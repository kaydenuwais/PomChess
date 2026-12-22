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
const CAROL_UID = "carol_uid_003";
const INITIAL_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
const AFTER_E4_FEN = "rnbqkbnr/pppppppp/8/8/4P3/8/PPPP1PPP/RNBQKBNR b KQkq e3 0 1";
const AFTER_E5_FEN = "rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq e6 0 2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function makeWaitingMatch(overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    joinCode: "POM4K7",
    status: "WAITING",
    hostUid: ALICE_UID,
    whiteUid: ALICE_UID,
    whiteName: "Alice",
    blackUid: "",
    blackName: "",
    memberUids: [ALICE_UID],
    fen: INITIAL_FEN,
    turn: "WHITE",
    moveCount: 0,
    lastMoveUci: "",
    lastMoveSan: "",
    movesUci: [],
    outcome: "",
    winnerUid: "",
    drawOfferedBy: "",
    createdAt: now,
    updatedAt: now,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read, list, create, or update matches", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("matches").doc("POM4K7").get());
  await assertFails(
    unauthDb.collection("matches").where("status", "==", "WAITING").get()
  );
  await assertFails(
    unauthDb.collection("matches").doc("POM4K7").set(makeWaitingMatch())
  );
});

test("Host creates waiting room; invalid payloads and future timestamps fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertSucceeds(
    aliceDb.collection("matches").doc("POM4K7").set(makeWaitingMatch())
  );

  // Signed-in users can check whether an unused valid 6-char room code exists
  await assertSucceeds(
    aliceDb.collection("matches").doc("UNUSED").get()
  );

  // Reject extra @DocumentId field 'id'
  await assertFails(
    aliceDb
      .collection("matches")
      .doc("POM4K8")
      .set(makeWaitingMatch({ joinCode: "POM4K8", id: "POM4K8" }))
  );

  // Reject mismatched joinCode
  await assertFails(
    aliceDb
      .collection("matches")
      .doc("POM4K9")
      .set(makeWaitingMatch({ joinCode: "ZZZZZZ" }))
  );

  // Reject spoofed hostUid
  await assertFails(
    aliceDb
      .collection("matches")
      .doc("BADUID")
      .set(makeWaitingMatch({ joinCode: "BADUID", hostUid: BOB_UID, whiteUid: BOB_UID, memberUids: [BOB_UID] }))
  );

  // Reject future timestamp
  await assertFails(
    aliceDb
      .collection("matches")
      .doc("FUTR01")
      .set(makeWaitingMatch({ joinCode: "FUTR01", createdAt: new Date(Date.now() + 60000) }))
  );

  // Reject creating directly as ACTIVE
  await assertFails(
    aliceDb
      .collection("matches")
      .doc("ACTV01")
      .set(makeWaitingMatch({ joinCode: "ACTV01", status: "ACTIVE" }))
  );
});

