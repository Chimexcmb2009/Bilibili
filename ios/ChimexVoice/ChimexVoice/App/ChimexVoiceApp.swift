import SwiftUI
import FirebaseCore
import FirebaseAppCheck
import FirebaseMessaging
import GoogleSignIn

final class ChimexAppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate, MessagingDelegate {
    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        if Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil {
            #if DEBUG
            AppCheck.setAppCheckProviderFactory(AppCheckDebugProviderFactory())
            #else
            AppCheck.setAppCheckProviderFactory(DeviceCheckProviderFactory())
            #endif
            FirebaseApp.configure()
            Messaging.messaging().delegate = self
        }
        UNUserNotificationCenter.current().delegate = self
        return true
    }

    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        Messaging.messaging().apnsToken = deviceToken
    }

    func application(_ app: UIApplication, open url: URL, options: [UIApplication.OpenURLOptionsKey: Any] = [:]) -> Bool {
        GIDSignIn.sharedInstance.handle(url)
    }

    nonisolated func messaging(_ messaging: Messaging, didReceiveRegistrationToken fcmToken: String?) {
        // Synced inside ChimexPushService once user session is active
    }
}

@main
struct ChimexVoiceApp: App {
    @UIApplicationDelegateAdaptor(ChimexAppDelegate.self) var delegate
    @StateObject private var auth = ChimexAuthService()
    @StateObject private var audio = ChimexAudioEngine()
    @StateObject private var repo = ChimexPlatformRepository()
    @StateObject private var webrtc = ChimexWebRtcService()
    @StateObject private var push = ChimexPushService()
    @StateObject private var ads = ChimexAdService()

    var body: some Scene {
        WindowGroup {
            ZStack {
                ChimexGlassBackground()
                if auth.currentUser != nil && auth.profile?.profileCompleted == true {
                    MainTabShellView()
                } else {
                    AuthOnboardingView()
                }
            }
            .environmentObject(auth)
            .environmentObject(audio)
            .environmentObject(repo)
            .environmentObject(webrtc)
            .environmentObject(push)
            .environmentObject(ads)
            .onAppear {
                ads.initializeAdsIfNeeded()
            }
            .onChange(of: auth.currentUser?.uid) { _, uid in
                if let uid {
                    repo.startObserving(uid: uid)
                    webrtc.startObserving(uid: uid)
                    push.observeNotifications(uid: uid)
                    ads.observeSubscription(uid: uid)
                    Task { await push.requestAuthorizationAndRegister(uid: uid) }
                } else {
                    repo.stopObserving()
                }
            }
        }
    }
}

struct MainTabShellView: View {
    @EnvironmentObject var webrtc: ChimexWebRtcService
    @EnvironmentObject var push: ChimexPushService
    @State private var selectedTab = 0
    @State private var showNotifications = false

    var body: some View {
        NavigationStack {
            TabView(selection: $selectedTab) {
                SocialFeedView()
                    .tabItem { Label("Feed", systemImage: "house.fill") }
                    .tag(0)
                VoiceStudioView()
                    .tabItem { Label("Studio", systemImage: "waveform") }
                    .tag(1)
                VoiceCloningView()
                    .tabItem { Label("Clone", systemImage: "mic.fill") }
                    .tag(2)
                ConnectHubView()
                    .tabItem { Label("Connect", systemImage: "bubble.left.and.bubble.right.fill") }
                    .tag(3)
                ProfileAndSettingsView()
                    .tabItem { Label("Profile", systemImage: "person.crop.circle.fill") }
                    .tag(4)
            }
            .navigationTitle(ChimexBranding.appName)
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button {
                        showNotifications = true
                    } label: {
                        ZStack(alignment: .topTrailing) {
                            Image(systemName: "bell.fill")
                            if push.unreadCount > 0 {
                                Text("\(push.unreadCount)")
                                    .font(.caption2.bold())
                                    .foregroundStyle(.white)
                                    .padding(4)
                                    .background(ChimexPalette.coral, in: Circle())
                                    .offset(x: 8, y: -8)
                            }
                        }
                    }
                }
            }
            .safeAreaInset(edge: .top) {
                if let incoming = webrtc.incomingCall {
                    IncomingCallOverlayView(call: incoming)
                }
            }
            .fullScreenCover(item: $webrtc.activeCall) { call in
                ActiveCallModalView(call: call)
            }
            .sheet(isPresented: $showNotifications) {
                NotificationsCenterSheet()
            }
        }
    }
}
