import Foundation
import FirebaseAuth

struct ChimexIceServerDto: Codable {
    let urls: [String]
    let username: String?
    let credential: String?
}

final class ChimexBackendClient {
    private let session: URLSession = .shared

    private func endpointURL(_ path: String) -> URL? {
        let base = ChimexRuntimeConfig.functionsBaseUrl
        let normalizedBase = base.hasSuffix("/") ? base : base + "/"
        let cleanPath = path.hasPrefix("/") ? String(path.dropFirst()) : path
        return URL(string: normalizedBase + cleanPath)
    }

    private func authToken() async throws -> String {
        guard let user = Auth.auth().currentUser else {
            throw NSError(domain: "ChimexAuth", code: 401, userInfo: [NSLocalizedDescriptionKey: "Sign in required before calling Chimex backend."])
        }
        return try await user.getIDToken()
    }

    func requestEmailOtp(email: String) async throws {
        try await postJson(path: "auth/request-otp", body: ["email": email], requiresAuth: false)
    }

    func verifyEmailOtp(email: String, code: String, password: String) async throws -> String {
        let data = try await postJson(
            path: "auth/verify-otp",
            body: ["email": email, "code": code, "password": password],
            requiresAuth: false
        )
        let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        guard let customToken = json["customToken"] as? String, !customToken.isEmpty else {
            throw NSError(domain: "ChimexBackend", code: 500, userInfo: [NSLocalizedDescriptionKey: "Missing customToken from backend."])
        }
        return customToken
    }

    func loginWithPassword(email: String, password: String) async throws -> String {
        let data = try await postJson(
            path: "auth/login-password",
            body: ["email": email, "password": password],
            requiresAuth: false
        )
        let json = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
        guard let customToken = json["customToken"] as? String, !customToken.isEmpty else {
            throw NSError(domain: "ChimexBackend", code: 500, userInfo: [NSLocalizedDescriptionKey: "Missing customToken from backend."])
        }
        return customToken
    }

    func sendNotification(
        recipientUid: String,
        title: String,
        body: String,
        category: String,
        targetRoute: String,
        targetId: String
    ) async {
        _ = try? await postJson(
            path: "notifications/send",
            body: [
                "recipientUid": recipientUid,
                "title": title,
                "body": body,
                "category": category,
                "targetRoute": targetRoute,
                "targetId": targetId
            ],
            requiresAuth: true
        )
    }

    func fetchIceConfig() async -> [ChimexIceServerDto] {
        guard let url = endpointURL("rtc/ice-config"),
              let token = try? await authToken() else {
            return [ChimexIceServerDto(urls: ["stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302"], username: nil, credential: nil)]
        }
        var request = URLRequest(url: url)
        request.httpMethod = "GET"
        request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        do {
            let (data, response) = try await session.data(for: request)
            guard let http = response as? HTTPURLResponse, (200..<300).contains(http.statusCode),
                  let json = try JSONSerialization.jsonObject(with: data) as? [String: Any],
                  let serversRaw = json["iceServers"] else {
                return [ChimexIceServerDto(urls: ["stun:stun.l.google.com:19302"], username: nil, credential: nil)]
            }
            let serversData = try JSONSerialization.data(withJSONObject: serversRaw)
            return try JSONDecoder().decode([ChimexIceServerDto].self, from: serversData)
        } catch {
            return [ChimexIceServerDto(urls: ["stun:stun.l.google.com:19302"], username: nil, credential: nil)]
        }
    }

    func deleteAccountPermanently() async throws {
        _ = try await postJson(path: "account/delete", body: [:], requiresAuth: true)
    }

    @discardableResult
    private func postJson(path: String, body: [String: Any], requiresAuth: Bool) async throws -> Data {
        guard let url = endpointURL(path) else {
            throw NSError(domain: "ChimexBackend", code: 400, userInfo: [NSLocalizedDescriptionKey: "Invalid Cloud Functions URL."])
        }
        var request = URLRequest(url: url)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        if requiresAuth {
            let token = try await authToken()
            request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        }
        request.httpBody = try JSONSerialization.data(withJSONObject: body)
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else {
            throw NSError(domain: "ChimexBackend", code: -1, userInfo: [NSLocalizedDescriptionKey: "No HTTP response received."])
        }
        if !(200..<300).contains(http.statusCode) {
            let obj = (try? JSONSerialization.jsonObject(with: data) as? [String: Any]) ?? [:]
            let msg = obj["error"] as? String ?? "Backend error HTTP \(http.statusCode)"
            throw NSError(domain: "ChimexBackend", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: msg])
        }
        return data
    }
}
