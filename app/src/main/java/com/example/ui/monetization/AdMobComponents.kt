package com.example.ui.monetization

import android.app.Activity
import android.view.ViewGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.MonetizationOn
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.BuildConfig
import com.example.data.repository.findActivity
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.SubscriptionRecord
import com.example.service.monetization.AdConfigurationStatus
import com.example.service.monetization.MonetizationManager
import com.example.ui.components.GlassCard
import com.example.ui.components.GlassPrimaryButton
import com.example.ui.components.GlassSecondaryButton
import com.example.ui.components.GlassStatusBanner
import com.example.ui.notifications.SafetyMonetizationUiState
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView

@Composable
fun AdMobBannerSlot(
    isAdFreePlan: Boolean,
    personalizedAllowed: Boolean,
    monetizationManager: MonetizationManager?,
    modifier: Modifier = Modifier
) {
    if (isAdFreePlan || monetizationManager == null) return
    val unitId = BuildConfig.ADMOB_BANNER_UNIT_ID
    if (!MonetizationManager.isUnitConfigured(unitId)) return

    GlassCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("admob_banner_slot"),
        contentPadding = PaddingValues(6.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Sponsored",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            AndroidView(
                modifier = Modifier.fillMaxWidth(),
                factory = { ctx ->
                    AdView(ctx).apply {
                        setAdSize(AdSize.BANNER)
                        adUnitId = unitId
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT
                        )
                        loadAd(monetizationManager.buildAdRequest(personalizedAllowed))
                    }
                }
            )
        }
    }
}

@Composable
fun MonetizationAndSubscriptionsScreen(
    subscription: SubscriptionRecord,
    adStatus: AdConfigurationStatus,
    personalizedAdsAllowed: Boolean,
    ageConfirmed18Plus: Boolean,
    uiState: SafetyMonetizationUiState,
    monetizationManager: MonetizationManager?,
    onSelectPlan: (SubscriptionPlan) -> Unit,
    onDismissMessages: () -> Unit,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val activity: Activity? = context.findActivity()
    var rewardNotice by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("monetization_back_button")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                }
                Spacer(Modifier.width(4.dp))
                Text(
                    text = "Creator Plans & Ads",
                    style = MaterialTheme.typography.headlineMedium
                )
            }

            uiState.statusMessage?.let { msg ->
                GlassStatusBanner(
                    title = "Updated",
                    message = msg,
                    icon = Icons.Rounded.CheckCircle,
                    accentColor = MaterialTheme.colorScheme.tertiary,
                    actionLabel = "Dismiss",
                    onActionClick = onDismissMessages
                )
            }
            uiState.errorMessage?.let { err ->
                GlassStatusBanner(
                    title = "Monetization Notice",
                    message = err,
                    icon = Icons.Rounded.ErrorOutline,
                    accentColor = MaterialTheme.colorScheme.error,
                    actionLabel = "Dismiss",
                    onActionClick = onDismissMessages
                )
            }
            rewardNotice?.let { notice ->
                GlassStatusBanner(
                    title = "Rewarded Ad",
                    message = notice,
                    icon = Icons.Rounded.AutoAwesome,
                    accentColor = MaterialTheme.colorScheme.primary
                )
            }

            SubscriptionPlan.entries.forEach { plan ->
                val isCurrent = subscription.planId == plan.id
                GlassCard(
                    strong = isCurrent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("plan_card_${plan.id}")
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.WorkspacePremium,
                                    contentDescription = null,
                                    tint = if (plan.adFree) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.secondary
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(plan.title, style = MaterialTheme.typography.titleMedium)
                            }
                            Text(
                                text = plan.priceLabel,
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Text(
                            text = plan.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (isCurrent) {
                            Text(
                                text = if (subscription.status == "active") "Current Active Plan" else "Selected (${subscription.status})",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        } else {
                            GlassPrimaryButton(
                                text = if (plan == SubscriptionPlan.FREE) "Switch to Free" else "Select ${plan.title}",
                                onClick = { onSelectPlan(plan) },
                                isLoading = uiState.isBusy,
                                testTag = "select_plan_${plan.id}"
                            )
                        }
                    }
                }
            }

            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.MonetizationOn, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text("AdMob & Safety Guardrails", style = MaterialTheme.typography.titleMedium)
                    }
                    Text(
                        text = "Ads never interrupt active WebRTC calls, microphone voice cloning, or live synthesis. " +
                            "Personalized ads require both 18+ age confirmation and opt-in (${if (personalizedAdsAllowed && ageConfirmed18Plus) "Personalized" else "Non-Personalized"}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    StatusItem("AdMob Banner Unit", if (adStatus.bannerConfigured) "Configured" else "Needs ADMOB_BANNER_UNIT_ID")
                    StatusItem("AdMob Native Unit", if (adStatus.nativeConfigured) "Configured" else "Needs ADMOB_NATIVE_UNIT_ID")
                    StatusItem("AdMob Interstitial Unit", if (adStatus.interstitialConfigured) "Configured" else "Needs ADMOB_INTERSTITIAL_UNIT_ID")
                    StatusItem("AdMob Rewarded Unit", if (adStatus.rewardedConfigured) "Configured" else "Needs ADMOB_REWARDED_UNIT_ID")

                    Spacer(Modifier.height(4.dp))
                    GlassSecondaryButton(
                        text = "Watch Rewarded Ad for Priority Boost",
                        onClick = {
                            monetizationManager?.loadAndShowRewarded(
                                activity = activity,
                                personalizedAllowed = personalizedAdsAllowed && ageConfirmed18Plus,
                                onRewardEarned = { rewardNotice = "Priority synthesis boost unlocked for this session!" },
                                onUnavailable = { reason -> rewardNotice = reason }
                            )
                        },
                        testTag = "watch_rewarded_ad_button"
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusItem(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
    }
}
