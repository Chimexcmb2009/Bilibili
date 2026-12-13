import SwiftUI

struct VoiceStudioView: View {
    @EnvironmentObject var auth: ChimexAuthService
    @EnvironmentObject var audio: ChimexAudioEngine
    @EnvironmentObject var repo: ChimexPlatformRepository

    @State private var scriptText = ""
    @State private var selectedVoice = ChimexAudioEngine.builtInVoices[0]
    @State private var speed = 1.0
    @State private var pitch = 1.0
    @State private var isSynthesizing = false
    @State private var statusBanner: String?
    @State private var errorBanner: String?
    @State private var shareUrl: URL?

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                ChimexGlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 12) {
                        HStack {
                            Label("AI Voice Studio", systemImage: "waveform")
                                .font(.headline)
                            Spacer()
                            if selectedVoice.isDeviceFallback {
                                Text("Offline Fallback")
                                    .font(.caption2.bold())
                                    .padding(.horizontal, 8)
                                    .padding(.vertical, 4)
                                    .background(ChimexPalette.cyan.opacity(0.2), in: Capsule())
                            }
                        }

                        TextEditor(text: $scriptText)
                            .frame(minHeight: 110)
                            .padding(8)
                            .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 14))
                            .overlay(alignment: .topLeading) {
                                if scriptText.isEmpty {
                                    Text("Enter narration script, dialogue, or social post audio...")
                                        .foregroundStyle(.secondary)
                                        .padding(14)
                                        .allowsHitTesting(false)
                                }
                            }

                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(ChimexAudioEngine.builtInVoices) { voice in
                                    Button {
                                        selectedVoice = voice
                                    } label: {
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(voice.name).font(.caption.bold())
                                            Text("\(voice.genderLabel) • \(voice.language.uppercased())")
                                                .font(.caption2)
                                                .foregroundStyle(.secondary)
                                        }
                                        .padding(.horizontal, 12)
                                        .padding(.vertical, 8)
                                        .background(
                                            RoundedRectangle(cornerRadius: 12)
                                                .fill(selectedVoice.id == voice.id ? ChimexPalette.violet.opacity(0.24) : Color.clear)
                                        )
                                        .overlay(
                                            RoundedRectangle(cornerRadius: 12)
                                                .stroke(selectedVoice.id == voice.id ? ChimexPalette.violet : .secondary.opacity(0.3))
                                        )
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }

                        HStack {
                            Text("Speed \(String(format: "%.2fx", speed))").font(.caption)
                            Slider(value: $speed, in: 0.6...1.6, step: 0.05)
                        }
                        HStack {
                            Text("Pitch \(String(format: "%.2fx", pitch))").font(.caption)
                            Slider(value: $pitch, in: 0.7...1.4, step: 0.05)
                        }

                        if let err = errorBanner {
                            Text(err).font(.caption).foregroundStyle(ChimexPalette.coral)
                        }
                        if let ok = statusBanner {
                            Text(ok).font(.caption).foregroundStyle(ChimexPalette.emerald)
                        }

                        Button {
                            Task { await generateAudio() }
                        } label: {
                            HStack {
                                if isSynthesizing { ProgressView().tint(.white) }
                                Text(isSynthesizing ? "Synthesizing..." : "Generate Voice Audio")
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(ChimexPrimaryButtonStyle())
                        .disabled(isSynthesizing || scriptText.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
                    }
                }

                ChimexGlassCard {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("Recent Studio Generations (\(repo.generations.count))")
                            .font(.headline)
                        if repo.generations.isEmpty {
                            Text("Generated narrations will appear here and sync across iOS & Android.")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        } else {
                            ForEach(repo.generations.prefix(15)) { item in
                                HStack {
                                    VStack(alignment: .leading, spacing: 2) {
                                        Text(item.title).font(.subheadline.bold())
                                        Text("\(item.voiceName) • \(item.durationMs / 1000)s")
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                    }
                                    Spacer()
                                    Button {
                                        if !item.localAudioPath.isEmpty {
                                            audio.toggleLocalPlayback(filePath: item.localAudioPath, trackId: item.docId)
                                        } else if !item.remoteAudioUrl.isEmpty {
                                            audio.toggleRemotePlayback(urlString: item.remoteAudioUrl, trackId: item.docId)
                                        }
                                    } label: {
                                        Image(systemName: audio.activeTrackId == item.docId && audio.isPlaying ? "pause.circle.fill" : "play.circle.fill")
                                            .font(.title2)
                                            .foregroundStyle(ChimexPalette.violet)
                                    }
                                    if !item.localAudioPath.isEmpty {
                                        Button {
                                            shareUrl = URL(fileURLWithPath: item.localAudioPath)
                                        } label: {
                                            Image(systemName: "square.and.arrow.up")
                                                .font(.title3)
                                                .foregroundStyle(ChimexPalette.cyan)
                                        }
                                    }
                                }
                                .padding(.vertical, 4)
                            }
                        }
                    }
                }
            }
            .padding()
        }
        .sheet(item: Binding(
            get: { shareUrl.map { ShareableAudioFile(url: $0) } },
            set: { if $0 == nil { shareUrl = nil } }
        )) { item in
            ChimexActivitySheet(items: [item.url])
        }
    }

    private func generateAudio() async {
        guard let uid = auth.currentUser?.uid else { return }
        isSynthesizing = true
        errorBanner = nil
        statusBanner = nil
        defer { isSynthesizing = false }
        do {
            let record = try await audio.synthesizeSpeech(
                text: scriptText,
                voice: selectedVoice,
                speed: speed,
                pitch: pitch,
                userId: uid
            )
            try await repo.saveGeneration(record)
            statusBanner = "Saved to Personal Library (\(record.voiceName))."
        } catch {
            errorBanner = error.localizedDescription
        }
    }
}

