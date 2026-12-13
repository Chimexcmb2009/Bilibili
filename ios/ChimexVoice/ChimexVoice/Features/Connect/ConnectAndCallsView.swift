import SwiftUI
import WebRTC

struct ConnectHubView: View {
    @EnvironmentObject var auth: ChimexAuthService
    @EnvironmentObject var repo: ChimexPlatformRepository
    @EnvironmentObject var audio: ChimexAudioEngine
    @EnvironmentObject var webrtc: ChimexWebRtcService

    @State private var segment = 0 // 0 Chats, 1 Channels, 2 Calls
    @State private var activeChat: ChatThread?
    @State private var activeChannel: CommunityChannel?
    @State private var showNewGroup = false
    @State private var showNewChannel = false

    @State private var groupName = ""
    @State private var groupDesc = ""
    @State private var selectedMembers: Set<String> = []
    @State private var channelName = ""
    @State private var channelDesc = ""
    @State private var channelPrivate = false

    var body: some View {
        VStack(spacing: 12) {
            Picker("Section", selection: $segment) {
                Text("Chats (\(repo.chats.count))").tag(0)
                Text("Channels (\(repo.channels.count))").tag(1)
                Text("Calls (\(webrtc.callHistory.count))").tag(2)
            }
            .pickerStyle(.segmented)
            .padding(.horizontal)

            ScrollView {
                VStack(spacing: 12) {
                    if segment == 0 {
                        HStack {
                            Text("Messages & Groups").font(.headline)
                            Spacer()
                            Button("New Group") { showNewGroup = true }
                                .buttonStyle(.borderedProminent)
                        }
                        ForEach(repo.chats) { chat in
                            ChimexGlassCard(strong: true) {
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(chat.name.isEmpty ? "Direct Chat" : chat.name).font(.subheadline.bold())
                                        Text(chat.lastMessageText.isEmpty ? "Tap to start chatting" : chat.lastMessageText)
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Image(systemName: chat.isGroup ? "person.3.fill" : "message.fill")
                                        .foregroundStyle(ChimexPalette.violet)
                                }
                            }
                            .onTapGesture {
                                activeChat = chat
                                repo.observeMessages(chatId: chat.docId)
                            }
                        }
                    } else if segment == 1 {
                        HStack {
                            Text("Channels & Communities").font(.headline)
                            Spacer()
                            Button("New Channel") { showNewChannel = true }
                                .buttonStyle(.borderedProminent)
                        }
                        ForEach(repo.channels) { channel in
                            ChimexGlassCard(strong: true) {
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(channel.name).font(.subheadline.bold())
                                        Text("\(channel.isPrivate ? "Private" : "Public") • \(channel.subscriberCount) members")
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Image(systemName: channel.isPrivate ? "lock.fill" : "megaphone.fill")
                                        .foregroundStyle(ChimexPalette.cyan)
                                }
                            }
                            .onTapGesture {
                                activeChannel = channel
                                repo.observeChannelPosts(channelId: channel.docId)
                            }
                        }
                    } else {
                        ForEach(webrtc.callHistory) { call in
                            let peerName = call.callerUid == auth.currentUser?.uid ? call.calleeName : call.callerName
                            let peerUid = call.callerUid == auth.currentUser?.uid ? call.calleeUid : call.callerUid
                            ChimexGlassCard(strong: true) {
                                HStack {
                                    Image(systemName: call.callType == "video" ? "video.fill" : "phone.fill")
                                        .foregroundStyle(ChimexPalette.emerald)
                                    VStack(alignment: .leading) {
                                        Text(peerName).font(.subheadline.bold())
                                        Text("\(call.status) • \(call.durationSec)s").font(.caption).foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Button("Redial") {
                                        guard let me = auth.profile else { return }
                                        Task {
                                            await webrtc.startCall(
                                                caller: me,
                                                calleeUid: peerUid,
                                                calleeName: peerName,
                                                calleeAvatar: "",
                                                isVideo: call.callType == "video"
                                            )
                                        }
                                    }
                                    .buttonStyle(.bordered)
                                }
                            }
                        }
                    }
                }
                .padding()
            }
        }
        .sheet(item: $activeChat) { chat in
            ChatDetailSheet(chat: chat)
        }
        .sheet(item: $activeChannel) { channel in
            ChannelDetailSheet(channel: channel)
        }
        .sheet(isPresented: $showNewGroup) {
            NavigationStack {
                Form {
                    TextField("Group Name", text: $groupName)
                    TextField("Description", text: $groupDesc)
                    Section("Add Creators") {
                        ForEach(repo.creators) { creator in
                            Toggle(creator.fullName, isOn: Binding(
                                get: { selectedMembers.contains(creator.userId) },
                                set: { if $0 { selectedMembers.insert(creator.userId) } else { selectedMembers.remove(creator.userId) } }
                            ))
                        }
                    }
                }
                .navigationTitle("Create Group")
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showNewGroup = false } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Create") {
                            guard let me = auth.profile else { return }
                            Task {
                                _ = await repo.createGroupChat(me: me, name: groupName, description: groupDesc, memberUids: Array(selectedMembers))
                                groupName = ""
                                groupDesc = ""
                                selectedMembers.removeAll()
                                showNewGroup = false
                            }
                        }
                    }
                }
            }
        }
        .sheet(isPresented: $showNewChannel) {
            NavigationStack {
                Form {
                    TextField("Channel Name", text: $channelName)
                    TextField("Description", text: $channelDesc)
                    Toggle("Private Invite-Only Channel", isOn: $channelPrivate)
                }
                .navigationTitle("Create Channel")
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) { Button("Cancel") { showNewChannel = false } }
                    ToolbarItem(placement: .confirmationAction) {
                        Button("Create") {
                            guard let me = auth.profile else { return }
                            Task {
                                await repo.createChannel(owner: me, name: channelName, description: channelDesc, isPrivate: channelPrivate)
                                channelName = ""
                                channelDesc = ""
                                showNewChannel = false
                            }
                        }
                    }
                }
            }
        }
    }
}

