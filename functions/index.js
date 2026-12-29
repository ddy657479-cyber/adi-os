const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentCreated, onDocumentWritten } = require("firebase-functions/v2/firestore");
const { defineSecret } = require("firebase-functions/params");
const logger = require("firebase-functions/logger");

const DATABASE_ID = "ai-studio-android-adios-43065cd9-b7ed-45ea-aee3-f7d99d08ac62";
const ONESIGNAL_APP_ID = process.env.ONESIGNAL_APP_ID || "ef120a60-070c-40ed-9af1-82abd2622979";
const ONESIGNAL_API_URL = "https://api.onesignal.com/notifications";
const ONESIGNAL_REST_API_KEY = defineSecret("ONESIGNAL_REST_API_KEY");

const INVALID_TOKEN_CODES = new Set([
  "messaging/registration-token-not-registered",
  "messaging/invalid-registration-token",
]);

initializeApp();
const db = getFirestore(DATABASE_ID);
const messaging = getMessaging();

function buildMessagePreview(message) {
  const prefix = message.forwarded === true ? "↪ " : "";
  const rawText = typeof message.text === "string" ? message.text.trim() : "";
  switch (message.messageType) {
    case "IMAGE":
      return `${prefix}📷 صورة${rawText && rawText !== "صورة" ? `: ${rawText}` : ""}`.slice(0, 160);
    case "VIDEO":
      return `${prefix}🎥 فيديو${rawText && rawText !== "فيديو" ? `: ${rawText}` : ""}`.slice(0, 160);
    case "VOICE":
      return `${prefix}🎤 رسالة صوتية`;
    case "FILE":
      return `${prefix}📎 ${rawText || "ملف مرفق"}`.slice(0, 160);
    case "STICKER":
      return `${prefix}😊 ملصق`;
    default:
      return `${prefix}${rawText || "رسالة جديدة"}`.slice(0, 160);
  }
}

async function isBlockedPair(uidA, uidB) {
  if (!uidA || !uidB || uidA === uidB) return false;
  const [ab, ba] = await Promise.all([
    db.collection("connect_blocks").doc(`${uidA}__${uidB}`).get(),
    db.collection("connect_blocks").doc(`${uidB}__${uidA}`).get(),
  ]);
  return ab.exists || ba.exists;
}

async function fetchUserTokenDocs(uid) {
  const snap = await db.collection("users").doc(uid).collection("fcm_tokens").get();
  return snap.docs
    .map((doc) => ({
      ref: doc.ref,
      token: typeof doc.data().token === "string" ? doc.data().token.trim() : "",
    }))
    .filter((entry) => entry.token.length >= 20);
}

async function fetchUserOneSignalIds(uid) {
  const snap = await db.collection("users").doc(uid).collection("onesignal_id").get();
  return snap.docs
    .map((doc) => {
      const data = doc.data() || {};
      const id = String(data.subscriptionId || data.playerId || data.oneSignalId || data.id || "").trim();
      return { ref: doc.ref, id };
    })
    .filter((entry) => entry.id.length >= 8);
}

/**
 * Sends a push notification securely via OneSignal REST API using the Cloud Function secret.
 * Uses external_id aliases first and also falls back to stored subscription IDs if needed.
 */
