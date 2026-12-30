const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const ADMIN_UID = "super_admin_001";
const ADMIN_EMAIL = "ujualyash@gmail.com";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write profiles or signals", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("signals").get());
  await assertFails(unauthDb.collection("markets").get());
  await assertFails(unauthDb.collection("audit_logs").get());
});

test("User can create own profile as USER, cannot self-promote to SUPER_ADMIN", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "SUPER_ADMIN",
      active: true,
      language: "pt",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@example.com",
      displayName: "Alice",
      role: "USER",
      active: true,
      language: "pt",
      accountBalance: 25.0,
      riskPercent: 1.0,
      maxDailyLossPercent: 5.0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Can update language & risk
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      language: "en",
      accountBalance: 50.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot escalate role or deactivate self
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      role: "SUPER_ADMIN",
      updatedAt: new Date(Date.now() - 400),
    })
  );
});

test("PII & cross-user isolation on users, signals, notifications", async () => {
  const now = new Date(Date.now() - 2000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@example.com",
      displayName: "Bob",
      role: "USER",
      active: true,
      language: "pt",
      createdAt: now,
      updatedAt: now,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("signals").get());
});

test("Trading signals: valid create, allowed status update, terminal lock, reject ghost field", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_01").set({
      userId: ALICE_UID,
      symbol: "R_75",
      marketName: "Volatility 75",
      provider: "Deriv WebSocket",
      direction: "BUY",
      entry: 500000.0,
      stopLoss: 498000.0,
      tp1: 503000.0,
      tp2: 505000.0,
      tp3: 508000.0,
      riskReward: 2.5,
      confidenceScore: 78,
      timeframe: "M15",
      explanationPt: "Tendencia de alta confirmada.",
      explanationEn: "Confirmed bullish trend.",
      status: "ACTIVE",
      setupType: "PULLBACK",
      expiresAtEpochMs: Date.now() + 3600000,
      dedupKey: "R_75_M15_BUY_123",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject ghost field / @DocumentId id leak
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_02").set({
      id: "sig_02",
      userId: ALICE_UID,
      symbol: "R_75",
      marketName: "Volatility 75",
      direction: "BUY",
      entry: 100.0,
      stopLoss: 90.0,
      tp1: 115.0,
      tp2: 125.0,
      tp3: 140.0,
      riskReward: 1.5,
      confidenceScore: 70,
      timeframe: "M5",
      explanationPt: "ok",
      explanationEn: "ok",
      status: "ACTIVE",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Terminal state locking
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_01").update({
      status: "SL_HIT",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_01").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Email spoofing rejected; verified bootstrap super admin succeeds", async () => {
  const spoofDb = testEnv.authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(spoofDb.collection("users").get());
  await assertFails(
    spoofDb.collection("markets").doc("R_75").set({
      symbol: "R_75",
      displayName: "Volatility 75",
      provider: "Deriv",
      enabled: true,
      updatedAt: now,
    })
  );

  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  await assertSucceeds(adminDb.collection("users").get());
  await assertSucceeds(
    adminDb.collection("markets").doc("R_75").set({
      symbol: "R_75",
      displayName: "Volatility 75",
      provider: "Deriv WebSocket",
      enabled: true,
      minStake: 0.35,
      pipSize: 0.01,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("audit_logs").doc("log_01").set({
      actorUid: ADMIN_UID,
      actorEmail: ADMIN_EMAIL,
      action: "ENABLE_MARKET",
      target: "R_75",
      details: "Enabled Volatility 75",
      createdAt: now,
    })
  );
  // Audit logs are immutable
  await assertFails(adminDb.collection("audit_logs").doc("log_01").delete());
});

test("DemoTrade isolation, validation, and closed-state lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("demoTrades").doc("dt_01").set({
      userId: ALICE_UID,
      symbol: "R_75",
      marketName: "Volatility 75",
      direction: "BUY",
      entryPrice: 500000.0,
      stopLoss: 498000.0,
      takeProfit: 504000.0,
      lotSize: 0.01,
      contractValue: 1.0,
      status: "OPEN",
      exitPrice: 0.0,
      realizedPnl: 0.0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("demoTrades").get());

  // Closing allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("demoTrades").doc("dt_01").update({
      status: "CLOSED",
      exitPrice: 502500.0,
      realizedPnl: 25.0,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Reopening closed trade blocked
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("demoTrades").doc("dt_01").update({
      status: "OPEN",
      exitPrice: 0.0,
      realizedPnl: 0.0,
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("9-state signal lifecycle supports WAITING_FOR_ENTRY, stateHistory, and locks CANCELLED", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_9s").set({
      userId: ALICE_UID,
      symbol: "R_25",
      marketName: "Volatility 25",
      direction: "BUY",
      entry: 2000.0,
      stopLoss: 1990.0,
      tp1: 2015.0,
      tp2: 2025.0,
      tp3: 2040.0,
      riskReward: 2.5,
      confidenceScore: 81,
      timeframe: "M15",
      explanationPt: "Alta confirmada.",
      explanationEn: "Confirmed bullish.",
      status: "WAITING_FOR_ENTRY",
      marketCondition: "STRONG_BULLISH",
      stateHistory: "1000:WAITING_FOR_ENTRY",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_9s").update({
      status: "CANCELLED",
      stateHistory: "1000:WAITING_FOR_ENTRY|2000:CANCELLED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_9s").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Fixed Entry Protection: immutable entry/levels cannot be overwritten; MISSED_ENTRY is terminal", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").set({
      userId: ALICE_UID,
      symbol: "R_75",
      marketName: "Volatility 75",
      direction: "BUY",
      entry: 380.0,
      originalEntry: 380.0,
      entryZoneLow: 379.0,
      entryZoneHigh: 381.0,
      stopLoss: 375.0,
      tp1: 387.5,
      tp2: 392.5,
      tp3: 400.0,
      riskReward: 2.5,
      confidenceScore: 80,
      timeframe: "M15",
      strategyVersion: "INTEL_3.0",
      isProvisional: false,
      smcSummary: "SMC BUY | Last: Bullish BOS | Active OBs: 1 | Open FVGs: 1",
      scenarioSummary: "Evidence weight (not win prob.): Bull 62% | Bear 18% | Neutral 20%.",
      uncertaintyLevel: "MODERATE",
      explanationSource: "VERIFIED_DATA_ENGINE",
      explanationPt: "Entrada fixa em 380.",
      explanationEn: "Fixed entry at 380.",
      status: "WAITING_FOR_ENTRY",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Attempting to overwrite originalEntry, entry, timeframe, or strategyVersion must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").update({
      entry: 382.0,
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").update({
      originalEntry: 382.0,
      updatedAt: new Date(Date.now() - 750),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").update({
      stopLoss: 370.0,
      updatedAt: new Date(Date.now() - 700),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").update({
      direction: "SELL",
      updatedAt: new Date(Date.now() - 650),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").update({
      timeframe: "H1",
      updatedAt: new Date(Date.now() - 620),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").update({
      strategyVersion: "FAKE_1.0",
      updatedAt: new Date(Date.now() - 610),
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").update({
      explanationEn: "Rewritten explanation",
      updatedAt: new Date(Date.now() - 600),
    })
  );

  // Deleting historical signals is permanently prohibited (even for owner)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").delete()
  );

  // Marking MISSED_ENTRY with reason without changing entry must succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").update({
      status: "MISSED_ENTRY",
      missedEntryReason: "Price ran above permitted zone",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reopening MISSED_ENTRY must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("signals").doc("sig_fixed").update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});


