const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_1";
const BOB_UID = "bob_student_2";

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

test("Unauthenticated users are denied all profile, attempt, and history operations", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).collection("attempts").get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Ada Obi",
      email: "ada@example.com",
      course: "Medicine & Surgery",
      stream: "SCIENCE",
      electiveSubjects: ["Physics", "Chemistry", "Biology"],
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create, read, and partially update student profile without mutating createdAt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Ada Obi",
      email: "ada@example.com",
      course: "Medicine & Surgery",
      stream: "SCIENCE",
      electiveSubjects: ["Physics", "Chemistry", "Biology"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      course: "Pharmacy",
      electiveSubjects: ["Chemistry", "Biology", "Mathematics"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid stream enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      stream: "UNKNOWN",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      course: "Law",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject listing root users collection (PII protection)
  await assertFails(aliceDb.collection("users").get());
});

test("Cross-user access to student profile, attempts, and seen history is denied", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      fullName: "Chidi Eze",
      email: "chidi@example.com",
      course: "Law",
      stream: "ARTS",
      electiveSubjects: ["Literature in English", "Government", "CRS"],
      createdAt: created,
      updatedAt: created,
    });
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      course: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("attempts").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("seenQuestions").get()
  );
});

test("Owner can create and list immutable exam attempts and paper snapshots", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  const attemptRef = aliceDb.collection("users").doc(ALICE_UID).collection("attempts").doc("att_2026_1");
  await assertSucceeds(
    attemptRef.set({
      userId: ALICE_UID,
      examYear: 2026,
      course: "Computer Science",
      englishCorrect: 48,
      englishScore: 80,
      subject2Name: "Mathematics",
      subject2Correct: 32,
      subject2Score: 80,
      subject3Name: "Physics",
      subject3Correct: 30,
      subject3Score: 75,
      subject4Name: "Chemistry",
      subject4Correct: 34,
      subject4Score: 85,
      totalCorrect: 144,
      totalQuestions: 180,
      totalScore: 320,
      durationSeconds: 5120,
      createdAt: created,
    })
  );

  // Immutable once submitted
  await assertFails(attemptRef.update({ totalScore: 400 }));

  // Reject out-of-range year
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("attempts").doc("att_bad").set({
      userId: ALICE_UID,
      examYear: 2019,
      course: "Computer Science",
      englishCorrect: 40,
      englishScore: 67,
      subject2Name: "Mathematics",
      subject2Correct: 20,
      subject2Score: 50,
      subject3Name: "Physics",
      subject3Correct: 20,
      subject3Score: 50,
      subject4Name: "Chemistry",
      subject4Correct: 20,
      subject4Score: 50,
      totalCorrect: 100,
      totalQuestions: 180,
      totalScore: 217,
      durationSeconds: 3600,
      createdAt: created,
    })
  );

  // Reject @DocumentId `id` field inside map
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("attempts").doc("att_with_id").set({
      id: "att_with_id",
      userId: ALICE_UID,
      examYear: 2025,
      course: "Computer Science",
      englishCorrect: 40,
      englishScore: 67,
      subject2Name: "Mathematics",
      subject2Correct: 20,
      subject2Score: 50,
      subject3Name: "Physics",
      subject3Correct: 20,
      subject3Score: 50,
      subject4Name: "Chemistry",
      subject4Correct: 20,
      subject4Score: 50,
      totalCorrect: 100,
      totalQuestions: 180,
      totalScore: 217,
      durationSeconds: 3600,
      createdAt: created,
    })
  );

  // List attempts (owner-scoped subcollection)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("attempts").get()
  );

  // Save paper review snapshot
  const paperRef = attemptRef.collection("papers").doc("paper_0");
  await assertSucceeds(
    paperRef.set({
      userId: ALICE_UID,
      subject: "Use of English",
      examYear: 2026,
      correctCount: 48,
      questionCount: 1,
      score: 80,
      items: [
        {
          question: "In Wounds to Wings, who is the protagonist?",
          options: ["Ade Deji", "Mr. Bepo", "Simi", "David"],
          correctIndex: 0,
          selectedIndex: 0,
          explanation: "Ade Deji narrates Wounds to Wings in the first person.",
          topic: "Wounds to Wings",
        },
      ],
      createdAt: created,
    })
  );
  await assertSucceeds(attemptRef.collection("papers").get());
  await assertFails(paperRef.update({ score: 100 }));
});

test("Owner can create and update seenQuestions non-repetition history", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 8000);
  const ref = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("seenQuestions")
    .doc("use_of_english_2026");

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      subjectKey: "use_of_english",
      examYear: 2026,
      seenHashes: ["h1", "h2"],
      recentPrompts: ["Ade Deji father death cause"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    ref.update({
      seenHashes: ["h1", "h2", "h3"],
      recentPrompts: ["Ade Deji father death cause", "Oral English vowel sound"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot change subjectKey or examYear
  await assertFails(
    ref.update({
      examYear: 2024,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
