import Foundation
import AVFoundation
import FirebaseFirestore
import WebRTC

@MainActor
final class ChimexWebRtcService: NSObject, ObservableObject {
    @Published var incomingCall: CallSession?
    @Published var activeCall: CallSession?
    @Published var callHistory: [CallSession] = []
    @Published var isMuted: Bool = false
    @Published var isSpeakerOn: Bool = false
    @Published var isCameraOff: Bool = false
    @Published var connectionStateLabel: String = "Idle"
    @Published var errorMessage: String?

    private let backend = ChimexBackendClient()
    private var factory: RTCPeerConnectionFactory?
    private var peerConnection: RTCPeerConnection?
    private var localAudioTrack: RTCAudioTrack?
    private(set) var localVideoTrack: RTCVideoTrack?
    private(set) var remoteVideoTrack: RTCVideoTrack?
    private var videoCapturer: RTCCameraVideoCapturer?
    private var usingFrontCamera = true

    private var activeCallListener: ListenerRegistration?
    private var candidatesListener: ListenerRegistration?
    private var incomingListener: ListenerRegistration?
    private var historyListener: ListenerRegistration?
    private var appliedCandidateIds: Set<String> = []
    private var pendingRemoteIce: [RTCIceCandidate] = []
    private var isRemoteDescriptionSet = false
    private var currentUid: String = ""

    override init() {
        super.init()
        RTCInitializeSSL()
        let videoEncoder = RTCDefaultVideoEncoderFactory()
        let videoDecoder = RTCDefaultVideoDecoderFactory()
        factory = RTCPeerConnectionFactory(encoderFactory: videoEncoder, decoderFactory: videoDecoder)
    }

    func startObserving(uid: String) {
        currentUid = uid
        let db = ChimexRuntimeConfig.firestore

        incomingListener?.remove()
        incomingListener = db.collection("calls")
            .whereField("calleeUid", isEqualTo: uid)
            .whereField("status", isEqualTo: "ringing")
            .addSnapshotListener { [weak self] snap, _ in
                Task { @MainActor in
                    let sessions = snap?.documents.compactMap { Self.decodeCall($0) } ?? []
                    self?.incomingCall = sessions.first(where: { $0.docId != self?.activeCall?.docId })
                }
            }

        historyListener?.remove()
        historyListener = db.collection("calls")
            .whereField("participantUids", arrayContains: uid)
            .order(by: "updatedAtMs", descending: true)
            .limit(to: 40)
            .addSnapshotListener { [weak self] snap, _ in
                Task { @MainActor in
                    self?.callHistory = snap?.documents.compactMap { Self.decodeCall($0) } ?? []
                }
            }
    }

    func startCall(caller: UserPrivateProfile, calleeUid: String, calleeName: String, calleeAvatar: String, isVideo: Bool) async {
        let callId = UUID().uuidString
        let now = Int64(Date().timeIntervalSince1970 * 1000)
        var session = CallSession(
            docId: callId,
            callerUid: caller.userId,
            callerName: caller.fullName.isEmpty ? caller.username : caller.fullName,
            callerAvatarUrl: caller.avatarUrl,
            calleeUid: calleeUid,
            calleeName: calleeName,
            calleeAvatarUrl: calleeAvatar,
            participantUids: [caller.userId, calleeUid],
            callType: isVideo ? "video" : "audio",
            status: "ringing",
            createdAtMs: now,
            updatedAtMs: now
        )

        do {
            try await setupPeerConnection(callId: callId, isVideo: isVideo, isCaller: true)
            let offer = try await createOffer()
            session.offerSdp = offer.sdp
            try await ChimexRuntimeConfig.firestore.collection("calls").document(callId).setData([
                "docId": session.docId,
                "callerUid": session.callerUid,
                "callerName": session.callerName,
                "callerAvatarUrl": session.callerAvatarUrl,
                "calleeUid": session.calleeUid,
                "calleeName": session.calleeName,
                "calleeAvatarUrl": session.calleeAvatarUrl,
                "participantUids": session.participantUids,
                "callType": session.callType,
                "status": "ringing",
                "offerSdp": offer.sdp,
                "answerSdp": "",
                "durationSec": 0,
                "createdAtMs": now,
                "updatedAtMs": now
            ])
            activeCall = session
            connectionStateLabel = "Ringing..."
            observeCallSignaling(callId: callId, isCaller: true)
            await backend.sendNotification(
                recipientUid: calleeUid,
                title: isVideo ? "Incoming Video Call" : "Incoming Audio Call",
                body: "\(session.callerName) is calling you on Chimex Voice",
                category: "call",
                targetRoute: "calls",
                targetId: callId
            )
        } catch {
            errorMessage = error.localizedDescription
            cleanupPeerConnection()
        }
    }

