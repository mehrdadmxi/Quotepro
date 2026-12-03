/**
 * Cloudflare Pages Function: /api/auth
 * بک‌اند مشترک احراز هویت و همگام‌سازی پروفایل و اسناد QuotePro بین وب‌سایت و اپلیکیشن اندروید.
 * از Cloudflare KV (با نام QUOTEPRO_KV) یا Cloudflare D1 (با نام QUOTEPRO_DB) پشتیبانی می‌کند.
 */

const ADMIN_IDENTITY = "09145827568";
const ADMIN_PASSWORD_SHA256 = "602e5691a815434ab897732898b68507d1ad0d4a042e44b0de78f2b208307c2a";
const INACTIVITY_EXPIRY_MS = 365 * 24 * 60 * 60 * 1000;
const PLAN_DURATION_MS = {
  MONTHLY: 30 * 24 * 60 * 60 * 1000,
  YEARLY: 365 * 24 * 60 * 60 * 1000
};
const MIN_PASSWORD_LENGTH = 8;
const TOKEN_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const INDEX_KEY = "accounts:index";
const HMAC_SECRET_KEY = "secret:hmac_key";

let d1Initialized = false;

const ALLOWED_ORIGINS = new Set([
  "https://quotepro.ir",
  "https://www.quotepro.ir",
  "https://quotepro.pages.dev"
]);

function resolveAllowedOrigin(request) {
  const origin = String(request?.headers?.get("Origin") || "").trim();
  if (!origin) return "https://quotepro.ir";
  if (ALLOWED_ORIGINS.has(origin) || /^http:\/\/(localhost|127\.0\.0\.1)(:\d+)?$/i.test(origin)) {
    return origin;
  }
  return "https://quotepro.ir";
}

function corsHeaders(request) {
  return {
    "Access-Control-Allow-Origin": resolveAllowedOrigin(request),
    "Access-Control-Allow-Methods": "POST, OPTIONS",
    "Access-Control-Allow-Headers": "Content-Type, Authorization",
    "Vary": "Origin"
  };
}

function jsonResponse(request, payload, status = 200) {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      ...corsHeaders(request)
    }
  });
}

function toEnDigits(str) {
  return String(str || "")
    .replace(/[۰-۹]/g, (d) => String(d.charCodeAt(0) - 1776))
    .replace(/[٠-٩]/g, (d) => String(d.charCodeAt(0) - 1632));
}

function toFaDigits(str) {
  const fa = ["۰", "۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹"];
  return String(str || "").replace(/[0-9]/g, (d) => fa[Number(d)]);
}

function normalizeIdentity(val) {
  return toEnDigits(String(val || "").trim().toLowerCase());
}

function tehranTodayShamsiStr(nowMs = Date.now()) {
  const tehran = new Date(nowMs + 3.5 * 60 * 60 * 1000);
  const gy = tehran.getUTCFullYear();
  const gm = tehran.getUTCMonth() + 1;
  const gd = tehran.getUTCDate();
  const gDays = [0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334];
  const gy2 = gy - 1600;
  const gm2 = gm - 1;
  const gd2 = gd - 1;
  let gDayNo = 365 * gy2 + Math.floor((gy2 + 3) / 4) - Math.floor((gy2 + 99) / 100) + Math.floor((gy2 + 399) / 400);
  gDayNo += gDays[gm2] + gd2;
  if (gm2 > 1 && ((gy % 4 === 0 && gy % 100 !== 0) || gy % 400 === 0)) gDayNo++;
  let jDayNo = gDayNo - 79;
  const jNp = Math.floor(jDayNo / 12053);
  jDayNo %= 12053;
  let jy = 979 + 33 * jNp + 4 * Math.floor(jDayNo / 1461);
  jDayNo %= 1461;
  if (jDayNo >= 366) {
    jy += Math.floor((jDayNo - 1) / 365);
    jDayNo = (jDayNo - 1) % 365;
  }
  const jMonthDays = [31, 31, 31, 31, 31, 31, 30, 30, 30, 30, 30, 29];
  let jm = 0;
  while (jm < 11 && jDayNo >= jMonthDays[jm]) {
    jDayNo -= jMonthDays[jm];
    jm++;
  }
  const mm = String(jm + 1).padStart(2, "0");
  const dd = String(jDayNo + 1).padStart(2, "0");
  return toFaDigits(`${jy}/${mm}/${dd}`);
}

