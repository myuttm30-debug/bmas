"use strict";

function formatBdCurrency(amount) {
  const num = Number(amount || 0);
  if (!Number.isFinite(num)) return "0";
  return Math.round(num).toLocaleString("en-US");
}

function getTodayDateKey(nowMs = Date.now()) {
  const d = new Date(nowMs);
  // Asia/Dhaka UTC+6 offset
  const dhaka = new Date(d.getTime() + 6 * 60 * 60 * 1000);
  return dhaka.toISOString().slice(0, 10);
}

function formatDhakaDateTime(nowMs = Date.now()) {
  const d = new Date(nowMs);
  const dhaka = new Date(d.getTime() + 6 * 60 * 60 * 1000);
  return dhaka.toISOString().replace("T", " ").slice(0, 16);
}

function isTokenInvalidError(code) {
  return (
    code === "messaging/registration-token-not-registered" ||
    code === "messaging/invalid-registration-token" ||
    code === "messaging/mismatched-credential"
  );
}

function createNotificationService({
  db,
  messaging,
  serverTimestamp,
  nowProvider = () => Date.now(),
}) {
  const settingsDoc = () => db.collection("society_settings").doc("general");
  const deviceTokensCol = () => db.collection("device_tokens");
  const adminNotificationsCol = () => db.collection("admin_notifications");
  const dispatchLogsCol = () => db.collection("notification_dispatch_logs");

  async function isAdminOnlineNotificationEnabled() {
    try {
      const snap = await settingsDoc().get();
      if (!snap.exists) return true;
      return snap.get("adminOnlineNotificationEnabled") !== false;
    } catch (_) {
      return true;
    }
  }

  async function isAdminPrefEnabled(prefKey) {
    if (!prefKey) return true;
    try {
      const snap = await settingsDoc().get();
      if (!snap.exists) return true;
      const prefs = snap.get("adminNotificationPrefs");
      if (!prefs || typeof prefs !== "object") return true;
      if (Object.prototype.hasOwnProperty.call(prefs, prefKey)) {
        return prefs[prefKey] !== false;
      }
      return true;
    } catch (_) {
      return true;
    }
  }

  function formatTxDateTime(dateHint, nowMs) {
    const cleanDate = String(dateHint || "").trim();
    const dhakaNow = formatDhakaDateTime(nowMs);
    if (!cleanDate) return dhakaNow;
    const timePart = dhakaNow.slice(11);
    return cleanDate.length <= 10 ? `${cleanDate} ${timePart}` : cleanDate;
  }

  async function sendMulticastPush({
    tokens,
    title,
    body,
    dataPayload,
    channelId = "somiti_internet_messages_channel",
  }) {
    if (!messaging || !Array.isArray(tokens) || tokens.length === 0) {
      return { successCount: 0, failureCount: 0 };
    }

    const uniqueTokens = Array.from(new Set(tokens.map((t) => String(t || "").trim()).filter(Boolean)));
    if (uniqueTokens.length === 0) {
      return { successCount: 0, failureCount: 0 };
    }

    const stringData = {};
    Object.entries(dataPayload || {}).forEach(([k, v]) => {
      stringData[k] = String(v == null ? "" : v);
    });
    stringData.title = String(title || "");
    stringData.body = String(body || "");

    const response = await messaging.sendEachForMulticast({
      tokens: uniqueTokens,
      notification: {
        title: String(title || "").slice(0, 120),
        body: String(body || "").slice(0, 240),
      },
      data: stringData,
      android: {
        priority: "high",
        ttl: channelId === "somiti_calls_channel" ? 60000 : 86400000,
        notification: {
          channelId,
          priority: channelId === "somiti_calls_channel" ? "max" : "high",
          defaultSound: true,
        },
      },
    });

    if (response && Array.isArray(response.responses)) {
      const deadDeactivations = [];
      response.responses.forEach((resp, index) => {
        if (!resp.success && resp.error && isTokenInvalidError(resp.error.code)) {
          const badToken = uniqueTokens[index];
          deadDeactivations.push(
            Promise.all([
              deviceTokensCol().where("fcmToken", "==", badToken).get(),
              deviceTokensCol().where("token", "==", badToken).get(),
            ])
              .then(([fcmSnap, legacySnap]) => {
                const seen = new Set();
                const updates = [];
                [...fcmSnap.docs, ...legacySnap.docs].forEach((d) => {
                  if (!seen.has(d.id)) {
                    seen.add(d.id);
                    updates.push(d.ref.update({ active: false, updatedAt: serverTimestamp() }));
                  }
                });
                return Promise.all(updates);
              })
              .catch(() => {})
          );
        }
      });
      if (deadDeactivations.length > 0) {
        await Promise.all(deadDeactivations);
      }
    }

    return {
      successCount: response?.successCount || 0,
      failureCount: response?.failureCount || 0,
    };
  }

  async function hasAlreadySentOfflineSms(entityDocId) {
    const cleanDocId = String(entityDocId || "").trim();
    if (!cleanDocId || !db || typeof db.collection !== "function") return false;
    try {
      const col = db.collection("admin_alert_logs");
      if (!col || typeof col.where !== "function") return false;
      const snap = await col.where("entityDocId", "==", cleanDocId).limit(5).get();
      if (!snap || !Array.isArray(snap.docs)) return false;
      return snap.docs.some((d) => {
        const st = String(typeof d.get === "function" ? d.get("status") : d.data?.()?.status || "").toUpperCase();
        return st === "SENT_SMS" || st === "DELIVERED_SMS";
      });
    } catch (_) {
      return false;
    }
  }

  async function dispatchAdminNotification({
    eventKey,
    prefKey,
    category,
    title,
    body,
    targetType,
    targetId,
    actorName = "",
    amount = 0,
    allowDuplicate = false,
    suppressPush = false,
    extraData = {},
  }) {
    const cleanEventKey = String(eventKey || "").replace(/[^\w\-:.]/g, "_").slice(0, 140);
    if (!cleanEventKey) {
      return { skipped: true, reason: "empty_event_key" };
    }

    const nowMs = nowProvider();
    const docRef = adminNotificationsCol().doc(cleanEventKey);
    const onlineEnabled = await isAdminOnlineNotificationEnabled();
    const prefEnabled = await isAdminPrefEnabled(prefKey);
    const shouldPush = !suppressPush && onlineEnabled && prefEnabled;

    if (!allowDuplicate) {
      try {
        await docRef.create({
          notificationId: cleanEventKey,
          category: String(category || prefKey || "GENERAL"),
          prefKey: String(prefKey || ""),
          title: String(title || "").slice(0, 140),
          body: String(body || "").slice(0, 400),
          targetType: String(targetType || "DASHBOARD"),
          targetId: String(targetId || ""),
          actorName: String(actorName || "").slice(0, 100),
          amount: Number(amount || 0),
          read: Boolean(suppressPush),
          pushSent: shouldPush,
          dateKey: getTodayDateKey(nowMs),
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      } catch (err) {
        // ALREADY_EXISTS (code 6) guarantees zero duplicate pushes on retries
        if (err && (err.code === 6 || String(err.message || "").includes("ALREADY_EXISTS"))) {
          return { skipped: true, reason: "already_dispatched" };
        }
        throw err;
      }
    } else {
      await docRef.set({
        notificationId: cleanEventKey,
        category: String(category || prefKey || "GENERAL"),
        prefKey: String(prefKey || ""),
        title: String(title || "").slice(0, 140),
        body: String(body || "").slice(0, 400),
        targetType: String(targetType || "DASHBOARD"),
        targetId: String(targetId || ""),
        actorName: String(actorName || "").slice(0, 100),
        amount: Number(amount || 0),
        read: Boolean(suppressPush),
        pushSent: shouldPush,
        dateKey: getTodayDateKey(nowMs),
        createdAt: serverTimestamp(),
        updatedAt: serverTimestamp(),
      });
    }

    if (!shouldPush) {
      return {
        saved: true,
        pushSent: false,
        reason: suppressPush
          ? "already_sent_via_offline_sms"
          : (onlineEnabled ? "pref_disabled" : "online_disabled"),
      };
    }

    const tokensSnap = await deviceTokensCol()
      .where("userRole", "==", "SUPER_ADMIN")
      .where("active", "==", true)
      .get();

    const tokens = tokensSnap.docs
      .map((d) => d.get("fcmToken") || d.get("token"))
      .filter(Boolean);
    const pushResult = await sendMulticastPush({
      tokens,
      title,
      body,
      dataPayload: {
        notificationCode: cleanEventKey,
        category: String(category || prefKey || "GENERAL"),
        targetType: String(targetType || "DASHBOARD"),
        targetId: String(targetId || ""),
        senderName: String(actorName || "বন্ধু মহল আস্থা সমিতি"),
        sentDateTime: formatDhakaDateTime(nowMs),
        ...extraData,
      },
    });

    return {
      saved: true,
      pushSent: true,
      tokenCount: tokens.length,
      ...pushResult,
    };
  }

  async function dispatchMemberPush({
    eventKey,
    targetUid,
    title,
    body,
    targetType = "MEMBER_PORTAL",
    targetId = "",
    category = "MEMBER_ALERT",
    extraData = {},
    channelId = "somiti_internet_messages_channel",
  }) {
    const uid = String(targetUid || "").trim();
    const cleanKey = String(eventKey || "").replace(/[^\w\-:.]/g, "_").slice(0, 140);
    if (!uid || !cleanKey) {
      return { skipped: true, reason: "missing_uid_or_key" };
    }

    try {
      await dispatchLogsCol().doc(`member_${cleanKey}`).create({
        targetUid: uid,
        category,
        createdAt: serverTimestamp(),
      });
    } catch (err) {
      if (err && (err.code === 6 || String(err.message || "").includes("ALREADY_EXISTS"))) {
        return { skipped: true, reason: "already_dispatched" };
      }
      throw err;
    }

    const tokensSnap = await deviceTokensCol()
      .where("userId", "==", uid)
      .where("active", "==", true)
      .get();

    const tokens = tokensSnap.docs
      .map((d) => d.get("fcmToken") || d.get("token"))
      .filter(Boolean);
    const pushResult = await sendMulticastPush({
      tokens,
      title,
      body,
      channelId,
      dataPayload: {
        notificationCode: cleanKey,
        category,
        targetType,
        targetId,
        senderName: "বন্ধু মহল আস্থা সমিতি",
        sentDateTime: formatDhakaDateTime(nowProvider()),
        ...extraData,
      },
    });

    return { pushSent: true, tokenCount: tokens.length, ...pushResult };
  }

  async function handleSavingsTransactionCreated(docId, data) {
    if (!data) return { skipped: true, reason: "empty_data" };
    const txType = String(data.type || "DEPOSIT").toUpperCase();
    const isWithdrawal = txType === "WITHDRAWAL";
    const typeLabel = isWithdrawal ? "উত্তোলন" : "সঞ্চয় জমা";
    const memberName = String(data.memberName || "সদস্য").trim() || "সদস্য";
    const memberCode = String(data.memberCode || "").trim();
    const amount = Number(data.amount || 0);
    const txCode = String(data.transactionCode || docId).trim() || docId;
    const dateTimeText = formatTxDateTime(data.depositDate, nowProvider());
    const memberPart = memberCode ? `${memberName} (${memberCode})` : memberName;
    const alreadySentSms = await hasAlreadySentOfflineSms(docId);

    return dispatchAdminNotification({
      eventKey: `savings_tx_${docId}`,
      prefKey: isWithdrawal ? "savingsWithdrawal" : "savingsDeposit",
      category: isWithdrawal ? "SAVINGS_WITHDRAWAL" : "SAVINGS_DEPOSIT",
      title: isWithdrawal ? "নতুন সঞ্চয় উত্তোলন" : "নতুন সঞ্চয় জমা",
      body: `সদস্য: ${memberPart} • ধরন: ${typeLabel} • পরিমাণ: ৳${formatBdCurrency(amount)} • TX: ${txCode} • সময়: ${dateTimeText}`,
      targetType: "SAVINGS",
      targetId: docId,
      actorName: memberName,
      amount,
      suppressPush: alreadySentSms,
      extraData: {
        transactionId: txCode,
        memberCode,
        transactionType: isWithdrawal ? "WITHDRAWAL" : "DEPOSIT",
        dateTime: dateTimeText,
      },
    });
  }

  async function handleLoanCreated(docId, data) {
    if (!data) return { skipped: true, reason: "empty_data" };
    const memberName = String(data.memberName || "সদস্য").trim() || "সদস্য";
    const memberCode = String(data.memberCode || "").trim();
    const amount = Number(data.principalAmount || 0);
    const loanCode = String(data.loanCode || docId).trim() || docId;
    const status = String(data.status || "PENDING").toUpperCase();
    const dateTimeText = formatTxDateTime(data.disbursementDate || data.applicationDate, nowProvider());
    const memberPart = memberCode ? `${memberName} (${memberCode})` : memberName;
    const alreadySentSms = await hasAlreadySentOfflineSms(docId);

    return dispatchAdminNotification({
      eventKey: `loan_created_${docId}`,
      prefKey: "loanApplication",
      category: "LOAN_APPLICATION",
      title: status === "PENDING" ? "নতুন ঋণের আবেদন" : "নতুন ঋণ লেনদেন",
      body: `সদস্য: ${memberPart} • ধরন: ঋণ • পরিমাণ: ৳${formatBdCurrency(amount)} • TX: ${loanCode} • সময়: ${dateTimeText}`,
      targetType: "LOAN",
      targetId: docId,
      actorName: memberName,
      amount,
      suppressPush: alreadySentSms,
      extraData: {
        transactionId: loanCode,
        memberCode,
        transactionType: "LOAN",
        loanStatus: status,
        dateTime: dateTimeText,
      },
    });
  }

  async function handleMediaCommentCreated(docId, data) {
    if (!data) return { skipped: true };
    const authorName = data.authorName || "সদস্য";
    const parentId = String(data.parentCommentId || "").trim();
    const isReply = parentId.length > 0;
    const textPreview = String(data.text || "").trim().slice(0, 90);
    return dispatchAdminNotification({
      eventKey: `media_comment_${docId}`,
      prefKey: isReply ? "mediaReply" : "mediaComment",
      category: isReply ? "MEDIA_REPLY" : "MEDIA_COMMENT",
      title: isReply ? "মিডিয়া কমেন্টে নতুন রিপ্লাই" : "নতুন ছবি/মিডিয়া কমেন্ট",
      body: isReply
        ? `${authorName} একটি কমেন্টে রিপ্লাই দিয়েছেন: "${textPreview}"`
        : `${authorName} একটি মিডিয়া পোস্টে কমেন্ট করেছেন: "${textPreview}"`,
      targetType: "MEDIA_COMMENT",
      targetId: String(data.mediaId || docId),
      actorName: authorName,
    });
  }

  async function handleMemberApplicationCreated(docId, data) {
    if (!data) return { skipped: true };
    const applicantName = data.fullName || "নতুন আবেদনকারী";
    const identifier = data.username || data.normalizedUsername || data.normalizedPhone || data.phone || "";
    const idLabel = identifier ? ` (${identifier})` : "";
    return dispatchAdminNotification({
      eventKey: `member_app_${docId}`,
      prefKey: "memberApplication",
      category: "MEMBER_APPLICATION",
      title: "নতুন সদস্য নিবন্ধন আবেদন",
      body: `${applicantName}${idLabel} সদস্য হওয়ার আবেদন জমা দিয়েছেন।`,
      targetType: "MEMBER_APPLICATION",
      targetId: docId,
      actorName: applicantName,
    });
  }

  async function handlePaymentCreated(docId, data) {
    if (!data) return { skipped: true };
    const memberName = data.memberName || "সদস্য";
    const amount = Number(data.amount || 0);
    const provider = data.provider || "ONLINE";
    if (data.status === "SUCCESS") {
      return handlePaymentSucceeded(docId, data);
    }
    return dispatchAdminNotification({
      eventKey: `pay_req_${docId}`,
      prefKey: "savingsPaymentRequest",
      category: "SAVINGS_PAYMENT_REQUEST",
      title: "নতুন সঞ্চয় জমার পেমেন্ট অনুরোধ",
      body: `${memberName} ${provider} মাধ্যমে ৳${formatBdCurrency(amount)} সঞ্চয় জমার অনুরোধ করেছেন।`,
      targetType: "PAYMENT",
      targetId: docId,
      actorName: memberName,
      amount,
    });
  }

  async function handlePaymentSucceeded(docId, data) {
    if (!data || data.status !== "SUCCESS") return { skipped: true };
    const memberName = data.memberName || "সদস্য";
    const amount = Number(data.amount || 0);
    const provider = data.provider || "ONLINE";
    const txId = data.transactionId || docId;

    const adminRes = await dispatchAdminNotification({
      eventKey: `pay_success_${docId}`,
      prefKey: "onlinePaymentSuccess",
      category: "ONLINE_PAYMENT_SUCCESS",
      title: "অনলাইন পেমেন্ট সম্পন্ন হয়েছে",
      body: `${memberName}-এর ৳${formatBdCurrency(amount)} (${provider}, TX: ${txId}) সঞ্চয় পেমেন্ট সফল হয়েছে।`,
      targetType: "PAYMENT",
      targetId: docId,
      actorName: memberName,
      amount,
    });

    if (data.memberUserId) {
      await dispatchMemberPush({
        eventKey: `member_pay_ok_${docId}`,
        targetUid: data.memberUserId,
        title: "সঞ্চয় জমা সফল হয়েছে",
        body: `আপনার সঞ্চয় জমা সফল হয়েছে। আপনার সঞ্চয় হিসাবে ${formatBdCurrency(amount)} টাকা যুক্ত হয়েছে।`,
        targetType: "ONLINE_DEPOSIT",
        targetId: docId,
        category: "SAVINGS_DEPOSIT_SUCCESS",
      });
    }

    return adminRes;
  }

  async function handleMemberRequestCreated(docId, data) {
    if (!data) return { skipped: true };
    const memberName = data.memberName || "সদস্য";
    const reqType = String(data.requestType || "OTHER").toUpperCase();
    const isComplaint = reqType === "OTHER" || reqType === "COMPLAINT" || reqType === "SUPPORT";
    const amount = Number(data.amount || 0);
    const notePreview = String(data.note || "").trim().slice(0, 80);

    return dispatchAdminNotification({
      eventKey: `member_req_${docId}`,
      prefKey: isComplaint ? "complaintOrMessage" : "otherRequests",
      category: isComplaint ? "COMPLAINT_MESSAGE" : "OTHER_REQUEST",
      title: isComplaint ? "নতুন অভিযোগ বা সহায়তা বার্তা" : "নতুন সদস্য অনুরোধ এসেছে",
      body: isComplaint
        ? `${memberName} একটি বার্তা/অভিযোগ পাঠিয়েছেন${notePreview ? `: "${notePreview}"` : "।"}`
        : `${memberName} (${reqType}) ৳${formatBdCurrency(amount)} অনুরোধ জমা দিয়েছেন।`,
      targetType: "MEMBER_REQUEST",
      targetId: docId,
      actorName: memberName,
      amount,
    });
  }

  async function handlePasswordResetCreated(docId, data) {
    if (!data) return { skipped: true };
    const fullName = data.fullName || data.username || data.phone || "সদস্য";
    const identifier = data.username || data.normalizedUsername || data.normalizedPhone || data.phone || "";
    const idLabel = identifier ? ` (${identifier})` : "";
    return dispatchAdminNotification({
      eventKey: `pw_reset_${docId}`,
      prefKey: "otherRequests",
      category: "PASSWORD_RESET_REQUEST",
      title: "নতুন পাসওয়ার্ড রিসেট অনুরোধ",
      body: `${fullName}${idLabel} পাসওয়ার্ড রিসেটের অনুরোধ পাঠিয়েছেন।`,
      targetType: "PASSWORD_RESET",
      targetId: docId,
      actorName: fullName,
    });
  }

  async function handleMemberProfileUpdated(docId, beforeData, afterData) {
    if (!beforeData || !afterData) return { skipped: true };
    const trackedProfileFields = [
      "name",
      "phone",
      "address",
      "presentAddress",
      "permanentAddress",
      "occupation",
      "nid",
      "dateOfBirth",
      "fatherOrHusbandName",
      "motherName",
      "nomineeName",
      "photoDataUri",
      "policyNumber",
    ];
    const changedFields = trackedProfileFields.filter(
      (field) => String(beforeData[field] || "") !== String(afterData[field] || "")
    );
    if (changedFields.length === 0) {
      return { skipped: true, reason: "no_profile_field_changed" };
    }
    // Skip pure balance updates triggered alongside anything else if role is SUPER_ADMIN changing own system fields without personal change
    const memberName = afterData.name || beforeData.name || "সদস্য";
    const versionStamp = afterData.updatedAt && typeof afterData.updatedAt.toMillis === "function"
      ? afterData.updatedAt.toMillis()
      : Math.floor(nowProvider() / 5000);

    return dispatchAdminNotification({
      eventKey: `member_profile_${docId}_${versionStamp}`,
      prefKey: "memberProfileUpdate",
      category: "MEMBER_PROFILE_UPDATE",
      title: "সদস্যের প্রোফাইল তথ্য হালনাগাদ",
      body: `${memberName} গুরুত্বপূর্ণ প্রোফাইল তথ্য (${changedFields.slice(0, 3).join(", ")}) পরিবর্তন করেছেন।`,
      targetType: "MEMBER",
      targetId: docId,
      actorName: memberName,
    });
  }

  async function handleFdrOfferInterestCreated(docId, data) {
    if (!data) return { skipped: true };
    const memberName = data.memberName || "সদস্য";
    const offerTitle = data.offerTitle || "FDR অফার";
    const intendedAmount = Number(data.intendedDepositAmount || 0);
    const amountPart = intendedAmount > 0 ? ` (প্রস্তাবিত জমা: ৳${formatBdCurrency(intendedAmount)})` : "";
    return dispatchAdminNotification({
      eventKey: `fdr_offer_interest_${docId}`,
      prefKey: "fdrOfferInterest",
      category: "FDR_OFFER_INTEREST",
      title: "নতুন FDR অফার আগ্রহ অনুরোধ",
      body: `${memberName} '${offerTitle}' অফারে FDR নিতে আগ্রহ প্রকাশ করেছেন${amountPart}।`,
      targetType: "FDR_OFFER",
      targetId: String(data.offerId || docId),
      actorName: memberName,
      amount: intendedAmount,
    });
  }

  async function handleDirectMessageCreated(docId, data) {
    if (!data) return { skipped: true };
    const senderRole = String(data.senderRole || "").toUpperCase();
    const preview = String(data.text || "").trim().slice(0, 120);
    const threadId = String(data.memberId || data.threadId || docId);

    if (senderRole === "MEMBER") {
      const memberName = data.memberName || data.senderName || "সদস্য";
      return dispatchAdminNotification({
        eventKey: `direct_msg_admin_${docId}`,
        prefKey: "directMessage",
        category: "DIRECT_MESSAGE",
        title: `নতুন মেসেজ: ${memberName}`,
        body: preview || "সদস্য আপনাকে একটি সরাসরি মেসেজ পাঠিয়েছেন।",
        targetType: "DIRECT_CHAT",
        targetId: threadId,
        actorName: memberName,
      });
    }

    if (senderRole === "ADMIN" && data.memberUserId) {
      return dispatchMemberPush({
        eventKey: `direct_msg_member_${docId}`,
        targetUid: String(data.memberUserId),
        title: "এডমিনের নতুন মেসেজ",
        body: preview || "এডমিন আপনাকে একটি নতুন মেসেজ পাঠিয়েছেন।",
        targetType: "DIRECT_CHAT",
        targetId: threadId,
        category: "DIRECT_MESSAGE",
      });
    }

    return { skipped: true, reason: "no_target" };
  }

  async function handleCallSessionCreated(docId, data) {
    if (!data || String(data.status || "").toUpperCase() !== "RINGING") {
      return { skipped: true, reason: "not_ringing" };
    }
    const callType = String(data.callType || "AUDIO").toUpperCase() === "VIDEO" ? "VIDEO" : "AUDIO";
    const callTypeBn = callType === "VIDEO" ? "অনলাইন ভিডিও কল" : "অনলাইন অডিও কল";
    const calleeRole = String(data.calleeRole || "").toUpperCase();
    const callerName = String(data.callerName || data.memberName || "ব্যবহারকারী");
    const memberCode = String(data.memberCode || "");

    if (calleeRole === "SUPER_ADMIN") {
      const tokensSnap = await deviceTokensCol()
        .where("userRole", "==", "SUPER_ADMIN")
        .where("active", "==", true)
        .get();
      const tokens = tokensSnap.docs
        .map((d) => d.get("fcmToken") || d.get("token"))
        .filter(Boolean);
      const idSuffix = memberCode ? ` (${memberCode})` : "";
      const pushRes = await sendMulticastPush({
        tokens,
        title: `ইনকামিং ${callTypeBn}`,
        body: `${callerName}${idSuffix} আপনাকে কল করছেন। রিসিভ করতে ট্যাপ করুন।`,
        channelId: "somiti_calls_channel",
        dataPayload: {
          notificationCode: `incoming_call_${docId}`,
          category: "INCOMING_CALL",
          targetType: "INCOMING_CALL",
          targetId: docId,
          callType,
          callerName,
          callerMemberCode: memberCode,
          memberId: String(data.memberId || ""),
          senderName: callerName,
          sentDateTime: formatDhakaDateTime(nowProvider()),
        },
      });
      return { pushSent: true, targetRole: "SUPER_ADMIN", tokenCount: tokens.length, ...pushRes };
    }

    if (calleeRole === "MEMBER" && data.memberUserId) {
      return dispatchMemberPush({
        eventKey: `incoming_call_member_${docId}`,
        targetUid: String(data.memberUserId),
        title: `ইনকামিং ${callTypeBn}`,
        body: `${callerName} আপনাকে কল করছেন। রিসিভ করতে ট্যাপ করুন।`,
        targetType: "INCOMING_CALL",
        targetId: docId,
        category: "INCOMING_CALL",
        channelId: "somiti_calls_channel",
        extraData: {
          callType,
          callerName,
          callerMemberCode: memberCode,
          memberId: String(data.memberId || ""),
        },
      });
    }

    return { skipped: true, reason: "no_callee" };
  }

  async function handleCallSessionUpdated(docId, beforeData, afterData) {
    if (!beforeData || !afterData) return { skipped: true };
    const prevStatus = String(beforeData.status || "").toUpperCase();
    const nextStatus = String(afterData.status || "").toUpperCase();
    if (prevStatus === nextStatus || nextStatus !== "MISSED") {
      return { skipped: true, reason: "not_missed_transition" };
    }

    const callType = String(afterData.callType || "AUDIO").toUpperCase() === "VIDEO" ? "VIDEO" : "AUDIO";
    const callTypeBn = callType === "VIDEO" ? "ভিডিও কল" : "অডিও কল";
    const calleeRole = String(afterData.calleeRole || "").toUpperCase();
    const callerName = String(afterData.callerName || afterData.memberName || "ব্যবহারকারী");
    const memberCode = String(afterData.memberCode || "");
    const idSuffix = memberCode ? ` (${memberCode})` : "";

    if (calleeRole === "SUPER_ADMIN") {
      return dispatchAdminNotification({
        eventKey: `missed_call_admin_${docId}`,
        prefKey: "missedCall",
        category: "MISSED_CALL",
        title: `মিসড ${callTypeBn}`,
        body: `${callerName}${idSuffix}-এর একটি ${callTypeBn} মিস হয়েছে।`,
        targetType: "CALL_HISTORY",
        targetId: docId,
        actorName: callerName,
      });
    }

    if (calleeRole === "MEMBER" && afterData.memberUserId) {
      const targetUid = String(afterData.memberUserId);
      const notifCode = `MISSED-CALL-${docId}`;
      const nowStr = formatDhakaDateTime(nowProvider());
      try {
        await db.collection("user_notifications").doc(notifCode).set({
          notificationCode: notifCode,
          messageId: docId,
          recipientUserId: targetUid,
          recipientMemberId: String(afterData.memberId || targetUid),
          recipientMemberCode: memberCode,
          recipientName: String(afterData.memberName || "সদস্য"),
          title: `মিসড ${callTypeBn}`,
          body: `${callerName} আপনাকে একটি ${callTypeBn} করেছিলেন।`,
          preview: `${callerName}-এর মিসড ${callTypeBn}`,
          attachmentName: "",
          attachmentDataUri: "",
          senderId: String(afterData.callerUid || "ADMIN"),
          senderName: callerName,
          targetType: "INDIVIDUAL",
          deliveryMode: "INTERNET_ONLY",
          read: false,
          readAtDateTime: "",
          sentDateTime: nowStr,
          createdAt: serverTimestamp(),
          updatedAt: serverTimestamp(),
        });
      } catch (_) {}

      return dispatchMemberPush({
        eventKey: `missed_call_member_${docId}`,
        targetUid,
        title: `মিসড ${callTypeBn}`,
        body: `${callerName} আপনাকে একটি ${callTypeBn} করেছিলেন।`,
        targetType: "CALL_HISTORY",
        targetId: docId,
        category: "MISSED_CALL",
        extraData: { callType },
      });
    }

    return { skipped: true, reason: "no_missed_target" };
  }

  return {
    isAdminOnlineNotificationEnabled,
    isAdminPrefEnabled,
    dispatchAdminNotification,
    dispatchMemberPush,
    handleSavingsTransactionCreated,
    handleLoanCreated,
    handleMediaCommentCreated,
    handleMemberApplicationCreated,
    handlePaymentCreated,
    handlePaymentSucceeded,
    handleMemberRequestCreated,
    handlePasswordResetCreated,
    handleMemberProfileUpdated,
    handleFdrOfferInterestCreated,
    handleDirectMessageCreated,
    handleCallSessionCreated,
    handleCallSessionUpdated,
  };
}

module.exports = {
  formatBdCurrency,
  getTodayDateKey,
  createNotificationService,
};
