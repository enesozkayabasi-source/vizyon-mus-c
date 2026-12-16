"use strict";

const http = require("node:http");
const test = require("node:test");
const assert = require("node:assert/strict");
const {
  channelForNotificationType,
  defaultTargetTypeForType,
  cleanDisplayNameOnly,
  sanitizeNotificationBody,
  createWorkerTelemetry,
  processNotificationSnapshot,
  createThrottledWakeHandler,
  clearUserTokenCache,
  startHttpServer
} = require("./index");

function createFakeFirestore(initialDocs) {
  const store = new Map(Object.entries(initialDocs));
  const readCounts = new Map();

  function makeDocRef(docPath) {
    const parts = docPath.split("/");
    return {
      path: docPath,
      id: parts[parts.length - 1],
      parent: {
        parent: parts.length >= 4 ? { id: parts[parts.length - 3] } : null
      },
      async get() {
        readCounts.set(docPath, (readCounts.get(docPath) || 0) + 1);
        const data = store.get(docPath);
        return {
          exists: data !== undefined,
          id: parts[parts.length - 1],
          ref: this,
          data: () => (data ? { ...data } : undefined)
        };
      },
      async update(patch) {
        const existing = store.get(docPath);
        if (!existing) throw new Error(`Missing doc ${docPath}`);
        const next = { ...existing };
        for (const [k, v] of Object.entries(patch)) {
          if (v && v.constructor && v.constructor.name === "DeleteTransform") {
            delete next[k];
          } else {
            next[k] = v;
          }
        }
        store.set(docPath, next);
      }
    };
  }

  return {
    store,
    readCounts,
    makeDocRef,
    collection(name) {
      return {
        doc(id) {
          return makeDocRef(`${name}/${id}`);
        }
      };
    },
    async runTransaction(fn) {
      const updates = [];
      const tx = {
        async get(ref) {
          return ref.get();
        },
        update(ref, patch) {
          updates.push([ref, patch]);
        }
      };
      const result = await fn(tx);
      for (const [ref, patch] of updates) {
        await ref.update(patch);
      }
      return result;
    }
  };
}

function httpGet(port, pathName) {
  return new Promise((resolve, reject) => {
    http
      .get(`http://127.0.0.1:${port}${pathName}`, (res) => {
        let body = "";
        res.on("data", (chunk) => {
          body += chunk;
        });
        res.on("end", () => {
          resolve({ statusCode: res.statusCode, headers: res.headers, body });
        });
      })
      .on("error", reject);
  });
}

test("channelForNotificationType maps all Vizyon channels to v6 IDs", () => {
  assert.equal(channelForNotificationType("FOLLOW"), "vizyon_social_follows_v6");
  assert.equal(channelForNotificationType("FOLLOW_REQUEST"), "vizyon_social_follows_v6");
  assert.equal(channelForNotificationType("STORY"), "vizyon_social_stories_v6");
  assert.equal(channelForNotificationType("LIKE"), "vizyon_social_reactions_v6");
  assert.equal(channelForNotificationType("COMMENT"), "vizyon_social_reactions_v6");
  assert.equal(channelForNotificationType("REPOST"), "vizyon_social_reactions_v6");
  assert.equal(channelForNotificationType("MESSAGE"), "vizyon_social_messages_v6");
  assert.equal(channelForNotificationType("VOICE_MESSAGE"), "vizyon_social_messages_v6");
  assert.equal(channelForNotificationType("MESSAGE_REQUEST"), "vizyon_social_messages_v6");
});

