const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_br_123";
const BOB_UID = "bob_cs_456";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId: uid,
    nickname: "CapaBR",
    level: 3,
    xp: 45,
    gold: 520,
    unlockedSkinIds: ["classic", "crimson_cloak"],
    equippedSkinId: "crimson_cloak",
    totalBooyahs: 2,
    bestKills: 14,
    bestCapaStreak: 6,
    totalMatches: 8,
    brRankPoints: 1250,
    csRankPoints: 890,
    csWins: 3,
    x1Wins: 2,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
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

test("Unauthenticated user cannot read or write user profiles", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID)));
});

test("Owner can create, read, and partially update own profile with BR/CS ranks", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { createdAt: created, updatedAt: created }))
  );
  await assertSucceeds(db.collection("users").doc(ALICE_UID).get());
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).update({
      brRankPoints: 6250,
      csRankPoints: 4300,
      gold: 740,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access and list queries are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(BOB_UID).set(validProfile(BOB_UID));
  });
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).update({ gold: 99999 }));
  await assertFails(aliceDb.collection("users").get());
});

test("Rejects extra ghost fields, @DocumentId id key, future timestamps, negative ranks, and createdAt mutation", async () => {
  const db = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(
    db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { id: ALICE_UID }))
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { isAdmin: true }))
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { brRankPoints: -50 }))
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { updatedAt: new Date(Date.now() + 60000) }))
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { nickname: "A" }))
  );

  const created = new Date(Date.now() - 10000);
  await assertSucceeds(
    db.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, { createdAt: created, updatedAt: created }))
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    db.collection("users").doc(ALICE_UID).update({
      userId: BOB_UID,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
