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
const ADMIN_UID = "admin_uid_789";
const ALICE_DEVICE = "a".repeat(64);
const BOB_DEVICE = "b".repeat(64);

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

function adminContext() {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: "zarifsikder51@gmail.com",
    email_verified: true,
  });
}

test("Unauthenticated users are denied across all v5 collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("v5_app_users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("v5_app_config").doc("global").get());
  await assertFails(
    unauthDb.collection("v5_app_posts").where("visibility", "==", "public").get()
  );
  await assertFails(unauthDb.collection("v5_vip_keys").doc("DZ-PRO-1001").get());
  await assertFails(unauthDb.collection("v5_blocked_devices").doc(ALICE_DEVICE).get());
  await assertFails(unauthDb.collection("v5_vercel_vault").doc("secrets").get());
});

test("v5_app_users enforces ownership, immutable blocked field for user, and admin directory list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, {
    email: "alice@example.com",
    email_verified: true,
  }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = adminContext().firestore();
  const nowPast = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("v5_app_users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      deviceId: ALICE_DEVICE,
      deviceLabel: "Pixel 9",
      vipActive: false,
      vipKeyId: "",
      vipTier: "STANDARD",
      vipExpiresAtMs: 0,
      blocked: false,
      checkInCount: 1,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  await assertFails(bobDb.collection("v5_app_users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("v5_app_users").get());
  await assertFails(
    aliceDb.collection("v5_app_users").doc(ALICE_UID).update({
      blocked: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(adminDb.collection("v5_app_users").get());
  await assertSucceeds(
    adminDb.collection("v5_app_users").doc(ALICE_UID).update({
      blocked: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("v5_app_config, v5_app_posts, and v5_vercel_vault enforce admin write and public post query alignment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = adminContext().firestore();
  const nowPast = new Date(Date.now() - 2000);

  await assertFails(
    aliceDb.collection("v5_app_config").doc("global").set({
      headerTitle: "Tampered",
      headerSubtitle: "Nope",
      maintenanceNotice: "",
      vipWelcomeNote: "",
      vipOnlyLaunch: false,
      supportUrl: "",
      channelUrl: "",
      vercelApiUrl: "",
      vercelCertPins: "",
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(
    adminDb.collection("v5_app_config").doc("global").set({
      headerTitle: "DZ Team",
      headerSubtitle: "Python & Vault Studio",
      maintenanceNotice: "",
      vipWelcomeNote: "Welcome to DZ Team VIP",
      vipOnlyLaunch: true,
      supportUrl: "https://t.me/dzteam",
      channelUrl: "https://t.me/dzteam_channel",
      vercelApiUrl: "https://dz-gateway.vercel.app/api/v5",
      vercelCertPins: "",
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(aliceDb.collection("v5_app_config").doc("global").get());
  await assertFails(aliceDb.collection("v5_vercel_vault").doc("secrets").get());

  await assertSucceeds(
    adminDb.collection("v5_vercel_vault").doc("secrets").set({
      vercelApiUrl: "https://dz-gateway.vercel.app/api/v5",
      hmacSecret: "a".repeat(64),
      adminPassport: "dz_admin_passport_1234",
      secretVersion: 1,
      configured: true,
      updatedBy: ADMIN_UID,
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(
    adminDb.collection("v5_app_posts").doc("vip_free").set({
      title: "Free Daily VIP",
      body: "Claim today's free VIP drop key below",
      category: "Free VIP",
      freeKeyCode: "DZ-FREE-2026",
      channelUrl: "https://t.me/dzteam_channel",
      supportUrl: "https://t.me/dzteam",
      visibility: "public",
      active: true,
      pinned: true,
      authorId: ADMIN_UID,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(
    aliceDb.collection("v5_app_posts").where("visibility", "==", "public").get()
  );
  await assertFails(aliceDb.collection("v5_app_posts").get());
});

test("v5_vip_keys enforces multi-slot self-redemption with device binding", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = adminContext().firestore();
  const nowPast = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("v5_vip_keys").doc("DZ-PRO-8888").set({
      keyCode: "DZ-PRO-8888",
      label: "Team Member",
      tier: "PRO",
      active: true,
      durationHours: 48,
      maxUsers: 2,
      usedCount: 0,
      redeemedUids: [],
      usedByDeviceIds: [],
      createdBy: ADMIN_UID,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  await assertFails(aliceDb.collection("v5_vip_keys").get());
  await assertSucceeds(aliceDb.collection("v5_vip_keys").doc("DZ-PRO-8888").get());
  await assertSucceeds(
    aliceDb.collection("v5_vip_keys").doc("DZ-PRO-8888").update({
      usedCount: 1,
      redeemedUids: [ALICE_UID],
      usedByDeviceIds: [ALICE_DEVICE],
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("v5_blocked_devices and v5_tamper_alerts protect device ban list and tamper log", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = adminContext().firestore();
  const nowPast = new Date(Date.now() - 2000);

  await assertFails(
    aliceDb.collection("v5_blocked_devices").doc(BOB_DEVICE).set({
      deviceId: BOB_DEVICE,
      reason: "Fake ban",
      source: "CLIENT",
      blocked: true,
      blockedBy: ALICE_UID,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(
    adminDb.collection("v5_blocked_devices").doc(BOB_DEVICE).set({
      deviceId: BOB_DEVICE,
      reason: "Tamper attempt",
      source: "ADMIN",
      blocked: true,
      blockedBy: ADMIN_UID,
      createdAt: nowPast,
      updatedAt: nowPast,
    })
  );

  await assertSucceeds(aliceDb.collection("v5_blocked_devices").doc(ALICE_DEVICE).get());
  await assertFails(aliceDb.collection("v5_blocked_devices").get());

  // User can report tamper alert for themselves, cannot list alerts
  await assertSucceeds(
    aliceDb.collection("v5_tamper_alerts").doc("alert_1").set({
      userId: ALICE_UID,
      deviceId: ALICE_DEVICE,
      deviceLabel: "Pixel 9",
      reason: "DEBUGGER_ATTACHED",
      details: "Debugger probe detected",
      read: false,
      createdAt: nowPast,
    })
  );
  await assertFails(aliceDb.collection("v5_tamper_alerts").get());
  await assertSucceeds(adminDb.collection("v5_tamper_alerts").get());
});