test("processNotificationSnapshot delivers high-priority DATA-ONLY payload once via atomic sent claim", async () => {
  const notifPath = "users/u_recv_1/notifications/notif_101";
  const db = createFakeFirestore({
    "users/u_recv_1": {
      fcmToken: "fcm_tok_valid_123",
      fcmPushEnabled: true
    },
    [notifPath]: {
      recipientId: "u_recv_1",
      senderId: "u_sender_1",
      senderName: "Deniz (@deniz)",
      senderHandle: "@deniz",
      type: "MESSAGE",
      trackId: "tr_1",
      trackTitle: "Firuze",
      message: "Deniz (@deniz): Bunu dinle",
      targetType: "CHAT",
      targetId: "u_sender_1",
      read: false,
      sent: false
    }
  });

  const sentPayloads = [];
  const messaging = {
    async send(payload) {
      sentPayloads.push(payload);
      return "projects/gen-lang-client-0103909720/messages/msg_101";
    }
  };
  const telemetry = createWorkerTelemetry("gen-lang-client-0103909720", "db_1");

  const snap = await db.makeDocRef(notifPath).get();
  await processNotificationSnapshot(db, messaging, snap, telemetry);
  await processNotificationSnapshot(db, messaging, snap, telemetry);

  assert.equal(sentPayloads.length, 1);
  assert.equal(telemetry.stats.sentCount, 1);
  const p = sentPayloads[0];
  assert.equal(p.token, "fcm_tok_valid_123");
  assert.equal(p.notification, undefined);
  assert.equal(p.android.priority, "high");
  assert.equal(p.android.notification, undefined);
  assert.equal(p.data.senderName, "Deniz");
  assert.equal(p.data.message, "Bunu dinle (♪ Firuze)");
  assert.equal(p.data.channelId, "vizyon_social_messages_v6");
  assert.equal(p.data.notificationId, "notif_101");
  assert.equal(p.data.targetType, "CHAT");
  assert.equal(p.data.targetId, "u_sender_1");
  assert.equal(p.data.trackId, "tr_1");

  const storedNotif = db.store.get(notifPath);
  assert.equal(storedNotif.sent, true);
  assert.equal(storedNotif.fcmMessageId, "projects/gen-lang-client-0103909720/messages/msg_101");
});

test("processNotificationSnapshot delivers legacy notification missing sent field once and stamps sent=true", async () => {
  const notifPath = "users/u_legacy_recv/notifications/notif_legacy_1";
  const db = createFakeFirestore({
    "users/u_legacy_recv": {
      fcmToken: "legacy_apk_recipient_tok",
      fcmPushEnabled: true
    },
    [notifPath]: {
      recipientId: "u_legacy_recv",
      senderId: "u_legacy_sender",
      senderName: "Mert",
      senderHandle: "@mert",
      type: "FOLLOW",
      message: "Seni takip etmeye başladı!",
      targetType: "PROFILE",
      targetId: "u_legacy_sender",
      read: false
      // Note: no 'sent' field (legacy APK behavior)
    }
  });

  const sentPayloads = [];
  const messaging = {
    async send(payload) {
      sentPayloads.push(payload);
      return "projects/gen-lang-client-0103909720/messages/msg_legacy_1";
    }
  };

  const snap = await db.makeDocRef(notifPath).get();
  await processNotificationSnapshot(db, messaging, snap);
  await processNotificationSnapshot(db, messaging, snap);

  assert.equal(sentPayloads.length, 1);
  assert.equal(sentPayloads[0].data.channelId, "vizyon_social_follows_v6");
  assert.equal(db.store.get(notifPath).sent, true);
});

test("processNotificationSnapshot cleans up stale FCM token cleanly", async () => {
  const notifPath = "users/u_stale/notifications/notif_stale_1";
  const db = createFakeFirestore({
    "users/u_stale": {
      fcmToken: "stale_token_xyz",
      fcmPushEnabled: true
    },
    [notifPath]: {
      recipientId: "u_stale",
      senderId: "u_sender_2",
      senderName: "Ece",
      type: "LIKE",
      message: "Beğendi",
      read: false,
      sent: false
    }
  });

  const messaging = {
    async send() {
      const err = new Error("Requested entity was not found.");
      err.code = "messaging/registration-token-not-registered";
      throw err;
    }
  };

  const snap = await db.makeDocRef(notifPath).get();
  await processNotificationSnapshot(db, messaging, snap);

  const userDoc = db.store.get("users/u_stale");
  assert.equal(userDoc.fcmToken, "");
  assert.equal(userDoc.fcmPushEnabled, false);
  const notifDoc = db.store.get(notifPath);
  assert.equal(notifDoc.sent, true);
  assert.equal(notifDoc.fcmError, "messaging/registration-token-not-registered");
});

