const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_1";
const BOB_UID = "bob_user_2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host: emulatorHost, port: emulatorPort },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("orders").get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("devices").get());
  await assertFails(db.collection("license_keys").doc("hash123").get());
  await assertFails(db.collection("checkout_orders").doc("ord123").get());
});

test("Signed-in users cannot directly read or write license_keys or checkout_orders", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("license_keys").doc("hash123").get());
  await assertFails(aliceDb.collection("license_keys").doc("hash123").set({ status: "active" }));
  await assertFails(aliceDb.collection("checkout_orders").doc("ord123").get());
  await assertFails(aliceDb.collection("checkout_orders").doc("ord123").set({ fulfilled: true }));
});

test("User can initialize free account, update profile, but CANNOT self-upgrade subscription", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      planId: "free",
      subscriptionStatus: "inactive",
      deviceLimit: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Profile update works
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Alice VPN",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Self-upgrade attack MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      planId: "pro_12m",
      subscriptionStatus: "active",
      deviceLimit: 10,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user read MUST fail
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());

  // Creating account directly as pro MUST fail
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
      planId: "pro_12m",
      subscriptionStatus: "active",
      deviceLimit: 10,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User can create pending EUR crypto order with exact plan price, cannot forge finished status or tamper price", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);
  const orderId = `${ALICE_UID}_pro_12m_1700000000`;

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc(orderId).set({
      userId: ALICE_UID,
      orderId,
      planId: "pro_12m",
      priceAmount: 3.99,
      priceCurrency: "eur",
      payCurrency: "usdttrc20",
      payAmount: 4.30,
      invoiceUrl: "https://nowpayments.io/payment/?iid=12345",
      paymentStatus: "waiting",
      createdAt: now,
      updatedAt: now,
    })
  );

  // 6-month EUR plan works
  const order6m = `${ALICE_UID}_pro_6m_1700000000`;
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc(order6m).set({
      userId: ALICE_UID,
      orderId: order6m,
      planId: "pro_6m",
      priceAmount: 1.99,
      priceCurrency: "eur",
      payCurrency: "ltc",
      paymentStatus: "waiting",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Listing own orders works
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").get()
  );

  // Forging 'finished' status MUST fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc(orderId).update({
      paymentStatus: "finished",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Tampered price on create MUST fail
  const fakeOrder = `${ALICE_UID}_pro_12m_1700000001`;
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc(fakeOrder).set({
      userId: ALICE_UID,
      orderId: fakeOrder,
      planId: "pro_12m",
      priceAmount: 0.01,
      priceCurrency: "eur",
      payCurrency: "usdttrc20",
      paymentStatus: "waiting",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Wrong currency (usd instead of eur) MUST fail
  const usdOrder = `${ALICE_UID}_pro_3m_1700000003`;
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc(usdOrder).set({
      userId: ALICE_UID,
      orderId: usdOrder,
      planId: "pro_3m",
      priceAmount: 0.99,
      priceCurrency: "usd",
      payCurrency: "ltc",
      paymentStatus: "waiting",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Future timestamp attack MUST fail
  const futureOrder = `${ALICE_UID}_pro_3m_1700000002`;
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("orders").doc(futureOrder).set({
      userId: ALICE_UID,
      orderId: futureOrder,
      planId: "pro_3m",
      priceAmount: 0.99,
      priceCurrency: "eur",
      payCurrency: "ltc",
      paymentStatus: "waiting",
      createdAt: new Date(Date.now() + 120000),
      updatedAt: now,
    })
  );
});

test("User can register and list own devices, cross-user access denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").doc("dev_1").set({
      userId: ALICE_UID,
      deviceName: "Pixel 9",
      model: "Google Pixel 9",
      androidVersion: "15",
      lastActiveAt: now,
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("devices").get()
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("devices").get()
  );
});
