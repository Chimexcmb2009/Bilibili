import Foundation
import AVFoundation
import FirebaseAI

@MainActor
final class ChimexAudioEngine: NSObject, ObservableObject, AVAudioPlayerDelegate, AVSpeechSynthesizerDelegate {
    @Published var isRecording: Bool = false
    @Published var recordingAmplitude: Float = 0.0
    @Published var recordingElapsedMs: Int64 = 0
    @Published var isPlaying: Bool = false
    @Published var activeTrackId: String = ""
    @Published var statusError: String?

    private var recorder: AVAudioRecorder?
    private var recordedUrl: URL?
    private var levelTimer: Timer?
    private var recordingStartDate: Date?
    private var player: AVAudioPlayer?
    private var urlPlayer: AVPlayer?
    private let synthesizer = AVSpeechSynthesizer()

    static let builtInVoices: [VoiceProfileOption] = [
        VoiceProfileOption(id: "kore_warm", name: "Kore Warm Studio", language: "en", genderLabel: "Female", styleHint: "Warm narrative & creator storytelling", geminiVoiceName: "Kore", isDeviceFallback: false),
        VoiceProfileOption(id: "puck_bright", name: "Puck Bright Host", language: "en", genderLabel: "Neutral", styleHint: "Upbeat podcast & social announcements", geminiVoiceName: "Puck", isDeviceFallback: false),
        VoiceProfileOption(id: "charon_deep", name: "Charon Deep Cinema", language: "en", genderLabel: "Male", styleHint: "Rich documentary & trailer baritone", geminiVoiceName: "Charon", isDeviceFallback: false),
        VoiceProfileOption(id: "aoede_clear", name: "Aoede Lyric Clear", language: "en", genderLabel: "Female", styleHint: "Crisp educational & audiobook delivery", geminiVoiceName: "Aoede", isDeviceFallback: false),
        VoiceProfileOption(id: "fenrir_bold", name: "Fenrir Bold Anchor", language: "en", genderLabel: "Male", styleHint: "Commanding newsroom & live commentary", geminiVoiceName: "Fenrir", isDeviceFallback: false),
        VoiceProfileOption(id: "device_ios_en", name: "Apple AVSpeech (Offline)", language: "en", genderLabel: "System", styleHint: "Zero-network on-device iOS speech", geminiVoiceName: "device", isDeviceFallback: true)
    ]

    override init() {
        super.init()
        synthesizer.delegate = self
    }