struct ChatDetailSheet: View {
    @EnvironmentObject var auth: ChimexAuthService
    @EnvironmentObject var repo: ChimexPlatformRepository
    @EnvironmentObject var audio: ChimexAudioEngine
    @EnvironmentObject var webrtc: ChimexWebRtcService
    @Environment(\.dismiss) var dismiss

    let chat: ChatThread
    @State private var text = ""

    var body: some View {
        NavigationStack {
            VStack {
                List(repo.activeMessages) { msg in
                    let isMine = msg.senderUid == auth.currentUser?.uid
                    VStack(alignment: isMine ? .trailing : .leading, spacing: 4) {
                        Text(msg.senderName).font(.caption2).foregroundStyle(.secondary)
                        if msg.messageType == "voice_note" && !msg.mediaUrl.isEmpty {
                            Button {
                                audio.toggleRemotePlayback(urlString: msg.mediaUrl, trackId: msg.docId)
                            } label: {
                                Label("Voice Note (\(msg.audioDurationMs / 1000)s)", systemImage: "waveform")
                            }
                            .buttonStyle(.borderedProminent)
                        } else {
                            Text(msg.isDeleted ? "[deleted]" : msg.text)
                                .padding(10)
                                .background(isMine ? ChimexPalette.violet.opacity(0.22) : Color.secondary.opacity(0.14), in: RoundedRectangle(cornerRadius: 12))
                        }
                    }
                    .frame(maxWidth: .infinity, alignment: isMine ? .trailing : .leading)
                }
                .listStyle(.plain)

                HStack(spacing: 8) {
                    Button {
                        guard let uid = auth.currentUser?.uid, let me = auth.profile else { return }
                        if audio.isRecording {
                            if let rec = audio.stopRecording() {
                                Task { await repo.sendChatMessage(chat: chat, me: me, text: "Voice note", voiceFileUrl: rec.url, durationMs: rec.durationMs) }
                            }
                        } else {
                            _ = audio.startRecording(userId: uid)
                        }
                    } label: {
                        Image(systemName: audio.isRecording ? "stop.circle.fill" : "mic.circle.fill")
                            .font(.title2)
                            .foregroundStyle(audio.isRecording ? ChimexPalette.coral : ChimexPalette.cyan)
                    }
                    TextField("Message...", text: $text)
                        .textFieldStyle(.roundedBorder)
                    Button("Send") {
                        guard let me = auth.profile, !text.isEmpty else { return }
                        let msg = text
                        text = ""
                        Task { await repo.sendChatMessage(chat: chat, me: me, text: msg) }
                    }
                }
                .padding()
            }
            .navigationTitle(chat.name)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } }
                if !chat.isGroup, let peerUid = chat.memberUids.first(where: { $0 != auth.currentUser?.uid }), let me = auth.profile {
                    ToolbarItemGroup(placement: .primaryAction) {
                        Button {
                            Task { await webrtc.startCall(caller: me, calleeUid: peerUid, calleeName: chat.name, calleeAvatar: "", isVideo: false) }
                        } label: { Image(systemName: "phone.fill") }
                        Button {
                            Task { await webrtc.startCall(caller: me, calleeUid: peerUid, calleeName: chat.name, calleeAvatar: "", isVideo: true) }
                        } label: { Image(systemName: "video.fill") }
                    }
                }
            }
        }
    }
}

struct ChannelDetailSheet: View {
    @EnvironmentObject var auth: ChimexAuthService
    @EnvironmentObject var repo: ChimexPlatformRepository
    @Environment(\.dismiss) var dismiss

    let channel: CommunityChannel
    @State private var announcementText = ""