async function sendOneSignalPush({
  recipientUids,
  subscriptionIds,
  title,
  body,
  data,
  channelId,
  ttlSeconds,
  isCallAlert = false,
  includeChannelId = true,
}) {
  const apiKey = (ONESIGNAL_REST_API_KEY.value() || "").trim();
  if (!apiKey) {
    logger.warn("ONESIGNAL_REST_API_KEY secret is not configured; skipping OneSignal server push.");
    return false;
  }

  const safeTitle = String(title || "رسالة جديدة").slice(0, 60);
  const safeBody = String(body || "لديك إشعار جديد").slice(0, 160);
  const uniqueUids = [...new Set((recipientUids || []).filter((u) => typeof u === "string" && u.trim()))];
  const uniqueSubs = [...new Set((subscriptionIds || []).filter((s) => typeof s === "string" && s.trim()))];

  if (!uniqueUids.length && !uniqueSubs.length) return false;

  const payload = {
    app_id: ONESIGNAL_APP_ID,
    target_channel: "push",
    headings: { en: safeTitle, ar: safeTitle },
    contents: { en: safeBody, ar: safeBody },
    data: data || {},
    android_visibility: 1,
    priority: 10,
    ttl: ttlSeconds || 86400,
  };

  if (uniqueSubs.length > 0) {
    payload.include_subscription_ids = uniqueSubs;
  } else {
    payload.include_aliases = { external_id: uniqueUids };
  }

  if (includeChannelId && channelId) {
    payload.existing_android_channel_id = channelId;
  }
  if (isCallAlert) {
    payload.android_sound = "default";
  }

  try {
    const res = await fetch(ONESIGNAL_API_URL, {
      method: "POST",
      headers: {
        "Content-Type": "application/json; charset=utf-8",
        Accept: "application/json",
        Authorization: `Key ${apiKey}`,
      },
      body: JSON.stringify(payload),
    });

    const raw = await res.text();
    if (!res.ok) {
      if (includeChannelId && res.status === 400 && raw.toLowerCase().includes("channel")) {
        logger.warn("OneSignal rejected channelId; retrying without channel", { channelId, status: res.status });
        return sendOneSignalPush({
          recipientUids: uniqueUids,
          subscriptionIds: uniqueSubs,
          title: safeTitle,
          body: safeBody,
          data,
          channelId: "",
          ttlSeconds,
          isCallAlert,
          includeChannelId: false,
        });
      }
      logger.error("OneSignal server push failed", { status: res.status, body: raw.slice(0, 300) });
      return false;
    }

    let parsed = null;
    try {
      parsed = JSON.parse(raw);
    } catch (_) {}

    const recipientsCount = typeof parsed?.recipients === "number" ? parsed.recipients : -1;
    // If subscription IDs returned 0 recipients, try targeting by external_id alias once
    if (uniqueSubs.length > 0 && uniqueUids.length > 0 && recipientsCount === 0) {
      return sendOneSignalPush({
        recipientUids: uniqueUids,
        subscriptionIds: [],
        title: safeTitle,
        body: safeBody,
        data,
        channelId,
        ttlSeconds,
        isCallAlert,
        includeChannelId,
      });
    }

    logger.info("OneSignal server push sent", {
      type: data?.type || "UNKNOWN",
      id: parsed?.id || "",
      recipients: recipientsCount,
    });
    return true;
  } catch (err) {
    logger.error("OneSignal server push exception", { message: err?.message || String(err) });
    return false;
  }
}

async function sendDataMulticast(tokenEntries, dataPayload, ttlMs) {
  if (!tokenEntries.length) return;
  const stringData = Object.fromEntries(
    Object.entries(dataPayload).map(([k, v]) => [k, String(v ?? "")])
  );

  for (let i = 0; i < tokenEntries.length; i += 500) {
    const chunk = tokenEntries.slice(i, i + 500);
    const response = await messaging.sendEachForMulticast({
      tokens: chunk.map((item) => item.token),
      data: stringData,
      android: {
        priority: "high",
        ttl: ttlMs,
      },
    });

    const staleDeletes = [];
    response.responses.forEach((res, idx) => {
      if (!res.success && res.error && INVALID_TOKEN_CODES.has(res.error.code)) {
        staleDeletes.push(chunk[idx].ref.delete().catch(() => null));
      }
    });
    if (staleDeletes.length) {
      await Promise.all(staleDeletes);
    }
  }
}

async function sendMessageMulticast(tokenEntries, title, body, dataPayload, ttlMs) {
  if (!tokenEntries.length) return;
  const stringData = Object.fromEntries(
    Object.entries(dataPayload).map(([k, v]) => [k, String(v ?? "")])
  );

  for (let i = 0; i < tokenEntries.length; i += 500) {
    const chunk = tokenEntries.slice(i, i + 500);
    const response = await messaging.sendEachForMulticast({
      tokens: chunk.map((item) => item.token),
      notification: {
        title: String(title || "رسالة جديدة").slice(0, 60),
        body: String(body || "لديك رسالة جديدة").slice(0, 160),
      },
      data: stringData,
      android: {
        priority: "high",
        ttl: ttlMs,
        notification: {
          channelId: "adi_connect_messages",
          sound: "default",
          defaultVibrateTimings: true,
          tag: String(stringData.roomId || "message"),
        },
      },
    });

    const staleDeletes = [];
    response.responses.forEach((res, idx) => {
      if (!res.success && res.error && INVALID_TOKEN_CODES.has(res.error.code)) {
        staleDeletes.push(chunk[idx].ref.delete().catch(() => null));
      }
    });
    if (staleDeletes.length) {
      await Promise.all(staleDeletes);
    }
  }
}