    func startRecording(userId: String) -> URL? {
        stopPlayback()
        statusError = nil
        let session = AVAudioSession.sharedInstance()
        do {
            try session.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker, .allowBluetooth])
            try session.setActive(true)
        } catch {
            statusError = "Microphone session error: \(error.localizedDescription)"
            return nil
        }

        let dir = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("voice_samples", isDirectory: true)
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let outUrl = dir.appendingPathComponent("sample_\(userId)_\(Int(Date().timeIntervalSince1970 * 1000)).wav")

        let settings: [String: Any] = [
            AVFormatIDKey: Int(kAudioFormatLinearPCM),
            AVSampleRateKey: 16_000.0,
            AVNumberOfChannelsKey: 1,
            AVLinearPCMBitDepthKey: 16,
            AVLinearPCMIsBigEndianKey: false,
            AVLinearPCMIsFloatKey: false
        ]

        do {
            let rec = try AVAudioRecorder(url: outUrl, settings: settings)
            rec.isMeteringEnabled = true
            guard rec.record() else {
                statusError = "AVAudioRecorder failed to capture audio."
                return nil
            }
            recorder = rec
            recordedUrl = outUrl
            recordingStartDate = Date()
            recordingElapsedMs = 0
            isRecording = true

            levelTimer?.invalidate()
            levelTimer = Timer.scheduledTimer(withTimeInterval: 0.08, repeats: true) { [weak self] _ in
                Task { @MainActor in
                    guard let self, let rec = self.recorder, rec.isRecording else { return }
                    rec.updateMeters()
                    let db = rec.averagePower(forChannel: 0)
                    let normalized = max(0, min(1, (db + 55) / 55))
                    self.recordingAmplitude = normalized
                    if let start = self.recordingStartDate {
                        self.recordingElapsedMs = Int64(Date().timeIntervalSince(start) * 1000)
                    }
                }
            }
            return outUrl
        } catch {
            statusError = "Recording error: \(error.localizedDescription)"
            return nil
        }
    }

    func stopRecording() -> (url: URL, durationMs: Int64, sizeBytes: Int64)? {
        levelTimer?.invalidate()
        levelTimer = nil
        recorder?.stop()
        recorder = nil
        isRecording = false
        guard let url = recordedUrl else { return nil }
        let attrs = try? FileManager.default.attributesOfItem(atPath: url.path)
        let size = (attrs?[.size] as? NSNumber)?.int64Value ?? 0
        guard size > 64 else {
            statusError = "Recorded sample was empty. Please speak clearly and hold for at least 1 second."
            return nil
        }
        return (url, max(500, recordingElapsedMs), size)
    }

    func synthesizeSpeech(
        text: String,
        voice: VoiceProfileOption,
        speed: Double,
        pitch: Double,
        userId: String
    ) async throws -> AudioGenerationRecord {
        let trimmed = text.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else {
            throw NSError(domain: "ChimexTTS", code: 400, userInfo: [NSLocalizedDescriptionKey: "Enter text before generating speech."])
        }
        guard !voice.isDeviceFallback else {
            speakWithDeviceVoice(trimmed, language: voice.language, rate: Float(speed), pitch: Float(pitch))
            return AudioGenerationRecord(
                userId: userId,
                title: String(trimmed.prefix(32)),
                sourceText: trimmed,
                voiceId: voice.id,
                voiceName: voice.name,
                languageCode: voice.language,
                speechSpeed: speed,
                speechPitch: pitch,
                format: "device_tts",
                provider: "apple_avspeech",
                durationMs: Int64(max(1200, trimmed.count * 65))
            )
        }

        // Firebase AI Logic (Gemini API via App Check, no embedded API key)
        let ai = FirebaseAI.firebaseAI(backend: .googleAI())
        let config = GenerationConfig(
            responseModalities: [.audio],
            speechConfig: SpeechConfig(voiceConfig: VoiceConfig(prebuiltVoiceConfig: PrebuiltVoiceConfig(voiceName: voice.geminiVoiceName)))
        )
        let model = ai.generativeModel(modelName: "gemini-2.5-flash-preview-tts", generationConfig: config)
        let response = try await model.generateContent(trimmed)

        var rawAudio = Data()
        var mimeType = "audio/l16;rate=24000"
        for candidate in response.candidates {
            for part in candidate.content.parts {
                if let inlineData = part as? InlineDataPart {
                    rawAudio.append(inlineData.data)
                    mimeType = inlineData.mimeType
                }
            }
        }
        guard !rawAudio.isEmpty else {
            throw NSError(domain: "ChimexTTS", code: 502, userInfo: [NSLocalizedDescriptionKey: "Gemini returned an empty audio stream."])
        }

        let wavData = mimeType.lowercased().contains("wav")
            ? rawAudio
            : wrapPcm16MonoAsWav(pcm: rawAudio, sampleRate: parseRate(mimeType: mimeType))

        let outDir = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("generated_audio", isDirectory: true)
        try FileManager.default.createDirectory(at: outDir, withIntermediateDirectories: true)
        let docId = UUID().uuidString
        let fileUrl = outDir.appendingPathComponent("chimex_\(docId).wav")
        try wavData.write(to: fileUrl, options: .atomic)

        let durationMs = Int64((Double(rawAudio.count) / Double(parseRate(mimeType: mimeType) * 2)) * 1000.0)
        return AudioGenerationRecord(
            docId: docId,
            userId: userId,
            title: String(trimmed.prefix(34)),
            sourceText: trimmed,
            voiceId: voice.id,
            voiceName: voice.name,
            languageCode: voice.language,
            speechSpeed: speed,
            speechPitch: pitch,
            format: "wav",
            provider: "gemini_ai",
            localAudioPath: fileUrl.path,
            durationMs: max(400, durationMs),
            fileSizeBytes: Int64(wavData.count)
        )
    }

    func analyzeAndCloneVoice(sampleUrl: URL, voiceName: String, language: String, userId: String) async throws -> CustomVoiceRecord {
        let sampleData = try Data(contentsOf: sampleUrl)
        let ai = FirebaseAI.firebaseAI(backend: .googleAI())
        let model = ai.generativeModel(modelName: "gemini-2.5-flash")
        let prompt = """
        Analyze this recorded speaker voice sample. Return compact JSON ONLY with keys:
        {"baseVoiceId":"Kore|Puck|Charon|Aoede|Fenrir","pitchOffset":0.0,"speedMultiplier":1.0,"timbreSummary":"short description"}
        """
        let response = try await model.generateContent(
            prompt,
            InlineDataPart(data: sampleData, mimeType: "audio/wav")
        )
        let rawText = response.text ?? "{}"
        let cleaned = rawText
            .replacingOccurrences(of: "```json", with: "")
            .replacingOccurrences(of: "```", with: "")
            .trimmingCharacters(in: .whitespacesAndNewlines)
        let parsed = (try? JSONSerialization.jsonObject(with: Data(cleaned.utf8)) as? [String: Any]) ?? [:]

        return CustomVoiceRecord(
            userId: userId,
            voiceName: voiceName,
            baseVoiceId: parsed["baseVoiceId"] as? String ?? "Kore",
            sourceType: "microphone",
            sourceDurationMs: recordingElapsedMs,
            languageCode: language,
            pitchOffset: parsed["pitchOffset"] as? Double ?? 0.0,
            speedMultiplier: parsed["speedMultiplier"] as? Double ?? 1.0,
            timbreSummary: parsed["timbreSummary"] as? String ?? "Warm natural studio voice timbre",
            localSamplePath: sampleUrl.path,
            consentAttested: true
        )
    }

    func speakWithDeviceVoice(_ text: String, language: String, rate: Float, pitch: Float) {
        let utterance = AVSpeechUtterance(string: text)
        utterance.voice = AVSpeechSynthesisVoice(language: language)
        utterance.rate = max(0.35, min(0.65, AVSpeechUtteranceDefaultSpeechRate * rate))
        utterance.pitchMultiplier = max(0.6, min(1.8, pitch))
        synthesizer.speak(utterance)
    }

    func toggleLocalPlayback(filePath: String, trackId: String) {
        if activeTrackId == trackId && isPlaying {
            stopPlayback()
            return
        }
        stopPlayback()
        let url = URL(fileURLWithPath: filePath)
        guard FileManager.default.fileExists(atPath: url.path) else {
            statusError = "Audio file is no longer cached on this iPhone."
            return
        }
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default)
            try AVAudioSession.sharedInstance().setActive(true)
            let p = try AVAudioPlayer(contentsOf: url)
            p.delegate = self
            p.play()
            player = p
            activeTrackId = trackId
            isPlaying = true
        } catch {
            statusError = "Playback failed: \(error.localizedDescription)"
        }
    }

    func toggleRemotePlayback(urlString: String, trackId: String) {
        if activeTrackId == trackId && isPlaying {
            stopPlayback()
            return
        }
        stopPlayback()
        guard let url = URL(string: urlString) else { return }
        urlPlayer = AVPlayer(url: url)
        urlPlayer?.play()
        activeTrackId = trackId
        isPlaying = true
    }

    func stopPlayback() {
        player?.stop()
        player = nil
        urlPlayer?.pause()
        urlPlayer = nil
        isPlaying = false
        activeTrackId = ""
    }

    nonisolated func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        Task { @MainActor in
            self.isPlaying = false
            self.activeTrackId = ""
        }
    }

    private func parseRate(mimeType: String) -> Int {
        for part in mimeType.split(separator: ";") {
            let trimmed = part.trimmingCharacters(in: .whitespaces).lowercased()
            if trimmed.hasPrefix("rate="), let r = Int(trimmed.dropFirst(5)) {
                return r
            }
        }
        return 24_000
    }

    private func wrapPcm16MonoAsWav(pcm: Data, sampleRate: Int) -> Data {
        var header = Data()
        let byteRate = UInt32(sampleRate * 2)
        let dataLen = UInt32(pcm.count)
        let riffLen = UInt32(36 + pcm.count)

        header.append("RIFF".data(using: .ascii)!)
        header.append(withUnsafeBytes(of: riffLen.littleEndian) { Data($0) })
        header.append("WAVEfmt ".data(using: .ascii)!)
        header.append(withUnsafeBytes(of: UInt32(16).littleEndian) { Data($0) })
        header.append(withUnsafeBytes(of: UInt16(1).littleEndian) { Data($0) })
        header.append(withUnsafeBytes(of: UInt16(1).littleEndian) { Data($0) })
        header.append(withUnsafeBytes(of: UInt32(sampleRate).littleEndian) { Data($0) })
        header.append(withUnsafeBytes(of: byteRate.littleEndian) { Data($0) })
        header.append(withUnsafeBytes(of: UInt16(2).littleEndian) { Data($0) })
        header.append(withUnsafeBytes(of: UInt16(16).littleEndian) { Data($0) })
        header.append("data".data(using: .ascii)!)
        header.append(withUnsafeBytes(of: dataLen.littleEndian) { Data($0) })
        header.append(pcm)
        return header
    }
}
