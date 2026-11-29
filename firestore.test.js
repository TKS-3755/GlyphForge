const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_123";
const BOB_UID = "bob_uid_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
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

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("style_templates").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("favorites").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("preferences").doc("settings").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("style_templates")
      .doc("tpl_1")
      .set({
        userId: ALICE_UID,
        title: "Rogue Template",
        fontId: "small_caps",
        leftFrame: "꧁",
        rightFrame: "꧂",
        divider: "★",
        overlayId: "none",
        digitStyleId: "super",
        categoryId: "royal",
        source: "muse",
        description: "Unauthorized write",
        featuredSignature: true,
        sortOrder: 1,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      })
  );
});

test("Owner can create, update, list, and delete cloud style templates (curated, muse, studio)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastDate(10000);
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("style_templates")
    .doc("muse_tpl_1");

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      title: "Muse: Celestial Bali Crest",
      fontId: "small_caps",
      leftFrame: "༄",
      rightFrame: "᭄",
      divider: "✦",
      overlayId: "none",
      digitStyleId: "super",
      categoryId: "signature",
      source: "muse",
      description: "Balanced calligraphic sweep crafted by GlyphMuse",
      featuredSignature: true,
      sortOrder: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List query matching Kotlin repository query
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("style_templates")
      .orderBy("sortOrder", "asc")
      .get()
  );

  // Valid partial update preserving userId & createdAt
  await assertSucceeds(
    ref.update({
      title: "Muse: Sovereign Bali Crest",
      leftFrame: "꧁",
      rightFrame: "᭄꧂",
      updatedAt: pastDate(1000),
    })
  );

  // Reject mutating immutable source or createdAt or userId
  await assertFails(
    ref.update({
      source: "studio",
      updatedAt: pastDate(500),
    })
  );
  await assertFails(
    ref.update({
      createdAt: pastDate(500),
      updatedAt: pastDate(500),
    })
  );

  // Reject extra `id` field on create
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("style_templates")
      .doc("tpl_with_id")
      .set({
        id: "tpl_with_id",
        userId: ALICE_UID,
        title: "Bad Extra Id",
        fontId: "small_caps",
        leftFrame: "",
        rightFrame: "",
        divider: "•",
        overlayId: "none",
        digitStyleId: "normal",
        categoryId: "pro_sweat",
        source: "studio",
        description: "",
        featuredSignature: false,
        sortOrder: 1,
        createdAt: created,
        updatedAt: created,
      })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("style_templates")
      .doc("tpl_future")
      .set({
        userId: ALICE_UID,
        title: "Future Spoof",
        fontId: "small_caps",
        leftFrame: "",
        rightFrame: "",
        divider: "•",
        overlayId: "none",
        digitStyleId: "normal",
        categoryId: "pro_sweat",
        source: "studio",
        description: "",
        featuredSignature: false,
        sortOrder: 1,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  await assertSucceeds(ref.delete());
});

test("Cross-user isolation blocks Bob from reading, listing, or modifying Alice's templates or vault", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("style_templates")
      .doc("alice_tpl")
      .set({
        userId: ALICE_UID,
        title: "Starlight Orbit",
        fontId: "small_caps",
        leftFrame: "⎯⃝",
        rightFrame: "࿐",
        divider: "✰\u0336",
        overlayId: "none",
        digitStyleId: "super",
        categoryId: "signature",
        source: "curated",
        description: "Signature starlight frame",
        featuredSignature: true,
        sortOrder: 1,
        createdAt: pastDate(),
        updatedAt: pastDate(),
      });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("favorites")
      .doc("fav_1")
      .set({
        userId: ALICE_UID,
        styledText: "⎯⃝ꜱᴛᴀʀ✰\u0336ɢᴀᴢᴇʀ࿐",
        rawInput: "Stargazer",
        styleTag: "Starlight Orbit",
        timestampMillis: Date.now(),
        createdAt: pastDate(),
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("style_templates").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("style_templates").doc("alice_tpl").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("style_templates")
      .doc("alice_tpl")
      .update({ title: "Hijacked", updatedAt: pastDate() })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favorites").doc("fav_1").delete()
  );
});

test("Owner can manage favorites, clipboard_history, pinned_clipboard, session_history, and preferences", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = pastDate(5000);
  const nowMs = Date.now();

  // Favorites
  const favRef = aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("fav_abc");
  await assertSucceeds(
    favRef.set({
      userId: ALICE_UID,
      styledText: "꧁༺ꜱᴛᴀʀ★ɢᴀᴢᴇʀ༻꧂",
      rawInput: "Stargazer",
      styleTag: "Legend Wings",
      timestampMillis: nowMs,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favorites")
      .orderBy("timestampMillis", "desc")
      .get()
  );

  // Clipboard History create + timestamp update
  const clipRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("clipboard_history")
    .doc("clip_abc");
  await assertSucceeds(
    clipRef.set({
      userId: ALICE_UID,
      styledText: "『丂ㄒ卂尺』",
      rawInput: "Star",
      styleTag: "Katana Strike",
      timestampMillis: nowMs,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    clipRef.update({
      timestampMillis: nowMs + 100,
      styleTag: "Katana Strike",
    })
  );

  // Pinned Clipboard
  const pinRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("pinned_clipboard")
    .doc("pin_abc");
  await assertSucceeds(
    pinRef.set({
      userId: ALICE_UID,
      styledText: "『丂ㄒ卂尺』",
      rawInput: "Star",
      styleTag: "Katana Strike",
      timestampMillis: nowMs,
      createdAt: ts,
    })
  );

  // Session History
  const sessRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("session_history")
    .doc("sess_abc");
  await assertSucceeds(
    sessRef.set({
      userId: ALICE_UID,
      styledText: "༄ꜱᴛᴀʀ✦ɢᴀᴢᴇʀ᭄",
      rawInput: "Stargazer",
      styleTag: "Muse • Bali",
      source: "Muse AI",
      fontStyleId: "small_caps",
      leftFrame: "༄",
      rightFrame: "᭄",
      divider: "✦",
      overlayId: "none",
      timestampMillis: nowMs,
      createdAt: ts,
    })
  );

  // Preferences doc strictly keyed as 'settings'
  const settingsRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("preferences")
    .doc("settings");
  await assertSucceeds(
    settingsRef.set({
      userId: ALICE_UID,
      smartSplitEnabled: true,
      gameFilterEnabled: false,
      selectedGameId: "free_fire",
      darkThemeEnabled: true,
      clanTag: "",
      templatesSeededVersion: 1,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    settingsRef.update({
      darkThemeEnabled: false,
      updatedAt: pastDate(1000),
    })
  );

  // Reject wrong preferences doc ID
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("preferences").doc("other").set({
      userId: ALICE_UID,
      smartSplitEnabled: true,
      gameFilterEnabled: false,
      selectedGameId: "free_fire",
      darkThemeEnabled: true,
      clanTag: "",
      templatesSeededVersion: 1,
      updatedAt: ts,
    })
  );
});