    func acceptIncomingCall(_ call: CallSession) async {
        incomingCall = nil
        activeCall = call
        let isVideo = call.callType == "video"
        do {
            try await setupPeerConnection(callId: call.docId, isVideo: isVideo, isCaller: false)
            if !call.offerSdp.isEmpty {
                let remoteOffer = RTCSessionDescription(type: .offer, sdp: call.offerSdp)
                try await setRemoteDescription(remoteOffer)
                let answer = try await createAnswer()
                try await ChimexRuntimeConfig.firestore.collection("calls").document(call.docId).updateData([
                    "status": "connected",
                    "answerSdp": answer.sdp,
                    "updatedAtMs": Int64(Date().timeIntervalSince1970 * 1000)
                ])
            }
            connectionStateLabel = "Connected"
            observeCallSignaling(callId: call.docId, isCaller: false)
        } catch {
            errorMessage = error.localizedDescription
            cleanupPeerConnection()
        }
    }

    func rejectIncomingCall(_ call: CallSession) async {
        incomingCall = nil
        try? await ChimexRuntimeConfig.firestore.collection("calls").document(call.docId).updateData([
            "status": "rejected",
            "updatedAtMs": Int64(Date().timeIntervalSince1970 * 1000)
        ])
    }

    func endActiveCall() async {
        guard let call = activeCall else { return }
        let elapsedSec = max(0, (Int64(Date().timeIntervalSince1970 * 1000) - call.createdAtMs) / 1000)
        try? await ChimexRuntimeConfig.firestore.collection("calls").document(call.docId).updateData([
            "status": "ended",
            "durationSec": elapsedSec,
            "updatedAtMs": Int64(Date().timeIntervalSince1970 * 1000)
        ])
        cleanupPeerConnection()
    }

    func toggleMute() {
        isMuted.toggle()
        localAudioTrack?.isEnabled = !isMuted
    }

    func toggleSpeaker() {
        isSpeakerOn.toggle()
        let session = AVAudioSession.sharedInstance()
        try? session.overrideOutputAudioPort(isSpeakerOn ? .speaker : .none)
    }

    func toggleCamera() {
        isCameraOff.toggle()
        localVideoTrack?.isEnabled = !isCameraOff
    }

    func switchCamera() {
        guard let capturer = videoCapturer else { return }
        usingFrontCamera.toggle()
        let targetPos: AVCaptureDevice.Position = usingFrontCamera ? .front : .back
        guard let device = RTCCameraVideoCapturer.captureDevices().first(where: { $0.position == targetPos }),
              let format = RTCCameraVideoCapturer.supportedFormats(for: device).last,
              let fps = format.videoSupportedFrameRateRanges.first?.maxFrameRate else { return }
        capturer.startCapture(with: device, format: format, fps: Int(fps))
    }