exports.onNewConnectMessage = onDocumentCreated(
  {
    document: "connect_rooms/{roomId}/messages/{messageId}",
    database: DATABASE_ID,
    region: "europe-west2",
    secrets: [ONESIGNAL_REST_API_KEY],
  },
  async (event) => {
    const snap = event.data;
    if (!snap) return;

    const message = snap.data();
    const roomId = event.params.roomId;
    if (!message || message.messageType === "SYSTEM") return;

    const senderId = typeof message.senderId === "string" ? message.senderId : "";
    const senderName = (typeof message.senderName === "string" && message.senderName.trim())
      ? message.senderName.trim()
      : "مستخدم ADI";

    const roomSnap = await db.collection("connect_rooms").doc(roomId).get();
    if (!roomSnap.exists) return;

    const room = roomSnap.data() || {};
    const memberUids = Array.isArray(room.memberUids)
      ? [...new Set(room.memberUids.filter((u) => typeof u === "string" && u.length > 0))]
      : [];

    if (memberUids.length <= 1) return;

    const isGroup = room.roomType === "GROUP" || room.roomType === "PUBLIC";
    const recipients = memberUids.filter((uid) => uid !== senderId);
    if (!recipients.length) return;

    const preview = buildMessagePreview(message);
    const title = isGroup && typeof room.title === "string" && room.title.trim()
      ? room.title.trim()
      : senderName;
    const body = isGroup ? `${senderName}: ${preview}` : preview;

    const allowedRecipients = [];
    const targetTokenEntries = [];
    const targetOneSignalSubs = [];

    for (const recipientUid of recipients) {
      if (!isGroup && (await isBlockedPair(senderId, recipientUid))) continue;

      const profileSnap = await db.collection("connect_profiles").doc(recipientUid).get();
      if (profileSnap.exists) {
        const profile = profileSnap.data() || {};
        if (isGroup && profile.notifyGroups === false) continue;
        if (!isGroup && profile.notifyMessages === false) continue;
      }

      allowedRecipients.push(recipientUid);
      const [tokens, subs] = await Promise.all([
        fetchUserTokenDocs(recipientUid),
        fetchUserOneSignalIds(recipientUid),
      ]);
      targetTokenEntries.push(...tokens);
      targetOneSignalSubs.push(...subs.map((s) => s.id));
    }

    if (!allowedRecipients.length) return;

    const dataPayload = {
      type: "MESSAGE",
      roomId,
      extra_open_connect_room_id: roomId,
      messageId: event.params.messageId,
      senderId,
      title: title.slice(0, 60),
      body: body.slice(0, 160),
    };

    await Promise.all([
      sendOneSignalPush({
        recipientUids: allowedRecipients,
        subscriptionIds: targetOneSignalSubs,
        title,
        body,
        data: dataPayload,
        channelId: "adi_connect_messages",
        ttlSeconds: 3600,
      }),
      targetTokenEntries.length
        ? sendMessageMulticast(targetTokenEntries, title, body, dataPayload, 3600 * 1000)
        : Promise.resolve(),
    ]);
  }
);

