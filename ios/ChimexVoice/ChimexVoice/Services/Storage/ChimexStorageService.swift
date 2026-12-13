import Foundation
import FirebaseStorage

final class ChimexStorageService {
    private var storage: Storage { Storage.storage() }

    func uploadData(_ data: Data, path: String, contentType: String) async throws -> String {
        let ref = storage.reference(withPath: path)
        let metadata = StorageMetadata()
        metadata.contentType = contentType
        _ = try await ref.putDataAsync(data, metadata: metadata)
        let url = try await ref.downloadURL()
        return url.absoluteString
    }

    func uploadFile(url: URL, path: String, contentType: String) async throws -> String {
        let ref = storage.reference(withPath: path)
        let metadata = StorageMetadata()
        metadata.contentType = contentType
        _ = try await ref.putFileAsync(from: url, metadata: metadata)
        let download = try await ref.downloadURL()
        return download.absoluteString
    }
}