test("processNotificationSnapshot keeps sent=false when recipient fcmToken is missing and delivers once synced", async () => {
  const notifPath = "users/u_no_tok/notifications/notif_wait_tok_1";
  const db = createFakeFirestore({
    "users/u_no_tok": {
      fcmToken: "",
      fcmPushEnabled: true
    },
    [notifPath]: {
      recipientId: "u_no_tok",
      senderId: "u_sender_3",
      senderName: "Buse",
      type: "MESSAGE",
      message: "Token gelince düş",
      read: false,
      sent: false
    }
  });

  const sentPayloads = [];
  const messaging = {
    async send(payload) {
      sentPayloads.push(payload);
      return "projects/gen-lang-client-0103909720/messages/msg_recovered_1";
    }
  };

  const snap1 = await db.makeDocRef(notifPath).get();
  await processNotificationSnapshot(db, messaging, snap1);
  assert.equal(sentPayloads.length, 0);
  assert.equal(db.store.get(notifPath).sent, false);
  assert.equal(db.store.get(notifPath).fcmError, "missing_fcm_token");

  await db.makeDocRef("users/u_no_tok").update({ fcmToken: "recovered_tok_999" });
  const snap2 = await db.makeDocRef(notifPath).get();
  await processNotificationSnapshot(db, messaging, snap2);
  assert.equal(sentPayloads.length, 1);
  assert.equal(db.store.get(notifPath).sent, true);
});

test("cleanDisplayNameOnly and sanitizeNotificationBody strip handles cleanly", () => {
  assert.equal(cleanDisplayNameOnly("Can Demir (@can)"), "Can Demir");
  assert.equal(
    sanitizeNotificationBody(
      { message: "Can Demir (@can): Harika parça!", senderHandle: "@can" },
      "Can Demir",
      "MESSAGE",
      ""
    ),
    "Harika parça!"
  );
  assert.equal(defaultTargetTypeForType("FOLLOW_REQUEST"), "REQUESTS");
});