function shamsiAddDaysStr(days, nowMs = Date.now()) {
  const targetMs = nowMs + Number(days || 0) * 24 * 60 * 60 * 1000;
  return tehranTodayShamsiStr(targetMs);
}

function validateStrongPassword(password) {
  const str = String(password || "");
  if (!str.length) return "لطفاً رمز عبور را وارد کنید.";
  if (/\s/.test(str)) return "رمز عبور نباید شامل فاصله خالی باشد.";
  if (str.length < MIN_PASSWORD_LENGTH) return "رمز عبور باید حداقل ۸ کاراکتر باشد.";
  if (!/[A-Z]/.test(str)) return "رمز عبور باید حداقل یک حرف بزرگ انگلیسی (A-Z) داشته باشد.";
  if (!/[a-z]/.test(str)) return "رمز عبور باید حداقل یک حرف کوچک انگلیسی (a-z) داشته باشد.";
  if (!/[0-9]/.test(str)) return "رمز عبور باید حداقل یک عدد (0-9) داشته باشد.";
  if (!/[^A-Za-z0-9\s]/.test(str)) return "رمز عبور باید حداقل یک کاراکتر خاص (مثل @ # $ ! %) داشته باشد.";
  return null;
}

function bytesToHex(bytes) {
  return Array.from(bytes).map((b) => b.toString(16).padStart(2, "0")).join("");
}

function hexToBytes(hex) {
  const clean = String(hex || "");
  const out = new Uint8Array(clean.length / 2);
  for (let i = 0; i < out.length; i++) {
    out[i] = parseInt(clean.slice(i * 2, i * 2 + 2), 16) || 0;
  }
  return out;
}

function timingSafeEqualStr(a, b) {
  const sa = String(a || "");
  const sb = String(b || "");
  if (sa.length !== sb.length) return false;
  let diff = 0;
  for (let i = 0; i < sa.length; i++) {
    diff |= sa.charCodeAt(i) ^ sb.charCodeAt(i);
  }
  return diff === 0;
}

async function sha256Hex(text) {
  const buf = new TextEncoder().encode(String(text || ""));
  const digest = await crypto.subtle.digest("SHA-256", buf);
  return bytesToHex(new Uint8Array(digest));
}

async function pbkdf2Hash(password, saltHexInput = null) {
  const saltBytes = saltHexInput ? hexToBytes(saltHexInput) : crypto.getRandomValues(new Uint8Array(16));
  const saltHex = bytesToHex(saltBytes);
  const keyMaterial = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(String(password || "")),
    "PBKDF2",
    false,
    ["deriveBits"]
  );
  const derived = await crypto.subtle.deriveBits(
    { name: "PBKDF2", salt: saltBytes, iterations: 100000, hash: "SHA-256" },
    keyMaterial,
    256
  );
  const hashHex = bytesToHex(new Uint8Array(derived));
  return `pbkdf2_v1$${saltHex}$${hashHex}`;
}

async function verifyStoredPassword(password, storedHash) {
  const s = String(storedHash || "");
  if (s.startsWith("pbkdf2_v1$")) {
    const parts = s.split("$");
    if (parts.length !== 3) return false;
    const candidate = await pbkdf2Hash(password, parts[1]);
    return timingSafeEqualStr(candidate, s);
  }
  if (/^[0-9a-f]{64}$/i.test(s)) {
    const candidate = await sha256Hex(password);
    return timingSafeEqualStr(candidate, s.toLowerCase());
  }
  return false;
}

function base64UrlEncode(bytes) {
  let bin = "";
  for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
  return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
}