test("Full online game lifecycle: join, alternating turns, draw offer/accept, and terminal lock", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();
  const ref = (db) => db.collection("matches").doc("POM4K7");

  // 1. Alice creates room
  await assertSucceeds(ref(aliceDb).set(makeWaitingMatch()));

  // Alice cannot join her own room
  await assertFails(
    ref(aliceDb).update({
      blackUid: ALICE_UID,
      blackName: "Alice Clone",
      memberUids: [ALICE_UID, ALICE_UID],
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 2. Bob sees waiting room via filtered query and joins
  await assertSucceeds(
    bobDb.collection("matches").where("status", "==", "WAITING").get()
  );
  await assertFails(bobDb.collection("matches").get()); // unfiltered list denied

  await assertSucceeds(
    ref(bobDb).update({
      blackUid: BOB_UID,
      blackName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // 3. Carol cannot read, join, or move in an ACTIVE match she is not in
  await assertFails(ref(carolDb).get());
  await assertFails(
    ref(carolDb).update({
      blackUid: CAROL_UID,
      blackName: "Carol",
      memberUids: [ALICE_UID, CAROL_UID],
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 4. Bob cannot move on White's turn
  await assertFails(
    ref(bobDb).update({
      fen: AFTER_E4_FEN,
      turn: "BLACK",
      moveCount: 1,
      lastMoveUci: "e2e4",
      lastMoveSan: "e4",
      movesUci: ["e2e4"],
      status: "ACTIVE",
      outcome: "",
      winnerUid: "",
      drawOfferedBy: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // 5. Alice plays e2e4
  await assertSucceeds(
    ref(aliceDb).update({
      fen: AFTER_E4_FEN,
      turn: "BLACK",
      moveCount: 1,
      lastMoveUci: "e2e4",
      lastMoveSan: "e4",
      movesUci: ["e2e4"],
      status: "ACTIVE",
      outcome: "",
      winnerUid: "",
      drawOfferedBy: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Alice cannot move twice in a row
  await assertFails(
    ref(aliceDb).update({
      fen: AFTER_E5_FEN,
      turn: "WHITE",
      moveCount: 2,
      lastMoveUci: "e7e5",
      lastMoveSan: "e5",
      movesUci: ["e2e4", "e7e5"],
      status: "ACTIVE",
      outcome: "",
      winnerUid: "",
      drawOfferedBy: "",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // 6. Bob plays e7e5
  await assertSucceeds(
    ref(bobDb).update({
      fen: AFTER_E5_FEN,
      turn: "WHITE",
      moveCount: 2,
      lastMoveUci: "e7e5",
      lastMoveSan: "e5",
      movesUci: ["e2e4", "e7e5"],
      status: "ACTIVE",
      outcome: "",
      winnerUid: "",
      drawOfferedBy: "",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // 7. Alice offers draw; Alice cannot accept her own draw
  await assertSucceeds(
    ref(aliceDb).update({
      drawOfferedBy: ALICE_UID,
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    ref(aliceDb).update({
      status: "FINISHED",
      outcome: "DRAW",
      winnerUid: "",
      drawOfferedBy: "",
      updatedAt: new Date(Date.now() - 250),
    })
  );

  // 8. Bob accepts draw -> terminal lock
  await assertSucceeds(
    ref(bobDb).update({
      status: "FINISHED",
      outcome: "DRAW",
      winnerUid: "",
      drawOfferedBy: "",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Terminal state cannot be updated further
  await assertFails(
    ref(aliceDb).update({
      drawOfferedBy: ALICE_UID,
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Member query succeeds for both players
  await assertSucceeds(
    aliceDb.collection("matches").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("matches").where("memberUids", "array-contains", BOB_UID).get()
  );
});

test("Resignation awards win to opponent only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = (db) => db.collection("matches").doc("RESIGN");

  await assertSucceeds(ref(aliceDb).set(makeWaitingMatch({ joinCode: "RESIGN" })));
  await assertSucceeds(
    ref(bobDb).update({
      blackUid: BOB_UID,
      blackName: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot resign and claim self as winner
  await assertFails(
    ref(aliceDb).update({
      status: "FINISHED",
      outcome: "RESIGNATION",
      winnerUid: ALICE_UID,
      drawOfferedBy: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Valid resignation awards win to Bob
  await assertSucceeds(
    ref(aliceDb).update({
      status: "FINISHED",
      outcome: "RESIGNATION",
      winnerUid: BOB_UID,
      drawOfferedBy: "",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Host can cancel or delete waiting room; non-host cannot", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = (db) => db.collection("matches").doc("CNCL01");

  await assertSucceeds(ref(aliceDb).set(makeWaitingMatch({ joinCode: "CNCL01" })));
  await assertFails(ref(bobDb).delete());
  await assertFails(
    ref(bobDb).update({
      status: "ABANDONED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    ref(aliceDb).update({
      status: "ABANDONED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
