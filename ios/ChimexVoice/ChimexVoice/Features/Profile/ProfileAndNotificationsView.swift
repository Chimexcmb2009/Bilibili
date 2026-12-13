import SwiftUI

struct NotificationsCenterSheet: View {
    @EnvironmentObject var auth: ChimexAuthService
    @EnvironmentObject var push: ChimexPushService
    @Environment(\.dismiss) var dismiss

    var body: some View {
        NavigationStack {
            List(push.notifications) { item in
                HStack {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(item.title).font(.subheadline.bold())
                        Text(item.body).font(.caption).foregroundStyle(.secondary)
                    }
                    Spacer()
                    if !item.isRead {
                        Circle().fill(ChimexPalette.violet).frame(width: 8, height: 8)
                    }
                }
                .contentShape(Rectangle())
                .onTapGesture {
                    guard let uid = auth.currentUser?.uid else { return }
                    Task { await push.markRead(uid: uid, docId: item.docId) }
                }
            }
            .navigationTitle("Notifications")
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }
    }
}

struct ProfileAndSettingsView: View {
    @EnvironmentObject var auth: ChimexAuthService
    @EnvironmentObject var repo: ChimexPlatformRepository
    @EnvironmentObject var ads: ChimexAdService
    @EnvironmentObject var webrtc: ChimexWebRtcService
    @EnvironmentObject var audio: ChimexAudioEngine

    @State private var showDeleteConfirm = false
    @State private var showPlansSheet = false
    @State private var showBlockedSheet = false

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                ChimexGlassCard(strong: true) {
                    HStack(spacing: 14) {
                        Circle()
                            .fill(ChimexPalette.violet.opacity(0.25))
                            .frame(width: 58, height: 58)
                            .overlay(Text(String((auth.profile?.fullName ?? "C").prefix(1))).font(.title2.bold()))
                        VStack(alignment: .leading, spacing: 3) {
                            Text(auth.profile?.fullName ?? "Creator").font(.title3.bold())
                            Text("@\(auth.profile?.username ?? "chimex") • \(ads.currentPlan.title)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                    }
                }

                ChimexGlassCard {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Monetization & Creator Plans").font(.headline)
                        Text("Active Tier: \(ads.currentPlan.title) (\(ads.currentPlan.monthlyPrice))")
                            .font(.subheadline)
                        HStack {
                            Button("Manage Plans") { showPlansSheet = true }
                                .buttonStyle(.borderedProminent)
                            Button("Watch Rewarded Ad") {
                                ads.showRewardedAd(
                                    isCallActive: webrtc.activeCall != nil,
                                    isRecordingOrGenerating: audio.isRecording,
                                    adultConfirmed: auth.profile?.adult18Confirmed == true,
                                    personalizedAllowed: auth.privacy.personalizedAdsConsent
                                )
                            }
                            .buttonStyle(.bordered)
                        }
                        if let note = ads.statusNote {
                            Text(note).font(.caption).foregroundStyle(.secondary)
                        }
                    }
                }

                ChimexGlassCard {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Privacy, Safety & Controls").font(.headline)

                        Toggle("Allow Search Discovery", isOn: binding(\.allowSearchDiscovery))
                        Toggle("Show Online Status", isOn: binding(\.showOnlineStatus))
                        Toggle("Allow Calls From Friends Only", isOn: binding(\.allowCallsFromFriendsOnly))
                        Toggle("Allow Public Voice Sharing", isOn: binding(\.allowVoiceSharing))
                        Toggle("Push Notifications", isOn: binding(\.pushNotificationsEnabled))
                        Toggle("Confirm 18+ for Personalized Ads", isOn: Binding(
                            get: { auth.profile?.adult18Confirmed == true },
                            set: { newVal in Task { await auth.confirmAdult18(newVal) } }
                        ))
                        if auth.profile?.adult18Confirmed == true {
                            Toggle("Personalized Ads Consent", isOn: binding(\.personalizedAdsConsent))
                        }

                        Button("Blocked Accounts (\(repo.blocks.count))") {
                            showBlockedSheet = true
                        }
                        .buttonStyle(.bordered)
                    }
                }

                ChimexGlassCard {
                    VStack(spacing: 10) {
                        Button("Sign Out", role: .cancel) {
                            auth.signOut()
                        }
                        .frame(maxWidth: .infinity)
                        .buttonStyle(.bordered)

                        Button("Delete Account Permanently", role: .destructive) {
                            showDeleteConfirm = true
                        }
                        .frame(maxWidth: .infinity)
                        .buttonStyle(.bordered)
                    }
                }

                Text("\(ChimexBranding.appName) • Creator: \(ChimexBranding.creator)\n\(ChimexBranding.copyright)")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .multilineTextAlignment(.center)
                    .padding(.vertical, 8)
            }
            .padding()
        }
        .alert("Delete Account Permanently?", isPresented: $showDeleteConfirm) {
            Button("Delete Forever", role: .destructive) {
                Task { await auth.deleteAccountPermanently() }
            }
            Button("Cancel", role: .cancel) {}
        } message: {
            Text("This permanently erases your Chimex Voice profile, private data, voice clones, posts, and cloud files.")
        }
        .sheet(isPresented: $showPlansSheet) {
            NavigationStack {
                List(SubscriptionPlan.allCases) { plan in
                    HStack {
                        VStack(alignment: .leading) {
                            Text(plan.title).font(.headline)
                            Text("\(plan.monthlyPrice) • \(plan.adFree ? "Ad-Free + HD Studio" : "Ad-supported")")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Button(ads.currentPlan == plan ? "Active" : "Select") {
                            guard let uid = auth.currentUser?.uid else { return }
                            Task { await ads.selectPlan(uid: uid, plan: plan) }
                        }
                        .disabled(ads.currentPlan == plan)
                    }
                }
                .navigationTitle("Creator Plans")
                .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Done") { showPlansSheet = false } } }
            }
        }
        .sheet(isPresented: $showBlockedSheet) {
            NavigationStack {
                List(repo.blocks) { block in
                    HStack {
                        VStack(alignment: .leading) {
                            Text(block.blockedName).font(.subheadline.bold())
                            Text("@\(block.blockedUsername)").font(.caption).foregroundStyle(.secondary)
                        }
                        Spacer()
                        Button("Unblock") {
                            guard let uid = auth.currentUser?.uid else { return }
                            Task { await repo.unblockCreator(blockerUid: uid, blockedUid: block.blockedUid) }
                        }
                    }
                }
                .navigationTitle("Blocked Users")
                .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Done") { showBlockedSheet = false } } }
            }
        }
    }

    private func binding(_ keyPath: WritableKeyPath<UserPrivacySettings, Bool>) -> Binding<Bool> {
        Binding(
            get: { auth.privacy[keyPath: keyPath] },
            set: { newValue in
                var copy = auth.privacy
                copy[keyPath: keyPath] = newValue
                auth.privacy = copy
                Task { await auth.updatePrivacy(copy) }
            }
        )
    }
}
