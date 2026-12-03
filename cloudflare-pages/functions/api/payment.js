import {
  PLAN_DURATION_MS,
  jsonResponse,
  corsHeaders,
  normalizeIdentity,
  shamsiAddDaysStr,
  bytesToHex,
  getStorage,
  getHmacSecret,
  verifyToken,
  accountKey,
  toClientWorkspace,
  upsertIndexEntry,
  expireSubscriptionIfNeeded
} from "./auth.js";

const DEFAULT_BLUPAY_SHOP_ID = "d026a061-2936-4e72-95ae-8dd43acc4711";

const SUBSCRIPTION_PLANS = {
  MONTHLY: {
    plan: "MONTHLY",
    amountUsd: "0.67",
    amountNum: 0.67,
    durationDays: 30,
    titleFa: "اشتراک ماهانه QuotePro"
  },
  YEARLY: {
    plan: "YEARLY",
    amountUsd: "5.00",
    amountNum: 5.0,
    durationDays: 365,
    titleFa: "اشتراک سالانه QuotePro"
  }
};

function orderKey(orderId) {
  return `payment_order:${orderId}`;
}

function invoiceMapKey(invoiceId) {
  return `payment_invoice:${invoiceId}`;
}

function userPendingOrderKey(identity) {
  return `payment_pending_user:${identity}`;
}

function getShopId(env) {
  return String(env?.BLUPAY_SHOP_ID || DEFAULT_BLUPAY_SHOP_ID).trim() || DEFAULT_BLUPAY_SHOP_ID;
}

function buildPosCheckoutUrl(env, shopId, planDef, orderId, originUrl, phoneOrEmail) {
  const baseRaw = String(env?.BLUPAY_POS_URL || "").trim() || `https://blupay.me/pos/${encodeURIComponent(shopId)}`;
  const url = new URL(baseRaw);
  url.searchParams.set("amount", planDef.amountUsd);
  url.searchParams.set("currency", "USD");
  url.searchParams.set("order_id", orderId);
  url.searchParams.set("description", `${planDef.titleFa} (${orderId})`);
  url.searchParams.set("return_url", `${originUrl}/?payment_order=${encodeURIComponent(orderId)}`);
  url.searchParams.set("callback_url", `${originUrl}/api/blupay-webhook`);
  const cleanContact = String(phoneOrEmail || "").trim();
  if (cleanContact.includes("@")) {
    url.searchParams.set("email", cleanContact);
  }
  return url.toString();
}

async function activateAccountSubscription(storage, account, planDef, paymentMeta, nowMs = Date.now()) {
  const durationMs = PLAN_DURATION_MS[planDef.plan] || (planDef.durationDays * 24 * 60 * 60 * 1000);
  account.subscription = account.subscription || {
    plan: "FREE",
    dailyFreeLimit: 1,
    finalizedToday: 0
  };
  account.subscription.plan = planDef.plan;
  account.subscription.planStartedAtMillis = nowMs;
  account.subscription.planExpiresAtMillis = nowMs + durationMs;
  account.subscription.planExpiryShamsi = shamsiAddDaysStr(planDef.durationDays, nowMs);
  account.subscription.lastPaymentOrderId = paymentMeta.orderId || "";
  account.subscription.lastPaymentAmountUsd = paymentMeta.amountUsd || planDef.amountUsd;
  account.subscription.lastPaymentGateway = "blupay";
  account.subscription.paidAtMillis = nowMs;
  delete account.subscription.lastExpiredPlan;
  delete account.subscription.expiredAtMillis;
  await storage.putJson(accountKey(account.identity), account);
  await storage.del(userPendingOrderKey(account.identity));
  await upsertIndexEntry(storage, account);
  return account;
}

function isBluPayPaidStatus(rawStatus) {
  const s = String(rawStatus || "").trim().toLowerCase();
  return ["paid", "completed", "confirmed", "succeeded", "success", "settled"].includes(s);
}

export async function onRequestOptions(context) {
  return new Response(null, { status: 204, headers: corsHeaders(context.request) });
}

