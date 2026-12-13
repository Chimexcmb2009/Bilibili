import Foundation
import FirebaseFirestore

enum ThemePreference: String, CaseIterable, Codable, Identifiable {
    case system = "SYSTEM"
    case light = "LIGHT"
    case dark = "DARK"
    var id: String { rawValue }
    var label: String {
        switch self {
        case .system: return "System"
        case .light: return "Light Glass"
        case .dark: return "Dark Glass"
        }
    }
}

struct UserPrivateProfile: Codable, Identifiable {
    var id: String { userId }
    var userId: String = ""
    var fullName: String = ""
    var username: String = ""
    var email: String = ""
    var phone: String = ""
    var bio: String = ""
    var location: String = ""
    var birthday: String = ""
    var gender: String = ""
    var preferredLanguage: String = "en"
    var avatarUrl: String = ""
    var profileCompleted: Bool = false
    var emailVerified: Bool = false
    var verificationMethod: String = ""
    var age13Confirmed: Bool = false
    var adult18Confirmed: Bool = false
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct UserPrivacySettings: Codable {
    var themeMode: String = "SYSTEM"
    var allowSearchDiscovery: Bool = true
    var showEmailPublicly: Bool = false
    var showLocationPublicly: Bool = false
    var allowFollowerRequests: Bool = true
    var showOnlineStatus: Bool = true
    var allowDirectMessagesFromAnyone: Bool = false
    var allowCallsFromFriendsOnly: Bool = true
    var allowVoiceSharing: Bool = true
    var personalizedAdsConsent: Bool = false
    var pushNotificationsEnabled: Bool = true
    var updatedAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct CreatorDirectoryEntry: Codable, Identifiable {
    var id: String { userId }
    var userId: String = ""
    var fullName: String = ""
    var username: String = ""
    var bio: String = ""
    var avatarUrl: String = ""
    var preferredLanguage: String = "en"
    var verified: Bool = false
    var allowSearchDiscovery: Bool = true
    var allowFollowerRequests: Bool = true
    var updatedAtMs: Int64 = 0
}

struct VoiceProfileOption: Identifiable, Hashable {
    let id: String
    let name: String
    let language: String
    let genderLabel: String
    let styleHint: String
    let geminiVoiceName: String
    let isDeviceFallback: Bool
}

struct AudioGenerationRecord: Codable, Identifiable {
    var id: String { docId }
    var docId: String = UUID().uuidString
    var userId: String = ""
    var title: String = ""
    var sourceText: String = ""
    var voiceId: String = ""
    var voiceName: String = ""
    var languageCode: String = "en"
    var speechSpeed: Double = 1.0
    var speechPitch: Double = 1.0
    var format: String = "mp3"
    var provider: String = "gemini_ai"
    var localAudioPath: String = ""
    var remoteAudioUrl: String = ""
    var durationMs: Int64 = 0
    var fileSizeBytes: Int64 = 0
    var categoryTag: String = "Voice Studio"
    var isFavorite: Bool = false
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct CustomVoiceRecord: Codable, Identifiable {
    var id: String { docId }
    var docId: String = UUID().uuidString
    var userId: String = ""
    var voiceName: String = ""
    var baseVoiceId: String = "Kore"
    var sourceType: String = "microphone"
    var sourceDurationMs: Int64 = 0
    var languageCode: String = "en"
    var pitchOffset: Double = 0.0
    var speedMultiplier: Double = 1.0
    var timbreSummary: String = ""
    var localSamplePath: String = ""
    var remoteSampleUrl: String = ""
    var consentAttested: Bool = true
    var isFavorite: Bool = false
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct SocialPost: Codable, Identifiable {
    var id: String { docId }
    var docId: String = UUID().uuidString
    var authorUid: String = ""
    var authorName: String = ""
    var authorUsername: String = ""
    var authorAvatarUrl: String = ""
    var postType: String = "text"
    var visibility: String = "public"
    var text: String = ""
    var imageUrl: String = ""
    var audioUrl: String = ""
    var audioTitle: String = ""
    var audioDurationMs: Int64 = 0
    var sharedVoiceId: String = ""
    var sharedVoiceName: String = ""
    var sharedVoiceLanguage: String = ""
    var sharedVoiceBaseId: String = ""
    var repostOfPostId: String = ""
    var repostOfAuthorName: String = ""
    var likesCount: Int64 = 0
    var commentsCount: Int64 = 0
    var repostsCount: Int64 = 0
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct PostComment: Codable, Identifiable {
    var id: String { docId }
    var docId: String = UUID().uuidString
    var postId: String = ""
    var authorUid: String = ""
    var authorName: String = ""
    var authorUsername: String = ""
    var authorAvatarUrl: String = ""
    var text: String = ""
    var replyToCommentId: String = ""
    var replyToAuthorName: String = ""
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct FriendRequestRecord: Codable, Identifiable {
    var id: String { docId }
    var docId: String = ""
    var senderUid: String = ""
    var senderName: String = ""
    var senderUsername: String = ""
    var senderAvatarUrl: String = ""
    var receiverUid: String = ""
    var status: String = "pending"
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct ChatThread: Codable, Identifiable {
    var id: String { docId }
    var docId: String = ""
    var isGroup: Bool = false
    var name: String = ""
    var description: String = ""
    var avatarUrl: String = ""
    var memberUids: [String] = []
    var adminUids: [String] = []
    var memberNames: [String: String] = [:]
    var membersCanSendAudio: Bool = true
    var membersCanAddOthers: Bool = false
    var lastMessageText: String = ""
    var lastMessageType: String = "text"
    var lastSenderUid: String = ""
    var updatedAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct ChatMessage: Codable, Identifiable {
    var id: String { docId }
    var docId: String = UUID().uuidString
    var chatId: String = ""
    var senderUid: String = ""
    var senderName: String = ""
    var messageType: String = "text"
    var text: String = ""
    var mediaUrl: String = ""
    var audioDurationMs: Int64 = 0
    var reactions: [String: String] = [:]
    var readByUids: [String] = []
    var isDeleted: Bool = false
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct CallSession: Codable, Identifiable {
    var id: String { docId }
    var docId: String = UUID().uuidString
    var callerUid: String = ""
    var callerName: String = ""
    var callerAvatarUrl: String = ""
    var calleeUid: String = ""
    var calleeName: String = ""
    var calleeAvatarUrl: String = ""
    var participantUids: [String] = []
    var callType: String = "audio"
    var status: String = "ringing"
    var offerSdp: String = ""
    var answerSdp: String = ""
    var durationSec: Int64 = 0
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
    var updatedAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct CommunityChannel: Codable, Identifiable {
    var id: String { docId }
    var docId: String = UUID().uuidString
    var ownerUid: String = ""
    var ownerName: String = ""
    var name: String = ""
    var description: String = ""
    var avatarUrl: String = ""
    var isPrivate: Bool = false
    var adminUids: [String] = []
    var subscriberCount: Int64 = 1
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct ChannelPost: Codable, Identifiable {
    var id: String { docId }
    var docId: String = UUID().uuidString
    var channelId: String = ""
    var authorUid: String = ""
    var authorName: String = ""
    var isAnnouncement: Bool = true
    var text: String = ""
    var audioUrl: String = ""
    var audioTitle: String = ""
    var imageUrl: String = ""
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct InAppNotification: Codable, Identifiable {
    var id: String { docId }
    var docId: String = UUID().uuidString
    var recipientUid: String = ""
    var actorUid: String = ""
    var actorName: String = ""
    var category: String = "social"
    var title: String = ""
    var body: String = ""
    var targetRoute: String = ""
    var targetId: String = ""
    var isRead: Bool = false
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

struct UserBlockRecord: Codable, Identifiable {
    var id: String { blockedUid }
    var blockerUid: String = ""
    var blockedUid: String = ""
    var blockedName: String = ""
    var blockedUsername: String = ""
    var createdAtMs: Int64 = Int64(Date().timeIntervalSince1970 * 1000)
}

enum SubscriptionPlan: String, CaseIterable, Identifiable {
    case free = "free"
    case creatorPlus = "creator_plus"
    case proStudio = "pro_studio"

    var id: String { rawValue }
    var title: String {
        switch self {
        case .free: return "Free Tier"
        case .creatorPlus: return "Creator Plus"
        case .proStudio: return "Pro Studio"
        }
    }
    var monthlyPrice: String {
        switch self {
        case .free: return "$0 / mo"
        case .creatorPlus: return "$6.99 / mo"
        case .proStudio: return "$14.99 / mo"
        }
    }
    var adFree: Bool { self != .free }
}
