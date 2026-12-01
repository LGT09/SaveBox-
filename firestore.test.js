const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_uid_001";
const ADMIN_EMAIL = "traxxiontech@gmail.com";
const USER_UID = "user_uid_002";
const USER_EMAIL = "listener@example.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function adminContext(emailVerified = true) {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: emailVerified,
  });
}

function spoofedEmailUnverifiedContext() {
  return testEnv.authenticatedContext(USER_UID, {
    email: ADMIN_EMAIL,
    email_verified: false,
  });
}

function regularUserContext() {
  return testEnv.authenticatedContext(USER_UID, {
    email: USER_EMAIL,
    email_verified: true,
  });
}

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

test("Unauthenticated user: cannot read or write announcements or admins", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("app_announcements").where("published", "==", true).get()
  );
  await assertFails(
    unauthDb.collection("app_announcements").doc("ann_1").set({
      authorUid: ADMIN_UID,
      authorLabel: "Traxxion Tech",
      category: "MESSAGE",
      title: "Hello",
      message: "Test message",
      published: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(unauthDb.collection("admins").doc(USER_UID).get());
});

test("Spoofed admin email with email_verified=false is denied admin writes", async () => {
  const spoofDb = spoofedEmailUnverifiedContext().firestore();
  await assertFails(
    spoofDb.collection("app_announcements").doc("spoof_ann").set({
      authorUid: USER_UID,
      authorLabel: "Spoof",
      category: "NEW_VERSION",
      title: "Fake Update",
      message: "Malicious payload",
      published: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Verified bootstrapped admin: can create, update, publish, and delete announcements matching Kotlin payloads", async () => {
  const adminDb = adminContext(true).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("app_announcements").doc("ver_2_0").set({
      authorUid: ADMIN_UID,
      authorLabel: "Traxxion Tech Admin",
      category: "NEW_VERSION",
      title: "SaveBox 2.0 Liquid Pearl",
      message: "New Light Pearl Liquid Glass theme, multi-language support, and faster downloads.",
      published: true,
      versionName: "2.0.0",
      versionCode: 2,
      changelog: "- Light Pearl default\n- Language selector",
      updateUrl: "https://traxxiontech.com/savebox",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Partial update preserves authorUid & createdAt
  await assertSucceeds(
    adminDb.collection("app_announcements").doc("ver_2_0").update({
      title: "SaveBox 2.0.1 Release",
      published: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    adminDb.collection("app_announcements").doc("ver_2_0").update({
      isVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    adminDb.collection("app_announcements").doc("ver_2_0").update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    adminDb.collection("app_announcements").doc("future_ann").set({
      authorUid: ADMIN_UID,
      authorLabel: "Traxxion Tech Admin",
      category: "MESSAGE",
      title: "Future notice",
      message: "Clock tampered",
      published: true,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  await assertSucceeds(adminDb.collection("app_announcements").doc("ver_2_0").delete());
});

test("Regular authenticated user: can read published announcements via filtered query, cannot read drafts or unfiltered list or write", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    const past = new Date(Date.now() - 5000);
    await db.collection("app_announcements").doc("live_msg").set({
      authorUid: ADMIN_UID,
      authorLabel: "Traxxion Tech Admin",
      category: "MESSAGE",
      title: "Welcome to SaveBox",
      message: "Enjoy offline playback in Light Pearl.",
      published: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("app_announcements").doc("draft_msg").set({
      authorUid: ADMIN_UID,
      authorLabel: "Traxxion Tech Admin",
      category: "UPDATE",
      title: "Internal Draft",
      message: "Not published yet.",
      published: false,
      createdAt: past,
      updatedAt: past,
    });
  });

  const userDb = regularUserContext().firestore();

  // Filtered published query (matches Kotlin AnnouncementsRepository) succeeds
  await assertSucceeds(
    userDb.collection("app_announcements").where("published", "==", true).limit(50).get()
  );

  // Unfiltered list fails because draft_msg has published == false
  await assertFails(userDb.collection("app_announcements").get());

  // Direct get of unpublished draft fails
  await assertFails(userDb.collection("app_announcements").doc("draft_msg").get());

  // Regular user cannot create, update, or self-assign admin
  await assertFails(
    userDb.collection("app_announcements").doc("user_spam").set({
      authorUid: USER_UID,
      authorLabel: "User",
      category: "MESSAGE",
      title: "Spam",
      message: "Unauthorized announcement",
      published: true,
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    userDb.collection("admins").doc(USER_UID).set({
      uid: USER_UID,
      label: "Self-Promoted",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User metrics: each user writes only own metrics; only traxxiontech@gmail.com lists all users for analytics", async () => {
  const userDb = regularUserContext().firestore();
  const adminDb = adminContext(true).firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    userDb.collection("user_metrics").doc(USER_UID).set({
      uid: USER_UID,
      displayLabel: "SaveBox Listener",
      downloadsCount: 4,
      totalTimeInAppMs: 120000,
      sessionsCount: 2,
      appVersion: "1.0",
      lastActiveAt: past,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Regular user cannot impersonate another user's metric or list all users
  await assertFails(
    userDb.collection("user_metrics").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      displayLabel: "Impersonated",
      downloadsCount: 99,
      totalTimeInAppMs: 1000,
      sessionsCount: 1,
      appVersion: "1.0",
      lastActiveAt: past,
      createdAt: past,
      updatedAt: past,
    })
  );
  await assertFails(userDb.collection("user_metrics").get());

  // Verified traxxiontech@gmail.com admin CAN list all user_metrics
  await assertSucceeds(adminDb.collection("user_metrics").get());
});

test("Pop-up special offer ads: admin creates/updates/deletes, users only list active offers", async () => {
  const adminDb = adminContext(true).firestore();
  const userDb = regularUserContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertSucceeds(
    adminDb.collection("pop_ads").doc("offer_launch").set({
      authorUid: ADMIN_UID,
      badgeText: "SPECIAL OFFER",
      title: "Weekend VIP Media Bundle",
      body: "Get priority links and check out our latest featured pack.",
      promoCode: "SAVEBOX20",
      ctaLabel: "Claim Offer",
      actionUrl: "https://traxxiontech.com/offers",
      accentStyle: "AMBER",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(
    adminDb.collection("pop_ads").doc("offer_draft").set({
      authorUid: ADMIN_UID,
      badgeText: "FLASH DEAL",
      title: "Hidden Draft Offer",
      body: "Not live yet.",
      ctaLabel: "View",
      accentStyle: "CYAN",
      active: false,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Regular user can list active pop_ads, cannot read drafts or write pop_ads
  await assertSucceeds(userDb.collection("pop_ads").where("active", "==", true).limit(10).get());
  await assertFails(userDb.collection("pop_ads").get());
  await assertFails(userDb.collection("pop_ads").doc("offer_draft").get());
  await assertFails(
    userDb.collection("pop_ads").doc("user_pop").set({
      authorUid: USER_UID,
      badgeText: "SPAM",
      title: "Unauthorized",
      body: "Should fail",
      ctaLabel: "Click",
      accentStyle: "ROSE",
      active: true,
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertSucceeds(adminDb.collection("pop_ads").doc("offer_launch").delete());
});
