const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const { onDocumentCreated, onDocumentWritten } = require("firebase-functions/v2/firestore");
const logger = require("firebase-functions/logger");

const DATABASE_ID = "ai-studio-android-adios-43065cd9-b7ed-45ea-aee3-f7d99d08ac62";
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

    // Skip self-chat ("ملاحظاتي")
    if (memberUids.length <= 1) return;

    const isGroup = room.roomType === "GROUP" || room.roomType === "PUBLIC";
    const recipients = memberUids.filter((uid) => uid !== senderId);
    if (!recipients.length) return;

    const preview = buildMessagePreview(message);
    const title = isGroup && typeof room.title === "string" && room.title.trim()
      ? room.title.trim()
      : senderName;
    const body = isGroup ? `${senderName}: ${preview}` : preview;

    const targetTokenEntries = [];
    for (const recipientUid of recipients) {
      if (!isGroup && (await isBlockedPair(senderId, recipientUid))) {
        continue;
      }

      const profileSnap = await db.collection("connect_profiles").doc(recipientUid).get();
      if (profileSnap.exists) {
        const profile = profileSnap.data() || {};
        if (isGroup && profile.notifyGroups === false) continue;
        if (!isGroup && profile.notifyMessages === false) continue;
      }

      const tokens = await fetchUserTokenDocs(recipientUid);
      targetTokenEntries.push(...tokens);
    }

    if (!targetTokenEntries.length) return;

    await sendMessageMulticast(
      targetTokenEntries,
      title,
      body,
      {
        type: "MESSAGE",
        roomId,
        extra_open_connect_room_id: roomId,
        messageId: event.params.messageId,
        senderId,
        title: title.slice(0, 60),
        body: body.slice(0, 160),
      },
      3600 * 1000
    );

    logger.info("Message FCM sent", { roomId, recipientCount: recipients.length, tokenCount: targetTokenEntries.length });
  }
);

exports.onConnectCallWritten = onDocumentWritten(
  {
    document: "connect_calls/{callId}",
    database: DATABASE_ID,
    region: "europe-west2",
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
    const isVideo = refDoc.isVideo === true || refDoc.callType === "video";
    const isDirect = refDoc.roomType === "DIRECT";
    const memberUids = Array.isArray(refDoc.memberUids)
      ? [...new Set(refDoc.memberUids.filter((u) => typeof u === "string" && u.length > 0))]
      : [];

    const recipients = memberUids.filter((uid) => uid !== callerUid);
    if (!recipients.length) return;

    const targetTokenEntries = [];
    for (const recipientUid of recipients) {
      if (isDirect && (await isBlockedPair(callerUid, recipientUid))) {
        continue;
      }
      const tokens = await fetchUserTokenDocs(recipientUid);
      targetTokenEntries.push(...tokens);
    }

    if (!targetTokenEntries.length) return;

    if (startedRinging) {
      await sendDataMulticast(
        targetTokenEntries,
        {
          type: "CALL",
          callId,
          roomId,
          callerUid,
          callerName: callerName.slice(0, 60),
          roomTitle: (typeof refDoc.roomTitle === "string" ? refDoc.roomTitle : "").slice(0, 80),
          isVideo: isVideo ? "true" : "false",
        },
        60 * 1000
      );
      logger.info("Incoming call FCM sent", { callId, roomId, tokenCount: targetTokenEntries.length });
    } else if (stoppedRinging) {
      await sendDataMulticast(
        targetTokenEntries,
        {
          type: "CALL_CANCEL",
          callId,
          roomId,
        },
        30 * 1000
      );
      logger.info("Call cancel FCM sent", { callId, roomId, tokenCount: targetTokenEntries.length });
    }
  }
);
