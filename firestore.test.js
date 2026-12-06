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
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const SAMPLE_AVATAR_DATA_URL = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAgGBgcGBQgHBwcJCQgKDBQNDAsLDBkSEw8U";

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

test("Unauthenticated users are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(unauthDb.collection("activity_feed").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauthDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("chats").where("participantIds", "array-contains", ALICE_UID).get());
});

test("User profile supports vault passcode backup, data-url avatar, and enforces strict owner isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "@alice",
      bio: "Gece müzikleri",
      photoUrl: SAMPLE_AVATAR_DATA_URL,
      favoriteGenres: ["Türkçe Pop", "Anadolu Rock", "Elektronik"],
      shareActivity: true,
      chatPrivacy: "PUBLIC",
      defaultStoryTheme: "AMOLED_GOLD",
      securityPasscodeHash: "abcdef1234567890",
      securityPasscodeSalt: "salt99",
      rememberMe: true,
      lockOnLaunch: false,
      preferredThemeMode: "NIGHT_AMOLED",
      preferredAccentPalette: "VIZYON_BLUE",
      preferredCornerDensity: "BALANCED",
      preferredLanguage: "TURKISH",
      onboardingCompleted: true,
      recentTracks: [
        {
          trackId: "tr_1",
          title: "Kış Güneşi",
          artistId: "art_tarkan",
          artistName: "Tarkan",
          source: "HYBRID",
          playedAtMillis: Date.now() - 1000,
        },
      ],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & write must fail (including passcode hash protection)
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner can sync FCM push token and toggle push status
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      fcmToken: "fcm_sample_token_alice_001",
      fcmPushEnabled: true,
      fcmUpdatedAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      fcmToken: "spoofed_token",
      fcmPushEnabled: false,
      fcmUpdatedAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Favorites create + list + @DocumentId 'id' rejection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("yt_abc123").set({
      trackId: "yt_abc123",
      title: "Midnight Echoes",
      artistId: "art_1",
      artistName: "Neon Pulse",
      albumName: "Nocturne",
      durationMs: 210000,
      source: "YOUTUBE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("favorites").get());

  // Reject extra @DocumentId 'id' field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").doc("yt_bad").set({
      id: "yt_bad",
      trackId: "yt_bad",
      title: "Invalid",
      artistId: "art_1",
      artistName: "Neon Pulse",
      durationMs: 120000,
      source: "YOUTUBE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Legacy downloads collection rejects new client writes, allows owner read/delete on existing doc
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("downloads").doc("sp_track1").set({
      trackId: "sp_track1",
      title: "Emerald Horizon",
      artistId: "art_2",
      artistName: "Vizyon Collective",
      durationMs: 185000,
      source: "YOUTUBE",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("users").doc(ALICE_UID).collection("downloads").doc("sp_track1").set({
      trackId: "sp_track1",
      title: "Emerald Horizon",
      artistId: "art_2",
      artistName: "Vizyon Collective",
      durationMs: 185000,
      source: "YOUTUBE",
      createdAt: ts,
      updatedAt: ts,
    });
  });
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("downloads").doc("sp_track1").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("downloads").doc("sp_track1").delete());

  // Customizable playlist + tracks subcollection
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_night").set({
      userId: ALICE_UID,
      title: "Gece Sürüşü",
      description: "AMOLED gece modunda dinlenecekler",
      accentColorHex: "#1ED760",
      coverStyle: "CHROME",
      sharedPublic: true,
      trackCount: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("playlists").doc("pl_night")
      .collection("tracks").doc("sp_track1").set({
        trackId: "sp_track1",
        title: "Emerald Horizon",
        artistId: "art_2",
        artistName: "Vizyon Collective",
        durationMs: 185000,
        source: "YOUTUBE",
        createdAt: ts,
        updatedAt: ts,
      })
  );
});

