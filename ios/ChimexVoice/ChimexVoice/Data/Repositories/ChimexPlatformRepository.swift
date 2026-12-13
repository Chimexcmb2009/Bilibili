import Foundation
import FirebaseFirestore

@MainActor
final class ChimexPlatformRepository: ObservableObject {
    @Published var generations: [AudioGenerationRecord] = []
    @Published var customVoices: [CustomVoiceRecord] = []
    @Published var creators: [CreatorDirectoryEntry] = []
    @Published var posts: [SocialPost] = []
    @Published var comments: [PostComment] = []
    @Published var incomingRequests: [FriendRequestRecord] = []
    @Published var chats: [ChatThread] = []
    @Published var activeMessages: [ChatMessage] = []
    @Published var channels: [CommunityChannel] = []
    @Published var channelPosts: [ChannelPost] = []
    @Published var blocks: [UserBlockRecord] = []
    @Published var blockedUids: Set<String> = []
    @Published var followingUids: Set<String> = []
    @Published var friendUids: Set<String> = []
    @Published var likedPostIds: Set<String> = []
    @Published var subscribedChannelIds: Set<String> = []

    private var listeners: [ListenerRegistration] = []
    private var activeChatListener: ListenerRegistration?
    private var activeCommentsListener: ListenerRegistration?
    private var activeChannelPostsListener: ListenerRegistration?

    private var db: Firestore { ChimexRuntimeConfig.firestore }
    private let storage = ChimexStorageService()
    private let backend = ChimexBackendClient()