    private func setupPeerConnection(callId: String, isVideo: Bool, isCaller: Bool) async throws {
        cleanupPeerConnection()
        guard let factory else { return }

        let session = AVAudioSession.sharedInstance()
        try? session.setCategory(.playAndRecord, mode: .voiceChat, options: [.allowBluetooth, .defaultToSpeaker])
        try? session.setActive(true)
        isSpeakerOn = isVideo

        let dtos = await backend.fetchIceConfig()
        var iceServers: [RTCIceServer] = dtos.map {
            RTCIceServer(urlStrings: $0.urls, username: $0.username, credential: $0.credential)
        }
        let customTurn = ChimexRuntimeConfig.infoValue("CHIMEX_TURN_URL")
        if !customTurn.isEmpty {
            iceServers.append(RTCIceServer(
                urlStrings: [customTurn],
                username: ChimexRuntimeConfig.infoValue("CHIMEX_TURN_USERNAME"),
                credential: ChimexRuntimeConfig.infoValue("CHIMEX_TURN_CREDENTIAL")
            ))
        }

        let config = RTCConfiguration()
        config.iceServers = iceServers
        config.sdpSemantics = .unifiedPlan
        let constraints = RTCMediaConstraints(mandatoryConstraints: nil, optionalConstraints: nil)
        guard let pc = factory.peerConnection(with: config, constraints: constraints, delegate: self) else {
            throw NSError(domain: "ChimexWebRTC", code: -1, userInfo: [NSLocalizedDescriptionKey: "Failed to initialize RTCPeerConnection."])
        }
        peerConnection = pc

        let audioSource = factory.audioSource(with: nil)
        let audioTrack = factory.audioTrack(with: audioSource, trackId: "chimex_audio")
        pc.add(audioTrack, streamIds: ["chimex_stream"])
        localAudioTrack = audioTrack

        if isVideo {
            let videoSource = factory.videoSource()
            let capturer = RTCCameraVideoCapturer(delegate: videoSource)
            videoCapturer = capturer
            if let device = RTCCameraVideoCapturer.captureDevices().first(where: { $0.position == .front }) ?? RTCCameraVideoCapturer.captureDevices().first,
               let format = RTCCameraVideoCapturer.supportedFormats(for: device).last,
               let fps = format.videoSupportedFrameRateRanges.first?.maxFrameRate {
                capturer.startCapture(with: device, format: format, fps: min(30, Int(fps)))
            }
            let vTrack = factory.videoTrack(with: videoSource, trackId: "chimex_video")
            pc.add(vTrack, streamIds: ["chimex_stream"])
            localVideoTrack = vTrack
        }
    }

    private func createOffer() async throws -> RTCSessionDescription {
        guard let pc = peerConnection else { throw NSError(domain: "WebRTC", code: -1) }
        let constraints = RTCMediaConstraints(
            mandatoryConstraints: ["OfferToReceiveAudio": "true", "OfferToReceiveVideo": "true"],
            optionalConstraints: nil
        )
        return try await withCheckedThrowingContinuation { cont in
            pc.offer(for: constraints) { [weak pc] sdp, err in
                if let err { cont.resume(throwing: err); return }
                guard let sdp, let pc else { cont.resume(throwing: NSError(domain: "WebRTC", code: -2)); return }
                pc.setLocalDescription(sdp) { setErr in
                    if let setErr { cont.resume(throwing: setErr) } else { cont.resume(returning: sdp) }
                }
            }
        }
    }

    private func createAnswer() async throws -> RTCSessionDescription {
        guard let pc = peerConnection else { throw NSError(domain: "WebRTC", code: -1) }
        let constraints = RTCMediaConstraints(
            mandatoryConstraints: ["OfferToReceiveAudio": "true", "OfferToReceiveVideo": "true"],
            optionalConstraints: nil
        )
        return try await withCheckedThrowingContinuation { cont in
            pc.answer(for: constraints) { [weak pc] sdp, err in
                if let err { cont.resume(throwing: err); return }
                guard let sdp, let pc else { cont.resume(throwing: NSError(domain: "WebRTC", code: -2)); return }
                pc.setLocalDescription(sdp) { setErr in
                    if let setErr { cont.resume(throwing: setErr) } else { cont.resume(returning: sdp) }
                }
            }
        }
    }

    private func setRemoteDescription(_ sdp: RTCSessionDescription) async throws {
        guard let pc = peerConnection else { return }
        try await withCheckedThrowingContinuation { (cont: CheckedContinuation<Void, Error>) in
            pc.setRemoteDescription(sdp) { [weak self] err in
                if let err { cont.resume(throwing: err); return }
                Task { @MainActor in
                    self?.isRemoteDescriptionSet = true
                    for ice in self?.pendingRemoteIce ?? [] {
                        pc.add(ice)
                    }
                    self?.pendingRemoteIce.removeAll()
                }
                cont.resume()
            }
        }
    }