test("Public profiles, data-URL avatars, bi-directional following/followers, and safe reactions pass rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "@alice",
      photoUrl: SAMPLE_AVATAR_DATA_URL,
      discoverable: true,
      chatPrivacy: "PUBLIC",
      defaultStoryTheme: "NEON_WAVE",
      followerCount: 1,
      followingCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered discovery query and unfiltered list query succeed for signed-in users
  await assertSucceeds(bobDb.collection("public_profiles").where("discoverable", "==", true).get());
  await assertSucceeds(bobDb.collection("public_profiles").get());
  await assertFails(unauthDb.collection("public_profiles").get());

  // Bi-directional follow: Bob writes to bob/following/alice and alice/followers/bob and increments Alice followerCount +1
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("following").doc(ALICE_UID).set({
      targetUserId: ALICE_UID,
      displayName: "Alice",
      handle: "@alice",
      photoUrl: SAMPLE_AVATAR_DATA_URL,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("followers").doc(BOB_UID).set({
      targetUserId: BOB_UID,
      displayName: "Bob",
      handle: "@bob",
      photoUrl: SAMPLE_AVATAR_DATA_URL,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("public_profiles").doc(ALICE_UID).update({
      followerCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Charlie cannot spoof Bob in Alice's followers or jump followerCount by +5
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("followers").doc(BOB_UID).set({
      targetUserId: BOB_UID,
      displayName: "Spoof",
      handle: "@spoof",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    charlieDb.collection("public_profiles").doc(ALICE_UID).update({
      followerCount: 7,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Signed-in users can read followers & following lists
  await assertSucceeds(charlieDb.collection("users").doc(ALICE_UID).collection("followers").get());
  await assertSucceeds(charlieDb.collection("users").doc(BOB_UID).collection("following").get());

  // Activity feed create + data-URL avatar + filtered query + like increment
  await assertSucceeds(
    aliceDb.collection("activity_feed").doc("act_1").set({
      userId: ALICE_UID,
      userName: "Alice",
      userHandle: "@alice",
      userAvatarUrl: SAMPLE_AVATAR_DATA_URL,
      actionType: "SHARED_TRACK",
      trackId: "dz_999",
      trackTitle: "Starlight Synth",
      artistId: "art_9",
      artistName: "Aurora",
      source: "HYBRID",
      note: "Bu geçiş harika!",
      visibility: "PUBLIC",
      likesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("activity_feed").where("visibility", "==", "PUBLIC").get());
  await assertSucceeds(bobDb.collection("activity_feed").get());
  await assertFails(unauthDb.collection("activity_feed").get());

  await assertSucceeds(
    bobDb.collection("activity_feed").doc("act_1").collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      handle: "@bob",
      photoUrl: SAMPLE_AVATAR_DATA_URL,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("activity_feed").doc("act_1").update({
      likesCount: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(aliceDb.collection("activity_feed").doc("act_1").collection("likes").get());
  await assertSucceeds(bobDb.collection("activity_feed").doc("act_1").collection("likes").doc(BOB_UID).delete());
  await assertSucceeds(
    bobDb.collection("activity_feed").doc("act_1").update({
      likesCount: 0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  // Charlie cannot spoof a like doc as Bob
  await assertFails(
    charlieDb.collection("activity_feed").doc("act_1").collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Spoof",
      handle: "@spoof",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("activity_feed").doc("act_1").update({
      likesCount: 5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Direct messages (/chats and /messages) and MESSAGE notifications enforce participant-only isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 2000);
  const chatId = "dm_alice_123__bob_456";

  // Opening a brand-new chat thread before parent chat document exists must succeed for listener query
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages")
      .where("participantIds", "array-contains", ALICE_UID).get()
  );

  // Alice starts DM thread with Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      participantHandles: { [ALICE_UID]: "@alice", [BOB_UID]: "@bob" },
      participantAvatars: { [ALICE_UID]: SAMPLE_AVATAR_DATA_URL, [BOB_UID]: "" },
      lastMessageText: "Selam Bob, bu parçayı dinledin mi?",
      lastSenderId: ALICE_UID,
      lastTrackTitle: "Gülpembe",
      lastMessageAtMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice sends a track-attached message
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      senderHandle: "@alice",
      senderAvatarUrl: SAMPLE_AVATAR_DATA_URL,
      text: "Selam Bob, bu parçayı dinledin mi?",
      trackId: "tr_gulpembe",
      trackTitle: "Gülpembe",
      artistName: "Barış Manço",
      source: "YOUTUBE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can query chats and messages
  await assertSucceeds(bobDb.collection("chats").where("participantIds", "array-contains", BOB_UID).get());
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages")
      .where("participantIds", "array-contains", BOB_UID).get()
  );

  // Bob updates thread & replies
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).update({
      lastMessageText: "Evet harika!",
      lastSenderId: BOB_UID,
      lastMessageAtMillis: Date.now() - 500,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Charlie cannot read, list, or inject into Alice-Bob chat
  await assertFails(charlieDb.collection("chats").doc(chatId).get());
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages")
      .where("participantIds", "array-contains", CHARLIE_UID).get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_evil").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: CHARLIE_UID,
      senderName: "Charlie",
      senderHandle: "@charlie",
      text: "Intruder!",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice sends MESSAGE notification to Bob
  await assertSucceeds(
    aliceDb.collection("users").doc(BOB_UID).collection("notifications").doc("notif_msg_1").set({
      recipientId: BOB_UID,
      senderId: ALICE_UID,
      senderName: "Alice",
      senderHandle: "@alice",
      senderAvatarUrl: SAMPLE_AVATAR_DATA_URL,
      type: "MESSAGE",
      trackId: "tr_gulpembe",
      trackTitle: "Gülpembe",
      targetType: "CHAT",
      targetId: ALICE_UID,
      message: "Alice (@alice) sana mesaj gönderdi: Selam Bob...",
      read: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("PublicProfile recentTracks (max 5), /stories collection, and STORY deep-link notifications pass rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);

  const recentTracks = [1, 2, 3, 4, 5].map((i) => ({
    trackId: `tr_${i}`,
    title: `Track ${i}`,
    artistId: `art_${i}`,
    artistName: `Artist ${i}`,
    artworkUrl: "https://example.com/art.jpg",
    youtubeVideoId: "",
    source: "HYBRID",
    playedAtMillis: Date.now() - i * 1000,
  }));

  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "@alice",
      discoverable: true,
      recentTracks,
      followerCount: 2,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Exceeding 5 recentTracks must fail
  await assertFails(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      recentTracks: [...recentTracks, { trackId: "tr_6", title: "Track 6" }],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Stories: Alice publishes PUBLIC story with data-url avatar
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_1").set({
      userId: ALICE_UID,
      userName: "Alice",
      userHandle: "@alice",
      userAvatarUrl: SAMPLE_AVATAR_DATA_URL,
      trackId: "tr_1",
      trackTitle: "Track 1",
      artistId: "art_1",
      artistName: "Artist 1",
      source: "HYBRID",
      note: "Gece hikayesi",
      cardTheme: "AMOLED_GOLD",
      visibility: "PUBLIC",
      expiresAtMillis: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(bobDb.collection("stories").where("visibility", "==", "PUBLIC").get());
  await assertSucceeds(bobDb.collection("stories").get());
  await assertFails(unauthDb.collection("stories").get());
  await assertFails(bobDb.collection("stories").doc("story_1").delete());
  await assertSucceeds(aliceDb.collection("stories").doc("story_1").delete());
});

test("Blocking, user reporting, follow/message requests, voice messages, and discoverable=true with shareActivity=false pass rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 2000);

  // Discoverable profile stays searchable even when shareActivity == false
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "@alice",
      discoverable: true,
      shareActivity: false,
      requireFollowApproval: true,
      chatPrivacy: "FOLLOWERS_ONLY",
      followerCount: 0,
      followingCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("public_profiles").where("discoverable", "==", true).get());

  // User blocking (owner only)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(CHARLIE_UID).set({
      blockedUserId: CHARLIE_UID,
      displayName: "Charlie",
      handle: "@charlie",
      photoUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("blocked_users").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(CHARLIE_UID).delete());

  // User reporting
  await assertSucceeds(
    bobDb.collection("user_reports").doc("rep_1").set({
      reporterId: BOB_UID,
      targetUserId: CHARLIE_UID,
      targetType: "USER",
      targetId: CHARLIE_UID,
      reason: "SPAM",
      details: "Spam paylaşım",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    charlieDb.collection("user_reports").doc("rep_spoof").set({
      reporterId: BOB_UID,
      targetUserId: ALICE_UID,
      targetType: "USER",
      targetId: ALICE_UID,
      reason: "HARASSMENT",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(charlieDb.collection("user_reports").doc("rep_1").get());

  // Follow request -> Alice accepts -> atomic follower + following edges + outgoing cleanup
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("follow_requests").doc(BOB_UID).set({
      requesterId: BOB_UID,
      requesterName: "Bob",
      requesterHandle: "@bob",
      requesterAvatarUrl: "",
      recipientId: ALICE_UID,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("outgoing_requests").doc(`follow_${ALICE_UID}`).set({
      requesterId: BOB_UID,
      recipientId: ALICE_UID,
      requestType: "FOLLOW",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Charlie cannot forge a follow request as Bob
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("follow_requests").doc(BOB_UID).set({
      requesterId: BOB_UID,
      requesterName: "Spoof",
      requesterHandle: "@spoof",
      recipientId: ALICE_UID,
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Alice accepts Bob's follow request
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("followers").doc(BOB_UID).set({
      targetUserId: BOB_UID,
      displayName: "Bob",
      handle: "@bob",
      photoUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(BOB_UID).collection("following").doc(ALICE_UID).set({
      targetUserId: ALICE_UID,
      displayName: "Alice",
      handle: "@alice",
      photoUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("follow_requests").doc(BOB_UID).delete());
  await assertSucceeds(aliceDb.collection("users").doc(BOB_UID).collection("outgoing_requests").doc(`follow_${ALICE_UID}`).delete());

  // Message request + voice direct message
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("message_requests").doc(BOB_UID).set({
      requesterId: BOB_UID,
      requesterName: "Bob",
      requesterHandle: "@bob",
      requesterAvatarUrl: "",
      recipientId: ALICE_UID,
      previewText: "Merhaba Alice!",
      messageType: "TEXT",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("message_requests").where("status", "==", "PENDING").get());

  // Voice message in chat
  const chatId = "dm_alice_123__bob_456";
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      lastMessageText: "🎤 Sesli mesaj (0:12)",
      lastSenderId: ALICE_UID,
      lastMessageAtMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_voice_1").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      senderHandle: "@alice",
      text: "🎤 Sesli mesaj (0:12)",
      messageType: "VOICE",
      audioBase64: "AAAAIGZ0eXBNNEEg",
      audioDurationMs: 12000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Over 30s audio must fail rules
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_voice_too_long").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      senderHandle: "@alice",
      text: "🎤 Sesli mesaj (0:45)",
      messageType: "VOICE",
      audioBase64: "AAAAIGZ0eXBNNEEg",
      audioDurationMs: 45000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Mutual blocking rejects chats, messages, requests, and notifications while allowing single-doc self check", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = new Date(Date.now() - 2000);
  const chatId = "dm_alice_123__bob_456";

  // Alice creates chat before blocking
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      lastMessageText: "Merhaba",
      lastSenderId: ALICE_UID,
      lastMessageAtMillis: Date.now() - 1000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Alice blocks Bob
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).set({
      blockedUserId: BOB_UID,
      displayName: "Bob",
      handle: "@bob",
      photoUrl: "",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can check his own block status doc against Alice, but cannot list or inspect others
  await assertSucceeds(bobDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("blocked_users").get());
  await assertFails(charlieDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).get());

  // Blocked Bob cannot update chat, send message, send message request, or write notification to Alice
  await assertFails(
    bobDb.collection("chats").doc(chatId).update({
      lastMessageText: "Engellendim mi?",
      lastSenderId: BOB_UID,
      lastMessageAtMillis: Date.now(),
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_blocked").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderName: "Bob",
      senderHandle: "@bob",
      text: "Engelli mesaj",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_blocked").set({
      recipientId: ALICE_UID,
      senderId: BOB_UID,
      senderName: "Bob",
      senderHandle: "@bob",
      type: "MESSAGE",
      message: "Düşmemesi gereken bildirim",
      read: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("message_requests").doc(BOB_UID).set({
      requesterId: BOB_UID,
      requesterName: "Bob",
      requesterHandle: "@bob",
      recipientId: ALICE_UID,
      previewText: "İstek denemesi",
      messageType: "TEXT",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unblocking Bob restores messaging
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("blocked_users").doc(BOB_UID).delete());
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_unblocked").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderName: "Bob",
      senderHandle: "@bob",
      text: "Engel kalktı!",
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Chat participants can update their own lastReadAtBy timestamp without overwriting peer receipt", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);
  const chatId = "dm_alice_123__bob_456";

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      lastMessageText: "Selam",
      lastSenderId: ALICE_UID,
      lastMessageAtMillis: Date.now() - 1500,
      lastReadAtBy: { [ALICE_UID]: 1000 },
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can update only his own read timestamp
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).update({
      lastReadAtBy: { [ALICE_UID]: 1000, [BOB_UID]: 2500 },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Bob must NOT overwrite Alice's lastReadAtBy timestamp
  await assertFails(
    bobDb.collection("chats").doc(chatId).update({
      lastReadAtBy: { [ALICE_UID]: 999999, [BOB_UID]: 3000 },
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Sender can delete a single message for everyone (tombstone) while non-sender and arbitrary edits fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 2000);
  const chatId = "dm_alice_123__bob_456";

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      lastMessageText: "Yanlış yazılan mesaj",
      lastSenderId: ALICE_UID,
      lastTrackTitle: "Track 1",
      lastMessageAtMillis: Date.now() - 1500,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      senderHandle: "@alice",
      text: "Yanlış yazılan mesaj",
      messageType: "TRACK",
      trackId: "t_1",
      trackTitle: "Track 1",
      artistName: "Artist 1",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Non-sender (Bob) cannot delete Alice's message for everyone
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      deletedForEveryone: true,
      deletedAtMillis: Date.now(),
      text: "Bu mesaj herkes için silindi",
      messageType: "TEXT",
      trackId: "",
      trackTitle: "",
      artistName: "",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // Sender cannot inject arbitrary text under update
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      text: "Düzenlenmiş metin",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Sender CAN tombstone their own message for everyone and update thread summary
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_1").update({
      deletedForEveryone: true,
      deletedAtMillis: Date.now(),
      text: "Bu mesaj herkes için silindi",
      messageType: "TEXT",
      audioBase64: "",
      audioDurationMs: 0,
      trackId: "",
      trackTitle: "",
      artistName: "",
      albumArtUrl: "",
      youtubeVideoId: "",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).update({
      lastMessageText: "Bu mesaj herkes için silindi",
      lastSenderId: ALICE_UID,
      lastTrackTitle: "",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Direct chat supports stickers, story replies, and per-user message reactions", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const chatId = "chat_alice_bob_reactions";
  const now = new Date(Date.now() - 5000);

  // Create chat thread between Alice and Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
      participantHandles: { [ALICE_UID]: "@alice", [BOB_UID]: "@bob" },
      participantAvatars: { [ALICE_UID]: SAMPLE_AVATAR_DATA_URL, [BOB_UID]: "" },
      lastMessageText: "Selam",
      lastSenderId: ALICE_UID,
      lastTrackTitle: "",
      lastMessageAtMillis: Date.now() - 5000,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice sends a STICKER message
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_sticker").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      senderHandle: "@alice",
      text: "[Çıkartma]",
      messageType: "STICKER",
      stickerId: "fire_beat",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob sends a STORY_REPLY message with preview card fields
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_story_reply").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: BOB_UID,
      senderName: "Bob",
      senderHandle: "@bob",
      text: "Bu parçaya bayıldım harika seçim!",
      messageType: "STORY_REPLY",
      storyId: "story_alice_1",
      storyOwnerId: ALICE_UID,
      storyOwnerName: "Alice",
      storyTheme: "VAPORWAVE_NEON",
      storyNote: "Gecenin ritmi",
      trackTitle: "Kış Güneşi",
      artistName: "Tarkan",
      albumArtUrl: "https://example.com/art.jpg",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob reacts with a heart to Alice's sticker message
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_sticker").update({
      reactions: { [BOB_UID]: "❤️" },
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // Bob cannot modify Alice's reaction
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_sticker").update({
      reactions: { [ALICE_UID]: "😂", [BOB_UID]: "❤️" },
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Bob reacts to a legacy message that omitted optional messageType field
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_legacy").set({
      chatId,
      participantIds: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "Alice",
      senderHandle: "@alice",
      text: "Eski mesaj",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_legacy").update({
      reactions: { [BOB_UID]: "🔥" },
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Non-participant Charlie cannot read, write, or react to messages
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_sticker").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_sticker").update({
      reactions: { [CHARLIE_UID]: "🔥" },
      updatedAt: new Date(Date.now() - 2000),
    })
  );
});

test("Music stories support likes count updates and likes subcollection with strict ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const storyId = "story_test_likes_1";
  const now = new Date(Date.now() - 5000);

  // Alice publishes a story with likesCount = 0
  await assertSucceeds(
    aliceDb.collection("stories").doc(storyId).set({
      userId: ALICE_UID,
      userName: "Alice",
      userHandle: "@alice",
      trackId: "track_101",
      trackTitle: "Dudu",
      artistId: "art_tarkan",
      artistName: "Tarkan",
      source: "HYBRID",
      cardTheme: "AMOLED_GOLD",
      visibility: "PUBLIC",
      expiresAtMillis: Date.now() + 86400000,
      note: "Yaza damga vuran şarkı",
      likesCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob likes the story: creates his like document
  await assertSucceeds(
    bobDb.collection("stories").doc(storyId).collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      handle: "@bob",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Increment likesCount by 1
  await assertSucceeds(
    bobDb.collection("stories").doc(storyId).update({
      likesCount: 1,
      updatedAt: new Date(Date.now() - 4000),
    })
  );

  // Bob sends STORY_LIKE notification to Alice
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_story_like_1").set({
      recipientId: ALICE_UID,
      senderId: BOB_UID,
      senderName: "Bob",
      senderHandle: "@bob",
      type: "STORY_LIKE",
      trackId: "track_101",
      trackTitle: "Dudu",
      targetType: "STORY",
      targetId: storyId,
      message: "Müzik hikayeni beğendi ❤️",
      read: false,
      sent: false,
      createdAt: new Date(Date.now() - 3500),
      updatedAt: new Date(Date.now() - 3500),
    })
  );

  // Bob cannot create a like under Charlie's UID
  await assertFails(
    bobDb.collection("stories").doc(storyId).collection("likes").doc(CHARLIE_UID).set({
      userId: CHARLIE_UID,
      displayName: "Charlie",
      handle: "@charlie",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie unlikes Bob's like - MUST FAIL
  await assertFails(
    charlieDb.collection("stories").doc(storyId).collection("likes").doc(BOB_UID).delete()
  );

  // Bob unlikes his own like
  await assertSucceeds(
    bobDb.collection("stories").doc(storyId).collection("likes").doc(BOB_UID).delete()
  );

  // Decrement likesCount back to 0
  await assertSucceeds(
    bobDb.collection("stories").doc(storyId).update({
      likesCount: 0,
      updatedAt: new Date(Date.now() - 3000),
    })
  );
});

test("Remove follower, withdraw follow request notification, and parent-owner cleanup enforce strict security bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 5000);

  // Create Alice & Bob public profiles
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      handle: "@alice",
      discoverable: true,
      followerCount: 1,
      followingCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("public_profiles").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      handle: "@bob",
      discoverable: true,
      followerCount: 0,
      followingCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob follows Alice
  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("following").doc(ALICE_UID).set({
      targetUserId: ALICE_UID,
      displayName: "Alice",
      handle: "@alice",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("followers").doc(BOB_UID).set({
      targetUserId: BOB_UID,
      displayName: "Bob",
      handle: "@bob",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot remove Bob's following link to Alice
  await assertFails(
    charlieDb.collection("users").doc(BOB_UID).collection("following").doc(ALICE_UID).delete()
  );

  // Alice CAN remove Bob as her follower ("Takipten Çıkart") and decrement counts by 1
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("followers").doc(BOB_UID).delete()
  );
  await assertSucceeds(
    aliceDb.collection("users").doc(BOB_UID).collection("following").doc(ALICE_UID).delete()
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(ALICE_UID).update({
      followerCount: 0,
      updatedAt: new Date(Date.now() - 2000),
    })
  );
  await assertSucceeds(
    aliceDb.collection("public_profiles").doc(BOB_UID).update({
      followingCount: 0,
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Reject jumping followingCount below 0 or by > 1 or with ghost fields
  await assertFails(
    aliceDb.collection("public_profiles").doc(BOB_UID).update({
      followingCount: -1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("public_profiles").doc(BOB_UID).update({
      followingCount: 2,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob sends a FOLLOW_REQUEST notification to Alice with deterministic ID, then withdraws it
  const followReqNotifId = `follow_req_${BOB_UID}_${ALICE_UID}`;
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").doc(followReqNotifId).set({
      recipientId: ALICE_UID,
      senderId: BOB_UID,
      senderName: "Bob",
      senderHandle: "@bob",
      type: "FOLLOW_REQUEST",
      message: "Sana takip isteği gönderdi.",
      targetType: "REQUESTS",
      targetId: BOB_UID,
      read: false,
      sent: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot delete Bob's notification sent to Alice
  await assertFails(
    charlieDb.collection("users").doc(ALICE_UID).collection("notifications").doc(followReqNotifId).delete()
  );

  // Bob CAN delete his own sent notification when withdrawing or deleting his account
  await assertSucceeds(
    bobDb.collection("users").doc(ALICE_UID).collection("notifications").doc(followReqNotifId).delete()
  );

  // Parent post owner Alice can delete Bob's comment & like inside her activity post before deleting post
  const actId = "act_cleanup_test";
  await assertSucceeds(
    aliceDb.collection("activity_feed").doc(actId).set({
      userId: ALICE_UID,
      userName: "Alice",
      userHandle: "@alice",
      actionType: "SHARED_TRACK",
      trackId: "tr_1",
      trackTitle: "Test Track",
      artistId: "art_1",
      artistName: "Test Artist",
      source: "HYBRID",
      visibility: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      repostsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("activity_feed").doc(actId).collection("comments").doc("cmt_bob_1").set({
      activityId: actId,
      userId: BOB_UID,
      userName: "Bob",
      userHandle: "@bob",
      text: "Süper parça!",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("activity_feed").doc(actId).collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      displayName: "Bob",
      handle: "@bob",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    charlieDb.collection("activity_feed").doc(actId).collection("comments").doc("cmt_bob_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("activity_feed").doc(actId).collection("comments").doc("cmt_bob_1").delete()
  );
  await assertSucceeds(
    aliceDb.collection("activity_feed").doc(actId).collection("likes").doc(BOB_UID).delete()
  );
  await assertSucceeds(
    aliceDb.collection("activity_feed").doc(actId).delete()
  );
});