function base64UrlDecode(str) {
  const norm = String(str || "").replace(/-/g, "+").replace(/_/g, "/");
  const pad = norm + "=".repeat((4 - (norm.length % 4)) % 4);
  const bin = atob(pad);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return bytes;
}

async function getStorage(env) {
  if (env?.QUOTEPRO_KV) {
    const kv = env.QUOTEPRO_KV;
    return {
      mode: "kv",
      async getJson(key) {
        return await kv.get(key, "json");
      },
      async putJson(key, val) {
        await kv.put(key, JSON.stringify(val));
      },
      async del(key) {
        await kv.delete(key);
      }
    };
  }
  if (env?.QUOTEPRO_DB) {
    const db = env.QUOTEPRO_DB;
    if (!d1Initialized) {
      await db.prepare(
        "CREATE TABLE IF NOT EXISTS quotepro_kv (k TEXT PRIMARY KEY, v TEXT NOT NULL, updated_at INTEGER NOT NULL)"
      ).run();
      d1Initialized = true;
    }
    return {
      mode: "d1",
      async getJson(key) {
        const row = await db.prepare("SELECT v FROM quotepro_kv WHERE k = ?1").bind(key).first();
        if (!row || typeof row.v !== "string") return null;
        try {
          return JSON.parse(row.v);
        } catch (_) {
          return null;
        }
      },
      async putJson(key, val) {
        const now = Date.now();
        await db
          .prepare("INSERT OR REPLACE INTO quotepro_kv (k, v, updated_at) VALUES (?1, ?2, ?3)")
          .bind(key, JSON.stringify(val), now)
          .run();
      },
      async del(key) {
        await db.prepare("DELETE FROM quotepro_kv WHERE k = ?1").bind(key).run();
      }
    };
  }
  return null;
}

async function getHmacSecret(env, storage) {
  const envSecret = String(env?.AUTH_TOKEN_SECRET || "").trim();
  if (envSecret.length >= 16) return envSecret;
  const cached = await storage.getJson(HMAC_SECRET_KEY);
  if (cached && typeof cached.secret === "string" && cached.secret.length >= 32) {
    return cached.secret;
  }
  const generated = bytesToHex(crypto.getRandomValues(new Uint8Array(32)));
  await storage.putJson(HMAC_SECRET_KEY, { secret: generated, createdAt: Date.now() });
  return generated;
}

async function signToken(payload, secret) {
  const body = base64UrlEncode(new TextEncoder().encode(JSON.stringify(payload)));
  const key = await crypto.subtle.importKey(
    "raw",
    new TextEncoder().encode(secret),
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  const sig = new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(body)));
  return `${body}.${base64UrlEncode(sig)}`;
}

async function verifyToken(token, secret, nowMs = Date.now()) {
  const parts = String(token || "").split(".");
  if (parts.length !== 2) return null;
  const [body, sigB64] = parts;
  if (!body || !sigB64) return null;
  try {
    const key = await crypto.subtle.importKey(
      "raw",
      new TextEncoder().encode(secret),
      { name: "HMAC", hash: "SHA-256" },
      false,
      ["sign"]
    );
    const expectedSig = base64UrlEncode(
      new Uint8Array(await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(body)))
    );
    if (!timingSafeEqualStr(sigB64, expectedSig)) return null;
    const payload = JSON.parse(new TextDecoder().decode(base64UrlDecode(body)));
    if (!payload || !payload.uid || !payload.idn) return null;
    if (typeof payload.exp === "number" && nowMs > payload.exp) return null;
    return payload;
  } catch (_) {
    return null;
  }
}

function accountKey(identity) {
  return `account:${identity}`;
}

