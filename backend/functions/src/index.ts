import * as admin from "firebase-admin";
import { getFirestore } from "firebase-admin/firestore";
import { onRequest } from "firebase-functions/v2/https";
import { defineSecret } from "firebase-functions/params";
import * as crypto from "node:crypto";

const app = admin.initializeApp();
const FIRESTORE_DATABASE_ID =
  process.env.CHIMEX_FIRESTORE_DATABASE_ID ||
  "ai-studio-android-chimexvo-d0bd37eb-e641-44ec-b5ac-727641987900";
const db = getFirestore(app, FIRESTORE_DATABASE_ID);

// Store SMTP / Resend API key and HMAC pepper in Firebase Secret Manager (never in client APK)
const OTP_PEPPER = defineSecret("CHIMEX_OTP_PEPPER");
const EMAIL_PROVIDER_API_KEY = defineSecret("CHIMEX_EMAIL_API_KEY");
const EMAIL_FROM = defineSecret("CHIMEX_EMAIL_FROM");

const OTP_TTL_MS = 10 * 60 * 1000; // 10 minutes
const RESEND_COOLDOWN_MS = 60 * 1000; // 60 seconds
const MAX_OTP_ATTEMPTS = 5;

function hashOtp(email: string, code: string, pepper: string): string {
  return crypto
    .createHmac("sha256", pepper)
    .update(`${email.toLowerCase()}:${code}`)
    .digest("hex");
}

function hashPasswordScrypt(password: string): string {
  const salt = crypto.randomBytes(16).toString("hex");
  const derived = crypto.scryptSync(password, salt, 64).toString("hex");
  return `${salt}:${derived}`;
}

function verifyPasswordScrypt(password: string, stored: string): boolean {
  const [salt, originalHex] = stored.split(":");
  if (!salt || !originalHex) return false;
  const derived = crypto.scryptSync(password, salt, 64);
  const original = Buffer.from(originalHex, "hex");
  if (derived.length !== original.length) return false;
  return crypto.timingSafeEqual(derived, original);
}

async function sendOtpEmail(toEmail: string, code: string, purpose: string): Promise<void> {
  const apiKey = EMAIL_PROVIDER_API_KEY.value();
  const from = EMAIL_FROM.value();
  if (!apiKey || !from) {
    throw new Error("Email provider credentials are not configured.");
  }
  const response = await fetch("https://api.resend.com/emails", {
    method: "POST",
    headers: {
      Authorization: `Bearer ${apiKey}`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      from,
      to: [toEmail],
      subject: purpose === "recovery" ? "Chimex Voice Password Recovery Code" : "Verify your Chimex Voice Email",
      html: `<p>Your Chimex Voice verification code is <strong>${code}</strong>. It expires in 10 minutes.</p>`,
    }),
  });
  if (!response.ok) {
    throw new Error(`Email provider error: ${response.status}`);
  }
}

