import Foundation
import FirebaseCore
import FirebaseFirestore

enum ChimexRuntimeConfig {
    static let defaultDatabaseId = "ai-studio-android-chimexvo-d0bd37eb-e641-44ec-b5ac-727641987900"
    static let defaultFunctionsBaseUrl = "https://us-central1-gen-lang-client-0996731832.cloudfunctions.net/api/"

    static func infoValue(_ key: String) -> String {
        let raw = (Bundle.main.object(forInfoDictionaryKey: key) as? String ?? "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        if raw.isEmpty || raw.hasPrefix("$(") || raw.uppercased() == "UNCONFIGURED" {
            return ""
        }
        return raw
    }

    static var firestoreDatabaseId: String {
        let fromPlist = infoValue("CHIMEX_FIRESTORE_DATABASE_ID")
        return fromPlist.isEmpty ? defaultDatabaseId : fromPlist
    }

    static var functionsBaseUrl: String {
        let fromPlist = infoValue("CHIMEX_FUNCTIONS_BASE_URL")
        return fromPlist.isEmpty ? defaultFunctionsBaseUrl : fromPlist
    }

    static var firestore: Firestore {
        if let app = FirebaseApp.app() {
            return Firestore.firestore(app: app, database: firestoreDatabaseId)
        }
        return Firestore.firestore(database: firestoreDatabaseId)
    }

    static var googleServiceConfigured: Bool {
        Bundle.main.path(forResource: "GoogleService-Info", ofType: "plist") != nil && FirebaseApp.app() != nil
    }
}