function createWorkspaceRecord({ userId, fullName, storeName, guildName, phoneOrEmail, passwordHash, isAdmin, plan, nowMs }) {
  const identity = normalizeIdentity(phoneOrEmail);
  const todayStr = tehranTodayShamsiStr(nowMs);
  return {
    userId,
    identity,
    phoneOrEmail: String(phoneOrEmail || "").trim(),
    passwordHash,
    createdAtMillis: nowMs,
    createdAtShamsi: todayStr,
    lastLoginAtMillis: nowMs,
    lastLoginAtShamsi: todayStr,
    session: {
      userId,
      fullName: String(fullName || "").trim(),
      phoneOrEmail: String(phoneOrEmail || "").trim(),
      isAdmin: Boolean(isAdmin),
      createdAtShamsi: todayStr,
      lastLoginAtShamsi: todayStr,
      lastLoginAtMillis: nowMs
    },
    store: {
      storeName: String(storeName || "").trim(),
      guildName: String(guildName || "").trim(),
      ownerName: String(fullName || "").trim(),
      phone: "",
      mobile: String(phoneOrEmail || "").trim(),
      economicCode: "",
      nationalId: "",
      postalCode: "",
      address: "",
      logoDataUrl: "",
      stampDataUrl: "",
      useBuiltInStamp: false,
      sellerSignatureDataUrl: "",
      defaultTaxPercent: 9,
      defaultValidityDays: 7,
      defaultNotes: ""
    },
    customers: [],
    catalog: [],
    documents: [],
    nextSeq: 1001,
    subscription: {
      plan: plan || "FREE",
      dailyFreeLimit: 1,
      finalizedToday: 0,
      lastQuotaDay: todayStr
    }
  };
}

function toClientWorkspace(record) {
  if (!record) return null;
  const copy = { ...record };
  delete copy.passwordHash;
  return copy;
}

async function loadIndex(storage) {
  const list = await storage.getJson(INDEX_KEY);
  return Array.isArray(list) ? list : [];
}

async function upsertIndexEntry(storage, record) {
  const index = await loadIndex(storage);
  const filtered = index.filter((item) => item && item.identity !== record.identity);
  filtered.push({
    userId: record.userId,
    identity: record.identity,
    lastLoginAtMillis: record.lastLoginAtMillis,
    isAdmin: Boolean(record.session?.isAdmin && record.identity === ADMIN_IDENTITY)
  });
  await storage.putJson(INDEX_KEY, filtered);
}

async function purgeExpiredAccountsInCloud(storage, nowMs = Date.now()) {
  const index = await loadIndex(storage);
  const remaining = [];
  const expiredIdentities = new Set();
  let changed = false;

  for (const item of index) {
    if (!item || !item.identity) {
      changed = true;
      continue;
    }
    const isAdmin = item.identity === ADMIN_IDENTITY && item.isAdmin === true;
    const lastActive = Number(item.lastLoginAtMillis) || nowMs;
    if (!isAdmin && nowMs - lastActive >= INACTIVITY_EXPIRY_MS) {
      expiredIdentities.add(item.identity);
      changed = true;
      await storage.del(accountKey(item.identity));
    } else {
      remaining.push(item);
    }
  }

  if (changed) {
    await storage.putJson(INDEX_KEY, remaining);
  }
  return { remaining, expiredIdentities };
}

function expireSubscriptionIfNeeded(record, nowMs = Date.now()) {
  if (!record) return false;
  const isAdmin = record.identity === ADMIN_IDENTITY && record.session?.isAdmin === true;
  if (isAdmin) return false;
  const sub = record.subscription;
  if (!sub || !sub.plan || sub.plan === "FREE") return false;
  const expiresAt = Number(sub.planExpiresAtMillis || 0);
  if (expiresAt > 0 && nowMs >= expiresAt) {
    sub.lastExpiredPlan = sub.plan;
    sub.expiredAtMillis = nowMs;
    sub.plan = "FREE";
    sub.planStartedAtMillis = null;
    sub.planExpiresAtMillis = null;
    sub.planExpiryShamsi = "نامحدود (رایگان)";
    return true;
  }
  return false;
}

