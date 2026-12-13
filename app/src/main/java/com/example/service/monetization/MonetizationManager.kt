package com.example.service.monetization

import android.app.Activity
import android.content.Context
import android.os.Bundle
import com.example.BuildConfig
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionRecord
import com.google.ads.mediation.admob.AdMobAdapter
import com.google.android.gms.ads.AdError
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

data class AdConfigurationStatus(
    val sdkInitialized: Boolean,
    val bannerConfigured: Boolean,
    val nativeConfigured: Boolean,
    val interstitialConfigured: Boolean,
    val rewardedConfigured: Boolean
)

class MonetizationManager(
    private val appContext: Context,
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth
) {
    private var initialized = false
    private var interstitialAd: InterstitialAd? = null
    private var rewardedAd: RewardedAd? = null
    private var lastInterstitialShownAt = 0L

    fun getAdStatus(): AdConfigurationStatus = AdConfigurationStatus(
        sdkInitialized = initialized,
        bannerConfigured = isUnitConfigured(BuildConfig.ADMOB_BANNER_UNIT_ID),
        nativeConfigured = isUnitConfigured(BuildConfig.ADMOB_NATIVE_UNIT_ID),
        interstitialConfigured = isUnitConfigured(BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID),
        rewardedConfigured = isUnitConfigured(BuildConfig.ADMOB_REWARDED_UNIT_ID)
    )

    fun initializeAdsIfConfigured() {
        if (initialized) return
        if (BuildConfig.ADMOB_APP_ID.isBlank()) return
        runCatching {
            MobileAds.initialize(appContext) {}
            initialized = true
        }
    }

    fun buildAdRequest(personalizedAllowed: Boolean): AdRequest {
        val builder = AdRequest.Builder()
        if (!personalizedAllowed) {
            val extras = Bundle().apply { putString("npa", "1") }
            builder.addNetworkExtrasBundle(AdMobAdapter::class.java, extras)
        }
        return builder.build()
    }

    fun preloadInterstitialIfEligible(
        isAdFreePlan: Boolean,
        personalizedAllowed: Boolean
    ) {
        if (isAdFreePlan) return
        val unitId = BuildConfig.ADMOB_INTERSTITIAL_UNIT_ID
        if (!isUnitConfigured(unitId)) return
        initializeAdsIfConfigured()
        InterstitialAd.load(
            appContext,
            unitId,
            buildAdRequest(personalizedAllowed),
            object : InterstitialAdLoadCallback() {
                override fun onAdLoaded(ad: InterstitialAd) {
                    interstitialAd = ad
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    interstitialAd = null
                }
            }
        )
    }

    /**
     * Strictly non-intrusive: never interrupts active calls, mic capture, or active synthesis,
     * and respects at least a 3-minute cooldown between interstitial impressions.
     */
    fun maybeShowInterstitial(
        activity: Activity?,
        isCallActive: Boolean,
        isRecordingMic: Boolean,
        isSynthesizing: Boolean,
        isAdFreePlan: Boolean
    ): Boolean {
        if (activity == null || isAdFreePlan || isCallActive || isRecordingMic || isSynthesizing) {
            return false
        }
        val ad = interstitialAd ?: return false
        val now = System.currentTimeMillis()
        if (now - lastInterstitialShownAt < 180_000L) return false
        lastInterstitialShownAt = now
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() {
                interstitialAd = null
            }

            override fun onAdFailedToShowFullScreenContent(error: AdError) {
                interstitialAd = null
            }
        }
        ad.show(activity)
        return true
    }

    fun loadAndShowRewarded(
        activity: Activity?,
        personalizedAllowed: Boolean,
        onRewardEarned: () -> Unit,
        onUnavailable: (String) -> Unit
    ) {
        val unitId = BuildConfig.ADMOB_REWARDED_UNIT_ID
        if (!isUnitConfigured(unitId)) {
            onUnavailable("Rewarded Ad Unit ID is not configured in Secrets (ADMOB_REWARDED_UNIT_ID).")
            return
        }
        if (activity == null) {
            onUnavailable("Activity context required to display rewarded ad.")
            return
        }
        initializeAdsIfConfigured()
        val cached = rewardedAd
        if (cached != null) {
            cached.show(activity) { onRewardEarned() }
            rewardedAd = null
            return
        }
        RewardedAd.load(
            appContext,
            unitId,
            buildAdRequest(personalizedAllowed),
            object : RewardedAdLoadCallback() {
                override fun onAdLoaded(ad: RewardedAd) {
                    rewardedAd = ad
                    ad.show(activity) { onRewardEarned() }
                }

                override fun onAdFailedToLoad(error: LoadAdError) {
                    rewardedAd = null
                    onUnavailable(error.message)
                }
            }
        )
    }

    fun observeSubscription(): Flow<SubscriptionRecord> = flow {
        val uid = auth.currentUser?.uid ?: throw IllegalStateException("Sign in required.")
        emitAll(
            db.collection("users").document(uid)
                .collection("subscriptions").document("current")
                .snapshots()
                .map { snap ->
                    snap.toObject(SubscriptionRecord::class.java)
                        ?: SubscriptionRecord(userId = uid, planId = SubscriptionPlan.FREE.id, status = "active")
                }
                .catch { error ->
                    if (error is CancellationException) throw error
                    emit(SubscriptionRecord(userId = uid, planId = SubscriptionPlan.FREE.id, status = "active"))
                }
        )
    }

    suspend fun selectSubscriptionPlan(plan: SubscriptionPlan): Result<Unit> {
        val uid = auth.currentUser?.uid
            ?: return Result.failure(IllegalStateException("Sign in required."))
        return try {
            val status = if (plan == SubscriptionPlan.FREE) "active" else "pending"
            db.collection("users").document(uid)
                .collection("subscriptions").document("current")
                .set(
                    mapOf(
                        "userId" to uid,
                        "planId" to plan.id,
                        "status" to status,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    companion object {
        fun isUnitConfigured(unitId: String): Boolean {
            val trimmed = unitId.trim()
            return trimmed.startsWith("ca-app-pub-") && trimmed.contains("/")
        }
    }
}