exports.onConnectCallWritten = onDocumentWritten(
  {
    document: "connect_calls/{callId}",
    database: DATABASE_ID,
    region: "europe-west2",
    secrets: [ONESIGNAL_REST_API_KEY],
  },
  async (event) => {
    const callId = event.params.callId;
    const before = event.data?.before?.exists ? event.data.before.data() : null;
    const after = event.data?.after?.exists ? event.data.after.data() : null;

    const beforeStatus = before?.status || "";
    const afterStatus = after?.status || "";

    const startedRinging = Boolean(after) && afterStatus === "RINGING" && beforeStatus !== "RINGING";
    const stoppedRinging = beforeStatus === "RINGING" && (!after || afterStatus === "ENDED" || afterStatus === "DECLINED");

    if (!startedRinging && !stoppedRinging) return;

    const refDoc = after || before;
    const roomId = typeof refDoc.roomId === "string" ? refDoc.roomId : "";
    const callerUid = typeof refDoc.callerUid === "string" ? refDoc.callerUid : "";
    const callerName = (typeof refDoc.callerName === "string" && refDoc.callerName.trim())
      ? refDoc.callerName.trim()
      : "مكالمة واردة";
    const roomTitle = typeof refDoc.roomTitle === "string" ? refDoc.roomTitle.slice(0, 80) : "";
    const isVideo = refDoc.isVideo === true || refDoc.callType === "video";
    const isGroup = refDoc.roomType !== "DIRECT";
    const isDirect = !isGroup;
    const memberUids = Array.isArray(refDoc.memberUids)
      ? [...new Set(refDoc.memberUids.filter((u) => typeof u === "string" && u.length > 0))]
      : [];

    const recipients = memberUids.filter((uid) => uid !== callerUid);
    if (!recipients.length) return;

    const allowedRecipients = [];
    const targetTokenEntries = [];
    const targetOneSignalSubs = [];

    for (const recipientUid of recipients) {
      if (isDirect && (await isBlockedPair(callerUid, recipientUid))) continue;
      allowedRecipients.push(recipientUid);
      const [tokens, subs] = await Promise.all([
        fetchUserTokenDocs(recipientUid),
        fetchUserOneSignalIds(recipientUid),
      ]);
      targetTokenEntries.push(...tokens);
      targetOneSignalSubs.push(...subs.map((s) => s.id));
    }

    if (!allowedRecipients.length) return;

    if (startedRinging) {
      const title = isGroup && roomTitle ? roomTitle : callerName;
      const body = isGroup
        ? (isVideo ? `مكالمة فيديو جماعية من ${callerName}` : `مكالمة صوتية جماعية من ${callerName}`)
        : (isVideo ? "مكالمة فيديو واردة..." : "مكالمة صوتية واردة...");

      const dataPayload = {
        type: "CALL",
        callId,
        roomId,
        callerUid,
        callerName: callerName.slice(0, 60),
        roomTitle,
        isVideo,
        isGroup,
      };

      await Promise.all([
        sendOneSignalPush({
          recipientUids: allowedRecipients,
          subscriptionIds: targetOneSignalSubs,
          title,
          body,
          data: dataPayload,
          channelId: "calls",
          ttlSeconds: 60,
          isCallAlert: true,
        }),
        targetTokenEntries.length
          ? sendDataMulticast(
              targetTokenEntries,
              { ...dataPayload, isVideo: isVideo ? "true" : "false", isGroup: isGroup ? "true" : "false" },
              60 * 1000
            )
          : Promise.resolve(),
      ]);
    } else if (stoppedRinging) {
      const participants = Array.isArray(refDoc.participantUids) ? refDoc.participantUids : [];
      const isMissed = afterStatus === "ENDED" && !recipients.some((r) => participants.includes(r));
      const dataPayload = {
        type: "CALL_CANCEL",
        callId,
        roomId,
        callerName: callerName.slice(0, 60),
        isVideo,
        missed: isMissed,
      };

      await Promise.all([
        sendOneSignalPush({
          recipientUids: allowedRecipients,
          subscriptionIds: targetOneSignalSubs,
          title: "مكالمة فائتة",
          body: isVideo ? `مكالمة فيديو فائتة من ${callerName}` : `مكالمة صوتية فائتة من ${callerName}`,
          data: dataPayload,
          channelId: "calls",
          ttlSeconds: 30,
        }),
        targetTokenEntries.length
          ? sendDataMulticast(targetTokenEntries, dataPayload, 30 * 1000)
          : Promise.resolve(),
      ]);
    }
  }
);

exports.onNewFriendRequest = onDocumentCreated(
  {
    document: "connect_friend_requests/{reqId}",
    database: DATABASE_ID,
    region: "europe-west2",
    secrets: [ONESIGNAL_REST_API_KEY],
  },
  async (event) => {
    const req = event.data?.data();
    if (!req || req.status !== "PENDING") return;

    const toUid = typeof req.toUid === "string" ? req.toUid.trim() : "";
    const fromUid = typeof req.fromUid === "string" ? req.fromUid.trim() : "";
    if (!toUid || toUid === fromUid) return;
    if (await isBlockedPair(fromUid, toUid)) return;

    const profileSnap = await db.collection("connect_profiles").doc(toUid).get();
    if (profileSnap.exists && profileSnap.data()?.notifyFriendRequests === false) return;

    const fromName = typeof req.fromName === "string" && req.fromName.trim()
      ? req.fromName.trim()
      : "مستخدم ADI";
    const subs = await fetchUserOneSignalIds(toUid);

    await sendOneSignalPush({
      recipientUids: [toUid],
      subscriptionIds: subs.map((s) => s.id),
      title: "طلب صداقة جديد",
      body: `أرسل لك ${fromName} طلب صداقة داخل ADI CONNECT`,
      data: {
        type: "FRIEND_REQUEST",
        requestId: event.params.reqId,
        fromUid,
      },
      channelId: "adi_connect_messages",
      ttlSeconds: 86400,
    });
  }
);