function refreshQuotaIfNewDay(record, nowMs = Date.now()) {
  const todayStr = tehranTodayShamsiStr(nowMs);
  record.subscription = record.subscription || {
    plan: "FREE",
    dailyFreeLimit: 1,
    finalizedToday: 0,
    lastQuotaDay: todayStr
  };
  if (record.subscription.lastQuotaDay !== todayStr) {
    record.subscription.finalizedToday = 0;
    record.subscription.lastQuotaDay = todayStr;
  }
  expireSubscriptionIfNeeded(record, nowMs);
  record.lastLoginAtMillis = nowMs;
  record.lastLoginAtShamsi = todayStr;
  record.createdAtMillis = record.createdAtMillis || nowMs;
  record.createdAtShamsi = record.createdAtShamsi || todayStr;
  if (record.session) {
    record.session.createdAtShamsi = record.createdAtShamsi;
    record.session.lastLoginAtShamsi = todayStr;
    record.session.lastLoginAtMillis = nowMs;
  }
}

export async function onRequestOptions(context) {
  return new Response(null, { status: 204, headers: corsHeaders(context.request) });
}

export async function onRequestPost(context) {
  const request = context.request;
  try {
    const storage = await getStorage(context.env);
    const body = await request.json().catch(() => null);
    if (!body || typeof body !== "object") {
      return jsonResponse(request, { ok: false, error: "درخواست نامعتبر است." }, 400);
    }

    const action = String(body.action || "").trim();
    if (action === "status") {
      return jsonResponse(request, {
        ok: true,
        storageReady: Boolean(storage),
        mode: storage?.mode || "none"
      });
    }

    if (!storage) {
      return jsonResponse(
        request,
        {
          ok: false,
          code: "storage_not_configured",
          error: "سرویس ذخیره‌سازی ابری (QUOTEPRO_KV) در تنظیمات Cloudflare Pages متصل نشده است."
        },
        503
      );
    }

    const nowMs = Date.now();
    const secret = await getHmacSecret(context.env, storage);

    if (action === "register") {
      const fullName = String(body.fullName || "").trim();
      const storeName = String(body.storeName || "").trim();
      const guildName = String(body.guildName || "").trim();
      const phoneOrEmail = String(body.phoneOrEmail || "").trim();
      const identity = normalizeIdentity(phoneOrEmail);
      const password = String(body.password || "");

      if (!fullName || !storeName || !guildName || !identity) {
        return jsonResponse(
          request,
          { ok: false, error: "لطفاً نام مدیر، نام فروشگاه، نام صنف و شماره تماس/ایمیل را کامل وارد کنید." },
          400
        );
      }

      const pwdErr = validateStrongPassword(password);
      if (pwdErr) {
        return jsonResponse(request, { ok: false, error: pwdErr }, 400);
      }

      if (identity === ADMIN_IDENTITY) {
        return jsonResponse(
          request,
          { ok: false, error: "این شماره تماس متعلق به مدیریت سیستم است و قابل ثبت‌نام مجدد نیست." },
          403
        );
      }

      await purgeExpiredAccountsInCloud(storage, nowMs);

      const existing = await storage.getJson(accountKey(identity));
      if (existing && nowMs - (Number(existing.lastLoginAtMillis) || nowMs) < INACTIVITY_EXPIRY_MS) {
        return jsonResponse(
          request,
          { ok: false, error: "این شماره موبایل یا ایمیل قبلاً ثبت‌نام شده است. لطفاً وارد حساب شوید." },
          409
        );
      }

      const passwordHash = await pbkdf2Hash(password);
      const userId = `usr_${nowMs}_${bytesToHex(crypto.getRandomValues(new Uint8Array(4)))}`;
      const record = createWorkspaceRecord({
        userId,
        fullName,
        storeName,
        guildName,
        phoneOrEmail,
        passwordHash,
        isAdmin: false,
        plan: "FREE",
        nowMs
      });

      await storage.putJson(accountKey(identity), record);
      await upsertIndexEntry(storage, record);

      const token = await signToken(
        { uid: record.userId, idn: record.identity, adm: false, iat: nowMs, exp: nowMs + TOKEN_TTL_MS },
        secret
      );

      return jsonResponse(request, { ok: true, token, workspace: toClientWorkspace(record) }, 201);
    }

    if (action === "login") {
      const phoneOrEmail = String(body.phoneOrEmail || "").trim();
      const identity = normalizeIdentity(phoneOrEmail);
      const password = String(body.password || "");

      if (!identity) {
        return jsonResponse(request, { ok: false, error: "لطفاً شماره موبایل یا ایمیل را وارد کنید." }, 400);
      }

      const pwdErr = validateStrongPassword(password);
      if (pwdErr) {
        return jsonResponse(request, { ok: false, error: pwdErr }, 400);
      }

      if (identity === ADMIN_IDENTITY) {
        const candidateSha = await sha256Hex(password);
        if (!timingSafeEqualStr(candidateSha, ADMIN_PASSWORD_SHA256)) {
          return jsonResponse(request, { ok: false, error: "رمز عبور پنل مدیریت نادرست است." }, 401);
        }
        await purgeExpiredAccountsInCloud(storage, nowMs);

        let adminRecord = await storage.getJson(accountKey(ADMIN_IDENTITY));
        if (!adminRecord) {
          adminRecord = createWorkspaceRecord({
            userId: "admin_09145827568",
            fullName: "مدیریت سیستم QuotePro",
            storeName: "مدیریت QuotePro",
            guildName: "مدیریت پلتفرم",
            phoneOrEmail: ADMIN_IDENTITY,
            passwordHash: ADMIN_PASSWORD_SHA256,
            isAdmin: true,
            plan: "YEARLY",
            nowMs
          });
          adminRecord.subscription.planExpiryShamsi = "نامحدود (ادمین)";
        } else {
          adminRecord.session = adminRecord.session || {};
          adminRecord.session.isAdmin = true;
          adminRecord.passwordHash = ADMIN_PASSWORD_SHA256;
        }
        refreshQuotaIfNewDay(adminRecord, nowMs);
        await storage.putJson(accountKey(ADMIN_IDENTITY), adminRecord);
        await upsertIndexEntry(storage, adminRecord);

        const token = await signToken(
          { uid: adminRecord.userId, idn: ADMIN_IDENTITY, adm: true, iat: nowMs, exp: nowMs + TOKEN_TTL_MS },
          secret
        );
        return jsonResponse(request, { ok: true, token, workspace: toClientWorkspace(adminRecord) });
      }

      const prePurgeExisting = await storage.getJson(accountKey(identity));
      const wasDirectExpired = Boolean(
        prePurgeExisting &&
        !prePurgeExisting.session?.isAdmin &&
        nowMs - (Number(prePurgeExisting.lastLoginAtMillis) || nowMs) >= INACTIVITY_EXPIRY_MS
      );
      if (wasDirectExpired) {
        await storage.del(accountKey(identity));
      }
      const { expiredIdentities } = await purgeExpiredAccountsInCloud(storage, nowMs);
      if (wasDirectExpired || expiredIdentities.has(identity)) {
        return jsonResponse(
          request,
          {
            ok: false,
            code: "account_expired",
            error: "حساب کاربری شما به دلیل عدم ورود به مدت یک سال (۳۶۵ روز) حذف شده است. لطفاً مجدداً ثبت‌نام کنید."
          },
          410
        );
      }

      const record = await storage.getJson(accountKey(identity));
      if (!record) {
        return jsonResponse(
          request,
          { ok: false, error: "حسابی با این مشخصات یافت نشد. لطفاً ابتدا ثبت‌نام کنید." },
          404
        );
      }

      const passOk = await verifyStoredPassword(password, record.passwordHash);
      if (!passOk) {
        return jsonResponse(request, { ok: false, error: "رمز عبور نادرست است." }, 401);
      }

      if (!String(record.passwordHash || "").startsWith("pbkdf2_v1$")) {
        record.passwordHash = await pbkdf2Hash(password);
      }
      if (record.session) record.session.isAdmin = false;
      refreshQuotaIfNewDay(record, nowMs);
      await storage.putJson(accountKey(identity), record);
      await upsertIndexEntry(storage, record);

      const token = await signToken(
        { uid: record.userId, idn: record.identity, adm: false, iat: nowMs, exp: nowMs + TOKEN_TTL_MS },
        secret
      );
      return jsonResponse(request, { ok: true, token, workspace: toClientWorkspace(record) });
    }

    // اقدامات نیازمند احراز هویت با Bearer Token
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

    if (action === "sync_get") {
      const record = await storage.getJson(accountKey(claims.idn));
      if (!record || record.userId !== claims.uid) {
        return jsonResponse(
          request,
          { ok: false, code: "not_found", error: "حساب کاربری یافت نشد." },
          404
        );
      }
      const isAdmin = claims.idn === ADMIN_IDENTITY && record.session?.isAdmin === true;
      if (!isAdmin && nowMs - (Number(record.lastLoginAtMillis) || nowMs) >= INACTIVITY_EXPIRY_MS) {
        await storage.del(accountKey(claims.idn));
        await purgeExpiredAccountsInCloud(storage, nowMs);
        return jsonResponse(
          request,
          {
            ok: false,
            code: "account_expired",
            error: "حساب کاربری شما به دلیل عدم ورود به مدت یک سال (۳۶۵ روز) به‌صورت خودکار حذف شد."
          },
          410
        );
      }

      refreshQuotaIfNewDay(record, nowMs);
      await storage.putJson(accountKey(claims.idn), record);
      await upsertIndexEntry(storage, record);
      return jsonResponse(request, { ok: true, workspace: toClientWorkspace(record) });
    }

    if (action === "sync_save") {
      const existing = await storage.getJson(accountKey(claims.idn));
      if (!existing || existing.userId !== claims.uid) {
        return jsonResponse(request, { ok: false, error: "حساب کاربری یافت نشد." }, 404);
      }
      const incoming = body.workspace;
      if (!incoming || typeof incoming !== "object") {
        return jsonResponse(request, { ok: false, error: "ساختار داده‌های ارسالی معتبر نیست." }, 400);
      }

      const todayStr = tehranTodayShamsiStr(nowMs);
      const isAuthoritativeAdmin = claims.idn === ADMIN_IDENTITY && existing.session?.isAdmin === true;

      if (incoming.store && typeof incoming.store === "object") {
        existing.store = { ...existing.store, ...incoming.store };
      }
      if (Array.isArray(incoming.customers)) {
        existing.customers = incoming.customers.slice(0, 2000);
      }
      if (Array.isArray(incoming.catalog)) {
        existing.catalog = incoming.catalog.slice(0, 2000);
      }
      if (Array.isArray(incoming.documents)) {
        existing.documents = incoming.documents.slice(0, 3000);
      }
      if (Number.isFinite(Number(incoming.nextSeq))) {
        existing.nextSeq = Math.max(Number(existing.nextSeq) || 1001, Number(incoming.nextSeq));
      }

      // حفظ طرح اشتراک سروری برای کاربران عادی تا فقط ادمین یا درگاه پرداخت قابل تغییر باشد
      refreshQuotaIfNewDay(existing, nowMs);
      const incSub = incoming.subscription || {};
      if (isAuthoritativeAdmin && typeof incSub.plan === "string") {
        existing.subscription.plan = incSub.plan;
      }
      if (Number.isFinite(Number(incSub.finalizedToday))) {
        existing.subscription.finalizedToday = Math.max(
          Number(existing.subscription.finalizedToday) || 0,
          Number(incSub.finalizedToday)
        );
      }
      existing.subscription.lastQuotaDay = todayStr;

      await storage.putJson(accountKey(claims.idn), existing);
      await upsertIndexEntry(storage, existing);
      return jsonResponse(request, { ok: true, workspace: toClientWorkspace(existing) });
    }

    if (action === "admin_list" || action === "admin_update_plan" || action === "admin_reset_quota") {
      if (!claims.adm || claims.idn !== ADMIN_IDENTITY) {
        return jsonResponse(request, { ok: false, error: "دسترسی غیرمجاز: مخصوص ادمین سیستم." }, 403);
      }

      const { remaining } = await purgeExpiredAccountsInCloud(storage, nowMs);

      if (action === "admin_update_plan") {
        const targetUserId = String(body.targetUserId || "");
        const plan = String(body.plan || "").toUpperCase();
        if (!["FREE", "MONTHLY", "YEARLY"].includes(plan)) {
          return jsonResponse(request, { ok: false, error: "طرح اشتراک نامعتبر است." }, 400);
        }
        const entry = remaining.find((it) => it.userId === targetUserId);
        if (!entry) return jsonResponse(request, { ok: false, error: "کاربر مورد نظر یافت نشد." }, 404);
        const target = await storage.getJson(accountKey(entry.identity));
        if (!target) return jsonResponse(request, { ok: false, error: "کاربر مورد نظر یافت نشد." }, 404);
        target.subscription = target.subscription || { plan: "FREE", dailyFreeLimit: 1, finalizedToday: 0 };
        target.subscription.plan = plan;
        if (plan === "FREE") {
          target.subscription.planStartedAtMillis = null;
          target.subscription.planExpiresAtMillis = null;
          target.subscription.planExpiryShamsi = "نامحدود (رایگان)";
        } else {
          const durationMs = PLAN_DURATION_MS[plan] || PLAN_DURATION_MS.MONTHLY;
          target.subscription.planStartedAtMillis = nowMs;
          target.subscription.planExpiresAtMillis = nowMs + durationMs;
          target.subscription.planExpiryShamsi =
            plan === "MONTHLY" ? shamsiAddDaysStr(30, nowMs) : shamsiAddDaysStr(365, nowMs);
          delete target.subscription.lastExpiredPlan;
          delete target.subscription.expiredAtMillis;
        }
        await storage.putJson(accountKey(entry.identity), target);
        return jsonResponse(request, { ok: true });
      }

      if (action === "admin_reset_quota") {
        const targetUserId = String(body.targetUserId || "");
        const entry = remaining.find((it) => it.userId === targetUserId);
        if (!entry) return jsonResponse(request, { ok: false, error: "کاربر مورد نظر یافت نشد." }, 404);
        const target = await storage.getJson(accountKey(entry.identity));
        if (!target) return jsonResponse(request, { ok: false, error: "کاربر مورد نظر یافت نشد." }, 404);
        target.subscription = target.subscription || { plan: "FREE", dailyFreeLimit: 1, finalizedToday: 0 };
        target.subscription.finalizedToday = 0;
        target.subscription.lastQuotaDay = tehranTodayShamsiStr(nowMs);
        await storage.putJson(accountKey(entry.identity), target);
        return jsonResponse(request, { ok: true });
      }

      const accounts = [];
      for (const entry of remaining) {
        const rec = await storage.getJson(accountKey(entry.identity));
        if (rec) {
          if (expireSubscriptionIfNeeded(rec, nowMs)) {
            await storage.putJson(accountKey(entry.identity), rec);
          }
          accounts.push(toClientWorkspace(rec));
        }
      }
      return jsonResponse(request, { ok: true, accounts });
    }

    return jsonResponse(request, { ok: false, error: "عملیات درخواستی پشتیبانی نمی‌شود." }, 400);
  } catch (err) {
    return jsonResponse(request, { ok: false, error: "خطا در پردازش درخواست سرور." }, 500);
  }
}

export {
  PLAN_DURATION_MS,
  jsonResponse,
  corsHeaders,
  normalizeIdentity,
  toEnDigits,
  toFaDigits,
  tehranTodayShamsiStr,
  shamsiAddDaysStr,
  bytesToHex,
  timingSafeEqualStr,
  getStorage,
  getHmacSecret,
  verifyToken,
  accountKey,
  toClientWorkspace,
  upsertIndexEntry,
  expireSubscriptionIfNeeded,
  refreshQuotaIfNewDay,
  loadIndex
};

