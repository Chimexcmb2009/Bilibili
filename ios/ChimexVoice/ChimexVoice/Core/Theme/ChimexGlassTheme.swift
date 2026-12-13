import SwiftUI

enum ChimexPalette {
    static let violet = Color(red: 0.42, green: 0.24, blue: 0.96)
    static let cyan = Color(red: 0.04, green: 0.68, blue: 0.89)
    static let emerald = Color(red: 0.06, green: 0.72, blue: 0.51)
    static let coral = Color(red: 0.93, green: 0.27, blue: 0.34)
    static let deepNight = Color(red: 0.05, green: 0.06, blue: 0.13)
    static let softMist = Color(red: 0.95, green: 0.96, blue: 1.0)
}

enum ChimexBranding {
    static let appName = "Chimex Voice"
    static let creator = "ChimexCMB"
    static let copyright = "© 2026 ChimexCMB. All rights reserved."
}

struct ChimexGlassBackground: View {
    @Environment(\.colorScheme) private var colorScheme

    var body: some View {
        ZStack {
            LinearGradient(
                colors: colorScheme == .dark
                    ? [ChimexPalette.deepNight, Color(red: 0.09, green: 0.08, blue: 0.22), Color(red: 0.05, green: 0.12, blue: 0.19)]
                    : [ChimexPalette.softMist, Color(red: 0.91, green: 0.93, blue: 1.0), Color(red: 0.92, green: 0.98, blue: 0.99)],
                startPoint: .topLeading,
                endPoint: .bottomTrailing
            )
            Circle()
                .fill(ChimexPalette.violet.opacity(colorScheme == .dark ? 0.24 : 0.14))
                .frame(width: 280, height: 280)
                .blur(radius: 64)
                .offset(x: -110, y: -220)
            Circle()
                .fill(ChimexPalette.cyan.opacity(colorScheme == .dark ? 0.18 : 0.13))
                .frame(width: 240, height: 240)
                .blur(radius: 58)
                .offset(x: 130, y: 240)
        }
        .ignoresSafeArea()
    }
}

struct ChimexGlassCard<Content: View>: View {
    let strong: Bool
    @ViewBuilder let content: () -> Content

    init(strong: Bool = false, @ViewBuilder content: @escaping () -> Content) {
        self.strong = strong
        self.content = content
    }

    var body: some View {
        content()
            .padding(16)
            .background(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .fill(strong ? .regularMaterial : .ultraThinMaterial)
            )
            .overlay(
                RoundedRectangle(cornerRadius: 22, style: .continuous)
                    .strokeBorder(
                        LinearGradient(
                            colors: [.white.opacity(0.45), .white.opacity(0.08)],
                            startPoint: .topLeading,
                            endPoint: .bottomTrailing
                        ),
                        lineWidth: 1
                    )
            )
            .shadow(color: .black.opacity(0.08), radius: 14, x: 0, y: 8)
    }
}

struct ChimexPrimaryButtonStyle: ButtonStyle {
    var tint: Color = ChimexPalette.violet

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .font(.headline)
            .foregroundStyle(.white)
            .padding(.horizontal, 18)
            .padding(.vertical, 13)
            .frame(minHeight: 48)
            .background(
                RoundedRectangle(cornerRadius: 16, style: .continuous)
                    .fill(
                        LinearGradient(
                            colors: [tint, ChimexPalette.cyan.opacity(0.9)],
                            startPoint: .leading,
                            endPoint: .trailing
                        )
                    )
            )
            .scaleEffect(configuration.isPressed ? 0.97 : 1.0)
            .animation(.spring(response: 0.25, dampingFraction: 0.78), value: configuration.isPressed)
    }
}
