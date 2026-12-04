import {
  jsonResponse,
  normalizeIdentity,
  shamsiAddDaysStr,
  bytesToHex,
  timingSafeEqualStr,
  getStorage,
  accountKey,
  upsertIndexEntry
} from "./auth.js";
import {
  SUBSCRIPTION_PLANS,
  orderKey,
  invoiceMapKey,
  userPendingOrderKey,
  planLatestPendingKey,
  getShopId,
  activateAccountSubscription
} from "./payment.js";

const MAX_WEBHOOK_AGE_SECONDS = 300;
const ALLOWED_CURRENCIES = new Set(["USD", "USDT", "USDC", "USD-T", "USDD"]);

function eventKey(eventId) {
  return `blupay_event:${eventId}`;
}

function parseTimestampToSeconds(rawTimestamp) {
  const str = String(rawTimestamp || "").trim();
  if (!str) return null;
  if (/^\d+$/.test(str)) {
    const num = Number(str);
    if (!Number.isFinite(num)) return null;
    return num > 1_000_000_000_000 ? Math.floor(num / 1000) : num;
  }
  const parsedMs = Date.parse(str);
  if (!Number.isFinite(parsedMs)) return null;
  return Math.floor(parsedMs / 1000);
}

async function computeHmacHex(algorithm, secret, message) {
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(String(secret)),
    { name: "HMAC", hash: algorithm },
    false,
    ["sign"]
  );
  const sig = new Uint8Array(
    await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(String(message)))
  );
  return bytesToHex(sig);
}

function normalizeSignatureCandidate(rawHeader) {
  const raw = String(rawHeader || "").trim();
  if (!raw) return null;
  const lower = raw.toLowerCase();
  if (lower.startsWith("sha256=")) {
    return { algo: "SHA-256", hex: lower.slice(7).trim() };
  }
  if (lower.startsWith("sha512=")) {
    return { algo: "SHA-512", hex: lower.slice(7).trim() };
  }
  if (/^[0-9a-f]{128}$/i.test(lower)) {
    return { algo: "SHA-512", hex: lower };
  }
  if (/^[0-9a-f]{64}$/i.test(lower)) {
    return { algo: "SHA-256", hex: lower };
  }
  return null;
}

async function verifyBluPaySignature(rawBody, timestampHeader, signatureHeader, secret, nowMs = Date.now()) {
  const parsedSig = normalizeSignatureCandidate(signatureHeader);
  const tsSeconds = parseTimestampToSeconds(timestampHeader);
  if (!parsedSig || tsSeconds === null) {
    return { ok: false, reason: "missing_headers" };
  }

  const nowSeconds = Math.floor(nowMs / 1000);
  if (Math.abs(nowSeconds - tsSeconds) > MAX_WEBHOOK_AGE_SECONDS) {
    return { ok: false, reason: "timestamp_expired" };
  }

  const tsRaw = String(timestampHeader).trim();
  const candidates = [`${tsRaw}.${rawBody}`, rawBody];
  for (const msg of candidates) {
    const expectedHex = await computeHmacHex(parsedSig.algo, secret, msg);
    if (timingSafeEqualStr(parsedSig.hex, expectedHex)) {
      return { ok: true };
    }
  }
  return { ok: false, reason: "signature_mismatch" };
}

function isConfirmedPaidEvent(eventType, statusRaw) {
  const ev = String(eventType || "").trim().toLowerCase();
  const st = String(statusRaw || "").trim().toLowerCase();
  const negativeStates = ["failed", "expired", "canceled", "cancelled", "refunded", "pending", "unpaid", "created"];
  if (negativeStates.includes(st)) return false;

  const paidStatuses = new Set(["paid", "completed", "confirmed", "succeeded", "success", "settled"]);
  const paidEvents = new Set([
    "invoice.paid",
    "invoice.completed",
    "invoice.settled",
    "payment.paid",
    "payment.succeeded",
    "payment.completed",
    "pos.paid",
    "pos.payment.succeeded",
    "pos.completed"
  ]);
  return paidStatuses.has(st) || paidEvents.has(ev);
}

function parsePaidAmountUsd(data, event) {
  const candidates = [
    data?.paid_amount,
    data?.fiat_amount,
    data?.amount,
    data?.total,
    data?.price_amount,
    event?.amount
  ];
  for (const val of candidates) {
    if (val === undefined || val === null || val === "") continue;
    const num = Number.parseFloat(String(val));
    if (Number.isFinite(num) && num > 0) return num;
  }
  return 0;
}

