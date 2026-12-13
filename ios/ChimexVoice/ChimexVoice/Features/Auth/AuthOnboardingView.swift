import SwiftUI

struct AuthOnboardingView: View {
    @EnvironmentObject var auth: ChimexAuthService

    @State private var authMode = 0 // 0 Google/OTP, 1 Password
    @State private var email = ""
    @State private var otpCode = ""
    @State private var password = ""

    @State private var fullName = ""
    @State private var username = ""
    @State private var bio = ""
    @State private var language = "en"
    @State private var age13Confirmed = false

    var body: some View {
        ScrollView {
            VStack(spacing: 18) {
                VStack(spacing: 6) {
                    Image(systemName: "waveform.circle.fill")
                        .font(.system(size: 56))
                        .foregroundStyle(ChimexPalette.violet, ChimexPalette.cyan)
                    Text(ChimexBranding.appName)
                        .font(.largeTitle.bold())
                    Text("by \(ChimexBranding.creator) • AI Voice Studio, Cloning & Social")
                        .font(.subheadline)
                        .foregroundStyle(.secondary)
                        .multilineTextAlignment(.center)
                }
                .padding(.top, 24)

                if let err = auth.errorMessage {
                    ChimexGlassCard(strong: true) {
                        Label(err, systemImage: "exclamationmark.triangle.fill")
                            .foregroundStyle(ChimexPalette.coral)
                            .font(.footnote)
                    }
                }

                if auth.currentUser == nil {
                    authCard
                } else if auth.profile?.profileCompleted != true {
                    onboardingCard
                }

                Text(ChimexBranding.copyright)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .padding(.top, 8)
            }
            .padding()
        }
    }

    private var authCard: some View {
        ChimexGlassCard(strong: true) {
            VStack(spacing: 14) {
                Picker("Sign-In Method", selection: $authMode) {
                    Text("Google / Email OTP").tag(0)
                    Text("Email & Password").tag(1)
                }
                .pickerStyle(.segmented)

                Button {
                    Task { await auth.signInWithGoogle() }
                } label: {
                    HStack {
                        Image(systemName: "g.circle.fill")
                        Text("Continue with Google")
                    }
                    .frame(maxWidth: .infinity)
                }
                .buttonStyle(ChimexPrimaryButtonStyle())
                .disabled(auth.isBusy)

                Divider()

                TextField("Email address", text: $email)
                    .textContentType(.emailAddress)
                    .keyboardType(.emailAddress)
                    .textInputAutocapitalization(.never)
                    .padding(12)
                    .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12))

                if authMode == 0 {
                    if auth.otpSentEmail != nil {
                        TextField("6-digit OTP code", text: $otpCode)
                            .keyboardType(.numberPad)
                            .padding(12)
                            .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12))
                        SecureField("Set password (optional)", text: $password)
                            .padding(12)
                            .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12))
                        Button("Verify OTP & Sign In") {
                            Task { await auth.verifyEmailOtp(email: email, code: otpCode, password: password) }
                        }
                        .buttonStyle(ChimexPrimaryButtonStyle(tint: ChimexPalette.emerald))
                        .frame(maxWidth: .infinity)
                    } else {
                        Button("Send Verification OTP") {
                            Task { await auth.requestEmailOtp(email: email) }
                        }
                        .buttonStyle(ChimexPrimaryButtonStyle(tint: ChimexPalette.cyan))
                        .frame(maxWidth: .infinity)
                    }
                } else {
                    SecureField("Password", text: $password)
                        .padding(12)
                        .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12))
                    Button("Sign In with Password") {
                        Task { await auth.loginWithEmailPassword(email: email, password: password) }
                    }
                    .buttonStyle(ChimexPrimaryButtonStyle(tint: ChimexPalette.emerald))
                    .frame(maxWidth: .infinity)
                }
            }
        }
    }

    private var onboardingCard: some View {
        ChimexGlassCard(strong: true) {
            VStack(alignment: .leading, spacing: 12) {
                Text("Complete Creator Profile")
                    .font(.title3.bold())
                TextField("Full Name", text: $fullName)
                    .padding(12)
                    .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12))
                TextField("Username (letters, digits, _)", text: $username)
                    .textInputAutocapitalization(.never)
                    .padding(12)
                    .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12))
                TextField("Creator Bio", text: $bio, axis: .vertical)
                    .lineLimit(2...4)
                    .padding(12)
                    .background(.thinMaterial, in: RoundedRectangle(cornerRadius: 12))

                Toggle("I confirm I am at least 13 years old", isOn: $age13Confirmed)
                    .font(.footnote)

                Button("Enter Chimex Voice Studio") {
                    Task {
                        await auth.completeOnboarding(
                            fullName: fullName,
                            username: username,
                            bio: bio,
                            language: language,
                            age13Confirmed: age13Confirmed
                        )
                    }
                }
                .buttonStyle(ChimexPrimaryButtonStyle(tint: ChimexPalette.emerald))
                .disabled(fullName.isEmpty || username.isEmpty || !age13Confirmed || auth.isBusy)
            }
        }
    }
}