test("HTTP server exposes /health, /wake sweep trigger, and Play Console legal pages", async () => {
  const telemetry = createWorkerTelemetry("gen-lang-client-0103909720", "db_1");
  telemetry.listeners.sentQuery = "listening";
  telemetry.listeners.legacyReadQuery = "listening";
  let wakeCalls = 0;
  const server = startHttpServer(telemetry, {
    port: 0,
    supportEmail: "destek@vizyon.app",
    appAdsTxt: "google.com, pub-1234567890123456, DIRECT, f08c47fec0942fa0",
    onWake: async () => {
      wakeCalls += 1;
      return 2;
    }
  });

  try {
    if (!server.listening) {
      await new Promise((resolve) => server.once("listening", resolve));
    }
    const port = server.address().port;
    const appAdsRes = await httpGet(port, "/app-ads.txt");
    assert.equal(appAdsRes.statusCode, 200);
    assert.match(appAdsRes.body, /pub-1234567890123456/);
    const healthRes = await httpGet(port, "/health");
    assert.equal(healthRes.statusCode, 200);
    const parsed = JSON.parse(healthRes.body);
    assert.equal(parsed.ok, true);
    assert.equal(parsed.status, "listening");

    const wakeRes = await httpGet(port, "/wake");
    assert.equal(wakeRes.statusCode, 200);
    const wakeParsed = JSON.parse(wakeRes.body);
    assert.equal(wakeParsed.ok, true);
    assert.equal(wakeParsed.woke, true);
    assert.equal(wakeParsed.swept, 2);
    assert.equal(wakeCalls, 1);

    const privacyRes = await httpGet(port, "/privacy");
    assert.equal(privacyRes.statusCode, 200);
    assert.match(privacyRes.body, /Gizlilik Politikası/);
    assert.match(privacyRes.body, /destek@vizyon\.app/);

    const delRes = await httpGet(port, "/account-deletion");
    assert.equal(delRes.statusCode, 200);
    assert.match(delRes.body, /Hesap ve Veri Silme/);
    assert.match(delRes.body, /com\.vizyon\.music/);

    const childSafetyRes = await httpGet(port, "/child-safety");
    assert.equal(childSafetyRes.statusCode, 200);
    assert.match(childSafetyRes.body, /CSAE/);
    assert.match(childSafetyRes.body, /com\.vizyon\.music/);

    const headRes = await new Promise((resolve, reject) => {
      const req = http.request({ host: "127.0.0.1", port, path: "/wake", method: "HEAD" }, (res) => {
        let body = "";
        res.on("data", (chunk) => { body += chunk; });
        res.on("end", () => resolve({ statusCode: res.statusCode, body }));
      });
      req.on("error", reject);
      req.end();
    });
    assert.equal(headRes.statusCode, 200);
    assert.equal(headRes.body, "");
    assert.equal(wakeCalls, 2);
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});

test("processNotificationSnapshot caps missing_fcm_token after MAX_MISSING_TOKEN_ATTEMPTS to prevent infinite reads", async () => {
  clearUserTokenCache();
  const notifPath = "users/u_never_tok/notifications/notif_dead_1";
  const db = createFakeFirestore({
    "users/u_never_tok": {
      fcmToken: "",
      fcmPushEnabled: true
    },
    [notifPath]: {
      recipientId: "u_never_tok",
      senderId: "u_sender_dead",
      senderName: "Ali",
      type: "MESSAGE",
      message: "Mesaj",
      read: false,
      sent: false
    }
  });
  const messaging = { async send() { throw new Error("should not send"); } };

  const snap1 = await db.makeDocRef(notifPath).get();
  await processNotificationSnapshot(db, messaging, snap1);
  assert.equal(db.store.get(notifPath).sent, false);
  assert.equal(db.store.get(notifPath).fcmAttempts, 1);

  const snap2 = await db.makeDocRef(notifPath).get();
  await processNotificationSnapshot(db, messaging, snap2);
  assert.equal(db.store.get(notifPath).sent, true);
  assert.equal(db.store.get(notifPath).fcmAttempts, 2);
  assert.equal(db.store.get(notifPath).fcmError, "missing_fcm_token");
});

test("processNotificationSnapshot caches valid user tokens and clears cache on stale token error", async () => {
  clearUserTokenCache();
  const db = createFakeFirestore({
    "users/u_cached_1": {
      fcmToken: "tok_cached_valid",
      fcmPushEnabled: true
    },
    "users/u_cached_1/notifications/n1": {
      recipientId: "u_cached_1",
      senderId: "u_s1",
      senderName: "Ece",
      type: "MESSAGE",
      message: "Selam 1",
      read: false,
      sent: false
    },
    "users/u_cached_1/notifications/n2": {
      recipientId: "u_cached_1",
      senderId: "u_s1",
      senderName: "Ece",
      type: "MESSAGE",
      message: "Selam 2",
      read: false,
      sent: false
    }
  });

  const telemetry = createWorkerTelemetry("gen-lang-client-0103909720", "db_1");
  const messaging = { async send() { return "msg_ok"; } };

  await processNotificationSnapshot(db, messaging, await db.makeDocRef("users/u_cached_1/notifications/n1").get(), telemetry);
  await processNotificationSnapshot(db, messaging, await db.makeDocRef("users/u_cached_1/notifications/n2").get(), telemetry);

  assert.equal(db.readCounts.get("users/u_cached_1"), 1);
  assert.equal(telemetry.stats.userCacheMisses, 1);
  assert.equal(telemetry.stats.userCacheHits, 1);
});

test("createThrottledWakeHandler enforces sweep cooldown and /health stays healthy with legacy disabled", async () => {
  let sweeps = 0;
  const wake = createThrottledWakeHandler(async () => {
    sweeps += 1;
    return 3;
  }, 60000);

  assert.equal(await wake(), 3);
  assert.equal(await wake(), 0);
  assert.equal(sweeps, 1);

  const telemetry = createWorkerTelemetry("gen-lang-client-0103909720", "db_1");
  telemetry.listeners.sentQuery = "listening";
  const server = startHttpServer(telemetry, { port: 0 });
  try {
    if (!server.listening) {
      await new Promise((resolve) => server.once("listening", resolve));
    }
    const res = await httpGet(server.address().port, "/health");
    assert.equal(res.statusCode, 200);
    const parsed = JSON.parse(res.body);
    assert.equal(parsed.ok, true);
    assert.equal(parsed.listeners.legacyReadQuery, "disabled");
  } finally {
    await new Promise((resolve) => server.close(resolve));
  }
});