    private func observeCallSignaling(callId: String, isCaller: Bool) {
        let callRef = ChimexRuntimeConfig.firestore.collection("calls").document(callId)
        activeCallListener?.remove()
        activeCallListener = callRef.addSnapshotListener { [weak self] snap, _ in
            guard let snap, snap.exists, let session = Self.decodeCall(snap) else { return }
            Task { @MainActor in
                self?.activeCall = session
                if isCaller && !session.answerSdp.isEmpty && self?.isRemoteDescriptionSet == false {
                    try? await self?.setRemoteDescription(RTCSessionDescription(type: .answer, sdp: session.answerSdp))
                }
                if ["ended", "rejected", "missed"].contains(session.status) {
                    self?.cleanupPeerConnection()
                }
            }
        }

        candidatesListener?.remove()
        candidatesListener = callRef.collection("candidates").addSnapshotListener { [weak self] snap, _ in
            guard let docs = snap?.documents else { return }
            Task { @MainActor in
                for doc in docs {
                    guard self?.appliedCandidateIds.contains(doc.documentID) == false else { continue }
                    let data = doc.data()
                    let senderUid = data["senderUid"] as? String ?? ""
                    guard senderUid != self?.currentUid else { continue }
                    self?.appliedCandidateIds.insert(doc.documentID)
                    let candidate = RTCIceCandidate(
                        sdp: data["candidate"] as? String ?? "",
                        sdpMLineIndex: Int32(data["sdpMLineIndex"] as? Int ?? 0),
                        sdpMid: data["sdpMid"] as? String
                    )
                    if self?.isRemoteDescriptionSet == true {
                        self?.peerConnection?.add(candidate)
                    } else {
                        self?.pendingRemoteIce.append(candidate)
                    }
                }
            }
        }
    }

    private func cleanupPeerConnection() {
        activeCallListener?.remove()
        candidatesListener?.remove()
        videoCapturer?.stopCapture()
        videoCapturer = nil
        localAudioTrack = nil
        localVideoTrack = nil
        remoteVideoTrack = nil
        peerConnection?.close()
        peerConnection = nil
        activeCall = nil
        isRemoteDescriptionSet = false
        pendingRemoteIce.removeAll()
        appliedCandidateIds.removeAll()
        connectionStateLabel = "Idle"
    }

    private static func decodeCall(_ doc: DocumentSnapshot) -> CallSession? {
        guard let d = doc.data() else { return nil }
        return CallSession(
            docId: doc.documentID,
            callerUid: d["callerUid"] as? String ?? "",
            callerName: d["callerName"] as? String ?? "",
            callerAvatarUrl: d["callerAvatarUrl"] as? String ?? "",
            calleeUid: d["calleeUid"] as? String ?? "",
            calleeName: d["calleeName"] as? String ?? "",
            calleeAvatarUrl: d["calleeAvatarUrl"] as? String ?? "",
            participantUids: d["participantUids"] as? [String] ?? [],
            callType: d["callType"] as? String ?? "audio",
            status: d["status"] as? String ?? "ringing",
            offerSdp: d["offerSdp"] as? String ?? "",
            answerSdp: d["answerSdp"] as? String ?? "",
            durationSec: d["durationSec"] as? Int64 ?? 0,
            createdAtMs: d["createdAtMs"] as? Int64 ?? 0,
            updatedAtMs: d["updatedAtMs"] as? Int64 ?? 0
        )
    }
}

extension ChimexWebRtcService: RTCPeerConnectionDelegate {
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didChange stateChanged: RTCSignalingState) {}
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didAdd stream: RTCMediaStream) {
        Task { @MainActor in
            self.remoteVideoTrack = stream.videoTracks.first
        }
    }
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didRemove stream: RTCMediaStream) {}
    nonisolated func peerConnectionShouldNegotiate(_ peerConnection: RTCPeerConnection) {}
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceConnectionState) {
        Task { @MainActor in
            switch newState {
            case .connected, .completed: self.connectionStateLabel = "Connected"
            case .checking: self.connectionStateLabel = "Connecting..."
            case .failed: self.connectionStateLabel = "Connection failed"
            case .disconnected: self.connectionStateLabel = "Disconnected"
            default: break
            }
        }
    }
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didChange newState: RTCIceGatheringState) {}
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didGenerate candidate: RTCIceCandidate) {
        Task { @MainActor in
            guard let callId = self.activeCall?.docId, !self.currentUid.isEmpty else { return }
            let ref = ChimexRuntimeConfig.firestore.collection("calls").document(callId).collection("candidates").document()
            try? await ref.setData([
                "docId": ref.documentID,
                "senderUid": self.currentUid,
                "sdpMid": candidate.sdpMid ?? "",
                "sdpMLineIndex": candidate.sdpMLineIndex,
                "candidate": candidate.sdp,
                "createdAtMs": Int64(Date().timeIntervalSince1970 * 1000)
            ])
        }
    }
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didRemove candidates: [RTCIceCandidate]) {}
    nonisolated func peerConnection(_ peerConnection: RTCPeerConnection, didOpen dataChannel: RTCDataChannel) {}
}