    func startObserving(uid: String) {
        stopObserving()

        listeners.append(
            db.collection("users").document(uid).collection("audio_generations")
                .order(by: "createdAtMs", descending: true)
                .limit(to: 80)
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        self?.generations = snap?.documents.compactMap { Self.decodeGeneration($0) } ?? []
                    }
                }
        )

        listeners.append(
            db.collection("users").document(uid).collection("custom_voices")
                .order(by: "createdAtMs", descending: true)
                .limit(to: 50)
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        self?.customVoices = snap?.documents.compactMap { Self.decodeCustomVoice($0) } ?? []
                    }
                }
        )

        listeners.append(
            db.collection("creator_directory")
                .whereField("allowSearchDiscovery", isEqualTo: true)
                .limit(to: 80)
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        self?.creators = snap?.documents.compactMap { d in
                            let data = d.data()
                            return CreatorDirectoryEntry(
                                userId: d.documentID,
                                fullName: data["fullName"] as? String ?? "",
                                username: data["username"] as? String ?? "",
                                bio: data["bio"] as? String ?? "",
                                avatarUrl: data["avatarUrl"] as? String ?? "",
                                preferredLanguage: data["preferredLanguage"] as? String ?? "en",
                                verified: data["verified"] as? Bool ?? false,
                                allowSearchDiscovery: data["allowSearchDiscovery"] as? Bool ?? true,
                                allowFollowerRequests: data["allowFollowerRequests"] as? Bool ?? true,
                                updatedAtMs: data["updatedAtMs"] as? Int64 ?? 0
                            )
                        }.filter { $0.userId != uid } ?? []
                    }
                }
        )

        listeners.append(
            db.collection("posts")
                .order(by: "createdAtMs", descending: true)
                .limit(to: 80)
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        self?.posts = snap?.documents.compactMap { Self.decodePost($0) } ?? []
                    }
                }
        )

        listeners.append(
            db.collection("follows")
                .whereField("followerUid", isEqualTo: uid)
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        self?.followingUids = Set(snap?.documents.compactMap { $0.data()["followeeUid"] as? String } ?? [])
                    }
                }
        )

        listeners.append(
            db.collection("friends")
                .whereField("participantUids", arrayContains: uid)
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        let pairs = snap?.documents.compactMap { $0.data()["participantUids"] as? [String] } ?? []
                        self?.friendUids = Set(pairs.flatMap { $0 }.filter { $0 != uid })
                    }
                }
        )

        listeners.append(
            db.collection("friend_requests")
                .whereField("receiverUid", isEqualTo: uid)
                .whereField("status", isEqualTo: "pending")
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        self?.incomingRequests = snap?.documents.compactMap { d in
                            let x = d.data()
                            return FriendRequestRecord(
                                docId: d.documentID,
                                senderUid: x["senderUid"] as? String ?? "",
                                senderName: x["senderName"] as? String ?? "",
                                senderUsername: x["senderUsername"] as? String ?? "",
                                senderAvatarUrl: x["senderAvatarUrl"] as? String ?? "",
                                receiverUid: x["receiverUid"] as? String ?? uid,
                                status: x["status"] as? String ?? "pending",
                                createdAtMs: x["createdAtMs"] as? Int64 ?? 0
                            )
                        } ?? []
                    }
                }
        )

        listeners.append(
            db.collection("chats")
                .whereField("memberUids", arrayContains: uid)
                .order(by: "updatedAtMs", descending: true)
                .limit(to: 60)
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        self?.chats = snap?.documents.compactMap { Self.decodeChat($0) } ?? []
                    }
                }
        )

        listeners.append(
            db.collection("channels")
                .order(by: "createdAtMs", descending: true)
                .limit(to: 60)
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        self?.channels = snap?.documents.compactMap { Self.decodeChannel($0) } ?? []
                    }
                }
        )

        listeners.append(
            db.collection("blocks")
                .whereField("blockerUid", isEqualTo: uid)
                .addSnapshotListener { [weak self] snap, _ in
                    Task { @MainActor in
                        let list = snap?.documents.compactMap { d -> UserBlockRecord in
                            let x = d.data()
                            return UserBlockRecord(
                                blockerUid: x["blockerUid"] as? String ?? uid,
                                blockedUid: x["blockedUid"] as? String ?? "",
                                blockedName: x["blockedName"] as? String ?? "",
                                blockedUsername: x["blockedUsername"] as? String ?? "",
                                createdAtMs: x["createdAtMs"] as? Int64 ?? 0
                            )
                        } ?? []
                        self?.blocks = list
                        self?.blockedUids = Set(list.map(\.blockedUid))
                    }
                }
        )
    }

    func stopObserving() {
        listeners.forEach { $0.remove() }
        listeners.removeAll()
        activeChatListener?.remove()
        activeCommentsListener?.remove()
        activeChannelPostsListener?.remove()
    }

    func saveGeneration(_ record: AudioGenerationRecord) async throws {
        var copy = record
        if !record.localAudioPath.isEmpty {
            let url = URL(fileURLWithPath: record.localAudioPath)
            if let uploaded = try? await storage.uploadFile(url: url, path: "posts/\(record.userId)/gen_\(record.docId).wav", contentType: "audio/wav") {
                copy.remoteAudioUrl = uploaded
            }
        }
        try await db.collection("users").document(copy.userId).collection("audio_generations").document(copy.docId).setData([
            "docId": copy.docId,
            "userId": copy.userId,
            "title": copy.title,
            "sourceText": copy.sourceText,
            "voiceId": copy.voiceId,
            "voiceName": copy.voiceName,
            "languageCode": copy.languageCode,
            "speechSpeed": copy.speechSpeed,
            "speechPitch": copy.speechPitch,
            "format": copy.format,
            "provider": copy.provider,
            "localAudioPath": copy.localAudioPath,
            "remoteAudioUrl": copy.remoteAudioUrl,
            "durationMs": copy.durationMs,
            "fileSizeBytes": copy.fileSizeBytes,
            "categoryTag": copy.categoryTag,
            "isFavorite": copy.isFavorite,
            "createdAtMs": copy.createdAtMs
        ])
    }

    func saveCustomVoice(_ voice: CustomVoiceRecord) async throws {
        var copy = voice
        if !voice.localSamplePath.isEmpty {
            let url = URL(fileURLWithPath: voice.localSamplePath)
            if let uploaded = try? await storage.uploadFile(url: url, path: "voice_samples/\(voice.userId)/\(voice.docId).wav", contentType: "audio/wav") {
                copy.remoteSampleUrl = uploaded
            }
        }
        try await db.collection("users").document(copy.userId).collection("custom_voices").document(copy.docId).setData([
            "docId": copy.docId,
            "userId": copy.userId,
            "voiceName": copy.voiceName,
            "baseVoiceId": copy.baseVoiceId,
            "sourceType": copy.sourceType,
            "sourceDurationMs": copy.sourceDurationMs,
            "languageCode": copy.languageCode,
            "pitchOffset": copy.pitchOffset,
            "speedMultiplier": copy.speedMultiplier,
            "timbreSummary": copy.timbreSummary,
            "localSamplePath": copy.localSamplePath,
            "remoteSampleUrl": copy.remoteSampleUrl,
            "consentAttested": copy.consentAttested,
            "isFavorite": copy.isFavorite,
            "createdAtMs": copy.createdAtMs
        ])
    }

    func publishPost(profile: UserPrivateProfile, text: String, visibility: String, imageData: Data?, generation: AudioGenerationRecord?) async throws {
        let postId = UUID().uuidString
        var imageUrl = ""
        if let imageData {
            imageUrl = try await storage.uploadData(imageData, path: "posts/\(profile.userId)/\(postId).jpg", contentType: "image/jpeg")
        }
        let type = !imageUrl.isEmpty ? "image" : (generation != nil ? "audio" : "text")
        try await db.collection("posts").document(postId).setData([
            "docId": postId,
            "authorUid": profile.userId,
            "authorName": profile.fullName.isEmpty ? profile.username : profile.fullName,
            "authorUsername": profile.username,
            "authorAvatarUrl": profile.avatarUrl,
            "postType": type,
            "visibility": visibility,
            "text": text,
            "imageUrl": imageUrl,
            "audioUrl": generation?.remoteAudioUrl ?? "",
            "audioTitle": generation?.title ?? "",
            "audioDurationMs": generation?.durationMs ?? 0,
            "likesCount": 0,
            "commentsCount": 0,
            "repostsCount": 0,
            "createdAtMs": Int64(Date().timeIntervalSince1970 * 1000)
        ])
    }

    func toggleLike(post: SocialPost, uid: String) async {
        let likeRef = db.collection("posts").document(post.docId).collection("likes").document(uid)
        let postRef = db.collection("posts").document(post.docId)
        if likedPostIds.contains(post.docId) {
            likedPostIds.remove(post.docId)
            try? await likeRef.delete()
            try? await postRef.updateData(["likesCount": FieldValue.increment(Int64(-1))])
        } else {
            likedPostIds.insert(post.docId)
            try? await likeRef.setData(["userId": uid, "createdAtMs": Int64(Date().timeIntervalSince1970 * 1000)])
            try? await postRef.updateData(["likesCount": FieldValue.increment(Int64(1))])
        }
    }

    func observeComments(postId: String) {
        activeCommentsListener?.remove()
        activeCommentsListener = db.collection("posts").document(postId).collection("comments")
            .order(by: "createdAtMs", descending: false)
            .addSnapshotListener { [weak self] snap, _ in
                Task { @MainActor in
                    self?.comments = snap?.documents.compactMap { d in
                        let x = d.data()
                        return PostComment(
                            docId: d.documentID,
                            postId: postId,
                            authorUid: x["authorUid"] as? String ?? "",
                            authorName: x["authorName"] as? String ?? "",
                            authorUsername: x["authorUsername"] as? String ?? "",
                            authorAvatarUrl: x["authorAvatarUrl"] as? String ?? "",
                            text: x["text"] as? String ?? "",
                            replyToCommentId: x["replyToCommentId"] as? String ?? "",
                            replyToAuthorName: x["replyToAuthorName"] as? String ?? "",
                            createdAtMs: x["createdAtMs"] as? Int64 ?? 0
                        )
                    } ?? []
                }
            }
    }

    func submitComment(post: SocialPost, author: UserPrivateProfile, text: String, replyTo: PostComment?) async {
        let commentId = UUID().uuidString
        try? await db.collection("posts").document(post.docId).collection("comments").document(commentId).setData([
            "docId": commentId,
            "postId": post.docId,
            "authorUid": author.userId,
            "authorName": author.fullName.isEmpty ? author.username : author.fullName,
            "authorUsername": author.username,
            "text": text,
            "replyToCommentId": replyTo?.docId ?? "",
            "replyToAuthorName": replyTo?.authorName ?? "",
            "createdAtMs": Int64(Date().timeIntervalSince1970 * 1000)
        ])
        try? await db.collection("posts").document(post.docId).updateData(["commentsCount": FieldValue.increment(Int64(1))])
    }

    func toggleFollow(followerUid: String, followeeUid: String) async {
        let docId = "\(followerUid)_\(followeeUid)"
        let ref = db.collection("follows").document(docId)
        if followingUids.contains(followeeUid) {
            try? await ref.delete()
        } else {
            try? await ref.setData([
                "followerUid": followerUid,
                "followeeUid": followeeUid,
                "createdAtMs": Int64(Date().timeIntervalSince1970 * 1000)
            ])
        }
    }

    func openOrCreateDirectChat(me: UserPrivateProfile, other: CreatorDirectoryEntry) async -> String {
        let pair = [me.userId, other.userId].sorted()
        let chatId = "dm_\(pair[0])_\(pair[1])"
        let doc = db.collection("chats").document(chatId)
        let snap = try? await doc.getDocument()
        if snap?.exists != true {
            let now = Int64(Date().timeIntervalSince1970 * 1000)
            try? await doc.setData([
                "docId": chatId,
                "isGroup": false,
                "name": other.fullName,
                "memberUids": pair,
                "adminUids": pair,
                "memberNames": [me.userId: me.fullName, other.userId: other.fullName],
                "membersCanSendAudio": true,
                "membersCanAddOthers": false,
                "lastMessageText": "",
                "lastMessageType": "text",
                "updatedAtMs": now,
                "createdAtMs": now
            ])
        }
        return chatId
    }

    func createGroupChat(me: UserPrivateProfile, name: String, description: String, memberUids: [String]) async -> String {
        let chatId = "grp_\(UUID().uuidString)"
        let members = Array(Set([me.userId] + memberUids))
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        try? await db.collection("chats").document(chatId).setData([
            "docId": chatId,
            "isGroup": true,
            "name": name,
            "description": description,
            "memberUids": members,
            "adminUids": [me.userId],
            "membersCanSendAudio": true,
            "membersCanAddOthers": false,
            "lastMessageText": "Group created",
            "lastMessageType": "text",
            "updatedAtMs": now,
            "createdAtMs": now
        ])
        return chatId
    }

    func observeMessages(chatId: String) {
        activeChatListener?.remove()
        activeChatListener = db.collection("chats").document(chatId).collection("messages")
            .order(by: "createdAtMs", descending: false)
            .addSnapshotListener { [weak self] snap, _ in
                Task { @MainActor in
                    self?.activeMessages = snap?.documents.compactMap { d in
                        let x = d.data()
                        return ChatMessage(
                            docId: d.documentID,
                            chatId: chatId,
                            senderUid: x["senderUid"] as? String ?? "",
                            senderName: x["senderName"] as? String ?? "",
                            messageType: x["messageType"] as? String ?? "text",
                            text: x["text"] as? String ?? "",
                            mediaUrl: x["mediaUrl"] as? String ?? "",
                            audioDurationMs: x["audioDurationMs"] as? Int64 ?? 0,
                            reactions: x["reactions"] as? [String: String] ?? [:],
                            readByUids: x["readByUids"] as? [String] ?? [],
                            isDeleted: x["isDeleted"] as? Bool ?? false,
                            createdAtMs: x["createdAtMs"] as? Int64 ?? 0
                        )
                    } ?? []
                }
            }
    }

    func sendChatMessage(chat: ChatThread, me: UserPrivateProfile, text: String, voiceFileUrl: URL? = nil, durationMs: Int64 = 0) async {
        let msgId = UUID().uuidString
        var mediaUrl = ""
        var type = "text"
        if let voiceFileUrl {
            mediaUrl = (try? await storage.uploadFile(url: voiceFileUrl, path: "chats/\(chat.docId)/\(msgId).wav", contentType: "audio/wav")) ?? ""
            type = "voice_note"
        }
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        try? await db.collection("chats").document(chat.docId).collection("messages").document(msgId).setData([
            "docId": msgId,
            "chatId": chat.docId,
            "senderUid": me.userId,
            "senderName": me.fullName.isEmpty ? me.username : me.fullName,
            "messageType": type,
            "text": text,
            "mediaUrl": mediaUrl,
            "audioDurationMs": durationMs,
            "reactions": [:],
            "readByUids": [me.userId],
            "isDeleted": false,
            "createdAtMs": now
        ])
        try? await db.collection("chats").document(chat.docId).updateData([
            "lastMessageText": type == "voice_note" ? "Voice note" : text,
            "lastMessageType": type,
            "lastSenderUid": me.userId,
            "updatedAtMs": now
        ])
        for target in chat.memberUids where target != me.userId {
            await backend.sendNotification(
                recipientUid: target,
                title: chat.isGroup ? chat.name : me.fullName,
                body: type == "voice_note" ? "Sent a voice note" : text,
                category: "message",
                targetRoute: "chat",
                targetId: chat.docId
            )
        }
    }

    func createChannel(owner: UserPrivateProfile, name: String, description: String, isPrivate: Bool) async {
        let id = "chn_\(UUID().uuidString)"
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        try? await db.collection("channels").document(id).setData([
            "docId": id,
            "ownerUid": owner.userId,
            "ownerName": owner.fullName,
            "name": name,
            "description": description,
            "isPrivate": isPrivate,
            "adminUids": [owner.userId],
            "subscriberCount": 1,
            "createdAtMs": now
        ])
        try? await db.collection("channels").document(id).collection("members").document(owner.userId).setData([
            "userId": owner.userId,
            "displayName": owner.fullName,
            "role": "admin",
            "joinedAtMs": now
        ])
        subscribedChannelIds.insert(id)
    }

    func observeChannelPosts(channelId: String) {
        activeChannelPostsListener?.remove()
        activeChannelPostsListener = db.collection("channels").document(channelId).collection("posts")
            .order(by: "createdAtMs", descending: true)
            .addSnapshotListener { [weak self] snap, _ in
                Task { @MainActor in
                    self?.channelPosts = snap?.documents.compactMap { d in
                        let x = d.data()
                        return ChannelPost(
                            docId: d.documentID,
                            channelId: channelId,
                            authorUid: x["authorUid"] as? String ?? "",
                            authorName: x["authorName"] as? String ?? "",
                            isAnnouncement: x["isAnnouncement"] as? Bool ?? true,
                            text: x["text"] as? String ?? "",
                            audioUrl: x["audioUrl"] as? String ?? "",
                            audioTitle: x["audioTitle"] as? String ?? "",
                            imageUrl: x["imageUrl"] as? String ?? "",
                            createdAtMs: x["createdAtMs"] as? Int64 ?? 0
                        )
                    } ?? []
                }
            }
    }

    func publishChannelAnnouncement(channel: CommunityChannel, author: UserPrivateProfile, text: String) async {
        let id = UUID().uuidString
        try? await db.collection("channels").document(channel.docId).collection("posts").document(id).setData([
            "docId": id,
            "channelId": channel.docId,
            "authorUid": author.userId,
            "authorName": author.fullName,
            "isAnnouncement": true,
            "text": text,
            "createdAtMs": Int64(Date().timeIntervalSince1970 * 1000)
        ])
    }

    func blockCreator(blockerUid: String, creator: CreatorDirectoryEntry) async {
        let id = "\(blockerUid)_\(creator.userId)"
        try? await db.collection("blocks").document(id).setData([
            "blockerUid": blockerUid,
            "blockedUid": creator.userId,
            "blockedName": creator.fullName,
            "blockedUsername": creator.username,
            "createdAtMs": Int64(Date().timeIntervalSince1970 * 1000)
        ])
    }

    func unblockCreator(blockerUid: String, blockedUid: String) async {
        try? await db.collection("blocks").document("\(blockerUid)_\(blockedUid)").delete()
    }

    func submitReport(reporterUid: String, targetType: String, targetId: String, reason: String) async {
        let id = UUID().uuidString
        try? await db.collection("reports").document(id).setData([
            "docId": id,
            "reporterUid": reporterUid,
            "targetType": targetType,
            "targetId": targetId,
            "reason": reason,
            "createdAtMs": Int64(Date().timeIntervalSince1970 * 1000)
        ])
    }

    private static func decodeGeneration(_ doc: DocumentSnapshot) -> AudioGenerationRecord? {
        let x = doc.data() ?? [:]
        return AudioGenerationRecord(
            docId: doc.documentID,
            userId: x["userId"] as? String ?? "",
            title: x["title"] as? String ?? "",
            sourceText: x["sourceText"] as? String ?? "",
            voiceId: x["voiceId"] as? String ?? "",
            voiceName: x["voiceName"] as? String ?? "",
            languageCode: x["languageCode"] as? String ?? "en",
            speechSpeed: x["speechSpeed"] as? Double ?? 1.0,
            speechPitch: x["speechPitch"] as? Double ?? 1.0,
            format: x["format"] as? String ?? "wav",
            provider: x["provider"] as? String ?? "gemini_ai",
            localAudioPath: x["localAudioPath"] as? String ?? "",
            remoteAudioUrl: x["remoteAudioUrl"] as? String ?? "",
            durationMs: x["durationMs"] as? Int64 ?? 0,
            fileSizeBytes: x["fileSizeBytes"] as? Int64 ?? 0,
            categoryTag: x["categoryTag"] as? String ?? "Voice Studio",
            isFavorite: x["isFavorite"] as? Bool ?? false,
            createdAtMs: x["createdAtMs"] as? Int64 ?? 0
        )
    }

    private static func decodeCustomVoice(_ doc: DocumentSnapshot) -> CustomVoiceRecord? {
        let x = doc.data() ?? [:]
        return CustomVoiceRecord(
            docId: doc.documentID,
            userId: x["userId"] as? String ?? "",
            voiceName: x["voiceName"] as? String ?? "",
            baseVoiceId: x["baseVoiceId"] as? String ?? "Kore",
            sourceType: x["sourceType"] as? String ?? "microphone",
            sourceDurationMs: x["sourceDurationMs"] as? Int64 ?? 0,
            languageCode: x["languageCode"] as? String ?? "en",
            pitchOffset: x["pitchOffset"] as? Double ?? 0.0,
            speedMultiplier: x["speedMultiplier"] as? Double ?? 1.0,
            timbreSummary: x["timbreSummary"] as? String ?? "",
            localSamplePath: x["localSamplePath"] as? String ?? "",
            remoteSampleUrl: x["remoteSampleUrl"] as? String ?? "",
            consentAttested: x["consentAttested"] as? Bool ?? true,
            isFavorite: x["isFavorite"] as? Bool ?? false,
            createdAtMs: x["createdAtMs"] as? Int64 ?? 0
        )
    }

    private static func decodePost(_ doc: DocumentSnapshot) -> SocialPost? {
        let x = doc.data() ?? [:]
        return SocialPost(
            docId: doc.documentID,
            authorUid: x["authorUid"] as? String ?? "",
            authorName: x["authorName"] as? String ?? "",
            authorUsername: x["authorUsername"] as? String ?? "",
            authorAvatarUrl: x["authorAvatarUrl"] as? String ?? "",
            postType: x["postType"] as? String ?? "text",
            visibility: x["visibility"] as? String ?? "public",
            text: x["text"] as? String ?? "",
            imageUrl: x["imageUrl"] as? String ?? "",
            audioUrl: x["audioUrl"] as? String ?? "",
            audioTitle: x["audioTitle"] as? String ?? "",
            audioDurationMs: x["audioDurationMs"] as? Int64 ?? 0,
            sharedVoiceId: x["sharedVoiceId"] as? String ?? "",
            sharedVoiceName: x["sharedVoiceName"] as? String ?? "",
            sharedVoiceLanguage: x["sharedVoiceLanguage"] as? String ?? "",
            sharedVoiceBaseId: x["sharedVoiceBaseId"] as? String ?? "",
            repostOfPostId: x["repostOfPostId"] as? String ?? "",
            repostOfAuthorName: x["repostOfAuthorName"] as? String ?? "",
            likesCount: x["likesCount"] as? Int64 ?? 0,
            commentsCount: x["commentsCount"] as? Int64 ?? 0,
            repostsCount: x["repostsCount"] as? Int64 ?? 0,
            createdAtMs: x["createdAtMs"] as? Int64 ?? 0
        )
    }

    private static func decodeChat(_ doc: DocumentSnapshot) -> ChatThread? {
        let x = doc.data() ?? [:]
        return ChatThread(
            docId: doc.documentID,
            isGroup: x["isGroup"] as? Bool ?? false,
            name: x["name"] as? String ?? "",
            description: x["description"] as? String ?? "",
            avatarUrl: x["avatarUrl"] as? String ?? "",
            memberUids: x["memberUids"] as? [String] ?? [],
            adminUids: x["adminUids"] as? [String] ?? [],
            memberNames: x["memberNames"] as? [String: String] ?? [:],
            membersCanSendAudio: x["membersCanSendAudio"] as? Bool ?? true,
            membersCanAddOthers: x["membersCanAddOthers"] as? Bool ?? false,
            lastMessageText: x["lastMessageText"] as? String ?? "",
            lastMessageType: x["lastMessageType"] as? String ?? "text",
            lastSenderUid: x["lastSenderUid"] as? String ?? "",
            updatedAtMs: x["updatedAtMs"] as? Int64 ?? 0,
            createdAtMs: x["createdAtMs"] as? Int64 ?? 0
        )
    }

    private static func decodeChannel(_ doc: DocumentSnapshot) -> CommunityChannel? {
        let x = doc.data() ?? [:]
        return CommunityChannel(
            docId: doc.documentID,
            ownerUid: x["ownerUid"] as? String ?? "",
            ownerName: x["ownerName"] as? String ?? "",
            name: x["name"] as? String ?? "",
            description: x["description"] as? String ?? "",
            avatarUrl: x["avatarUrl"] as? String ?? "",
            isPrivate: x["isPrivate"] as? Bool ?? false,
            adminUids: x["adminUids"] as? [String] ?? [],
            subscriberCount: x["subscriberCount"] as? Int64 ?? 1,
            createdAtMs: x["createdAtMs"] as? Int64 ?? 0
        )
    }
}
