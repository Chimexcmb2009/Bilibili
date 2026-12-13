import Foundation
import UIKit
import FirebaseCore
import FirebaseAuth
import FirebaseFirestore
import GoogleSignIn

@MainActor
final class ChimexAuthService: ObservableObject {
    @Published var currentUser: User?
    @Published var profile: UserPrivateProfile?
    @Published var privacy: UserPrivacySettings = UserPrivacySettings()
    @Published var isBusy: Bool = false
    @Published var errorMessage: String?
    @Published var otpSentEmail: String?

    private let backend = ChimexBackendClient()
    private var authListener: AuthStateDidChangeListenerHandle?
    private var profileListener: ListenerRegistration?
    private var privacyListener: ListenerRegistration?

    init() {
        if ChimexRuntimeConfig.googleServiceConfigured {
            authListener = Auth.auth().addStateDidChangeListener { [weak self] _, user in
                Task { @MainActor in
                    self?.currentUser = user
                    if let uid = user?.uid {
                        self?.observeProfile(uid: uid)
                        await self?.updatePresence(uid: uid, isOnline: true)
                    } else {
                        self?.profileListener?.remove()
                        self?.privacyListener?.remove()
                        self?.profile = nil
                    }
                }
            }
        }
    }

    func signInWithGoogle() async {
        guard ChimexRuntimeConfig.googleServiceConfigured else {
            errorMessage = "GoogleService-Info.plist is required before Google Sign-In can initialize."
            return
        }
        guard let clientID = FirebaseApp.app()?.options.clientID else {
            errorMessage = "Missing Firebase OAuth clientID in GoogleService-Info.plist."
            return
        }
        isBusy = true
        errorMessage = nil
        defer { isBusy = false }

        do {
            GIDSignIn.sharedInstance.configuration = GIDConfiguration(clientID: clientID)
            guard let windowScene = UIApplication.shared.connectedScenes.first as? UIWindowScene,
                  let rootVC = windowScene.windows.first?.rootViewController else {
                throw NSError(domain: "ChimexAuth", code: -1, userInfo: [NSLocalizedDescriptionKey: "Unable to find root view controller."])
            }
            let result = try await GIDSignIn.sharedInstance.signIn(withPresenting: rootVC)
            guard let idToken = result.user.idToken?.tokenString else {
                throw NSError(domain: "ChimexAuth", code: -1, userInfo: [NSLocalizedDescriptionKey: "Missing Google ID token."])
            }
            let credential = GoogleAuthProvider.credential(
                withIDToken: idToken,
                accessToken: result.user.accessToken.tokenString
            )
            let authResult = try await Auth.auth().signIn(with: credential)
            try await ensureUserDocExists(user: authResult.user, method: "google")
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func requestEmailOtp(email: String) async {
        isBusy = true
        errorMessage = nil
        defer { isBusy = false }
        do {
            try await backend.requestEmailOtp(email: email.trimmingCharacters(in: .whitespacesAndNewlines))
            otpSentEmail = email
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func verifyEmailOtp(email: String, code: String, password: String) async {
        isBusy = true
        errorMessage = nil
        defer { isBusy = false }
        do {
            let token = try await backend.verifyEmailOtp(email: email, code: code, password: password)
            let result = try await Auth.auth().signIn(withCustomToken: token)
            try await ensureUserDocExists(user: result.user, method: "email_otp")
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func loginWithEmailPassword(email: String, password: String) async {
        isBusy = true
        errorMessage = nil
        defer { isBusy = false }
        do {
            let token = try await backend.loginWithPassword(email: email, password: password)
            let result = try await Auth.auth().signIn(withCustomToken: token)
            try await ensureUserDocExists(user: result.user, method: "email_password")
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func completeOnboarding(
        fullName: String,
        username: String,
        bio: String,
        language: String,
        age13Confirmed: Bool
    ) async {
        guard let uid = Auth.auth().currentUser?.uid else { return }
        isBusy = true
        errorMessage = nil
        defer { isBusy = false }

        let normalized = username.lowercased().filter { $0.isLetter || $0.isNumber || $0 == "_" }
        let db = ChimexRuntimeConfig.firestore
        let now = Int64(Date().timeIntervalSince1970 * 1000)

        do {
            try await db.collection("usernames").document(normalized).setData([
                "uid": uid,
                "username": normalized,
                "claimedAtMs": now
            ], merge: true)

            let email = Auth.auth().currentUser?.email ?? profile?.email ?? ""
            try await db.collection("users").document(uid).setData([
                "userId": uid,
                "fullName": fullName,
                "username": normalized,
                "email": email,
                "bio": bio,
                "preferredLanguage": language,
                "profileCompleted": true,
                "age13Confirmed": age13Confirmed,
                "createdAtMs": profile?.createdAtMs ?? now
            ], merge: true)

            try await db.collection("public_profiles").document(uid).setData([
                "userId": uid,
                "fullName": fullName,
                "username": normalized,
                "bio": bio,
                "preferredLanguage": language,
                "verified": false,
                "allowSearchDiscovery": true,
                "allowFollowerRequests": true,
                "updatedAtMs": now
            ], merge: true)

            try await db.collection("creator_directory").document(uid).setData([
                "userId": uid,
                "fullName": fullName,
                "username": normalized,
                "bio": bio,
                "preferredLanguage": language,
                "verified": false,
                "allowSearchDiscovery": true,
                "allowFollowerRequests": true,
                "updatedAtMs": now
            ], merge: true)
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func updatePrivacy(_ updated: UserPrivacySettings) async {
        guard let uid = Auth.auth().currentUser?.uid else { return }
        var copy = updated
        copy.updatedAtMs = Int64(Date().timeIntervalSince1970 * 1000)
        do {
            try await ChimexRuntimeConfig.firestore
                .collection("users")
                .document(uid)
                .collection("settings")
                .document("privacy")
                .setData([
                    "themeMode": copy.themeMode,
                    "allowSearchDiscovery": copy.allowSearchDiscovery,
                    "showEmailPublicly": copy.showEmailPublicly,
                    "showLocationPublicly": copy.showLocationPublicly,
                    "allowFollowerRequests": copy.allowFollowerRequests,
                    "showOnlineStatus": copy.showOnlineStatus,
                    "allowDirectMessagesFromAnyone": copy.allowDirectMessagesFromAnyone,
                    "allowCallsFromFriendsOnly": copy.allowCallsFromFriendsOnly,
                    "allowVoiceSharing": copy.allowVoiceSharing,
                    "personalizedAdsConsent": copy.personalizedAdsConsent,
                    "pushNotificationsEnabled": copy.pushNotificationsEnabled,
                    "updatedAtMs": copy.updatedAtMs
                ], merge: true)
            await updatePresence(uid: uid, isOnline: true)
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    func confirmAdult18(_ confirmed: Bool) async {
        guard let uid = Auth.auth().currentUser?.uid else { return }
        try? await ChimexRuntimeConfig.firestore.collection("users").document(uid).setData([
            "adult18Confirmed": confirmed
        ], merge: true)
    }

    func signOut() {
        if let uid = Auth.auth().currentUser?.uid {
            Task { await updatePresence(uid: uid, isOnline: false) }
        }
        try? Auth.auth().signOut()
        GIDSignIn.sharedInstance.signOut()
    }

    func deleteAccountPermanently() async {
        isBusy = true
        errorMessage = nil
        defer { isBusy = false }
        do {
            try await backend.deleteAccountPermanently()
            signOut()
        } catch {
            errorMessage = error.localizedDescription
        }
    }

    private func updatePresence(uid: String, isOnline: Bool) async {
        let visible = privacy.showOnlineStatus && isOnline
        try? await ChimexRuntimeConfig.firestore.collection("presence").document(uid).setData([
            "userId": uid,
            "isOnline": visible,
            "showOnlineStatus": privacy.showOnlineStatus,
            "lastSeenMs": Int64(Date().timeIntervalSince1970 * 1000)
        ], merge: true)
    }

    private func ensureUserDocExists(user: User, method: String) async throws {
        let docRef = ChimexRuntimeConfig.firestore.collection("users").document(user.uid)
        let snap = try await docRef.getDocument()
        if !snap.exists {
            try await docRef.setData([
                "userId": user.uid,
                "fullName": user.displayName ?? "",
                "email": user.email ?? "",
                "avatarUrl": user.photoURL?.absoluteString ?? "",
                "emailVerified": true,
                "verificationMethod": method,
                "profileCompleted": false,
                "createdAtMs": Int64(Date().timeIntervalSince1970 * 1000)
            ], merge: true)
        }
    }

    private func observeProfile(uid: String) {
        let db = ChimexRuntimeConfig.firestore
        profileListener?.remove()
        profileListener = db.collection("users").document(uid).addSnapshotListener { [weak self] snap, _ in
            guard let data = snap?.data() else { return }
            Task { @MainActor in
                self?.profile = UserPrivateProfile(
                    userId: data["userId"] as? String ?? uid,
                    fullName: data["fullName"] as? String ?? "",
                    username: data["username"] as? String ?? "",
                    email: data["email"] as? String ?? "",
                    phone: data["phone"] as? String ?? "",
                    bio: data["bio"] as? String ?? "",
                    location: data["location"] as? String ?? "",
                    birthday: data["birthday"] as? String ?? "",
                    gender: data["gender"] as? String ?? "",
                    preferredLanguage: data["preferredLanguage"] as? String ?? "en",
                    avatarUrl: data["avatarUrl"] as? String ?? "",
                    profileCompleted: data["profileCompleted"] as? Bool ?? false,
                    emailVerified: data["emailVerified"] as? Bool ?? false,
                    verificationMethod: data["verificationMethod"] as? String ?? "",
                    age13Confirmed: data["age13Confirmed"] as? Bool ?? false,
                    adult18Confirmed: data["adult18Confirmed"] as? Bool ?? false,
                    createdAtMs: data["createdAtMs"] as? Int64 ?? 0
                )
            }
        }

        privacyListener?.remove()
        privacyListener = db.collection("users").document(uid).collection("settings").document("privacy")
            .addSnapshotListener { [weak self] snap, _ in
                guard let data = snap?.data() else { return }
                Task { @MainActor in
                    self?.privacy = UserPrivacySettings(
                        themeMode: data["themeMode"] as? String ?? "SYSTEM",
                        allowSearchDiscovery: data["allowSearchDiscovery"] as? Bool ?? true,
                        showEmailPublicly: data["showEmailPublicly"] as? Bool ?? false,
                        showLocationPublicly: data["showLocationPublicly"] as? Bool ?? false,
                        allowFollowerRequests: data["allowFollowerRequests"] as? Bool ?? true,
                        showOnlineStatus: data["showOnlineStatus"] as? Bool ?? true,
                        allowDirectMessagesFromAnyone: data["allowDirectMessagesFromAnyone"] as? Bool ?? false,
                        allowCallsFromFriendsOnly: data["allowCallsFromFriendsOnly"] as? Bool ?? true,
                        allowVoiceSharing: data["allowVoiceSharing"] as? Bool ?? true,
                        personalizedAdsConsent: data["personalizedAdsConsent"] as? Bool ?? false,
                        pushNotificationsEnabled: data["pushNotificationsEnabled"] as? Bool ?? true,
                        updatedAtMs: data["updatedAtMs"] as? Int64 ?? 0
                    )
                }
            }
    }
}
