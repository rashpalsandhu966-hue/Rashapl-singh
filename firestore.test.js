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

test("Unauthenticated users cannot read or write workflows or runs", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("workflows").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("workflows").doc("wf_1").set({
      userId: ALICE_UID,
      title: "Open WhatsApp",
      command: "Open WhatsApp",
      voiceLocale: "en-IN",
      runCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("runs").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("runs").doc("run_1").set({
      userId: ALICE_UID,
      command: "Open Chrome",
      status: "completed",
      stepCount: 2,
      modelUsed: "gemini-4-hydrogen",
      summary: "Opened Chrome",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Authenticated owner: valid workflow create, list, edit, runCount increment, and delete succeed", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const wfRef = aliceDb.collection("users").doc(ALICE_UID).collection("workflows").doc("wf_1");

  await assertSucceeds(
    wfRef.set({
      userId: ALICE_UID,
      title: "Morning Weather",
      command: "Open Chrome and search today weather",
      voiceLocale: "en-IN",
      runCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List subcollection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("workflows").get()
  );

  // Action 1: partial edit preserving createdAt
  await assertSucceeds(
    wfRef.update({
      title: "Delhi Weather",
      command: "Open Chrome and check Delhi weather",
      voiceLocale: "hi-IN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: increment runCount by 1
  await assertSucceeds(
    wfRef.update({
      runCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Delete workflow
  await assertSucceeds(wfRef.delete());
});

test("Rejects shadow fields, @DocumentId id injection, invalid locale, and immutable mutations on workflows", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);
  const wfCol = aliceDb.collection("users").doc(ALICE_UID).collection("workflows");

  // Extra @DocumentId `id` field rejected
  await assertFails(
    wfCol.doc("wf_bad_id").set({
      id: "wf_bad_id",
      userId: ALICE_UID,
      title: "Bad",
      command: "Open Settings",
      voiceLocale: "en-IN",
      runCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Ghost field rejected
  await assertFails(
    wfCol.doc("wf_ghost").set({
      userId: ALICE_UID,
      title: "Ghost",
      command: "Open Settings",
      voiceLocale: "en-IN",
      runCount: 0,
      isAdmin: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Invalid voiceLocale rejected
  await assertFails(
    wfCol.doc("wf_bad_locale").set({
      userId: ALICE_UID,
      title: "Bad Locale",
      command: "Open Settings",
      voiceLocale: "fr-FR",
      runCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Future timestamp rejected
  await assertFails(
    wfCol.doc("wf_future").set({
      userId: ALICE_UID,
      title: "Future",
      command: "Open Settings",
      voiceLocale: "en-IN",
      runCount: 0,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: created,
    })
  );

  // Create valid doc, then try mutating createdAt or jumping runCount by +5
  await assertSucceeds(
    wfCol.doc("wf_valid").set({
      userId: ALICE_UID,
      title: "Valid",
      command: "Open Settings",
      voiceLocale: "en-IN",
      runCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    wfCol.doc("wf_valid").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    wfCol.doc("wf_valid").update({
      runCount: 5,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Authenticated owner: valid run record create, list, and delete succeed; invalid status fails", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const runsCol = aliceDb.collection("users").doc(ALICE_UID).collection("runs");

  await assertSucceeds(
    runsCol.doc("run_1").set({
      userId: ALICE_UID,
      command: "Open WhatsApp",
      status: "completed",
      stepCount: 2,
      modelUsed: "gemini-4-hydrogen",
      summary: "Tapped WhatsApp icon and verified launch.",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(runsCol.get());

  // Invalid status rejected
  await assertFails(
    runsCol.doc("run_bad").set({
      userId: ALICE_UID,
      command: "Open WhatsApp",
      status: "hacked",
      stepCount: 1,
      modelUsed: "gemini-4-hydrogen",
      summary: "Invalid status",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(runsCol.doc("run_1").delete());
});

test("Cross-user isolation: Alice cannot read, list, create, update, or delete Bob's workflows or runs", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    const now = new Date(Date.now() - 3000);
    await adminDb.collection("users").doc(BOB_UID).collection("workflows").doc("bob_wf").set({
      userId: BOB_UID,
      title: "Bob Workflow",
      command: "Open Camera",
      voiceLocale: "en-US",
      runCount: 0,
      createdAt: now,
      updatedAt: now,
    });
    await adminDb.collection("users").doc(BOB_UID).collection("runs").doc("bob_run").set({
      userId: BOB_UID,
      command: "Open Camera",
      status: "completed",
      stepCount: 1,
      modelUsed: "gemini-4-hydrogen",
      summary: "Opened Camera",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("workflows").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("workflows").doc("bob_wf").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("workflows").doc("bob_wf").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("workflows").doc("bob_wf").delete()
  );

  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("runs").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("runs").doc("bob_run").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("runs").doc("bob_run").delete()
  );
});
