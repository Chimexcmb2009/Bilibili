import Foundation
import UserNotifications
import FirebaseAuth
import FirebaseFirestore
import FirebaseMessaging

@MainActor
final class ChimexPushService: NSObject, ObservableObject {
    @Published var notifications: [InAppNotification] = []
    @Published var unreadCount: Int = 0
    @Published var pendingDeepRoute: String?
    @Published var fcmToken: String = ""

    private var listener: ListenerRegistration?
    private let backend = ChimexBackendClient()

    func requestAuthorizationAndRegister(uid: String) async {
        let center = UNUserNotificationCenter.current()
        let granted = (try? await center.requestAuthorization(options: [.alert, .sound, .badge])) ?? false
        if granted {
            await MainActor.run { UIApplication.shared.registerForRemoteNotifications() }
        }
        if let token = try? await Messaging.messaging().token() {
            fcmToken = token
            await syncFcmToken(uid: uid, token: token)
        }
    }

    func observeNotifications(uid: String) {
        listener?.remove()
        listener = ChimexRuntimeConfig.firestore
            .collection("users")
            .document(uid)
            .collection("notifications")
            .order(by: "createdAtMs", descending: true)
            .limit(to: 60)
            .addSnapshotListener { [weak self] snap, _ in
                Task { @MainActor in
                    let items: [InAppNotification] = snap?.documents.compactMap { doc in
                        let d = doc.data()
                        return InAppNotification(
                            docId: doc.documentID,
                            recipientUid: d["recipientUid"] as? String ?? uid,
                            actorUid: d["actorUid"] as? String ?? "",
                            actorName: d["actorName"] as? String ?? "",
                            category: d["category"] as? String ?? "social",
                            title: d["title"] as? String ?? "",
                            body: d["body"] as? String ?? "",
                            targetRoute: d["targetRoute"] as? String ?? "",
                            targetId: d["targetId"] as? String ?? "",
                            isRead: d["isRead"] as? Bool ?? false,
                            createdAtMs: d["createdAtMs"] as? Int64 ?? 0
                        )
                    } ?? []
                    self?.notifications = items
                    self?.unreadCount = items.filter { !$0.isRead }.count
                }
            }
    }

    func markRead(uid: String, docId: String) async {
        try? await ChimexRuntimeConfig.firestore
            .collection("users")
            .document(uid)
            .collection("notifications")
            .document(docId)
            .updateData(["isRead": true])
    }

    func syncFcmToken(uid: String, token: String) async {
        guard !token.isEmpty else { return }
        try? await ChimexRuntimeConfig.firestore
            .collection("users")
            .document(uid)
            .collection("fcm_tokens")
            .document(token)
            .setData([
                "token": token,
                "platform": "ios",
                "updatedAtMs": Int64(Date().timeIntervalSince1970 * 1000)
            ], merge: true)
    }

    func notifyUser(recipientUid: String, title: String, body: String, category: String, route: String, targetId: String) async {
        await backend.sendNotification(
            recipientUid: recipientUid,
            title: title,
            body: body,
            category: category,
            targetRoute: route,
            targetId: targetId
        )
    }
}