export const api = onRequest(
  { secrets: [OTP_PEPPER, EMAIL_PROVIDER_API_KEY, EMAIL_FROM], cors: false },
  async (req, res) => {
    try {
      const path = req.path;
      const body = req.body || {};

      if (req.method !== "POST") {
        res.status(405).json({ error: "Method not allowed" });
        return;
      }

      if (path === "/auth/register/request-otp") {
        const fullName = String(body.fullName || "").trim();
        const username = String(body.username || "").trim().toLowerCase();
        const email = String(body.email || "").trim().toLowerCase();
        const password = String(body.password || "");

        if (!fullName || !/^[a-z0-9_]{3,30}$/.test(username) || !email.includes("@") || password.length < 8) {
          res.status(400).json({ error: "Invalid registration payload." });
          return;
        }

        // Prevent duplicate account creation
        try {
          await admin.auth().getUserByEmail(email);
          res.status(409).json({ error: "An account with this email already exists." });
          return;
        } catch {
          // User does not exist yet — proceed
        }

        const usernameDoc = await db.collection("usernames").doc(username).get();
        if (usernameDoc.exists) {
          res.status(409).json({ error: "Username is already taken." });
          return;
        }

        const challengeRef = db.collection("otp_challenges").doc(crypto.createHash("sha256").update(email).digest("hex"));
        const existing = await challengeRef.get();
        const now = Date.now();
        if (existing.exists && now - (existing.data()?.lastSentAt || 0) < RESEND_COOLDOWN_MS) {
          res.status(429).json({ error: "Please wait 60 seconds before requesting another code." });
          return;
        }

        const code = String(crypto.randomInt(100000, 1000000));
        await challengeRef.set({
          purpose: "register",
          email,
          fullName,
          username,
          passwordHash: hashPasswordScrypt(password),
          otpHash: hashOtp(email, code, OTP_PEPPER.value()),
          attempts: 0,
          expiresAt: now + OTP_TTL_MS,
          lastSentAt: now,
        });

        await sendOtpEmail(email, code, "register");
        res.json({ ok: true, resendCooldownSeconds: 60 });
        return;
      }

      if (path === "/auth/register/verify-otp") {
        const email = String(body.email || "").trim().toLowerCase();
        const code = String(body.code || "").trim();
        const docId = crypto.createHash("sha256").update(email).digest("hex");
        const challengeRef = db.collection("otp_challenges").doc(docId);
        const snap = await challengeRef.get();

        if (!snap.exists) {
          res.status(404).json({ error: "Verification session not found." });
          return;
        }
        const data = snap.data()!;
        if (Date.now() > data.expiresAt) {
          await challengeRef.delete();
          res.status(410).json({ error: "Verification code expired. Please request a new code." });
          return;
        }
        if ((data.attempts || 0) >= MAX_OTP_ATTEMPTS) {
          await challengeRef.delete();
          res.status(429).json({ error: "Too many failed attempts. Please restart verification." });
          return;
        }

        const expectedHash = hashOtp(email, code, OTP_PEPPER.value());
        if (!crypto.timingSafeEqual(Buffer.from(expectedHash), Buffer.from(data.otpHash))) {
          await challengeRef.update({ attempts: admin.firestore.FieldValue.increment(1) });
          res.status(401).json({ error: "Invalid verification code." });
          return;
        }

        // Create Firebase Auth user ONLY after successful OTP verification
        const userRecord = await admin.auth().createUser({
          email,
          displayName: data.fullName,
          emailVerified: true,
        });
        await db.collection("auth_credentials").doc(userRecord.uid).set({
          passwordHash: data.passwordHash,
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        });
        await challengeRef.delete();

        const customToken = await admin.auth().createCustomToken(userRecord.uid);
        res.json({
          ok: true,
          customToken,
          uid: userRecord.uid,
          fullName: data.fullName,
          username: data.username,
          email,
        });
        return;
      }

      if (path === "/auth/login") {
        const email = String(body.email || "").trim().toLowerCase();
        const password = String(body.password || "");
        const userRecord = await admin.auth().getUserByEmail(email);
        const credSnap = await db.collection("auth_credentials").doc(userRecord.uid).get();
        if (!credSnap.exists || !verifyPasswordScrypt(password, credSnap.data()?.passwordHash || "")) {
          res.status(401).json({ error: "Invalid email or password." });
          return;
        }
        const customToken = await admin.auth().createCustomToken(userRecord.uid);
        res.json({ ok: true, customToken, uid: userRecord.uid });
        return;
      }

      if (path === "/auth/recover/request-otp") {
        const email = String(body.email || "").trim().toLowerCase();
        try {
          await admin.auth().getUserByEmail(email);
        } catch {
          // Do not leak account existence
          res.json({ ok: true, resendCooldownSeconds: 60 });
          return;
        }

        const docId = crypto.createHash("sha256").update(`recover:${email}`).digest("hex");
        const challengeRef = db.collection("otp_challenges").doc(docId);
        const now = Date.now();
        const existing = await challengeRef.get();
        if (existing.exists && now - (existing.data()?.lastSentAt || 0) < RESEND_COOLDOWN_MS) {
          res.status(429).json({ error: "Please wait 60 seconds before requesting another code." });
          return;
        }

        const code = String(crypto.randomInt(100000, 1000000));
        await challengeRef.set({
          purpose: "recovery",
          email,
          otpHash: hashOtp(email, code, OTP_PEPPER.value()),
          attempts: 0,
          expiresAt: now + OTP_TTL_MS,
          lastSentAt: now,
        });
        await sendOtpEmail(email, code, "recovery");
        res.json({ ok: true, resendCooldownSeconds: 60 });
        return;
      }

      if (path === "/auth/recover/confirm") {
        const email = String(body.email || "").trim().toLowerCase();
        const code = String(body.code || "").trim();
        const newPassword = String(body.newPassword || "");
        if (newPassword.length < 8) {
          res.status(400).json({ error: "Password must be at least 8 characters." });
          return;
        }
        const docId = crypto.createHash("sha256").update(`recover:${email}`).digest("hex");
        const challengeRef = db.collection("otp_challenges").doc(docId);
        const snap = await challengeRef.get();
        if (!snap.exists || Date.now() > snap.data()!.expiresAt) {
          res.status(410).json({ error: "Recovery code expired or not found." });
          return;
        }
        const data = snap.data()!;
        if ((data.attempts || 0) >= MAX_OTP_ATTEMPTS) {
          await challengeRef.delete();
          res.status(429).json({ error: "Too many failed attempts." });
          return;
        }
        const expectedHash = hashOtp(email, code, OTP_PEPPER.value());
        if (!crypto.timingSafeEqual(Buffer.from(expectedHash), Buffer.from(data.otpHash))) {
          await challengeRef.update({ attempts: admin.firestore.FieldValue.increment(1) });
          res.status(401).json({ error: "Invalid verification code." });
          return;
        }
        const userRecord = await admin.auth().getUserByEmail(email);
        await db.collection("auth_credentials").doc(userRecord.uid).set({
          passwordHash: hashPasswordScrypt(newPassword),
          updatedAt: admin.firestore.FieldValue.serverTimestamp(),
        });
        await challengeRef.delete();
        res.json({ ok: true });
        return;
      }

      if (path === "/voices/extract-audio") {
        const authHeader = String(req.headers.authorization || "");
        if (!authHeader.startsWith("Bearer ")) {
          res.status(401).json({ error: "Missing Firebase ID token." });
          return;
        }
        const idToken = authHeader.slice(7).trim();
        const decoded = await admin.auth().verifyIdToken(idToken);
        const mimeType = String(body.mimeType || "").toLowerCase();
        const fileName = String(body.fileName || "sample").slice(0, 120);
        const mediaBase64 = String(body.mediaBase64 || "");
        const supportedMime =
          mimeType.startsWith("audio/") ||
          mimeType === "video/mp4" ||
          mimeType === "video/webm" ||
          mimeType === "video/3gpp" ||
          mimeType === "video/quicktime" ||
          mimeType === "video/x-matroska";

        if (!supportedMime || !mediaBase64) {
          res.status(400).json({ error: "Unsupported video or audio format." });
          return;
        }

        const rawBytes = Buffer.from(mediaBase64, "base64");
        if (rawBytes.length === 0 || rawBytes.length > 25 * 1024 * 1024) {
          res.status(413).json({ error: "Media file exceeds 25 MB backend extraction limit." });
          return;
        }

        // Delegate heavy video-to-WAV extraction to Cloud Run FFmpeg worker when configured
        const mediaWorkerUrl = process.env.CHIMEX_MEDIA_PROCESSOR_URL || "";
        if (mediaWorkerUrl.startsWith("https://")) {
          const workerRes = await fetch(`${mediaWorkerUrl.replace(/\/$/, "")}/extract-audio`, {
            method: "POST",
            headers: {
              "Content-Type": "application/json",
              "X-Chimex-Uid": decoded.uid,
            },
            body: JSON.stringify({ fileName, mimeType, mediaBase64 }),
          });
          if (!workerRes.ok) {
            const workerErr = await workerRes.text();
            res.status(502).json({ error: `Media processor failed: ${workerErr.slice(0, 160)}` });
            return;
          }
          const workerPayload = await workerRes.json();
          res.json({
            ok: true,
            extractedVia: "cloud_run",
            audioBase64: workerPayload.audioBase64,
            audioMimeType: workerPayload.audioMimeType || "audio/wav",
            durationMs: workerPayload.durationMs || 0,
          });
          return;
        }

        // If no dedicated Cloud Run FFmpeg worker is attached yet, audio files pass through cleanly
        if (mimeType === "audio/wav" || mimeType === "audio/mpeg" || mimeType === "audio/mp3") {
          res.json({
            ok: true,
            extractedVia: "cloud_functions",
            audioBase64: mediaBase64,
            audioMimeType: mimeType === "audio/wav" ? "audio/wav" : "audio/mpeg",
            durationMs: 0,
          });
          return;
        }

        res.status(501).json({
          error: "Cloud Run video transcoder is not attached; falling back to device MediaExtractor.",
        });
        return;
      }

      if (path === "/notifications/send") {
        const authHeader = String(req.headers.authorization || "");
        if (!authHeader.startsWith("Bearer ")) {
          res.status(401).json({ error: "Missing Firebase ID token." });
          return;
        }
        const decoded = await admin.auth().verifyIdToken(authHeader.slice(7).trim());
        const targetUid = String(body.targetUid || "").trim();
        const title = String(body.title || "Chimex Voice").slice(0, 120);
        const messageBody = String(body.body || "").slice(0, 300);
        const type = String(body.type || "general").slice(0, 40);
        const referenceId = String(body.referenceId || "").slice(0, 128);

        if (!targetUid || !messageBody) {
          res.status(400).json({ error: "targetUid and body are required." });
          return;
        }

        // Do not push to a user who blocked the sender
        const blockDoc = await db.collection("blocks").doc(`${targetUid}_${decoded.uid}`).get();
        if (blockDoc.exists) {
          res.json({ ok: true, sentCount: 0, suppressed: true });
          return;
        }

        const tokensSnap = await db.collection("users").doc(targetUid).collection("fcm_tokens").get();
        const tokens = tokensSnap.docs
          .map((d) => String(d.data()?.token || ""))
          .filter((t) => t.length > 10);

        if (tokens.length === 0) {
          res.json({ ok: true, sentCount: 0 });
          return;
        }

        const multicastRes = await admin.messaging().sendEachForMulticast({
          tokens,
          notification: { title, body: messageBody },
          data: {
            type,
            referenceId,
            actorUid: decoded.uid,
          },
          android: {
            priority: type === "call" ? "high" : "normal",
          },
        });
        res.json({ ok: true, sentCount: multicastRes.successCount });
        return;
      }

      if (path === "/rtc/ice-config") {
        const authHeader = String(req.headers.authorization || "");
        if (!authHeader.startsWith("Bearer ")) {
          res.status(401).json({ error: "Missing Firebase ID token." });
          return;
        }
        await admin.auth().verifyIdToken(authHeader.slice(7).trim());

        const iceServers: Array<{ urls: string[]; username?: string; credential?: string }> = [
          { urls: ["stun:stun.l.google.com:19302", "stun:stun1.l.google.com:19302"] },
        ];
        const turnUrl = process.env.CHIMEX_TURN_URL || "";
        const turnUser = process.env.CHIMEX_TURN_USERNAME || "";
        const turnCred = process.env.CHIMEX_TURN_CREDENTIAL || "";
        if (turnUrl) {
          iceServers.push({
            urls: [turnUrl],
            username: turnUser || undefined,
            credential: turnCred || undefined,
          });
        }
        res.json({ ok: true, iceServers });
        return;
      }

      if (path === "/account/delete") {
        const authHeader = String(req.headers.authorization || "");
        if (!authHeader.startsWith("Bearer ")) {
          res.status(401).json({ error: "Missing Firebase ID token." });
          return;
        }
        const decoded = await admin.auth().verifyIdToken(authHeader.slice(7).trim());
        const uid = decoded.uid;

        const subcollections = [
          "generations",
          "saved_voices",
          "custom_voices",
          "notifications",
          "fcm_tokens",
          "preferences",
          "subscriptions",
        ];
        for (const sub of subcollections) {
          const snap = await db.collection("users").doc(uid).collection(sub).listDocuments();
          for (const docRef of snap) {
            await docRef.delete();
          }
        }

        const userDoc = await db.collection("users").doc(uid).get();
        const username = String(userDoc.data()?.username || "").trim().toLowerCase();
        if (username) {
          await db.collection("usernames").doc(username).delete().catch(() => {});
        }

        await Promise.all([
          db.collection("users").doc(uid).delete().catch(() => {}),
          db.collection("public_profiles").doc(uid).delete().catch(() => {}),
          db.collection("creator_directory").doc(uid).delete().catch(() => {}),
          db.collection("presence").doc(uid).delete().catch(() => {}),
          db.collection("auth_credentials").doc(uid).delete().catch(() => {}),
        ]);

        await admin.auth().deleteUser(uid);
        res.json({ ok: true });
        return;
      }

      res.status(404).json({ error: "Unknown route" });
    } catch (err: any) {
      res.status(500).json({ error: err?.message || "Internal server error" });
    }
  }
);
