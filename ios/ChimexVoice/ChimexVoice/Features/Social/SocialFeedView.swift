import SwiftUI
import PhotosUI

struct SocialFeedView: View {
    @EnvironmentObject var auth: ChimexAuthService
    @EnvironmentObject var repo: ChimexPlatformRepository
    @EnvironmentObject var audio: ChimexAudioEngine
    @EnvironmentObject var webrtc: ChimexWebRtcService
    @EnvironmentObject var ads: ChimexAdService

    @State private var searchQuery = ""
    @State private var showComposer = false
    @State private var newPostText = ""
    @State private var postVisibility = "public"
    @State private var selectedPhotoItem: PhotosPickerItem?
    @State private var selectedImageData: Data?
    @State private var selectedGenForPost: AudioGenerationRecord?
    @State private var commentPost: SocialPost?
    @State private var commentText = ""

    var body: some View {
        ScrollView {
            VStack(spacing: 14) {
                ChimexGlassCard {
                    VStack(alignment: .leading, spacing: 10) {
                        HStack {
                            Text("Discover Creators").font(.headline)
                            Spacer()
                            Text("\(repo.friendUids.count) friends • \(repo.followingUids.count) following")
                                .font(.caption)
                                .foregroundStyle(ChimexPalette.violet)
                        }
                        TextField("Search @handle or creator name", text: $searchQuery)
                            .padding(10)
                            .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12))

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 10) {
                                ForEach(filteredCreators) { creator in
                                    VStack(spacing: 6) {
                                        Circle()
                                            .fill(ChimexPalette.violet.opacity(0.2))
                                            .frame(width: 44, height: 44)
                                            .overlay(Text(String(creator.fullName.prefix(1))).bold())
                                        Text(creator.fullName).font(.caption.bold()).lineLimit(1)
                                        Text("@\(creator.username)").font(.caption2).foregroundStyle(.secondary).lineLimit(1)
                                        HStack(spacing: 6) {
                                            Button(repo.followingUids.contains(creator.userId) ? "Following" : "Follow") {
                                                guard let uid = auth.currentUser?.uid else { return }
                                                Task { await repo.toggleFollow(followerUid: uid, followeeUid: creator.userId) }
                                            }
                                            .font(.caption2.bold())
                                            Button {
                                                guard let me = auth.profile else { return }
                                                Task {
                                                    await webrtc.startCall(
                                                        caller: me,
                                                        calleeUid: creator.userId,
                                                        calleeName: creator.fullName,
                                                        calleeAvatar: creator.avatarUrl,
                                                        isVideo: false
                                                    )
                                                }
                                            } label: {
                                                Image(systemName: "phone.fill").font(.caption)
                                            }
                                        }
                                    }
                                    .frame(width: 132)
                                    .padding(10)
                                    .background(.ultraThinMaterial, in: RoundedRectangle(cornerRadius: 16))
                                }
                            }
                        }
                    }
                }

                if !ads.currentPlan.adFree && ads.isBannerConfigured {
                    ChimexAdBannerRepresentable(
                        unitId: ads.bannerUnitId,
                        personalizedAllowed: auth.privacy.personalizedAdsConsent && (auth.profile?.adult18Confirmed == true)
                    )
                    .frame(height: 52)
                }

                HStack {
                    Text("Voice Social Feed").font(.title3.bold())
                    Spacer()
                    Button {
                        showComposer = true
                    } label: {
                        Label("Post", systemImage: "plus.circle.fill")
                    }
                    .buttonStyle(ChimexPrimaryButtonStyle())
                }

                ForEach(visiblePosts) { post in
                    ChimexGlassCard(strong: true) {
                        VStack(alignment: .leading, spacing: 10) {
                            HStack {
                                VStack(alignment: .leading) {
                                    Text(post.authorName).font(.subheadline.bold())
                                    Text("@\(post.authorUsername) • \(post.visibility)")
                                        .font(.caption2)
                                        .foregroundStyle(.secondary)
                                }
                                Spacer()
                                if post.authorUid != auth.currentUser?.uid {
                                    Button {
                                        guard let uid = auth.currentUser?.uid else { return }
                                        Task { await repo.submitReport(reporterUid: uid, targetType: "post", targetId: post.docId, reason: "Reported from iOS feed") }
                                    } label: {
                                        Image(systemName: "flag").foregroundStyle(.secondary)
                                    }
                                }
                            }

                            if !post.text.isEmpty {
                                Text(post.text).font(.body)
                            }

                            if !post.imageUrl.isEmpty, let url = URL(string: post.imageUrl) {
                                AsyncImage(url: url) { img in
                                    img.resizable().scaledToFill()
                                } placeholder: {
                                    ProgressView()
                                }
                                .frame(height: 190)
                                .clipShape(RoundedRectangle(cornerRadius: 14))
                            }

                            if !post.audioUrl.isEmpty {
                                HStack {
                                    Button {
                                        audio.toggleRemotePlayback(urlString: post.audioUrl, trackId: "post_\(post.docId)")
                                    } label: {
                                        Label(
                                            audio.activeTrackId == "post_\(post.docId)" && audio.isPlaying ? "Pause Audio" : "Play Voice Track",
                                            systemImage: audio.activeTrackId == "post_\(post.docId)" && audio.isPlaying ? "pause.circle.fill" : "play.circle.fill"
                                        )
                                    }
                                    Spacer()
                                    Text(post.audioTitle).font(.caption).foregroundStyle(.secondary)
                                }
                                .padding(10)
                                .background(ChimexPalette.violet.opacity(0.1), in: RoundedRectangle(cornerRadius: 12))
                            }

                            HStack(spacing: 22) {
                                Button {
                                    guard let uid = auth.currentUser?.uid else { return }
                                    Task { await repo.toggleLike(post: post, uid: uid) }
                                } label: {
                                    Label("\(post.likesCount)", systemImage: repo.likedPostIds.contains(post.docId) ? "heart.fill" : "heart")
                                        .foregroundStyle(repo.likedPostIds.contains(post.docId) ? ChimexPalette.coral : .primary)
                                }
                                Button {
                                    commentPost = post
                                    repo.observeComments(postId: post.docId)
                                } label: {
                                    Label("\(post.commentsCount)", systemImage: "bubble.right")
                                }
                            }
                            .font(.subheadline)
                        }
                    }
                }
            }
            .padding()
        }
        .sheet(isPresented: $showComposer) {
            NavigationStack {
                Form {
                    TextField("Share a script, voice showcase, or studio update...", text: $newPostText, axis: .vertical)
                        .lineLimit(3...6)
                    Picker("Visibility", selection: $postVisibility) {
                        Text("Public").tag("public")
                        Text("Friends Only").tag("friends")
                    }
                    PhotosPicker("Attach Image", selection: $selectedPhotoItem, matching: .images)
                        .onChange(of: selectedPhotoItem) { _, item in
                            Task { selectedImageData = try? await item?.loadTransferable(type: Data.self) }
                        }
                    Picker("Attach AI Audio", selection: $selectedGenForPost) {
                        Text("None").tag(Optional<AudioGenerationRecord>.none)
                        ForEach(repo.generations) { gen in
                            Text(gen.title).tag(Optional(gen))
                        }
                    }
                }
                .navigationTitle("New Voice Post")
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showComposer = false } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Publish") {
                            guard let me = auth.profile else { return }
                            Task {
                                try? await repo.publishPost(profile: me, text: newPostText, visibility: postVisibility, imageData: selectedImageData, generation: selectedGenForPost)
                                newPostText = ""
                                selectedImageData = nil
                                showComposer = false
                            }
                        }
                    }
                }
            }
        }
        .sheet(item: $commentPost) { post in
            NavigationStack {
                VStack {
                    List(repo.comments) { c in
                        VStack(alignment: .leading, spacing: 2) {
                            Text(c.authorName).font(.caption.bold())
                            Text(c.text).font(.subheadline)
                        }
                    }
                    HStack {
                        TextField("Add a comment...", text: $commentText)
                            .textFieldStyle(.roundedBorder)
                        Button("Send") {
                            guard let me = auth.profile, !commentText.isEmpty else { return }
                            let txt = commentText
                            commentText = ""
                            Task { await repo.submitComment(post: post, author: me, text: txt, replyTo: nil) }
                        }
                    }
                    .padding()
                }
                .navigationTitle("Comments")
            }
        }
    }

    private var filteredCreators: [CreatorDirectoryEntry] {
        repo.creators.filter {
            !repo.blockedUids.contains($0.userId) &&
            (searchQuery.isEmpty || $0.fullName.localizedCaseInsensitiveContains(searchQuery) || $0.username.localizedCaseInsensitiveContains(searchQuery))
        }
    }

    private var visiblePosts: [SocialPost] {
        repo.posts.filter { !repo.blockedUids.contains($0.authorUid) }
    }
}
