const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across all Phase 1 collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("public_profiles").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("usernames").doc("alice_voice").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice",
      username: "alice_voice",
      email: "alice@example.com",
      emailVerified: true,
      onboardingCompleted: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create and partially update private user profile; cross-user PII read/write is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice Chimex",
      username: "alice_voice",
      email: "alice@chimexvoice.app",
      bio: "Audio creator",
      preferredLanguage: "en-US",
      emailVerified: true,
      onboardingCompleted: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Voice designer & podcaster",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Ghost field & immutable emailVerified tampering rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      emailVerified: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Bob cannot read or modify Alice's PII
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ bio: "Hacked" }));
});

test("Public profiles allow signed-in get, block verification/counter spoofing, and require filtered list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Cannot create with verified = true or followersCount > 0
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice",
      username: "alice_voice",
      verified: true,
      followersCount: 0,
      followingCount: 0,
      voicesCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Valid creation
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Alice",
      username: "alice_voice",
      verified: false,
      followersCount: 0,
      followingCount: 0,
      voicesCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Signed-in Bob can get Alice's non-PII public profile
  await assertSucceeds(bobDb.collection("public_profiles").doc(ALICE_UID).get());

  // Unfiltered list fails; owner-filtered list succeeds
  await assertFails(bobDb.collection("public_profiles").get());
  await assertSucceeds(
    aliceDb.collection("public_profiles").where("userId", "==", ALICE_UID).get()
  );

  // Alice cannot inflate her own followersCount
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      followersCount: 9999,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("User settings subcollection enforces owner isolation and valid themeMode enum", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").set({
      userId: ALICE_UID,
      privateAccount: true,
      allowStrangerMessages: false,
      friendsOnlyCalls: true,
      personalizedAdsEligible: false,
      themeMode: "dark",
      updatedAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").update({
      themeMode: "neon",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").get()
  );
});

test("Username claims prevent hijacking and enforce lowercase alphanumeric format", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  await assertFails(
    aliceDb.collection("usernames").doc("Alice!").set({
      userId: ALICE_UID,
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("usernames").doc("alice_voice").set({
      userId: ALICE_UID,
      createdAt: now,
    })
  );

  // Bob cannot overwrite or delete Alice's username claim
  await assertFails(
    bobDb.collection("usernames").doc("alice_voice").set({
      userId: BOB_UID,
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("usernames").doc("alice_voice").delete());

  // Alice can delete her own claim when releasing username
  await assertSucceeds(aliceDb.collection("usernames").doc("alice_voice").delete());
});

test("Phase 2 audio generations enforce owner isolation, valid provider, and safe partial updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 4000);

  const validGeneration = {
    userId: ALICE_UID,
    title: "Welcome Narration",
    text: "Welcome to Chimex Voice Studio.",
    providerId: "gemini_ai_logic",
    voiceId: "Kore",
    voiceName: "Kore",
    languageCode: "en-US",
    styleDirection: "Warm and bright",
    speed: 1.0,
    pitch: 1.0,
    durationMs: 3200,
    format: "mp3",
    fileName: "gen_001.mp3",
    fileSizeBytes: 51200,
    favorite: false,
    downloaded: false,
    createdAt: now,
    updatedAt: now,
  };

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("generations").doc("gen_001").set(validGeneration)
  );

  // Owner can list & toggle favorite / downloaded
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("generations").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("generations").doc("gen_001").update({
      favorite: true,
      downloaded: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid providerId or out-of-range speed
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("generations").doc("gen_bad").set({
      ...validGeneration,
      providerId: "fake_provider",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("generations").doc("gen_bad2").set({
      ...validGeneration,
      speed: 4.5,
    })
  );

  // Bob cannot read, create, update, or delete Alice's generations
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("generations").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("generations").doc("gen_001").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("generations").doc("gen_001").delete());

  // Alice can delete her own generation
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("generations").doc("gen_001").delete()
  );
});

test("Phase 2 saved_voices enforces owner isolation and schema bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_voices").doc("gemini_kore").set({
      userId: ALICE_UID,
      voiceId: "Kore",
      providerId: "gemini_ai_logic",
      name: "Kore",
      languageCode: "en-US",
      accent: "Multilingual (US)",
      toneLabel: "Firm • Female",
      createdAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("saved_voices").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("saved_voices").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("saved_voices").doc("gemini_kore").delete()
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("saved_voices").doc("gemini_kore").delete()
  );
});

test("Phase 3 custom_voices enforces consentAttested, owner isolation, and safe rename updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 3000);

  const validCustomVoice = {
    userId: ALICE_UID,
    name: "Studio Ada Clone",
    sourceType: "microphone",
    baseVoiceId: "Kore",
    languageCode: "en-US",
    accent: "Warm Neutral English",
    gender: "Female",
    vocalTimbre: "Warm resonant mezzo with steady studio articulation",
    stylePrompt: "warm resonant studio tone, steady measured pacing, clear diction",
    sampleFileName: "chimex_clone_01.mp3",
    sampleDurationMs: 12400,
    qualityScore: 91,
    qualityLabel: "Excellent",
    snrDb: 28.5,
    consentAttested: true,
    createdAt: now,
    updatedAt: now,
  };

  // Must reject unconsented voice creation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_voices").doc("clone_unconsented").set({
      ...validCustomVoice,
      consentAttested: false,
    })
  );

  // Valid custom voice creation succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_voices").doc("clone_01").set(validCustomVoice)
  );

  // Owner can list & rename custom voice
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("custom_voices").get());
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_voices").doc("clone_01").update({
      name: "Ada Podcast Narrator",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Owner cannot mutate immutable sourceType
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_voices").doc("clone_01").update({
      sourceType: "video_extraction",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cross-user access denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("custom_voices").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("custom_voices").doc("clone_01").delete());

  // Owner can delete custom voice
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("custom_voices").doc("clone_01").delete()
  );
});


