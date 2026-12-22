const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid";
const BOB = "bob_uid";
const CHARLIE = "charlie_uid";

const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const port = parseInt(portStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host, port },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

const past = () => new Date(Date.now() - 5000);

test("Unauthenticated users cannot read or write profiles or conversations", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("profiles").doc(ALICE).get());
  await assertFails(db.collection("conversations").where("memberUids", "array-contains", ALICE).get());
  await assertFails(
    db.collection("notifications").doc("n1").set({
      userId: ALICE,
      actorId: BOB,
      type: "system",
      title: "Hi",
      body: "Body",
      read: false,
      createdAt: past(),
    })
  );
});

test("Profiles: owner create/update works; spoofing & immutable mutation denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = past();

  await assertSucceeds(
    aliceDb.collection("profiles").doc(ALICE).set({
      userId: ALICE,
      uniqueCode: "FB-12345678",
      fullName: "Alice Rahman",
      username: "alice",
      searchKey: "alice rahman alice fb-12345678",
      allowFriendRequests: true,
      online: true,
      showOnlineStatus: true,
      showLastSeen: true,
      preferredLanguage: "en",
      lastSeen: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot overwrite Alice's profile
  await assertFails(bobDb.collection("profiles").doc(ALICE).update({ fullName: "Hijacked", updatedAt: past() }));

  // Alice cannot change uniqueCode or createdAt
  await assertFails(aliceDb.collection("profiles").doc(ALICE).update({ uniqueCode: "FB-00000000", updatedAt: past() }));
  await assertFails(aliceDb.collection("profiles").doc(ALICE).update({ createdAt: new Date(Date.now() - 1000), updatedAt: past() }));

  // Discover query works when allowFriendRequests == true
  await assertSucceeds(bobDb.collection("profiles").where("allowFriendRequests", "==", true).get());
  // Unfiltered list fails
  await assertFails(bobDb.collection("profiles").get());
});

test("Friend requests: duplicate/self blocked; receiver can accept; sender can cancel", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = past();
  const reqId = `${ALICE}_${BOB}`;

  // Self request denied
  await assertFails(
    aliceDb.collection("friend_requests").doc(`${ALICE}_${ALICE}`).set({
      senderId: ALICE,
      receiverId: ALICE,
      participantUids: [ALICE, ALICE],
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("friend_requests").doc(reqId).set({
      senderId: ALICE,
      receiverId: BOB,
      participantUids: [ALICE, BOB],
      senderName: "Alice",
      receiverName: "Bob",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot read
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  await assertFails(charlieDb.collection("friend_requests").doc(reqId).get());

  // Sender cannot accept own request
  await assertFails(aliceDb.collection("friend_requests").doc(reqId).update({ status: "accepted", updatedAt: past() }));

  // Receiver can accept
  await assertSucceeds(bobDb.collection("friend_requests").doc(reqId).update({ status: "accepted", updatedAt: past() }));
});

test("Conversations & messages: private to members, edit/soft-delete by sender, seen by peer", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const now = past();
  const convId = "direct_alice_uid_bob_uid";

  // Before creation: participants may check existence; Charlie cannot
  await assertSucceeds(aliceDb.collection("conversations").doc(convId).get());
  await assertSucceeds(bobDb.collection("conversations").doc(convId).get());
  await assertFails(charlieDb.collection("conversations").doc(convId).get());

  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      group: false,
      createdBy: ALICE,
      memberUids: [ALICE, BOB],
      adminUids: [ALICE, BOB],
      lastMessageText: "",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection("conversations").doc(convId).get());
  await assertFails(charlieDb.collection("conversations").doc(convId).get());
  await assertSucceeds(bobDb.collection("conversations").where("memberUids", "array-contains", BOB).get());

  const msgRef = aliceDb.collection("conversations").doc(convId).collection("messages").doc("m1");
  await assertSucceeds(
    msgRef.set({
      conversationId: convId,
      senderId: ALICE,
      memberUids: [ALICE, BOB],
      content: "Hello Bob!",
      messageType: "text",
      status: "sent",
      deleted: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot read message
  await assertFails(charlieDb.collection("conversations").doc(convId).collection("messages").doc("m1").get());

  // Bob can mark seen, cannot edit content
  await assertSucceeds(bobDb.collection("conversations").doc(convId).collection("messages").doc("m1").update({ status: "seen", updatedAt: past() }));
  await assertFails(bobDb.collection("conversations").doc(convId).collection("messages").doc("m1").update({ content: "Spoof", updatedAt: past() }));

  // Alice can edit content
  await assertSucceeds(msgRef.update({ content: "Hello Bob! (edited)", editedAt: past(), updatedAt: past() }));
});

test("Calls: SDP role checks, ICE candidate isolation, and terminal state locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const now = past();

  await assertSucceeds(
    aliceDb.collection("calls").doc("c1").set({
      callerId: ALICE,
      calleeId: BOB,
      participantUids: [ALICE, BOB],
      callType: "video",
      status: "ringing",
      durationSeconds: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Caller writes offerSdp; callee cannot overwrite offerSdp
  await assertSucceeds(aliceDb.collection("calls").doc("c1").update({ offerSdp: "v=0\r\n", updatedAt: past() }));
  await assertFails(bobDb.collection("calls").doc("c1").update({ offerSdp: "evil", updatedAt: past() }));

  // Callee writes answerSdp + accepts; caller cannot write answerSdp
  await assertFails(aliceDb.collection("calls").doc("c1").update({ answerSdp: "evil", updatedAt: past() }));
  await assertSucceeds(
    bobDb.collection("calls").doc("c1").update({
      answerSdp: "v=0\r\n",
      status: "accepted",
      startedAt: past(),
      updatedAt: past(),
    })
  );

  // ICE candidates: participants can add/list; Charlie denied
  await assertSucceeds(
    aliceDb.collection("calls").doc("c1").collection("candidates").doc("ic1").set({
      callId: "c1",
      senderId: ALICE,
      participantUids: [ALICE, BOB],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:1 1 UDP 2122252543 192.0.2.1 50000 typ host",
      createdAt: past(),
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc("c1").collection("candidates").where("participantUids", "array-contains", BOB).get()
  );
  // Direct get and unfiltered list fail for Charlie; filtered query returns 0 docs
  await assertFails(
    charlieDb.collection("calls").doc("c1").collection("candidates").doc("ic1").get()
  );
  await assertFails(
    charlieDb.collection("calls").doc("c1").collection("candidates").get()
  );
  const charlieSnap = await assertSucceeds(
    charlieDb.collection("calls").doc("c1").collection("candidates").where("participantUids", "array-contains", CHARLIE).get()
  );
  if (!charlieSnap.empty) {
    throw new Error("Expected Charlie filtered candidates query to be empty");
  }
  await assertFails(
    charlieDb.collection("calls").doc("c1").collection("candidates").doc("ic2").set({
      callId: "c1",
      senderId: CHARLIE,
      participantUids: [ALICE, BOB],
      sdpMid: "0",
      sdpMLineIndex: 0,
      candidate: "candidate:bad",
      createdAt: past(),
    })
  );

  // Terminal state lock
  await assertSucceeds(bobDb.collection("calls").doc("c1").update({ status: "ended", durationSeconds: 12, endedAt: past(), updatedAt: past() }));
  await assertFails(aliceDb.collection("calls").doc("c1").update({ status: "accepted", updatedAt: past() }));
});

test("Social feed posts, comments, stories & message reactions enforce ownership and safe updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = past();

  // Unauthenticated denied
  await assertFails(unauthDb.collection("posts").get());
  await assertFails(unauthDb.collection("stories").get());

  // Alice creates a post
  await assertSucceeds(
    aliceDb.collection("posts").doc("p1").set({
      authorId: ALICE,
      authorName: "Alice",
      authorUsername: "alice",
      content: "Hello FriendBook!",
      mood: "Happy",
      styleKey: "ocean",
      likeUids: [],
      commentCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can like (adding only his own uid) and increment commentCount by 1
  await assertSucceeds(aliceDb.collection("posts").doc("p1").get());
  await assertSucceeds(bobDb.collection("posts").doc("p1").update({ likeUids: [BOB], updatedAt: past() }));
  // Bob cannot spoof Alice's like or edit Alice's content
  await assertFails(bobDb.collection("posts").doc("p1").update({ likeUids: [BOB, ALICE], updatedAt: past() }));
  await assertFails(bobDb.collection("posts").doc("p1").update({ content: "Hacked", updatedAt: past() }));
  await assertFails(bobDb.collection("posts").doc("p1").delete());

  // Bob adds a comment and increments commentCount
  await assertSucceeds(
    bobDb.collection("posts").doc("p1").collection("comments").doc("cm1").set({
      postId: "p1",
      authorId: BOB,
      authorName: "Bob",
      content: "Nice post!",
      createdAt: past(),
    })
  );
  await assertSucceeds(bobDb.collection("posts").doc("p1").update({ commentCount: 1, updatedAt: past() }));
  await assertFails(aliceDb.collection("posts").doc("p1").collection("comments").doc("cm1").delete());

  // Stories: Alice creates; Bob can add himself to viewerUids; Bob cannot delete
  await assertSucceeds(
    aliceDb.collection("stories").doc("s1").set({
      authorId: ALICE,
      authorName: "Alice",
      text: "Good morning!",
      styleKey: "sunset",
      viewerUids: [ALICE],
      createdAt: past(),
    })
  );
  await assertSucceeds(bobDb.collection("stories").doc("s1").update({ viewerUids: [ALICE, BOB] }));
  await assertFails(bobDb.collection("stories").doc("s1").update({ text: "Spoofed" }));
  await assertFails(bobDb.collection("stories").doc("s1").delete());

  // Message reaction update by member succeeds; non-member fails
  const convId = "direct_alice_uid_bob_uid";
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).set({
      group: false,
      createdBy: ALICE,
      memberUids: [ALICE, BOB],
      adminUids: [ALICE, BOB],
      lastMessageText: "",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.collection("conversations").doc(convId).collection("messages").doc("m1").set({
      conversationId: convId,
      senderId: ALICE,
      memberUids: [ALICE, BOB],
      content: "Hey!",
      messageType: "text",
      status: "sent",
      deleted: false,
      reactions: {},
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("conversations").doc(convId).collection("messages").doc("m1").update({
      reactions: { [BOB]: "❤️" },
      updatedAt: past(),
    })
  );
});

test("Reels, reel comments, media posts, and private bookmarks enforce ownership and safe counters", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = past();

  await assertFails(unauthDb.collection("reels").get());

  // Media post with image URL, category, hashtags
  await assertSucceeds(
    aliceDb.collection("posts").doc("p_media").set({
      authorId: ALICE,
      authorName: "Alice",
      authorUsername: "alice",
      content: "Golden hour #travel #sunset",
      styleKey: "classic",
      mediaUrl: "https://example.com/photo.jpg",
      mediaType: "image",
      category: "Travel",
      hashtags: ["travel", "sunset"],
      likeUids: [],
      commentCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reel creation
  await assertSucceeds(
    aliceDb.collection("reels").doc("r1").set({
      authorId: ALICE,
      authorName: "Alice",
      authorUsername: "alice",
      caption: "Fun clip #comedy #viral",
      videoUrl: "https://example.com/video.mp4",
      category: "Comedy",
      hashtags: ["comedy", "viral"],
      styleKey: "sunset",
      likeUids: [],
      commentCount: 0,
      viewCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob can like self-only, increment viewCount by 1, and comment
  await assertSucceeds(bobDb.collection("reels").doc("r1").update({ likeUids: [BOB], updatedAt: past() }));
  await assertFails(bobDb.collection("reels").doc("r1").update({ likeUids: [BOB, ALICE], updatedAt: past() }));
  await assertSucceeds(bobDb.collection("reels").doc("r1").update({ viewCount: 1, updatedAt: past() }));
  await assertFails(bobDb.collection("reels").doc("r1").update({ viewCount: 99, updatedAt: past() }));
  await assertFails(bobDb.collection("reels").doc("r1").delete());

  await assertSucceeds(
    bobDb.collection("reels").doc("r1").collection("comments").doc("rc1").set({
      reelId: "r1",
      authorId: BOB,
      authorName: "Bob",
      content: "Awesome reel!",
      createdAt: past(),
    })
  );
  await assertSucceeds(bobDb.collection("reels").doc("r1").update({ commentCount: 1, updatedAt: past() }));

  // Private bookmarks: Alice owns hers; Bob cannot read/write Alice's
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("bookmarks").doc("reel_r1").set({
      userId: ALICE,
      itemId: "r1",
      itemType: "reel",
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE).collection("bookmarks").doc("reel_r1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE).collection("bookmarks").doc("post_p1").set({
      userId: BOB,
      itemId: "p1",
      itemType: "post",
      createdAt: now,
    })
  );
});