export async function onRequestGet(context) {
  return jsonResponse(context.request, {
    ok: true,
    service: "quotepro-blupay-webhook",
    configured: Boolean(String(context.env?.BLUPAY_WEBHOOK_SECRET || "").trim()),
    shopId: getShopId(context.env)
  });
}

export async function onRequestPost(context) {
  const request = context.request;
  try {
    const storage = await getStorage(context.env);
    if (!storage) {
      return jsonResponse(
        request,
        { ok: false, code: "storage_not_configured", error: "QUOTEPRO_KV متصل نیست." },
        503
      );
    }

    const webhookSecret = String(context.env?.BLUPAY_WEBHOOK_SECRET || "").trim();
    if (!webhookSecret) {
      return jsonResponse(
        request,
        { ok: false, code: "webhook_secret_missing", error: "BLUPAY_WEBHOOK_SECRET در سرور تنظیم نشده است." },
        503
      );
    }

    const rawBody = await request.text();
    const signatureHeader =
      request.headers.get("X-BluPay-Signature") ||
      request.headers.get("x-blupay-signature") ||
      request.headers.get("x-webhook-signature") ||
      "";
    const timestampHeader =
      request.headers.get("X-BluPay-Timestamp") ||
      request.headers.get("x-blupay-timestamp") ||
      request.headers.get("x-webhook-timestamp") ||
      "";

    const nowMs = Date.now();
    const sigCheck = await verifyBluPaySignature(rawBody, timestampHeader, signatureHeader, webhookSecret, nowMs);
    if (!sigCheck.ok) {
      return jsonResponse(
        request,
        { ok: false, error: "امضای وب‌هوک نامعتبر یا منقضی است.", reason: sigCheck.reason },
        401
      );
    }

    let event;
    try {
      event = JSON.parse(rawBody);
    } catch (_) {
      return jsonResponse(request, { ok: false, error: "بدنه JSON وب‌هوک معتبر نیست." }, 400);
    }

    const data = event?.data?.object || event?.data?.invoice || event?.data || event?.invoice || event?.payment || event;
    const eventType = String(event?.event || event?.type || event?.event_type || data?.event || "");
    const statusRaw = String(data?.status || event?.status || "");
    const eventId = String(
      request.headers.get("X-BluPay-Event-Id") ||
      request.headers.get("x-blupay-event-id") ||
      event?.event_id ||
      event?.id ||
      `${data?.id || data?.invoice_id || data?.order_id || "evt"}:${eventType || statusRaw}`
    ).trim();

    if (eventId) {
      const seen = await storage.getJson(eventKey(eventId));
      if (seen) {
        return jsonResponse(request, { ok: true, duplicate: true, eventId });
      }
    }

    const expectedShopId = getShopId(context.env);
    const incomingShopId = String(data?.shop_id || data?.shopId || event?.shop_id || event?.shopId || "").trim();
    if (incomingShopId && incomingShopId !== expectedShopId) {
      return jsonResponse(request, { ok: false, error: "شناسه فروشگاه وب‌هوک با این سیستم مطابقت ندارد." }, 403);
    }

    if (!isConfirmedPaidEvent(eventType, statusRaw)) {
      return jsonResponse(request, { ok: true, ignored: true, reason: "event_not_paid_status" });
    }

    const currency = String(data?.currency || data?.fiat_currency || event?.currency || "USD").trim().toUpperCase();
    if (!ALLOWED_CURRENCIES.has(currency)) {
      return jsonResponse(request, { ok: true, ignored: true, reason: "unsupported_currency" });
    }

    const paidAmount = parsePaidAmountUsd(data, event);
    if (!Number.isFinite(paidAmount) || paidAmount < 0.66) {
      return jsonResponse(request, { ok: true, ignored: true, reason: "amount_below_minimum" });
    }

    const metadata = (data?.metadata && typeof data.metadata === "object")
      ? data.metadata
      : (event?.metadata && typeof event.metadata === "object" ? event.metadata : {});

    let orderId = String(
      data?.order_id ||
      data?.orderId ||
      metadata?.order_id ||
      metadata?.orderId ||
      event?.order_id ||
      data?.external_id ||
      data?.reference ||
      ""
    ).trim();
    const invoiceId = String(data?.invoice_id || data?.invoiceId || data?.id || event?.invoice_id || "").trim();

    if (!orderId && invoiceId) {
      const invMap = await storage.getJson(invoiceMapKey(invoiceId));
      if (invMap?.orderId) orderId = String(invMap.orderId);
    }

    let order = orderId ? await storage.getJson(orderKey(orderId)) : null;
    let targetIdentity = order?.identity || normalizeIdentity(metadata?.identity || "");

    if (!targetIdentity) {
      const emailCandidate = normalizeIdentity(
        data?.payer_email || data?.customer_email || data?.email || metadata?.email || event?.email || ""
      );
      if (emailCandidate) {
        targetIdentity = emailCandidate;
        if (!order) {
          const pending = await storage.getJson(userPendingOrderKey(emailCandidate));
          if (pending?.orderId) {
            order = await storage.getJson(orderKey(pending.orderId));
            orderId = pending.orderId;
          }
        }
      }
    }

    if (!targetIdentity) {
      const prelimPlan = paidAmount >= SUBSCRIPTION_PLANS.YEARLY.amountNum - 0.01
        ? SUBSCRIPTION_PLANS.YEARLY
        : paidAmount >= SUBSCRIPTION_PLANS.MONTHLY.amountNum - 0.01
          ? SUBSCRIPTION_PLANS.MONTHLY
          : null;
      if (prelimPlan) {
        const latestPlanPending = await storage.getJson(planLatestPendingKey(prelimPlan.plan));
        if (
          latestPlanPending?.identity &&
          latestPlanPending?.orderId &&
          nowMs - Number(latestPlanPending.createdAtMillis || 0) <= 30 * 60 * 1000
        ) {
          targetIdentity = latestPlanPending.identity;
          orderId = latestPlanPending.orderId;
          order = await storage.getJson(orderKey(orderId));
        }
      }
    }

    if (!targetIdentity) {
      return jsonResponse(request, { ok: false, error: "کاربر یا سفارش مرتبط با پرداخت شناسایی نشد." }, 422);
    }

    const account = await storage.getJson(accountKey(targetIdentity));
    if (!account) {
      return jsonResponse(request, { ok: false, error: "حساب کاربری مقصد در سیستم یافت نشد." }, 404);
    }

    let resolvedPlanDef = null;
    if (paidAmount >= SUBSCRIPTION_PLANS.YEARLY.amountNum - 0.01) {
      resolvedPlanDef = SUBSCRIPTION_PLANS.YEARLY;
    } else if (paidAmount >= SUBSCRIPTION_PLANS.MONTHLY.amountNum - 0.01) {
      if (order && order.plan === "YEARLY") {
        return jsonResponse(request, { ok: true, ignored: true, reason: "partial_payment_for_yearly" });
      }
      resolvedPlanDef = SUBSCRIPTION_PLANS.MONTHLY;
    }

    if (!resolvedPlanDef) {
      return jsonResponse(request, { ok: true, ignored: true, reason: "amount_mismatch" });
    }

    if (order) {
      order.status = "PAID";
      order.paidAtMillis = nowMs;
      order.paidAmountUsd = paidAmount.toFixed(2);
      order.blupayInvoiceId = invoiceId || order.blupayInvoiceId;
      await storage.putJson(orderKey(order.orderId), order);
    }

    await activateAccountSubscription(
      storage,
      account,
      resolvedPlanDef,
      {
        orderId: orderId || invoiceId || eventId,
        amountUsd: paidAmount.toFixed(2)
      },
      nowMs
    );

    if (eventId) {
      await storage.putJson(eventKey(eventId), {
        eventId,
        orderId: orderId || null,
        invoiceId: invoiceId || null,
        identity: account.identity,
        plan: resolvedPlanDef.plan,
        amountUsd: paidAmount.toFixed(2),
        processedAtMillis: nowMs
      });
    }

    return jsonResponse(request, {
      ok: true,
      activated: true,
      plan: resolvedPlanDef.plan,
      identity: account.identity,
      planStartedAtMillis: account.subscription?.planStartedAtMillis || nowMs,
      planExpiresAtMillis: account.subscription?.planExpiresAtMillis || null,
      planExpiryShamsi: shamsiAddDaysStr(resolvedPlanDef.durationDays, nowMs)
    });
  } catch (err) {
    return jsonResponse(request, { ok: false, error: "خطا در پردازش وب‌هوک BluPay." }, 500);
  }
}

export { verifyBluPaySignature };
