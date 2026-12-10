/**
 * Cloudflare Pages Function: /api/public-doc
 * انتشار عمومی خواندنی اسناد برای مشاهده فاکتور پس از اسکن QR کد توسط هر کاربر یا مهمان (بدون نیاز به ورود).
 */
import {
  jsonResponse,
  corsHeaders,
  getStorage,
  getHmacSecret,
  verifyToken
} from "./auth.js";

const SHARE_ID_RE = /^[A-Za-z0-9_-]{8,48}$/;

function publicCorsHeaders(request) {
  return {
    ...corsHeaders(request),
    "Access-Control-Allow-Origin": "*",
    "Access-Control-Allow-Methods": "GET, POST, OPTIONS"
  };
}

function publicJson(request, payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...publicCorsHeaders(request)
    }
  });
}

function publicDocKey(shareId) {
  return `public_doc:${shareId}`;
}

function safeStr(val, maxLen = 500) {
  return String(val ?? "").slice(0, maxLen);
}

function safeDataUrl(val, maxLen = 220000) {
  const s = String(val || "").trim();
  if (!s) return "";
  if (s.length > maxLen) return "";
  if (s.startsWith("data:image/")) return s;
  return "";
}

function sanitizePublicDoc(rawDoc, shareId) {
  if (!rawDoc || typeof rawDoc !== "object") return null;
  const items = Array.isArray(rawDoc.items)
    ? rawDoc.items.slice(0, 200).map((it) => ({
      id: safeStr(it?.id, 64),
      title: safeStr(it?.title, 240),
      unit: safeStr(it?.unit || "عدد", 40) || "عدد",
      quantity: Math.max(0, Number(it?.quantity) || 0),
      unitPrice: Math.max(0, Math.round(Number(it?.unitPrice) || 0)),
      lineDiscount: Math.max(0, Math.round(Number(it?.lineDiscount) || 0))
    }))
    : [];

  const issue = rawDoc.issueDate && typeof rawDoc.issueDate === "object"
    ? {
      year: Number(rawDoc.issueDate.year) || 1404,
      month: Number(rawDoc.issueDate.month) || 1,
      day: Number(rawDoc.issueDate.day) || 1
    }
    : null;

  return {
    id: safeStr(rawDoc.id, 80),
    shareId,
    documentNumber: safeStr(rawDoc.documentNumber, 80),
    type: rawDoc.type === "INVOICE" ? "INVOICE" : "PROFORMA",
    status: safeStr(rawDoc.status || "FINALIZED", 32),
    issueDate: issue,
    validityDays: Math.max(0, Math.min(3650, Number(rawDoc.validityDays) || 7)),
    templateId: safeStr(rawDoc.templateId || "tpl_formal", 64),
    includeLogo: rawDoc.includeLogo !== false,
    includeStamp: rawDoc.includeStamp !== false,
    invoiceDiscount: Math.max(0, Math.round(Number(rawDoc.invoiceDiscount) || 0)),
    taxPercent: Math.max(0, Math.min(100, Number(rawDoc.taxPercent) || 0)),
    extraFee: Math.max(0, Math.round(Number(rawDoc.extraFee) || 0)),
    notes: safeStr(rawDoc.notes, 1500),
    customer: {
      fullName: safeStr(rawDoc.customer?.fullName, 160),
      companyName: safeStr(rawDoc.customer?.companyName, 160),
      phone: safeStr(rawDoc.customer?.phone, 64),
      address: safeStr(rawDoc.customer?.address, 400)
    },
    items,
    signatureDataUrl: safeDataUrl(rawDoc.signatureDataUrl, 180000),
    signerName: safeStr(rawDoc.signerName, 120),
    signedAt: safeStr(rawDoc.signedAt, 40)
  };
}

