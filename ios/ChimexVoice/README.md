# Chimex Voice — Native iOS (Swift / SwiftUI)

Creator: **ChimexCMB**  
© 2026 ChimexCMB. All rights reserved.

This directory contains the standalone native **iOS (Swift 5.10+ / SwiftUI, iOS 17+)** application for **Chimex Voice**, built to connect to the exact same Firebase backend, named Firestore database, Firebase Storage bucket, and Cloud Functions API as the Android app.

## Shared Backend Configuration
- **Firebase Project ID**: `gen-lang-client-0996731832`
- **Firestore Named Database**: `ai-studio-android-chimexvo-d0bd37eb-e641-44ec-b5ac-727641987900`
- **Firebase Storage Bucket**: `gen-lang-client-0996731832.firebasestorage.app`
- **Cloud Functions API**: `https://us-central1-gen-lang-client-0996731832.cloudfunctions.net/api/`
- **Bundle Identifier**: `com.aistudio.chimexvoice.ios`

## Build & Run on macOS / Xcode
> Note: This project was authored on Linux where `xcodebuild` and iOS SDKs are unavailable, so compiling an `.ipa` or running XCTest requires macOS with Xcode 16+.

1. Register an Apple iOS app (`com.aistudio.chimexvoice.ios`) inside Firebase Console project `gen-lang-client-0996731832` and download `GoogleService-Info.plist` into `ios/ChimexVoice/ChimexVoice/`.
2. Copy `Secrets.xcconfig.example` to `Secrets.xcconfig` and fill in your AdMob iOS App ID / Unit IDs, Google Sign-In Reversed Client ID, and optional TURN credentials.
3. Open `ios/ChimexVoice/ChimexVoice.xcodeproj` in Xcode 16+ (Swift Package Manager resolves `firebase-ios-sdk`, `GoogleSignIn-iOS`, `swift-package-manager-google-mobile-ads`, and `WebRTC`).
4. Select an iOS 17+ Simulator or physical iPhone and press **Cmd + R** (use a physical device for live microphone, camera, and WebRTC calls).
