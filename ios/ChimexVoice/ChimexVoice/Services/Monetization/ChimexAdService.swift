import Foundation
import SwiftUI
import GoogleMobileAds
import FirebaseFirestore

@MainActor
final class ChimexAdService: NSObject, ObservableObject {
    @Published var currentPlan: SubscriptionPlan = .free
    @Published var isLoadingAd: Bool = false
    @Published var rewardCreditsEarned: Int = 0
    @Published var statusNote: String?

    private var listener: ListenerRegistration?
    private var rewardedAd: GADRewardedAd?

    var bannerUnitId: String { ChimexRuntimeConfig.infoValue("ADMOB_BANNER_UNIT_ID") }
    var rewardedUnitId: String { ChimexRuntimeConfig.infoValue("ADMOB_REWARDED_UNIT_ID") }
    var isBannerConfigured: Bool { !bannerUnitId.isEmpty }
    var isRewardedConfigured: Bool { !rewardedUnitId.isEmpty }

    func initializeAdsIfNeeded() {
        GADMobileAds.sharedInstance().start(completionHandler: nil)
    }

    func observeSubscription(uid: String) {
        listener?.remove()
        listener = ChimexRuntimeConfig.firestore
            .collection("users")
            .document(uid)
            .collection("subscriptions")
            .document("active")
            .addSnapshotListener { [weak self] snap, _ in
                Task { @MainActor in
                    let planRaw = snap?.data()?["planId"] as? String ?? "free"
                    self?.currentPlan = SubscriptionPlan(rawValue: planRaw) ?? .free
                }
            }
    }

    func selectPlan(uid: String, plan: SubscriptionPlan) async {
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        try? await ChimexRuntimeConfig.firestore
            .collection("users")
            .document(uid)
            .collection("subscriptions")
            .document("active")
            .setData([
                "userId": uid,
                "planId": plan.rawValue,
                "status": "active",
                "adFree": plan.adFree,
                "updatedAtMs": now
            ], merge: true)
    }

    func showRewardedAd(
        isCallActive: Bool,
        isRecordingOrGenerating: Bool,
        adultConfirmed: Bool,
        personalizedAllowed: Bool
    ) {
        guard !isCallActive && !isRecordingOrGenerating else {
            statusNote = "Ads are paused while recording, generating speech, or inside an active call."
            return
        }
        guard isRewardedConfigured else {
            statusNote = "ADMOB_REWARDED_UNIT_ID is not configured yet in Secrets.xcconfig."
            return
        }
        let request = GADRequest()
        if !adultConfirmed || !personalizedAllowed {
            let extras = GADExtras()
            extras.additionalParameters = ["npa": "1"]
            request.register(extras)
        }
        isLoadingAd = true
        GADRewardedAd.load(withAdUnitID: rewardedUnitId, request: request) { [weak self] ad, error in
            Task { @MainActor in
                self?.isLoadingAd = false
                if let error {
                    self?.statusNote = error.localizedDescription
                    return
                }
                guard let ad,
                      let windowScene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
                      let root = windowScene.windows.first?.rootViewController else { return }
                self?.rewardedAd = ad
                ad.present(fromRootViewController: root) {
                    self?.rewardCreditsEarned += 3
                    self?.statusNote = "Reward unlocked: +3 Pro Studio priority credits."
                }
            }
        }
    }
}

struct ChimexAdBannerRepresentable: UIViewRepresentable {
    let unitId: String
    let personalizedAllowed: Bool

    func makeUIView(context: Context) -> GADBannerView {
        let banner = GADBannerView(adSize: GADAdSizeBanner)
        banner.adUnitID = unitId
        if let scene = UIApplication.shared.connectedScenes.first as? UIWindowScene {
            banner.rootViewController = scene.windows.first?.rootViewController
        }
        let request = GADRequest()
        if !personalizedAllowed {
            let extras = GADExtras()
            extras.additionalParameters = ["npa": "1"]
            request.register(extras)
        }
        banner.load(request)
        return banner
    }

    func updateUIView(_ uiView: GADBannerView, context: Context) {}
}