    var body: some View {
        NavigationStack {
            VStack {
                List(repo.channelPosts) { post in
                    VStack(alignment: .leading, spacing: 4) {
                        Text(post.authorName).font(.caption.bold())
                        Text(post.text).font(.body)
                    }
                }
                if channel.adminUids.contains(auth.currentUser?.uid ?? "") {
                    HStack {
                        TextField("Publish announcement...", text: $announcementText)
                            .textFieldStyle(.roundedBorder)
                        Button("Post") {
                            guard let me = auth.profile, !announcementText.isEmpty else { return }
                            let txt = announcementText
                            announcementText = ""
                            Task { await repo.publishChannelAnnouncement(channel: channel, author: me, text: txt) }
                        }
                    }
                    .padding()
                }
            }
            .navigationTitle(channel.name)
            .toolbar { ToolbarItem(placement: .cancellationAction) { Button("Close") { dismiss() } } }
        }
    }
}

struct IncomingCallOverlayView: View {
    @EnvironmentObject var webrtc: ChimexWebRtcService
    let call: CallSession

    var body: some View {
        ChimexGlassCard(strong: true) {
            HStack {
                VStack(alignment: .leading) {
                    Text(call.callerName).font(.headline)
                    Text(call.callType == "video" ? "Incoming Video Call" : "Incoming Audio Call")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                Button {
                    Task { await webrtc.rejectIncomingCall(call) }
                } label: {
                    Image(systemName: "phone.down.fill")
                        .foregroundStyle(.white)
                        .padding(12)
                        .background(ChimexPalette.coral, in: Circle())
                }
                Button {
                    Task { await webrtc.acceptIncomingCall(call) }
                } label: {
                    Image(systemName: "phone.fill")
                        .foregroundStyle(.white)
                        .padding(12)
                        .background(ChimexPalette.emerald, in: Circle())
                }
            }
        }
        .padding()
    }
}

struct ActiveCallModalView: View {
    @EnvironmentObject var auth: ChimexAuthService
    @EnvironmentObject var webrtc: ChimexWebRtcService
    let call: CallSession

    var body: some View {
        ZStack {
            Color.black.ignoresSafeArea()
            if call.callType == "video", let remote = webrtc.remoteVideoTrack {
                ChimexWebRtcVideoView(videoTrack: remote)
                    .ignoresSafeArea()
            }
            VStack {
                HStack {
                    VStack(alignment: .leading) {
                        let peer = call.callerUid == auth.currentUser?.uid ? call.calleeName : call.callerName
                        Text(peer).font(.title2.bold()).foregroundStyle(.white)
                        Text(webrtc.connectionStateLabel).font(.subheadline).foregroundStyle(.white.opacity(0.8))
                    }
                    Spacer()
                    if call.callType == "video", let local = webrtc.localVideoTrack, !webrtc.isCameraOff {
                        ChimexWebRtcVideoView(videoTrack: local)
                            .frame(width: 108, height: 152)
                            .clipShape(RoundedRectangle(cornerRadius: 16))
                    }
                }
                .padding()

                Spacer()

                HStack(spacing: 18) {
                    callControlButton(icon: webrtc.isMuted ? "mic.slash.fill" : "mic.fill", tint: .gray.opacity(0.4)) {
                        webrtc.toggleMute()
                    }
                    callControlButton(icon: webrtc.isSpeakerOn ? "speaker.wave.3.fill" : "speaker.fill", tint: .gray.opacity(0.4)) {
                        webrtc.toggleSpeaker()
                    }
                    if call.callType == "video" {
                        callControlButton(icon: webrtc.isCameraOff ? "video.slash.fill" : "video.fill", tint: .gray.opacity(0.4)) {
                            webrtc.toggleCamera()
                        }
                        callControlButton(icon: "camera.rotate.fill", tint: .gray.opacity(0.4)) {
                            webrtc.switchCamera()
                        }
                    }
                    callControlButton(icon: "phone.down.fill", tint: ChimexPalette.coral) {
                        Task { await webrtc.endActiveCall() }
                    }
                }
                .padding(.bottom, 36)
            }
        }
    }

    private func callControlButton(icon: String, tint: Color, action: @escaping () -> Void) -> some View {
        Button(action: action) {
            Image(systemName: icon)
                .font(.title2)
                .foregroundStyle(.white)
                .frame(width: 56, height: 56)
                .background(tint, in: Circle())
        }
    }
}

struct ChimexWebRtcVideoView: UIViewRepresentable {
    let videoTrack: RTCVideoTrack
    func makeUIView(context: Context) -> RTCMTLVideoView {
        let view = RTCMTLVideoView(frame: .zero)
        view.videoContentMode = .scaleAspectFill
        videoTrack.add(view)
        return view
    }
    func updateUIView(_ uiView: RTCMTLVideoView, context: Context) {}
}