struct VoiceCloningView: View {
    @EnvironmentObject var auth: ChimexAuthService
    @EnvironmentObject var audio: ChimexAudioEngine
    @EnvironmentObject var repo: ChimexPlatformRepository

    @State private var voiceName = ""
    @State private var language = "en"
    @State private var consentAttested = false
    @State private var lastRecordedUrl: URL?
    @State private var isAnalyzing = false
    @State private var statusBanner: String?
    @State private var errorBanner: String?

    var body: some View {
        ScrollView {
            VStack(spacing: 16) {
                ChimexGlassCard(strong: true) {
                    VStack(alignment: .leading, spacing: 12) {
                        Label("Voice Cloning Lab", systemImage: "mic.badge.plus")
                            .font(.headline)
                        Text("Record a clear 5-15 second sample of your own voice (or authorized voice) to create a reusable Chimex Voice profile.")
                            .font(.caption)
                            .foregroundStyle(.secondary)

                        TextField("Custom Voice Name (e.g. Chimex Host)", text: $voiceName)
                            .padding(12)
                            .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12))

                        Toggle("I confirm I own or have explicit rights to clone this voice.", isOn: $consentAttested)
                            .font(.caption)

                        HStack(spacing: 12) {
                            Button {
                                guard let uid = auth.currentUser?.uid else { return }
                                if audio.isRecording {
                                    if let res = audio.stopRecording() {
                                        lastRecordedUrl = res.url
                                        statusBanner = "Captured \(res.durationMs / 1000)s WAV sample."
                                    }
                                } else {
                                    errorBanner = nil
                                    statusBanner = nil
                                    lastRecordedUrl = audio.startRecording(userId: uid)
                                }
                            } label: {
                                Label(
                                    audio.isRecording ? "Stop (\(audio.recordingElapsedMs / 1000)s)" : "Record Mic",
                                    systemImage: audio.isRecording ? "stop.circle.fill" : "mic.fill"
                                )
                                .frame(maxWidth: .infinity)
                            }
                            .buttonStyle(ChimexPrimaryButtonStyle(tint: audio.isRecording ? ChimexPalette.coral : ChimexPalette.cyan))

                            if let sampleUrl = lastRecordedUrl {
                                Button {
                                    audio.toggleLocalPlayback(filePath: sampleUrl.path, trackId: "preview_sample")
                                } label: {
                                    Image(systemName: audio.activeTrackId == "preview_sample" && audio.isPlaying ? "pause.fill" : "play.fill")
                                        .frame(width: 48, height: 48)
                                }
                                .buttonStyle(.borderedProminent)
                            }
                        }

                        if audio.isRecording {
                            ProgressView(value: Double(audio.recordingAmplitude))
                                .tint(ChimexPalette.cyan)
                        }

                        if let err = errorBanner ?? audio.statusError {
                            Text(err).font(.caption).foregroundStyle(ChimexPalette.coral)
                        }
                        if let ok = statusBanner {
                            Text(ok).font(.caption).foregroundStyle(ChimexPalette.emerald)
                        }

                        Button {
                            Task { await createCustomVoice() }
                        } label: {
                            HStack {
                                if isAnalyzing { ProgressView().tint(.white) }
                                Text(isAnalyzing ? "Analyzing Voice Timbre..." : "Analyze & Save Custom Voice")
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(ChimexPrimaryButtonStyle(tint: ChimexPalette.emerald))
                        .disabled(lastRecordedUrl == nil || voiceName.isEmpty || !consentAttested || isAnalyzing)
                    }
                }

                ChimexGlassCard {
                    VStack(alignment: .leading, spacing: 10) {
                        Text("My Cloned Voices (\(repo.customVoices.count))").font(.headline)
                        ForEach(repo.customVoices) { voice in
                            VStack(alignment: .leading, spacing: 4) {
                                Text(voice.voiceName).font(.subheadline.bold())
                                Text("Base: \(voice.baseVoiceId) • \(voice.timbreSummary)")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                            .padding(.vertical, 4)
                        }
                    }
                }
            }
            .padding()
        }
    }

    private func createCustomVoice() async {
        guard let uid = auth.currentUser?.uid, let url = lastRecordedUrl else { return }
        isAnalyzing = true
        errorBanner = nil
        statusBanner = nil
        defer { isAnalyzing = false }
        do {
            let record = try await audio.analyzeAndCloneVoice(
                sampleUrl: url,
                voiceName: voiceName,
                language: language,
                userId: uid
            )
            try await repo.saveCustomVoice(record)
            statusBanner = "Custom voice '\(record.voiceName)' saved!"
            voiceName = ""
        } catch {
            errorBanner = error.localizedDescription
        }
    }
}

struct ShareableAudioFile: Identifiable {
    let id = UUID()
    let url: URL
}

struct ChimexActivitySheet: UIViewControllerRepresentable {
    let items: [Any]
    func makeUIViewController(context: Context) -> UIActivityViewController {
        UIActivityViewController(activityItems: items, applicationActivities: nil)
    }
    func updateUIViewController(_ uiViewController: UIActivityViewController, context: Context) {}
}