export async function onRequestPost(context) {
  const request = context.request;
  try {
    const body = await request.json().catch(() => null);
    if (!body || typeof body !== "object") {
      return jsonResponse(request, { ok: false, error: "درخواست نامعتبر است." }, 400);
    }

    const action = String(body.action || "").trim();
    const originUrl = new URL(request.url).origin;
    const shopId = getShopId(context.env);

    if (action === "config") {
      return jsonResponse(request, {
        ok: true,
        gateway: "blupay",
        shopId,
        currency: "USD",
        plans: {
          MONTHLY: SUBSCRIPTION_PLANS.MONTHLY.amountUsd,
          YEARLY: SUBSCRIPTION_PLANS.YEARLY.amountUsd
        },
        webhookUrl: `${originUrl}/api/blupay-webhook`
      });
    }

    const storage = await getStorage(context.env);
    if (!storage) {
      return jsonResponse(
        request,
        {
          ok: false,
          code: "storage_not_configured",
          error: "سرویس ذخیره‌سازی ابری (QUOTEPRO_KV) متصل نشده است."
        },
        503
      );
    }

    const nowMs = Date.now();
    const secret = await getHmacSecret(context.env, storage);
    const authHeader = String(request.headers.get("Authorization") || "");
    const bearer = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : String(body.token || "").trim();
    const claims = await verifyToken(bearer, secret, nowMs);
    if (!claims) {
      return jsonResponse(
        request,
        { ok: false, code: "unauthorized", error: "نشست کاربری نامعتبر یا منقضی است. لطفاً مجدداً وارد شوید." },
        401
      );
    }

    const account = await storage.getJson(accountKey(claims.idn));
    if (!account || account.userId !== claims.uid) {
      return jsonResponse(request, { ok: false, error: "حساب کاربری یافت نشد." }, 404);
    }

    if (action === "create_checkout") {
      const requestedPlan = String(body.plan || "").trim().toUpperCase();
      const planDef = SUBSCRIPTION_PLANS[requestedPlan];
      if (!planDef) {
        return jsonResponse(request, { ok: false, error: "طرح اشتراک انتخابی معتبر نیست." }, 400);
      }

      const orderId = `qp_ord_${nowMs}_${bytesToHex(crypto.getRandomValues(new Uint8Array(4)))}`;
      let checkoutUrl = buildPosCheckoutUrl(context.env, shopId, planDef, orderId, originUrl, account.phoneOrEmail);
      let invoiceId = null;
      let mode = "pos";

      const apiKey = String(context.env?.BLUPAY_API_KEY || "").trim();
      if (apiKey) {
        try {
          const invoiceRes = await fetch("https://blupay.me/api/v1/invoices", {
            method: "POST",
            headers: {
              "Content-Type": "application/json",
              "Authorization": `Bearer ${apiKey}`
            },
            body: JSON.stringify({
              shop_id: shopId,
              amount: planDef.amountUsd,
              currency: "USD",
              order_id: orderId,
              description: `${planDef.titleFa} (${account.phoneOrEmail})`,
              callback_url: `${originUrl}/api/blupay-webhook`,
              return_url: `${originUrl}/?payment_order=${encodeURIComponent(orderId)}`,
              metadata: {
                order_id: orderId,
                user_id: account.userId,
                identity: account.identity,
                plan: planDef.plan
              }
            })
          });
          if (invoiceRes.ok) {
            const invJson = await invoiceRes.json().catch(() => null);
            const invData = invJson?.data || invJson?.invoice || invJson;
            const hostedUrl = invData?.hosted_url || invData?.checkout_url || invData?.payment_url || invData?.url;
            if (typeof hostedUrl === "string" && /^https:\/\/blupay\.me\//i.test(hostedUrl)) {
              checkoutUrl = hostedUrl;
              invoiceId = invData?.id ? String(invData.id) : null;
              mode = "invoice_api";
            }
          }
        } catch (_) {
          // در صورت خطای ارتباط با API فاکتور، همان لینک POS اختصاصی شاپ استفاده می‌شود
        }
      }

      const orderRecord = {
        orderId,
        userId: account.userId,
        identity: account.identity,
        phoneOrEmail: account.phoneOrEmail,
        shopId,
        plan: planDef.plan,
        amountUsd: planDef.amountUsd,
        currency: "USD",
        status: "PENDING",
        mode,
        invoiceId,
        checkoutUrl,
        createdAtMillis: nowMs
      };
      await storage.putJson(orderKey(orderId), orderRecord);
      await storage.putJson(userPendingOrderKey(account.identity), {
        orderId,
        userId: account.userId,
        identity: account.identity,
        plan: planDef.plan,
        amountUsd: planDef.amountUsd,
        createdAtMillis: nowMs
      });
      if (invoiceId) {
        await storage.putJson(invoiceMapKey(invoiceId), { orderId });
      }

      return jsonResponse(request, {
        ok: true,
        orderId,
        plan: planDef.plan,
        amountUsd: planDef.amountUsd,
        currency: "USD",
        shopId,
        mode,
        checkoutUrl,
        webhookUrl: `${originUrl}/api/blupay-webhook`
      });
    }

    if (action === "check_order") {
      let targetOrderId = String(body.orderId || "").trim();
      if (!targetOrderId) {
        const latestPending = await storage.getJson(userPendingOrderKey(claims.idn));
        targetOrderId = String(latestPending?.orderId || "");
      }
      if (!targetOrderId) {
        if (expireSubscriptionIfNeeded(account, nowMs)) {
          await storage.putJson(accountKey(account.identity), account);
        }
        return jsonResponse(request, {
          ok: true,
          status: account.subscription?.plan && account.subscription.plan !== "FREE" ? "PAID" : "NONE",
          workspace: toClientWorkspace(account)
        });
      }

      const order = await storage.getJson(orderKey(targetOrderId));
      if (!order || order.userId !== claims.uid) {
        return jsonResponse(request, { ok: false, error: "سفارش پرداخت یافت نشد." }, 404);
      }

      let latestAccount = account;
      const apiKey = String(context.env?.BLUPAY_API_KEY || "").trim();
      if (order.status !== "PAID" && apiKey && order.invoiceId) {
        try {
          const checkRes = await fetch(`https://blupay.me/api/v1/invoices/${encodeURIComponent(order.invoiceId)}`, {
            method: "GET",
            headers: { "Authorization": `Bearer ${apiKey}` }
          });
          if (checkRes.ok) {
            const invJson = await checkRes.json().catch(() => null);
            const invData = invJson?.data || invJson?.invoice || invJson;
            const paidAmount = Number.parseFloat(String(invData?.amount ?? invData?.paid_amount ?? "0"));
            const planDef = SUBSCRIPTION_PLANS[order.plan];
            if (planDef && isBluPayPaidStatus(invData?.status) && Number.isFinite(paidAmount) && paidAmount >= planDef.amountNum - 0.01) {
              order.status = "PAID";
              order.paidAtMillis = nowMs;
              await storage.putJson(orderKey(order.orderId), order);
              latestAccount = await activateAccountSubscription(
                storage,
                latestAccount,
                planDef,
                { orderId: order.orderId, amountUsd: String(paidAmount) },
                nowMs
              );
            }
          }
        } catch (_) {}
      }

      if (expireSubscriptionIfNeeded(latestAccount, nowMs)) {
        await storage.putJson(accountKey(latestAccount.identity), latestAccount);
      }

      const isPaid =
        order.status === "PAID" ||
        latestAccount.subscription?.lastPaymentOrderId === order.orderId ||
        (latestAccount.subscription?.plan === order.plan &&
          Number(latestAccount.subscription?.paidAtMillis || 0) >= Number(order.createdAtMillis || 0));

      return jsonResponse(request, {
        ok: true,
        status: isPaid ? "PAID" : "PENDING",
        orderId: order.orderId,
        plan: order.plan,
        amountUsd: order.amountUsd,
        workspace: toClientWorkspace(latestAccount)
      });
    }

    return jsonResponse(request, { ok: false, error: "عملیات پرداخت پشتیبانی نمی‌شود." }, 400);
  } catch (err) {
    return jsonResponse(request, { ok: false, error: "خطا در پردازش درخواست پرداخت." }, 500);
  }
}

export {
  DEFAULT_BLUPAY_SHOP_ID,
  SUBSCRIPTION_PLANS,
  orderKey,
  invoiceMapKey,
  userPendingOrderKey,
  getShopId,
  activateAccountSubscription,
  normalizeIdentity
};