function sanitizePublicStore(rawStore) {
  const s = rawStore && typeof rawStore === "object" ? rawStore : {};
  return {
    storeName: safeStr(s.storeName, 160),
    guildName: safeStr(s.guildName, 160),
    ownerName: safeStr(s.ownerName, 160),
    phone: safeStr(s.phone, 64),
    mobile: safeStr(s.mobile, 64),
    economicCode: safeStr(s.economicCode, 64),
    nationalId: safeStr(s.nationalId, 64),
    address: safeStr(s.address, 400),
    useBuiltInStamp: Boolean(s.useBuiltInStamp),
    logoDataUrl: safeDataUrl(s.logoDataUrl, 220000),
    stampDataUrl: safeDataUrl(s.stampDataUrl, 220000),
    sellerSignatureDataUrl: safeDataUrl(s.sellerSignatureDataUrl, 180000)
  };
}

export async function onRequestOptions(context) {
  return new Response(null, { status: 204, headers: publicCorsHeaders(context.request) });
}

export async function onRequestGet(context) {
  const request = context.request;
  try {
    const url = new URL(request.url);
    const shareId = String(url.searchParams.get("id") || "").trim();
    if (!SHARE_ID_RE.test(shareId)) {
      return publicJson(request, { ok: false, error: "شناسه فاکتور نامعتبر است." }, 400);
    }

    const storage = await getStorage(context.env);
    if (!storage) {
      return publicJson(
        request,
        { ok: false, code: "storage_not_configured", error: "سرویس ذخیره‌سازی ابری متصل نیست." },
        503
      );
    }

    const record = await storage.getJson(publicDocKey(shareId));
    if (!record || !record.doc) {
      return publicJson(
        request,
        { ok: false, error: "این فاکتور یافت نشد یا هنوز توسط صادرکننده همگام‌سازی نشده است." },
        404
      );
    }

    return publicJson(request, {
      ok: true,
      shareId,
      doc: record.doc,
      store: record.store || {},
      updatedAtMillis: record.updatedAtMillis || null
    });
  } catch (_) {
    return publicJson(request, { ok: false, error: "خطا در دریافت اطلاعات فاکتور." }, 500);
  }
}

export async function onRequestPost(context) {
  const request = context.request;
  try {
    const storage = await getStorage(context.env);
    if (!storage) {
      return jsonResponse(
        request,
        { ok: false, code: "storage_not_configured", error: "سرویس ذخیره‌سازی ابری متصل نیست." },
        503
      );
    }

    const body = await request.json().catch(() => null);
    if (!body || typeof body !== "object") {
      return jsonResponse(request, { ok: false, error: "درخواست نامعتبر است." }, 400);
    }

    const authHeader = String(request.headers.get("Authorization") || "");
    const bearer = authHeader.startsWith("Bearer ") ? authHeader.slice(7).trim() : String(body.token || "").trim();
    const secret = await getHmacSecret(context.env, storage);
    const claims = await verifyToken(bearer, secret, Date.now());
    if (!claims) {
      return jsonResponse(
        request,
        { ok: false, code: "unauthorized", error: "نشست کاربری نامعتبر است. لطفاً مجدداً وارد شوید." },
        401
      );
    }

    const shareId = String(body.shareId || "").trim();
    if (!SHARE_ID_RE.test(shareId)) {
      return jsonResponse(request, { ok: false, error: "شناسه اشتراک‌گذاری معتبر نیست." }, 400);
    }

    const cleanDoc = sanitizePublicDoc(body.doc, shareId);
    if (!cleanDoc) {
      return jsonResponse(request, { ok: false, error: "اطلاعات فاکتور نامعتبر است." }, 400);
    }

    const existing = await storage.getJson(publicDocKey(shareId));
    if (existing && existing.ownerUid && existing.ownerUid !== claims.uid) {
      return jsonResponse(request, { ok: false, error: "دسترسی غیرمجاز به شناسه فاکتور." }, 403);
    }

    const cleanStore = sanitizePublicStore(body.store);
    const record = {
      shareId,
      ownerUid: claims.uid,
      doc: cleanDoc,
      store: cleanStore,
      updatedAtMillis: Date.now()
    };
    await storage.putJson(publicDocKey(shareId), record);

    return jsonResponse(request, { ok: true, shareId });
  } catch (_) {
    return jsonResponse(request, { ok: false, error: "خطا در انتشار عمومی فاکتور." }, 500);
  }
}
