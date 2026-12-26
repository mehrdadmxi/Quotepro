/**
 * QuotePro Web App - نسخه آماده اجرا روی Cloudflare Pages
 * معماری چندکاربره واقعی با ذخیره‌سازی مجزای هر حساب، پنل صنف/لوگو/مهر/امضای فروشنده،
 * تقویم شمسی دقیق، قالب‌های رسمی فاکتور، خروجی PDF و تکمیل هوشمند با AI.
 */
(function () {
  "use strict";

  const ACCOUNTS_KEY = "quotepro_accounts_v2";
  const ACTIVE_USER_KEY = "quotepro_active_user_v2";
  const AUTH_TOKEN_KEY = "quotepro_auth_token_v2";
  const PENDING_PAYMENT_KEY = "quotepro_pending_payment_v2";
  const SAVED_CRED_KEY = "quotepro_saved_cred_v1";
  const SAVED_CRED_KEY_MAT = "quotepro_saved_cred_k1";
  const ADMIN_IDENTITY = "mehrdadmxi";
  const ADMIN_PASSWORD_HASH = "602e5691a815434ab897732898b68507d1ad0d4a042e44b0de78f2b208307c2a";
  const INACTIVITY_EXPIRY_MS = 365 * 24 * 60 * 60 * 1000;
  const PLAN_DURATION_MS = {
    MONTHLY: 30 * 24 * 60 * 60 * 1000,
    YEARLY: 365 * 24 * 60 * 60 * 1000
  };
  const MIN_PASSWORD_LENGTH = 8;

  // --- ابزارهای کمکی تاریخ شمسی و ارقام فارسی ---
  const PERSIAN_DIGITS = ["۰", "۱", "۲", "۳", "۴", "۵", "۶", "۷", "۸", "۹"];
  const PERSIAN_MONTHS = [
    "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
    "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
  ];

  function toFaDigits(str) {
    return String(str).replace(/[0-9]/g, (d) => PERSIAN_DIGITS[Number(d)]);
  }

  function toEnDigits(str) {
    return String(str)
      .replace(/[۰-۹]/g, (d) => String(d.charCodeAt(0) - 1776))
      .replace(/[٠-٩]/g, (d) => String(d.charCodeAt(0) - 1632));
  }

  function sanitizeMoneyDigits(val) {
    const raw = toEnDigits(String(val ?? "")).replace(/[^\d]/g, "");
    if (!raw) return "";
    return raw.replace(/^0+(?=\d)/, "");
  }

  function formatMoneyInput(val) {
    const digits = sanitizeMoneyDigits(val);
    if (!digits) return "";
    return digits.replace(/\B(?=(\d{3})+(?!\d))/g, ",");
  }

  function parseMoneyInput(val) {
    const digits = sanitizeMoneyDigits(val);
    return digits ? Number(digits) : 0;
  }

  function hexLuminance(hex) {
    const clean = String(hex || "").replace("#", "");
    if (clean.length !== 6) return 0;
    const r = parseInt(clean.slice(0, 2), 16) / 255;
    const g = parseInt(clean.slice(2, 4), 16) / 255;
    const b = parseInt(clean.slice(4, 6), 16) / 255;
    return 0.299 * r + 0.587 * g + 0.114 * b;
  }

  function normalizeIdentity(val) {
    return toEnDigits(String(val || "").trim().toLowerCase());
  }

  function evaluatePasswordStrength(password) {
    const str = String(password || "");
    const hasMinLength = str.length >= MIN_PASSWORD_LENGTH;
    const hasUppercase = /[A-Z]/.test(str);
    const hasLowercase = /[a-z]/.test(str);
    const hasDigit = /[0-9]/.test(str);
    const hasSpecialChar = /[^A-Za-z0-9\s]/.test(str);
    const hasNoWhitespace = !/\s/.test(str);
    const metCount = [hasMinLength, hasUppercase, hasLowercase, hasDigit, hasSpecialChar].filter(Boolean).length;
    const isStrong = hasMinLength && hasUppercase && hasLowercase && hasDigit && hasSpecialChar && hasNoWhitespace;
    const strengthLabel = !hasNoWhitespace
      ? "نامعتبر (دارای فاصله)"
      : metCount <= 2
        ? "ضعیف"
        : metCount <= 4
          ? "متوسط"
          : "قوی";
    let firstError = null;
    if (!str.length) firstError = "لطفاً رمز عبور را وارد کنید.";
    else if (!hasNoWhitespace) firstError = "رمز عبور نباید شامل فاصله خالی باشد.";
    else if (!hasMinLength) firstError = "رمز عبور باید حداقل ۸ کاراکتر باشد.";
    else if (!hasUppercase) firstError = "رمز عبور باید حداقل یک حرف بزرگ انگلیسی (A-Z) داشته باشد.";
    else if (!hasLowercase) firstError = "رمز عبور باید حداقل یک حرف کوچک انگلیسی (a-z) داشته باشد.";
    else if (!hasDigit) firstError = "رمز عبور باید حداقل یک عدد (0-9) داشته باشد.";
    else if (!hasSpecialChar) firstError = "رمز عبور باید حداقل یک کاراکتر خاص (مثل @ # $ ! %) داشته باشد.";

    return {
      hasMinLength,
      hasUppercase,
      hasLowercase,
      hasDigit,
      hasSpecialChar,
      hasNoWhitespace,
      metCount,
      isStrong,
      strengthLabel,
      firstError
    };
  }

  function renderPasswordChecklistHtml(password) {
    const ev = evaluatePasswordStrength(password);
    const pct = Math.round((ev.metCount / 5) * 100);
    const color = !ev.hasNoWhitespace
      ? "var(--red)"
      : ev.isStrong
        ? "var(--green)"
        : ev.metCount >= 3
          ? "var(--blue)"
          : "var(--red)";
    const rule = (ok, text) => `<div class="pwd-rule ${ok ? "ok" : "pending"}">${ok ? "✓" : "○"} ${text}</div>`;
    return `
      <div class="pwd-checklist">
        <div class="row-between" style="font-size:0.78rem;">
          <span style="color:var(--text-sec);">قدرت رمز عبور:</span>
          <strong style="color:${color};">${ev.strengthLabel}</strong>
        </div>
        <div class="pwd-bar-track">
          <div class="pwd-bar-fill" style="width:${pct}%;background:${color};"></div>
        </div>
        ${rule(ev.hasMinLength, "حداقل ۸ کاراکتر")}
        ${rule(ev.hasUppercase, "حداقل یک حرف بزرگ انگلیسی (A-Z)")}
        ${rule(ev.hasLowercase, "حداقل یک حرف کوچک انگلیسی (a-z)")}
        ${rule(ev.hasDigit, "حداقل یک عدد (0-9)")}
        ${rule(ev.hasSpecialChar, "حداقل یک نماد خاص (مثل @ # $ ! %)")}
        ${!ev.hasNoWhitespace ? `<div class="pwd-rule err">✕ بدون فاصله خالی</div>` : ""}
      </div>
    `;
  }

  async function hashPassword(pass) {
    try {
      if (window.crypto?.subtle) {
        const buf = new TextEncoder().encode(String(pass));
        const digest = await window.crypto.subtle.digest("SHA-256", buf);
        return Array.from(new Uint8Array(digest))
          .map((b) => b.toString(16).padStart(2, "0"))
          .join("");
      }
    } catch (_) {}
    let h = 2166136261;
    const s = String(pass);
    for (let i = 0; i < s.length; i++) {
      h ^= s.charCodeAt(i);
      h += (h << 1) + (h << 4) + (h << 7) + (h << 8) + (h << 24);
    }
    return `fnv_${(h >>> 0).toString(16)}`;
  }

  function hasRememberedAuthCredentials() {
    try {
      return Boolean(localStorage.getItem(SAVED_CRED_KEY));
    } catch (_) {
      return false;
    }
  }

  async function getSavedCredentialCryptoKey() {
    if (!window.crypto?.subtle) return null;
    let rawHex = localStorage.getItem(SAVED_CRED_KEY_MAT);
    let keyBytes;
    if (rawHex && /^[0-9a-f]{64}$/i.test(rawHex)) {
      keyBytes = new Uint8Array(32);
      for (let i = 0; i < 32; i++) keyBytes[i] = parseInt(rawHex.slice(i * 2, i * 2 + 2), 16);
    } else {
      keyBytes = new Uint8Array(32);
      window.crypto.getRandomValues(keyBytes);
      rawHex = Array.from(keyBytes).map((b) => b.toString(16).padStart(2, "0")).join("");
      localStorage.setItem(SAVED_CRED_KEY_MAT, rawHex);
    }
    return window.crypto.subtle.importKey("raw", keyBytes, { name: "AES-GCM" }, false, ["encrypt", "decrypt"]);
  }

  async function saveRememberedAuthCredentials(phoneOrEmail, password) {
    const idVal = String(phoneOrEmail || "").trim();
    const pwdVal = String(password || "");
    if (!idVal || !pwdVal) return false;
    try {
      const payload = JSON.stringify({ phoneOrEmail: idVal, password: pwdVal, savedAt: Date.now() });
      const bytes = new TextEncoder().encode(payload);
      const key = await getSavedCredentialCryptoKey();
      if (key) {
        const iv = new Uint8Array(12);
        window.crypto.getRandomValues(iv);
        const cipherBuf = await window.crypto.subtle.encrypt({ name: "AES-GCM", iv }, key, bytes);
        const toB64 = (arr) => btoa(String.fromCharCode(...new Uint8Array(arr)));
        localStorage.setItem(SAVED_CRED_KEY, JSON.stringify({ v: 2, iv: toB64(iv), ct: toB64(cipherBuf) }));
        return true;
      }
      const b64 = btoa(unescape(encodeURIComponent(payload)));
      localStorage.setItem(SAVED_CRED_KEY, JSON.stringify({ v: 1, d: b64 }));
      return true;
    } catch (_) {
      return false;
    }
  }

  async function loadRememberedAuthCredentials() {
    try {
      const raw = localStorage.getItem(SAVED_CRED_KEY);
      if (!raw) return null;
      const parsed = JSON.parse(raw);
      if (parsed?.v === 2 && parsed.iv && parsed.ct) {
        const key = await getSavedCredentialCryptoKey();
        if (!key) return null;
        const fromB64 = (str) => Uint8Array.from(atob(str), (c) => c.charCodeAt(0));
        const plainBuf = await window.crypto.subtle.decrypt(
          { name: "AES-GCM", iv: fromB64(parsed.iv) },
          key,
          fromB64(parsed.ct)
        );
        const obj = JSON.parse(new TextDecoder().decode(plainBuf));
        if (obj?.phoneOrEmail && obj?.password) return obj;
        return null;
      }
      if (parsed?.v === 1 && parsed.d) {
        const obj = JSON.parse(decodeURIComponent(escape(atob(parsed.d))));
        if (obj?.phoneOrEmail && obj?.password) return obj;
      }
    } catch (_) {}
    return null;
  }

  function clearRememberedAuthCredentials() {
    try {
      localStorage.removeItem(SAVED_CRED_KEY);
    } catch (_) {}
  }

  function persistBrowserCredential(phoneOrEmail, password, displayName) {
    try {
      if (window.PasswordCredential && navigator.credentials && typeof navigator.credentials.store === "function") {
        const cred = new window.PasswordCredential({
          id: String(phoneOrEmail || "").trim(),
          password: String(password || ""),
          name: String(displayName || phoneOrEmail || "").trim()
        });
        navigator.credentials.store(cred).catch(() => {});
      }
    } catch (_) {}
  }

  async function finalizeCredentialMemory(remember, phoneOrEmail, password, displayName) {
    if (remember) {
      await saveRememberedAuthCredentials(phoneOrEmail, password);
      persistBrowserCredential(phoneOrEmail, password, displayName);
    } else {
      clearRememberedAuthCredentials();
    }
  }

  async function hydrateRememberedAuthForm(forceOverwrite = false) {
    const saved = await loadRememberedAuthCredentials();
    if (!saved || !ui.authForm) return;
    if (!forceOverwrite && (ui.authForm.phoneOrEmail || ui.authForm.password)) return;
    ui.authForm.phoneOrEmail = saved.phoneOrEmail;
    ui.authForm.password = saved.password;
    ui.authForm.rememberCredentials = true;
    if (!state) {
      render();
    }
  }

  function formatToman(amount, withUnit = true) {
    const n = Math.round(Number(amount) || 0);
    const formatted = toFaDigits(n.toLocaleString("en-US"));
    return withUnit ? `${formatted} تومان` : formatted;
  }

  function esc(val) {
    return String(val ?? "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  // --- مولد مستقل و آفلاین QR Code (استاندارد ISO/IEC 18004 - Byte Mode + ECC-M) ---
  const QrCodeGen = (function () {
    const SPECS = [
      { v: 1, total: 16, ec: 10, g1b: 1, g1d: 16, g2b: 0, g2d: 0 },
      { v: 2, total: 28, ec: 16, g1b: 1, g1d: 28, g2b: 0, g2d: 0 },
      { v: 3, total: 44, ec: 26, g1b: 1, g1d: 44, g2b: 0, g2d: 0 },
      { v: 4, total: 64, ec: 18, g1b: 2, g1d: 32, g2b: 0, g2d: 0 },
      { v: 5, total: 86, ec: 24, g1b: 2, g1d: 43, g2b: 0, g2d: 0 },
      { v: 6, total: 108, ec: 16, g1b: 4, g1d: 27, g2b: 0, g2d: 0 },
      { v: 7, total: 124, ec: 18, g1b: 4, g1d: 31, g2b: 0, g2d: 0 },
      { v: 8, total: 154, ec: 22, g1b: 2, g1d: 38, g2b: 2, g2d: 39 },
      { v: 9, total: 182, ec: 22, g1b: 3, g1d: 36, g2b: 2, g2d: 37 },
      { v: 10, total: 216, ec: 26, g1b: 4, g1d: 43, g2b: 1, g2d: 44 },
      { v: 11, total: 254, ec: 30, g1b: 1, g1d: 50, g2b: 4, g2d: 51 },
      { v: 12, total: 290, ec: 22, g1b: 6, g1d: 36, g2b: 2, g2d: 37 },
      { v: 13, total: 334, ec: 22, g1b: 8, g1d: 37, g2b: 1, g2d: 38 },
      { v: 14, total: 365, ec: 24, g1b: 4, g1d: 40, g2b: 5, g2d: 41 },
      { v: 15, total: 415, ec: 24, g1b: 5, g1d: 41, g2b: 5, g2d: 42 }
    ];
    const ALIGN = [
      [], [6, 18], [6, 22], [6, 26], [6, 30], [6, 34],
      [6, 22, 38], [6, 24, 42], [6, 26, 46], [6, 28, 50],
      [6, 30, 54], [6, 32, 58], [6, 34, 62], [6, 26, 46, 66], [6, 26, 48, 70]
    ];
    const GF_EXP = new Int32Array(512);
    const GF_LOG = new Int32Array(256);
    let x = 1;
    for (let i = 0; i < 255; i++) {
      GF_EXP[i] = x;
      GF_LOG[x] = i;
      x <<= 1;
      if (x & 0x100) x ^= 0x11D;
    }
    for (let i = 255; i < 512; i++) GF_EXP[i] = GF_EXP[i - 255];

    const gfMul = (a, b) => (a === 0 || b === 0 ? 0 : GF_EXP[GF_LOG[a] + GF_LOG[b]]);

    function rsDivisor(deg) {
      const res = new Int32Array(deg);
      res[deg - 1] = 1;
      let root = 1;
      for (let i = 0; i < deg; i++) {
        for (let j = 0; j < deg; j++) {
          res[j] = gfMul(res[j], root);
          if (j + 1 < deg) res[j] ^= res[j + 1];
        }
        root = gfMul(root, 2);
      }
      return res;
    }

    function computeEcc(data, ecLen) {
      const div = rsDivisor(ecLen);
      const res = new Int32Array(ecLen);
      for (let k = 0; k < data.length; k++) {
        const factor = data[k] ^ res[0];
        for (let i = 0; i < ecLen - 1; i++) res[i] = res[i + 1];
        res[ecLen - 1] = 0;
        for (let i = 0; i < ecLen; i++) res[i] ^= gfMul(div[i], factor);
      }
      return res;
    }

    function encodeUtf8Limited(text, maxBytes) {
      const raw = new TextEncoder().encode(String(text || ""));
      if (raw.length <= maxBytes) return raw;
      return raw.slice(0, maxBytes);
    }

    function generateMatrix(text) {
      const bytes = encodeUtf8Limited(text, 412);
      const spec = SPECS.find((s) => {
        const hdrBytes = s.v >= 10 ? 3 : 2;
        return bytes.length <= s.total - hdrBytes;
      }) || SPECS[SPECS.length - 1];

      const totalBits = spec.total * 8;
      const bits = [];
      const pushBits = (val, len) => {
        for (let i = len - 1; i >= 0; i--) bits.push((val >>> i) & 1);
      };
      pushBits(0b0100, 4);
      pushBits(bytes.length, spec.v >= 10 ? 16 : 8);
      for (let i = 0; i < bytes.length; i++) pushBits(bytes[i], 8);
      const term = Math.min(4, totalBits - bits.length);
      for (let i = 0; i < term; i++) bits.push(0);
      while (bits.length % 8 !== 0) bits.push(0);
      const pads = [0xEC, 0x11];
      let pi = 0;
      while (bits.length < totalBits) {
        pushBits(pads[pi % 2], 8);
        pi++;
      }

      const dataCw = new Int32Array(spec.total);
      for (let i = 0; i < spec.total; i++) {
        let v = 0;
        for (let b = 0; b < 8; b++) v = (v << 1) | bits[i * 8 + b];
        dataCw[i] = v;
      }

      const blocks = [];
      const eccs = [];
      let off = 0;
      for (let i = 0; i < spec.g1b; i++) {
        const bl = dataCw.slice(off, off + spec.g1d);
        off += spec.g1d;
        blocks.push(bl);
        eccs.push(computeEcc(bl, spec.ec));
      }
      for (let i = 0; i < spec.g2b; i++) {
        const bl = dataCw.slice(off, off + spec.g2d);
        off += spec.g2d;
        blocks.push(bl);
        eccs.push(computeEcc(bl, spec.ec));
      }

      const interleaved = [];
      const maxLen = Math.max(spec.g1d, spec.g2d);
      for (let i = 0; i < maxLen; i++) {
        for (const bl of blocks) if (i < bl.length) interleaved.push(bl[i]);
      }
      for (let i = 0; i < spec.ec; i++) {
        for (const ec of eccs) interleaved.push(ec[i]);
      }

      const size = spec.v * 4 + 17;
      const modules = Array.from({ length: size }, () => new Uint8Array(size));
      const isFunc = Array.from({ length: size }, () => new Uint8Array(size));

      const setFn = (r, c, dark) => {
        modules[r][c] = dark ? 1 : 0;
        isFunc[r][c] = 1;
      };

      const drawFinder = (tr, lc) => {
        for (let dr = -1; dr <= 7; dr++) {
          for (let dc = -1; dc <= 7; dc++) {
            const r = tr + dr, c = lc + dc;
            if (r >= 0 && r < size && c >= 0 && c < size) {
              const dist = Math.max(Math.abs(dr - 3), Math.abs(dc - 3));
              setFn(r, c, dist !== 2 && dist !== 4);
            }
          }
        }
      };

      for (let i = 0; i < size; i++) {
        setFn(6, i, i % 2 === 0);
        setFn(i, 6, i % 2 === 0);
      }
      drawFinder(0, 0);
      drawFinder(0, size - 7);
      drawFinder(size - 7, 0);

      const ap = ALIGN[spec.v - 1];
      for (const r of ap) {
        for (const c of ap) {
          const overlap = (r === 6 && c === 6) || (r === 6 && c === ap[ap.length - 1]) || (r === ap[ap.length - 1] && c === 6);
          if (!overlap) {
            for (let dr = -2; dr <= 2; dr++) {
              for (let dc = -2; dc <= 2; dc++) {
                setFn(r + dr, c + dc, Math.max(Math.abs(dr), Math.abs(dc)) !== 1);
              }
            }
          }
        }
      }

      for (let i = 0; i <= 8; i++) {
        if (i !== 6) {
          setFn(8, i, false);
          setFn(i, 8, false);
        }
      }
      for (let i = 0; i <= 7; i++) {
        setFn(8, size - 1 - i, false);
        if (i < 7) setFn(size - 1 - i, 8, false);
      }
      setFn(size - 8, 8, true);

      if (spec.v >= 7) {
        let rem = spec.v;
        for (let i = 0; i < 12; i++) rem = (rem << 1) ^ ((rem >>> 11) * 0x1F25);
        const vbits = (spec.v << 12) | rem;
        for (let i = 0; i < 18; i++) {
          const bit = ((vbits >>> i) & 1) !== 0;
          const a = size - 11 + (i % 3);
          const b = Math.floor(i / 3);
          setFn(a, b, bit);
          setFn(b, a, bit);
        }
      }

      const totBits = interleaved.length * 8;
      let bi = 0, up = true, right = size - 1;
      while (right >= 1) {
        if (right === 6) right--;
        for (let step = 0; step < size; step++) {
          const r = up ? size - 1 - step : step;
          for (let dx = 0; dx <= 1; dx++) {
            const c = right - dx;
            if (!isFunc[r][c]) {
              let dark = 0;
              if (bi < totBits) {
                dark = (interleaved[bi >>> 3] >>> (7 - (bi & 7))) & 1;
              }
              modules[r][c] = dark;
              bi++;
            }
          }
        }
        up = !up;
        right -= 2;
      }

      const applyMask = (mask) => {
        for (let r = 0; r < size; r++) {
          for (let c = 0; c < size; c++) {
            if (!isFunc[r][c]) {
              let inv = false;
              if (mask === 0) inv = (r + c) % 2 === 0;
              else if (mask === 1) inv = r % 2 === 0;
              else if (mask === 2) inv = c % 3 === 0;
              else if (mask === 3) inv = (r + c) % 3 === 0;
              else if (mask === 4) inv = (Math.floor(r / 2) + Math.floor(c / 3)) % 2 === 0;
              else if (mask === 5) inv = ((r * c) % 2) + ((r * c) % 3) === 0;
              else if (mask === 6) inv = (((r * c) % 2) + ((r * c) % 3)) % 2 === 0;
              else inv = (((r + c) % 2) + ((r * c) % 3)) % 2 === 0;
              if (inv) modules[r][c] ^= 1;
            }
          }
        }
      };

      const drawFormat = (mask) => {
        const d = mask & 7;
        let rem = d;
        for (let i = 0; i < 10; i++) rem = (rem << 1) ^ ((rem >>> 9) * 0x537);
        const fbits = ((d << 10) | rem) ^ 0x5412;
        for (let i = 0; i <= 5; i++) modules[i][8] = (fbits >>> i) & 1;
        modules[7][8] = (fbits >>> 6) & 1;
        modules[8][8] = (fbits >>> 7) & 1;
        modules[8][7] = (fbits >>> 8) & 1;
        for (let i = 9; i <= 14; i++) modules[8][14 - i] = (fbits >>> i) & 1;
        for (let i = 0; i <= 7; i++) modules[8][size - 1 - i] = (fbits >>> i) & 1;
        for (let i = 8; i <= 14; i++) modules[size - 15 + i][8] = (fbits >>> i) & 1;
        modules[size - 8][8] = 1;
      };

      const penaltyScore = () => {
        let p = 0;
        for (let r = 0; r < size; r++) {
          let rc = modules[r][0], rl = 1;
          for (let c = 1; c < size; c++) {
            if (modules[r][c] === rc) rl++;
            else { if (rl >= 5) p += 3 + (rl - 5); rc = modules[r][c]; rl = 1; }
          }
          if (rl >= 5) p += 3 + (rl - 5);
        }
        for (let c = 0; c < size; c++) {
          let rc = modules[0][c], rl = 1;
          for (let r = 1; r < size; r++) {
            if (modules[r][c] === rc) rl++;
            else { if (rl >= 5) p += 3 + (rl - 5); rc = modules[r][c]; rl = 1; }
          }
          if (rl >= 5) p += 3 + (rl - 5);
        }
        for (let r = 0; r < size - 1; r++) {
          for (let c = 0; c < size - 1; c++) {
            const col = modules[r][c];
            if (modules[r][c + 1] === col && modules[r + 1][c] === col && modules[r + 1][c + 1] === col) p += 3;
          }
        }
        return p;
      };

      let bestMask = 0, bestPen = Infinity;
      for (let m = 0; m < 8; m++) {
        applyMask(m);
        drawFormat(m);
        const pen = penaltyScore();
        if (pen < bestPen) { bestPen = pen; bestMask = m; }
        applyMask(m);
      }
      applyMask(bestMask);
      drawFormat(bestMask);

      return { size, modules };
    }

    return { generateMatrix };
  })();

  function getPublicBaseOrigin() {
    try {
      const origin = String(window.location?.origin || "");
      if (origin && origin !== "null" && /^https?:\/\//i.test(origin)) {
        return origin.replace(/\/+$/, "");
      }
    } catch (_) {}
    return "https://quotepro.ir";
  }

  function ensureDocShareId(doc) {
    if (!doc) return "";
    if (doc.shareId && /^[A-Za-z0-9_-]{8,48}$/.test(doc.shareId)) {
      return doc.shareId;
    }
    const chars = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";
    let id = "qp_";
    const rnd = new Uint8Array(11);
    if (window.crypto?.getRandomValues) {
      window.crypto.getRandomValues(rnd);
    } else {
      for (let i = 0; i < rnd.length; i++) rnd[i] = Math.floor(Math.random() * 256);
    }
    for (let i = 0; i < rnd.length; i++) id += chars[rnd[i] % chars.length];
    doc.shareId = id;
    return id;
  }

  function buildShortShareUrl(doc) {
    const shareId = ensureDocShareId(doc);
    return `${getPublicBaseOrigin()}/?share=${encodeURIComponent(shareId)}`;
  }

  function bytesToBase64Url(bytes) {
    let bin = "";
    for (let i = 0; i < bytes.length; i++) bin += String.fromCharCode(bytes[i]);
    return btoa(bin).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/g, "");
  }

  function base64UrlToBytes(str) {
    const norm = String(str || "").replace(/-/g, "+").replace(/_/g, "/");
    const pad = norm + "=".repeat((4 - (norm.length % 4)) % 4);
    const bin = atob(pad);
    const out = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) out[i] = bin.charCodeAt(i);
    return out;
  }

  function encodeCompactShareUrl(doc, store) {
    const base = `${getPublicBaseOrigin()}/?d=`;
    const enc = new TextEncoder();
    const issueStr = doc.issueDate
      ? `${doc.issueDate.year}/${doc.issueDate.month}/${doc.issueDate.day}`
      : "";
    const rawItems = Array.isArray(doc.items) ? doc.items : [];

    const makeUrl = (maxItems, maxTitle, maxNotes, includeCustAddr, maxMeta, includeGuildAndComp = true) => {
      const packedItems = rawItems.slice(0, maxItems).map((it) => [
        String(it.title || "").slice(0, maxTitle),
        String(it.unit || "عدد").slice(0, 10),
        Number(it.quantity) || 1,
        Math.round(Number(it.unitPrice) || 0),
        Math.round(Number(it.lineDiscount) || 0)
      ]);
      const arr = [
        1,
        String(doc.documentNumber || "").slice(0, 28),
        doc.type === "INVOICE" ? 1 : 0,
        String(doc.status || "FINALIZED").slice(0, 12),
        issueStr,
        isDocumentValidityVisible(doc) ? Math.max(1, Math.round(Number(doc.validityDays) || 7)) : 0,
        String(doc.templateId || "tpl_formal").slice(0, 24),
        String(store?.storeName || "").slice(0, maxMeta),
        includeGuildAndComp ? String(store?.guildName || "").slice(0, maxMeta) : "",
        String(store?.phone || store?.mobile || "").slice(0, 18),
        String(doc.customer?.fullName || "").slice(0, maxMeta),
        includeGuildAndComp ? String(doc.customer?.companyName || "").slice(0, maxMeta) : "",
        String(doc.customer?.phone || "").slice(0, 18),
        includeCustAddr ? String(doc.customer?.address || "").slice(0, 48) : "",
        Number(doc.taxPercent) || 0,
        Math.round(Number(doc.invoiceDiscount) || 0),
        Math.round(Number(doc.extraFee) || 0),
        maxNotes > 0 ? String(doc.notes || "").slice(0, maxNotes) : "",
        packedItems
      ];
      const jsonBytes = enc.encode(JSON.stringify(arr));
      return base + bytesToBase64Url(jsonBytes);
    };

    const attempts = [
      [8, 40, 60, true, 40, true],
      [6, 30, 30, false, 30, true],
      [5, 24, 0, false, 24, true],
      [4, 20, 0, false, 20, false],
      [3, 18, 0, false, 16, false],
      [2, 16, 0, false, 14, false],
      [1, 14, 0, false, 12, false]
    ];
    for (const [mi, mt, mn, addr, mm, gc] of attempts) {
      const candidate = makeUrl(mi, mt, mn, addr, mm, gc);
      if (enc.encode(candidate).length <= 405) return candidate;
    }
    return makeUrl(0, 0, 0, false, 14, false);
  }

  function decodeCompactSharePayload(encoded) {
    try {
      const jsonStr = new TextDecoder().decode(base64UrlToBytes(encoded));
      const arr = JSON.parse(jsonStr);
      if (!Array.isArray(arr) || arr[0] !== 1) return null;
      const [yStr, mStr, dStr] = String(arr[4] || "").split("/");
      const issueDate = (Number(yStr) && Number(mStr) && Number(dStr))
        ? { year: Number(yStr), month: Number(mStr), day: Number(dStr) }
        : shamsiOffset(0);
      const items = Array.isArray(arr[18])
        ? arr[18].map((it, idx) => ({
          id: `pub_it_${idx}`,
          title: String(it[0] || "کالا / خدمت"),
          unit: String(it[1] || "عدد"),
          quantity: Number(it[2]) || 1,
          unitPrice: Number(it[3]) || 0,
          lineDiscount: Number(it[4]) || 0
        }))
        : [];
      return {
        doc: {
          id: "public_inline",
          documentNumber: String(arr[1] || ""),
          type: arr[2] === 1 ? "INVOICE" : "PROFORMA",
          status: String(arr[3] || "FINALIZED"),
          issueDate,
          includeValidity: (Number(arr[5]) || 0) > 0,
          validityDays: (Number(arr[5]) || 0) > 0 ? Number(arr[5]) : 7,
          templateId: String(arr[6] || "tpl_formal"),
          includeLogo: true,
          includeStamp: true,
          customer: {
            fullName: String(arr[10] || "مشتری"),
            companyName: String(arr[11] || ""),
            phone: String(arr[12] || ""),
            address: String(arr[13] || "")
          },
          taxPercent: Number(arr[14]) || 0,
          invoiceDiscount: Number(arr[15]) || 0,
          extraFee: Number(arr[16]) || 0,
          notes: String(arr[17] || ""),
          items,
          signatureDataUrl: "",
          signerName: "",
          signedAt: ""
        },
        store: {
          storeName: String(arr[7] || "فروشگاه"),
          guildName: String(arr[8] || ""),
          phone: String(arr[9] || ""),
          mobile: "",
          useBuiltInStamp: Boolean(arr[7])
        }
      };
    } catch (_) {
      return null;
    }
  }

  function buildInvoiceQrPayload(doc, store) {
    const totals = calcTotals(doc);
    const showValidity = isDocumentValidityVisible(doc);
    const expiry = showValidity ? addShamsiDays(doc.issueDate, Number(doc.validityDays) || 7) : null;
    const statusMap = {
      DRAFT: "پیش‌نویس",
      FINALIZED: "نهایی‌شده",
      SENT: "ارسال‌شده",
      APPROVED: "تأییدشده",
      CONVERTED: "تبدیل‌شده به فاکتور"
    };
    const shareUrl = doc.shareId ? buildShortShareUrl(doc) : "";
    const lines = [
      `QuotePro | ${doc.type === "INVOICE" ? "فاکتور فروش" : "پیش‌فاکتور"}`,
      `شماره: ${doc.documentNumber}`,
      store?.storeName ? `فروشنده: ${store.storeName}` : "",
      store?.guildName ? `صنف: ${store.guildName}` : "",
      `خریدار: ${doc.customer?.companyName ? `${doc.customer.companyName} (${doc.customer.fullName})` : (doc.customer?.fullName || "مشتری")}`,
      doc.customer?.phone ? `تماس خریدار: ${doc.customer.phone}` : "",
      showValidity ? `تاریخ: ${formatShamsi(doc.issueDate)} | اعتبار: ${formatShamsi(expiry)}` : `تاریخ: ${formatShamsi(doc.issueDate)}`,
      `اقلام: ${toFaDigits((doc.items || []).length)} ردیف`,
      `مبلغ نهایی: ${formatToman(totals.grandTotal)}`,
      `وضعیت: ${statusMap[doc.status] || doc.status || ""}`,
      shareUrl ? `لینک مشاهده آنلاین: ${shareUrl}` : ""
    ].filter(Boolean);
    return lines.join("\n");
  }

  function gregorianToShamsi(gy, gm, gd) {
    const gDaysInMonth = [0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334];
    const gy2 = gy - 1600;
    const gm2 = gm - 1;
    const gd2 = gd - 1;
    let gDayNo = 365 * gy2 + Math.floor((gy2 + 3) / 4) - Math.floor((gy2 + 99) / 100) + Math.floor((gy2 + 399) / 400);
    gDayNo += gDaysInMonth[gm2] + gd2;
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
    return { year: jy, month: jm + 1, day: jDayNo + 1 };
  }

  function shamsiOffset(daysOffset = 0) {
    const d = new Date();
    d.setDate(d.getDate() + daysOffset);
    return gregorianToShamsi(d.getFullYear(), d.getMonth() + 1, d.getDate());
  }

  function formatShamsi(s, readable = false) {
    if (!s) return "";
    if (readable) {
      return toFaDigits(`${s.day} ${PERSIAN_MONTHS[s.month - 1] || ""} ${s.year}`);
    }
    const mm = String(s.month).padStart(2, "0");
    const dd = String(s.day).padStart(2, "0");
    return toFaDigits(`${s.year}/${mm}/${dd}`);
  }

  function addShamsiDays(s, days) {
    const isLeap = (y) => [1, 5, 9, 13, 17, 22, 26, 30].includes(y % 33);
    const dim = (y, m) => (m <= 6 ? 31 : m <= 11 ? 30 : isLeap(y) ? 30 : 29);
    let y = s.year, m = s.month, d = s.day + days;
    while (d > dim(y, m)) {
      d -= dim(y, m);
      m++;
      if (m > 12) { m = 1; y++; }
    }
    while (d < 1) {
      m--;
      if (m < 1) { m = 12; y--; }
      d += dim(y, m);
    }
    return { year: y, month: m, day: d };
  }

  function sameShamsi(a, b) {
    return a && b && a.year === b.year && a.month === b.month && a.day === b.day;
  }

  function calcTotals(doc) {
    const items = doc.items || [];
    let subBefore = 0;
    let lineDiscounts = 0;
    items.forEach((it) => {
      const q = Number(it.quantity) || 0;
      const p = Number(it.unitPrice) || 0;
      const d = Math.max(0, Number(it.lineDiscount) || 0);
      subBefore += Math.round(q * p);
      lineDiscounts += d;
    });
    const subAfterLine = Math.max(0, subBefore - lineDiscounts);
    const invDisc = Math.min(subAfterLine, Math.max(0, Number(doc.invoiceDiscount) || 0));
    const taxable = Math.max(0, subAfterLine - invDisc);
    const taxPct = Math.min(100, Math.max(0, Number(doc.taxPercent) || 0));
    const taxAmount = Math.round((taxable * taxPct) / 100);
    const extraFee = Math.max(0, Number(doc.extraFee) || 0);
    return {
      subAfterLine,
      invDisc,
      taxAmount,
      extraFee,
      grandTotal: taxable + taxAmount + extraFee
    };
  }

  // --- کاتالوگ ۱۲ قالب رسمی، شرکتی و تشریفاتی پیش‌فاکتور و فاکتور با تفکیک سطح اشتراک ---
  const TEMPLATES = [
    {
      id: "tpl_simple",
      nameFa: "سفید اداری مینیمال",
      desc: "طراحی سفید، خوانا و استاندارد با حاشیه ظریف؛ مناسب چاپ سریع و روزانه",
      cat: "ساده",
      tier: "FREE",
      layout: "CLEAN_MINIMAL",
      badgeTagFa: "پایه • استاندارد",
      primary: "#1E293B",
      accent: "#E2E8F0",
      darkHeader: false
    },
    {
      id: "tpl_formal",
      nameFa: "رسمی سرمه‌ای کلاسیک",
      desc: "سربرگ سرمه‌ای سازمانی با باکس تجمیعی فروشنده/خریدار و جدول رسمی ردیف‌دار",
      cat: "رسمی",
      tier: "FREE",
      layout: "CLASSIC_NAVY",
      badgeTagFa: "کلاسیک سازمانی",
      primary: "#0F2744",
      accent: "#CBD5E1",
      darkHeader: true
    },
    {
      id: "tpl_royal_blue",
      nameFa: "شرکتی دو‌ستونه آبی لاجوردی",
      desc: "کارت‌های مجزای فروشنده و خریدار در کنار هم، نوار تاکیدی کناری و خلاصه مالی برجسته",
      cat: "رسمی",
      tier: "MONTHLY",
      layout: "EXECUTIVE_SPLIT",
      badgeTagFa: "ستونی مدرن",
      primary: "#1E3A8A",
      accent: "#93C5FD",
      darkHeader: true
    },
    {
      id: "tpl_emerald_trade",
      nameFa: "بازرگانی سبز زمردی (کددار)",
      desc: "دفتر بازرگانی رسمی با ستون‌بندی عمودی کامل، تفکیک کد اقتصادی و مهر فروشگاهی",
      cat: "رسمی",
      tier: "MONTHLY",
      layout: "COMMERCE_LEDGER",
      badgeTagFa: "بازرگانی رسمی",
      primary: "#065F46",
      accent: "#D1FAE5",
      darkHeader: true
    },
    {
      id: "tpl_burgundy_legal",
      nameFa: "حقوقی و قراردادی عنابی کلاسیک",
      desc: "قاب دوخطی عنابی و کاغذ کرم تشریفاتی با سربرگ اسنادی ویژه قراردادها و مناقصات",
      cat: "رسمی",
      tier: "MONTHLY",
      layout: "OFFICIAL_LEDGER",
      badgeTagFa: "قراردادی ویژه",
      primary: "#6B1D2F",
      accent: "#F3D5B5",
      darkHeader: true
    },
    {
      id: "tpl_luxury",
      nameFa: "تشریفاتی VIP زغالی و طلایی",
      desc: "قاب طلایی دوخطی، سربرگ مشکی زغالی با پلاک مبلغ طلایی؛ ویژه برندهای ممتاز",
      cat: "لوکس",
      tier: "YEARLY",
      layout: "ROYAL_GOLD_FRAME",
      badgeTagFa: "VIP طلایی",
      primary: "#111827",
      accent: "#C99A2E",
      darkHeader: true
    },
    {
      id: "tpl_diplomatic_teal",
      nameFa: "دیپلماتیک فیروزه‌ای و پلاتینیوم",
      desc: "طراحی مدرن با سربرگ فیروزه‌ای عمیق، نوار پلاتینیوم و کارت دو‌ستونه اجرایی",
      cat: "لوکس",
      tier: "YEARLY",
      layout: "DIPLOMATIC_BORDER",
      badgeTagFa: "دیپلماتیک مدرن",
      primary: "#0E4D5C",
      accent: "#38BDF8",
      darkHeader: true
    },
    {
      id: "tpl_imperial_crimson",
      nameFa: "سلطنتی لاجورد و رزگلد (سند ممتاز)",
      desc: "گواهی‌نامه مالی دوخطی لاجوردی با حاشیه رزگلد، سربرگ مدالی و پلاک مهر تشریفاتی",
      cat: "لوکس",
      tier: "YEARLY",
      layout: "IMPERIAL_CERTIFICATE",
      badgeTagFa: "ممتاز سالانه",
      primary: "#1A1B41",
      accent: "#D49B7E",
      darkHeader: true
    },
    {
      id: "tpl_sample_v1",
      nameFa: "کلاسیک تیره اقیانوسی",
      desc: "سربرگ گرادیانت فیروزه‌ای تیره، پلاک قیمت همرنگ و جدول مدرن با کادر حاشیه‌ای",
      cat: "رسمی",
      tier: "FREE",
      layout: "SAMPLE_V1",
      sampleVariant: "v1",
      sampleTheme: "--head:linear-gradient(135deg,#0b3a4a,#0f5568);--acc:#38bdf8;--soft:#d4effd;--ink:#0f2a35;--line:#cfe0e8;--seal:#0b6b8a",
      badgeTagFa: "کلاسیک تیره",
      primary: "#0B3A4A",
      accent: "#38BDF8",
      darkHeader: true
    },
    {
      id: "tpl_sample_v2",
      nameFa: "مینیمال روشن نیلی",
      desc: "طراحی سفید مدرن با خط تاکیدی نیلی، کارت طرفین حاشیه‌دار و جمع کل برجسته",
      cat: "ساده",
      tier: "FREE",
      layout: "SAMPLE_V2",
      sampleVariant: "v2",
      sampleTheme: "--acc:#4f46e5;--soft:#eef0ff;--ink:#1b1b3a;--line:#e3e5f5;--seal:#4f46e5",
      badgeTagFa: "مینیمال مدرن",
      primary: "#4F46E5",
      accent: "#4F46E5",
      darkHeader: false
    },
    {
      id: "tpl_sample_v3",
      nameFa: "رسمی سبز ستونی (سایدبار)",
      desc: "ساختار دو‌ستونه حرفه‌ای با ستون کناری سبز زمردی برای مشخصات فروشگاه و طرفین",
      cat: "رسمی",
      tier: "MONTHLY",
      layout: "SAMPLE_V3",
      sampleVariant: "v3",
      sampleTheme: "--head:linear-gradient(180deg,#0f6b4f,#0a4a37);--acc:#10b981;--soft:#e4f6ee;--ink:#10261f;--line:#d3e7dd;--seal:#0f6b4f",
      badgeTagFa: "ستونی رسمی",
      primary: "#0F6B4F",
      accent: "#10B981",
      darkHeader: true
    },
    {
      id: "tpl_sample_v4",
      nameFa: "مشکی و طلایی VIP",
      desc: "کاغذ مشکی لوکس با کادر دوخطی طلایی، لوگوی مدور و پلاک مبلغ طلایی",
      cat: "لوکس",
      tier: "YEARLY",
      layout: "SAMPLE_V4",
      sampleVariant: "v4",
      sampleTheme: "--paper:#17171c;--head:#17171c;--acc:#d4a84b;--soft:#22222a;--ink:#f3ead2;--line:#4a4333;--seal:#d4a84b",
      badgeTagFa: "مشکی و طلایی",
      primary: "#17171C",
      accent: "#D4A84B",
      darkHeader: true
    }
  ];

  function getTemplateById(id) {
    return TEMPLATES.find((t) => t.id === id) || TEMPLATES.find((t) => t.id === "tpl_formal") || TEMPLATES[0];
  }

  function isTemplateUnlocked(tpl, acc = state) {
    if (!tpl) return true;
    const isAdmin = acc?.session?.isAdmin === true && acc?.identity === ADMIN_IDENTITY;
    if (isAdmin) return true;
    const plan = acc?.subscription?.plan || "FREE";
    if (tpl.tier === "FREE") return true;
    if (tpl.tier === "MONTHLY") return plan === "MONTHLY" || plan === "YEARLY";
    if (tpl.tier === "YEARLY") return plan === "YEARLY";
    return false;
  }

  function templateTierMeta(tier) {
    const totalCountText = toFaDigits(TEMPLATES.length);
    if (tier === "MONTHLY") {
      return {
        label: "اشتراک ماهانه",
        shortLabel: "ماهانه",
        cls: "tier-monthly",
        requiredPlan: "MONTHLY",
        upgradeLabel: "ارتقا به اشتراک ماهانه (۰.۶۷ دلار)",
        promoMsg: "این قالب حرفه‌ای در اشتراک ماهانه و سالانه فعال می‌شود."
      };
    }
    if (tier === "YEARLY") {
      return {
        label: "اختصاصی سالانه",
        shortLabel: "ویژه سالانه",
        cls: "tier-yearly",
        requiredPlan: "YEARLY",
        upgradeLabel: "ارتقا به اشتراک سالانه (۵ دلار)",
        promoMsg: `این قالب تشریفاتی VIP منحصراً در اشتراک سالانه فعال است (همراه با تمام ${totalCountText} قالب).`
      };
    }
    return {
      label: "رایگان",
      shortLabel: "رایگان",
      cls: "tier-free",
      requiredPlan: null,
      upgradeLabel: "",
      promoMsg: "این قالب برای تمام حساب‌ها رایگان و فعال است."
    };
  }

  function renderTemplateMiniWireframeHtml(t) {
    const style = t.layout;
    if (style === "SAMPLE_V3") {
      return `
        <div class="tpl-mini-wireframe" style="border-color:${t.primary};background:#ffffff;display:grid;grid-template-columns:36% 1fr;gap:4px;padding:3px;">
          <div style="background:${t.primary};border-radius:4px;padding:3px;display:flex;flex-direction:column;gap:3px;">
            <span style="display:block;width:12px;height:12px;border-radius:4px;background:rgba(255,255,255,0.85);"></span>
            <span style="display:block;height:4px;border-radius:2px;background:rgba(255,255,255,0.45);"></span>
            <span style="display:block;height:12px;border-radius:3px;background:rgba(255,255,255,0.22);margin-top:auto;"></span>
          </div>
          <div style="display:flex;flex-direction:column;gap:4px;padding:2px 0;">
            <span class="tpl-mini-line" style="background:${t.accent};height:3px;"></span>
            <span class="tpl-mini-line"></span>
            <span class="tpl-mini-line" style="width:75%;"></span>
            <span class="tpl-mini-total" style="margin-top:auto;background:${t.primary}22;"></span>
          </div>
        </div>
      `;
    }
    if (style === "SAMPLE_V4") {
      return `
        <div class="tpl-mini-wireframe is-double" style="border-color:${t.accent};background:#17171c;">
          <div class="tpl-mini-header is-centered" style="background:transparent;">
            <span style="display:block;width:12px;height:12px;border-radius:50%;background:${t.accent};"></span>
          </div>
          <div class="tpl-mini-blocks">
            <span class="tpl-mini-block" style="background:#22222a;border:1px solid #4a4333;"></span>
            <span class="tpl-mini-block" style="background:#22222a;border:1px solid #4a4333;"></span>
          </div>
          <div class="tpl-mini-lines">
            <span class="tpl-mini-line" style="background:${t.accent};height:2px;"></span>
            <span class="tpl-mini-line" style="background:#4a4333;"></span>
            <span class="tpl-mini-line" style="background:#4a4333;width:72%;"></span>
          </div>
          <div class="tpl-mini-total" style="background:transparent;border:1px solid ${t.accent};"></div>
        </div>
      `;
    }
    const hasDouble = style === "OFFICIAL_LEDGER" || style === "ROYAL_GOLD_FRAME" || style === "IMPERIAL_CERTIFICATE";
    const isCentered = style === "OFFICIAL_LEDGER" || style === "IMPERIAL_CERTIFICATE";
    const isTwin = style === "EXECUTIVE_SPLIT" || style === "DIPLOMATIC_BORDER" || style === "IMPERIAL_CERTIFICATE" || style === "SAMPLE_V1" || style === "SAMPLE_V2";
    const isDarkTotal = style === "ROYAL_GOLD_FRAME" || style === "DIPLOMATIC_BORDER" || style === "IMPERIAL_CERTIFICATE" || style === "SAMPLE_V1";
    const bgTint = style === "OFFICIAL_LEDGER"
      ? "#fdfbf6"
      : style === "ROYAL_GOLD_FRAME"
        ? "#fffefa"
        : style === "IMPERIAL_CERTIFICATE"
          ? "#fcfcff"
          : "#ffffff";
    const hdrBg = t.darkHeader ? t.primary : `${t.accent}`;
    return `
      <div class="tpl-mini-wireframe ${hasDouble ? "is-double" : ""}" style="border-color:${hasDouble ? t.accent : t.primary};background:${bgTint};">
        <div class="tpl-mini-header ${isCentered ? "is-centered" : ""}" style="background:${hdrBg};">
          ${isCentered ? `<span style="display:block;width:24px;height:4px;border-radius:999px;background:${t.accent};"></span>` : ""}
        </div>
        ${isTwin
          ? `<div class="tpl-mini-blocks"><span class="tpl-mini-block" style="background:${t.primary}22;"></span><span class="tpl-mini-block" style="background:${t.accent}55;"></span></div>`
          : `<div class="tpl-mini-block" style="width:100%;height:8px;background:#e2e8f0;"></div>`}
        <div class="tpl-mini-lines">
          <span class="tpl-mini-line" style="background:${t.primary}33;"></span>
          <span class="tpl-mini-line"></span>
          <span class="tpl-mini-line" style="width:76%;"></span>
        </div>
        <div class="tpl-mini-total" style="background:${isDarkTotal ? t.primary : `${t.primary}22`};border:${isDarkTotal ? `1px solid ${t.accent}` : "none"};"></div>
      </div>
    `;
  }

  function createEmptyWorkspace({ userId, fullName, storeName, guildName, phoneOrEmail, passwordHash, isAdmin = false, plan = "FREE" }) {
    const nowMs = Date.now();
    const today = shamsiOffset(0);
    const todayStr = formatShamsi(today);
    return {
      userId,
      identity: normalizeIdentity(phoneOrEmail),
      phoneOrEmail: String(phoneOrEmail || "").trim(),
      passwordHash,
      createdAtMillis: nowMs,
      createdAtShamsi: todayStr,
      lastLoginAtMillis: nowMs,
      lastLoginAtShamsi: todayStr,
      session: {
        userId,
        fullName,
        phoneOrEmail: String(phoneOrEmail || "").trim(),
        isAdmin: Boolean(isAdmin),
        createdAtShamsi: todayStr,
        lastLoginAtShamsi: todayStr,
        lastLoginAtMillis: nowMs
      },
      store: {
        storeName: storeName || "",
        guildName: guildName || "",
        ownerName: fullName || "",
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
        defaultTaxPercent: 0,
        taxCustomized: false,
        defaultValidityEnabled: false,
        defaultValidityDays: 7,
        defaultNotes: ""
      },
      customers: [],
      catalog: [],
      documents: [],
      nextSeq: 1001,
      subscription: {
        plan,
        dailyFreeLimit: 1,
        finalizedToday: 0,
        lastQuotaDay: todayStr
      }
    };
  }

  function loadAccounts() {
    try {
      const raw = localStorage.getItem(ACCOUNTS_KEY);
      if (raw) {
        const list = JSON.parse(raw);
        if (Array.isArray(list)) return list;
      }
    } catch (_) {}
    return [];
  }

  function saveAccounts(list) {
    try {
      localStorage.setItem(ACCOUNTS_KEY, JSON.stringify(list));
    } catch (_) {}
  }

  function purgeInactiveAccounts(accounts, nowMs = Date.now(), activeUserId = localStorage.getItem(ACTIVE_USER_KEY)) {
    const todayStr = formatShamsi(shamsiOffset(0));
    let changed = false;
    let activeExpired = false;
    const remaining = [];

    for (const acc of accounts) {
      if (!acc) continue;
      if (!Number.isFinite(acc.createdAtMillis)) {
        acc.createdAtMillis = nowMs;
        changed = true;
      }
      if (!acc.createdAtShamsi) {
        acc.createdAtShamsi = todayStr;
        changed = true;
      }
      if (!Number.isFinite(acc.lastLoginAtMillis)) {
        acc.lastLoginAtMillis = acc.createdAtMillis || nowMs;
        changed = true;
      }
      if (!acc.lastLoginAtShamsi) {
        acc.lastLoginAtShamsi = acc.createdAtShamsi || todayStr;
        changed = true;
      }
      const isSystemAdmin = acc.identity === ADMIN_IDENTITY && acc.session?.isAdmin === true;
      const isExpired = !isSystemAdmin && (nowMs - acc.lastLoginAtMillis >= INACTIVITY_EXPIRY_MS);
      if (isExpired) {
        changed = true;
        if (activeUserId && acc.userId === activeUserId) {
          activeExpired = true;
        }
      } else {
        remaining.push(acc);
      }
    }

    if (activeExpired) {
      try {
        localStorage.removeItem(ACTIVE_USER_KEY);
      } catch (_) {}
    }
    if (changed) {
      saveAccounts(remaining);
    }
    return {
      remaining,
      activeExpired,
      removedCount: accounts.length - remaining.length
    };
  }

  let initialExpiredNotice = null;
  let initialPlanExpiredToast = null;

  function loadPendingPayment() {
    try {
      const raw = localStorage.getItem(PENDING_PAYMENT_KEY);
      if (!raw) return null;
      const obj = JSON.parse(raw);
      if (!obj || !obj.orderId) return null;
      if (obj.createdAtMillis && Date.now() - Number(obj.createdAtMillis) > 24 * 60 * 60 * 1000) {
        localStorage.removeItem(PENDING_PAYMENT_KEY);
        return null;
      }
      return obj;
    } catch (_) {
      return null;
    }
  }

  function savePendingPayment(pending) {
    try {
      if (!pending || !pending.orderId) {
        localStorage.removeItem(PENDING_PAYMENT_KEY);
      } else {
        localStorage.setItem(
          PENDING_PAYMENT_KEY,
          JSON.stringify({ ...pending, createdAtMillis: pending.createdAtMillis || Date.now() })
        );
      }
    } catch (_) {}
  }

  function enforceSubscriptionExpiry(acc, nowMs = Date.now()) {
    if (!acc) return false;
    const isSystemAdmin = acc.identity === ADMIN_IDENTITY && acc.session?.isAdmin === true;
    if (isSystemAdmin) return false;
    const sub = acc.subscription;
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

  function loadActiveWorkspace() {
    const activeId = localStorage.getItem(ACTIVE_USER_KEY);
    const nowMs = Date.now();
    const { remaining, activeExpired } = purgeInactiveAccounts(loadAccounts(), nowMs, activeId);
    if (activeExpired) {
      initialExpiredNotice = "حساب کاربری شما به دلیل عدم ورود به مدت یک سال (۳۶۵ روز) به‌صورت خودکار حذف شد.";
      return null;
    }
    if (!activeId) return null;
    const acc = remaining.find((a) => a.userId === activeId);
    if (!acc) return null;

    const todayStr = formatShamsi(shamsiOffset(0));
    acc.lastLoginAtMillis = nowMs;
    acc.lastLoginAtShamsi = todayStr;
    if (acc.session) {
      acc.session.isAdmin = acc.identity === ADMIN_IDENTITY && acc.session.isAdmin === true;
      acc.session.createdAtShamsi = acc.createdAtShamsi || todayStr;
      acc.session.lastLoginAtShamsi = todayStr;
      acc.session.lastLoginAtMillis = nowMs;
    }
    if (acc.subscription && acc.subscription.lastQuotaDay !== todayStr) {
      acc.subscription.finalizedToday = 0;
      acc.subscription.lastQuotaDay = todayStr;
    }
    if (enforceSubscriptionExpiry(acc, nowMs)) {
      initialPlanExpiredToast = "مدت اشتراک شما به پایان رسید و حساب به پلن پایه (رایگان) بازگشت.";
    }
    saveAccounts(remaining);
    return acc;
  }

  let state = loadActiveWorkspace();

  let ui = {
    route: "dashboard", // dashboard | documents | customers | catalog | create | detail | templates | store | account | admin
    selectedDocId: null,
    templateTargetDocId: null,
    selectedTemplatePreviewId: null,
    templateTierFilter: "ALL",
    authRegisterMode: false,
    authLoading: false,
    authForm: {
      fullName: "",
      storeName: "",
      guildName: "",
      phoneOrEmail: "",
      password: "",
      confirmPassword: "",
      rememberCredentials: true
    },
    expiredNotice: initialExpiredNotice,
    cloudAccounts: null,
    cloudAccountsLoading: false,
    docSearch: "",
    docFilter: "ALL",
    statsPeriod: "ALL",
    custSearch: "",
    catSearch: "",
    catFilter: "ALL",
    adminSearch: "",
    draft: null,
    modal: null,
    qrShareState: null,
    publicShare: null,
    aiLoading: false,
    pendingPayment: null,
    paymentLoading: false,
    paymentChecking: false,
    postAuthAction: null,
    toast: null
  };

  async function callAuthApi(action, payload = {}, explicitToken = undefined) {
    const token = explicitToken === undefined ? localStorage.getItem(AUTH_TOKEN_KEY) : explicitToken;
    const headers = { "Content-Type": "application/json" };
    if (token) headers["Authorization"] = `Bearer ${token}`;
    const res = await fetch("/api/auth", {
      method: "POST",
      headers,
      body: JSON.stringify({ action, ...payload })
    });
    const data = await res.json().catch(() => ({}));
    return { ok: res.ok && data?.ok !== false, status: res.status, data };
  }

  async function callPaymentApi(action, payload = {}) {
    const token = localStorage.getItem(AUTH_TOKEN_KEY);
    const headers = { "Content-Type": "application/json" };
    if (token) headers["Authorization"] = `Bearer ${token}`;
    const res = await fetch("/api/payment", {
      method: "POST",
      headers,
      body: JSON.stringify({ action, ...payload })
    });
    const data = await res.json().catch(() => ({}));
    return { ok: res.ok && data?.ok !== false, status: res.status, data };
  }

  let paymentPollTimer = null;
  let paymentPollAttempts = 0;

  function stopPendingPaymentPolling() {
    if (paymentPollTimer) {
      clearInterval(paymentPollTimer);
      paymentPollTimer = null;
    }
    paymentPollAttempts = 0;
  }

  function startPendingPaymentPolling() {
    stopPendingPaymentPolling();
    if (!ui.pendingPayment || !state || !localStorage.getItem(AUTH_TOKEN_KEY)) return;
    paymentPollTimer = setInterval(() => {
      if (!ui.pendingPayment || !state || paymentPollAttempts >= 30) {
        stopPendingPaymentPolling();
        return;
      }
      paymentPollAttempts += 1;
      checkPendingBluPayOrder(true);
    }, 4000);
  }

  async function checkPendingBluPayOrder(silent = false) {
    const token = localStorage.getItem(AUTH_TOKEN_KEY);
    if (!state || !token || ui.paymentChecking) return;
    const orderId = ui.pendingPayment?.orderId || "";
    ui.paymentChecking = true;
    if (!silent) render();
    try {
      const res = await callPaymentApi("check_order", { orderId });
      if (res.ok && res.data?.workspace) {
        state = res.data.workspace;
        enforceSubscriptionExpiry(state);
        saveState(true);
      }
      if (res.ok && res.data?.status === "PAID") {
        ui.pendingPayment = null;
        savePendingPayment(null);
        stopPendingPaymentPolling();
        const planTitle = state?.subscription?.plan === "YEARLY" ? "اشتراک سالانه" : "اشتراک ماهانه";
        const expText = state?.subscription?.planExpiryShamsi ? ` (اعتبار تا ${state.subscription.planExpiryShamsi})` : "";
        showToast(`پرداخت تایید شد و ${planTitle} بلافاصله برای شما فعال گردید${expText}.`);
      } else if (!silent) {
        showToast(res.data?.error || "پرداخت هنوز از سمت درگاه BluPay تایید نهایی نشده است؛ پس از تکمیل پرداخت دوباره بررسی کنید.");
      }
    } catch (_) {
      if (!silent) showToast("خطا در بررسی وضعیت پرداخت با سرور.");
    } finally {
      ui.paymentChecking = false;
      render();
    }
  }

  let cloudSaveTimer = null;
  function queueCloudWorkspaceSave() {
    const token = localStorage.getItem(AUTH_TOKEN_KEY);
    if (!state || !token) return;
    clearTimeout(cloudSaveTimer);
    const snapshot = JSON.parse(JSON.stringify(state));
    cloudSaveTimer = setTimeout(async () => {
      try {
        const res = await callAuthApi("sync_save", { workspace: snapshot }, token);
        if (res.ok && res.data?.workspace && state && state.userId === res.data.workspace.userId) {
          state.subscription = res.data.workspace.subscription || state.subscription;
        }
      } catch (_) {}
    }, 350);
  }

  async function syncActiveWorkspaceFromCloud() {
    const token = localStorage.getItem(AUTH_TOKEN_KEY);
    if (!state || !token) return;
    try {
      const prevPlan = state?.subscription?.plan || "FREE";
      const res = await callAuthApi("sync_get", {}, token);
      if (res.ok && res.data?.workspace) {
        state = res.data.workspace;
        const localExpiredNow = enforceSubscriptionExpiry(state);
        saveState(true);
        if ((prevPlan !== "FREE" && state.subscription?.plan === "FREE") || localExpiredNow) {
          showToast("مدت اشتراک شما به پایان رسید و حساب به پلن پایه (رایگان) بازگشت.");
        } else {
          render();
        }
      } else if (res.status === 410 || res.data?.code === "account_expired") {
        const accounts = loadAccounts().filter((a) => a.identity !== state?.identity);
        saveAccounts(accounts);
        localStorage.removeItem(ACTIVE_USER_KEY);
        localStorage.removeItem(AUTH_TOKEN_KEY);
        savePendingPayment(null);
        stopPendingPaymentPolling();
        state = null;
        ui.expiredNotice = res.data?.error || "حساب کاربری شما به دلیل عدم ورود به مدت یک سال (۳۶۵ روز) حذف شد.";
        render();
      }
    } catch (_) {}
  }

  async function refreshAdminCloudAccounts() {
    const token = localStorage.getItem(AUTH_TOKEN_KEY);
    if (!state?.session?.isAdmin || !token || ui.cloudAccountsLoading) return;
    ui.cloudAccountsLoading = true;
    try {
      const res = await callAuthApi("admin_list", {}, token);
      if (res.ok && Array.isArray(res.data?.accounts)) {
        ui.cloudAccounts = res.data.accounts;
      }
    } catch (_) {
    } finally {
      ui.cloudAccountsLoading = false;
      if (ui.route === "admin") render();
    }
  }

  function saveState(skipCloudSync = false) {
    if (!state) return;
    const nowMs = Date.now();
    const todayStr = formatShamsi(shamsiOffset(0));
    enforceSubscriptionExpiry(state, nowMs);
    state.createdAtMillis = state.createdAtMillis || nowMs;
    state.createdAtShamsi = state.createdAtShamsi || todayStr;
    state.lastLoginAtMillis = nowMs;
    state.lastLoginAtShamsi = todayStr;
    if (state.session) {
      state.session.createdAtShamsi = state.createdAtShamsi;
      state.session.lastLoginAtShamsi = todayStr;
      state.session.lastLoginAtMillis = nowMs;
    }
    const accounts = loadAccounts();
    const idx = accounts.findIndex((a) => a.userId === state.userId);
    if (idx >= 0) accounts[idx] = state;
    else accounts.push(state);
    saveAccounts(accounts);
    localStorage.setItem(ACTIVE_USER_KEY, state.userId);
    if (!skipCloudSync) {
      queueCloudWorkspaceSave();
    }
  }

  function showToast(msg) {
    ui.toast = msg;
    render();
    setTimeout(() => {
      if (ui.toast === msg) {
        ui.toast = null;
        render();
      }
    }, 3400);
  }

  function resolveStoreDefaultTax(store) {
    if (!store) return 0;
    const raw = store.defaultTaxPercent;
    if (raw === undefined || raw === null || raw === "") return 0;
    const num = Number(raw);
    if (!Number.isFinite(num)) return 0;
    if (num === 9 && store.taxCustomized !== true) return 0;
    return Math.min(100, Math.max(0, num));
  }

  function resolveStoreValidityEnabled(store) {
    return Boolean(store && store.defaultValidityEnabled === true);
  }

  function resolveStoreDefaultValidityDays(store) {
    const num = Math.round(Number(store?.defaultValidityDays) || 0);
    if (!Number.isFinite(num) || num < 1) return 7;
    return Math.min(365, num);
  }

  function isDocumentValidityVisible(doc) {
    return Boolean(doc && doc.includeValidity === true && Number(doc.validityDays) > 0);
  }

  function initNewDraft() {
    const year = shamsiOffset(0).year;
    ui.draft = {
      documentNumber: toFaDigits(`QP-${year}-${state.nextSeq}`),
      type: "PROFORMA",
      customerId: "manual",
      customerName: "",
      customerCompany: "",
      customerPhone: "",
      customerAddress: "",
      quickItemTitle: "",
      quickItemUnit: "عدد",
      quickItemQty: 1,
      quickItemPrice: "",
      issueDate: shamsiOffset(0),
      includeValidity: resolveStoreValidityEnabled(state.store),
      validityDays: resolveStoreDefaultValidityDays(state.store),
      items: [],
      invoiceDiscount: 0,
      taxPercent: resolveStoreDefaultTax(state.store),
      extraFee: 0,
      notes: state.store.defaultNotes || "",
      templateId: "tpl_formal",
      includeLogo: true,
      includeStamp: true,
      signatureDataUrl: "",
      signerName: "",
      signedAt: ""
    };
  }

  function loadDocIntoDraft(doc) {
    if (!doc) return;
    const cust = doc.customer || {};
    ui.draft = {
      editingDocId: doc.id,
      originalStatus: doc.status || "DRAFT",
      shareId: doc.shareId || "",
      documentNumber: String(doc.documentNumber || ""),
      type: doc.type === "INVOICE" ? "INVOICE" : "PROFORMA",
      customerId: cust.id || doc.customerId || "manual",
      customerName: String(cust.fullName ?? doc.customerName ?? ""),
      customerCompany: String(cust.companyName ?? doc.customerCompany ?? ""),
      customerPhone: String(cust.phone ?? doc.customerPhone ?? ""),
      customerAddress: String(cust.address ?? doc.customerAddress ?? ""),
      quickItemTitle: "",
      quickItemUnit: "عدد",
      quickItemQty: 1,
      quickItemPrice: "",
      issueDate: doc.issueDate ? { ...doc.issueDate } : shamsiOffset(0),
      includeValidity: isDocumentValidityVisible(doc),
      validityDays: Number(doc.validityDays) > 0
        ? Math.min(365, Math.round(Number(doc.validityDays)))
        : resolveStoreDefaultValidityDays(state.store),
      items: Array.isArray(doc.items)
        ? doc.items.map((it, idx) => ({
          id: it.id || `line_${Date.now()}_${idx}`,
          catalogId: it.catalogId || undefined,
          title: String(it.title || ""),
          unit: String(it.unit || "عدد"),
          quantity: Number(it.quantity) || 1,
          unitPrice: Number(it.unitPrice) || 0,
          lineDiscount: Number(it.lineDiscount) || 0
        }))
        : [],
      invoiceDiscount: Math.max(0, Number(doc.invoiceDiscount) || 0),
      taxPercent: Number.isFinite(Number(doc.taxPercent)) ? Math.min(100, Math.max(0, Number(doc.taxPercent))) : 0,
      extraFee: Math.max(0, Number(doc.extraFee) || 0),
      notes: String(doc.notes || ""),
      templateId: doc.templateId || "tpl_formal",
      includeLogo: doc.includeLogo !== false,
      includeStamp: doc.includeStamp !== false,
      signatureDataUrl: String(doc.signatureDataUrl || ""),
      signerName: String(doc.signerName || ""),
      signedAt: String(doc.signedAt || "")
    };
  }

  function resolveDraftCustomer(d) {
    const fallback = state.customers.find((c) => c.id === d.customerId) || null;
    const fullName = (d.customerName ?? fallback?.fullName ?? "").trim() || "مشتری حضوری";
    const companyName = (d.customerCompany ?? fallback?.companyName ?? "").trim();
    const phone = (d.customerPhone ?? fallback?.phone ?? "").trim();
    const address = (d.customerAddress ?? fallback?.address ?? "").trim();
    return {
      id: d.customerId || "manual",
      fullName,
      companyName,
      phone,
      address
    };
  }

  function statusBadgeHtml(status) {
    const map = {
      DRAFT: ["پیش‌نویس", "badge-draft"],
      FINALIZED: ["نهایی‌شده", "badge-final"],
      SENT: ["ارسال‌شده", "badge-sent"],
      APPROVED: ["تأییدشده", "badge-approved"],
      CONVERTED: ["تبدیل به فاکتور", "badge-approved"]
    };
    const [label, cls] = map[status] || ["نامشخص", "badge-draft"];
    return `<span class="badge ${cls}">${label}</span>`;
  }

  function renderStoreLogoHtml(store, sizePx = 52) {
    if (store.logoDataUrl) {
      return `<img src="${esc(store.logoDataUrl)}" alt="لوگوی فروشگاه" style="width:${sizePx}px;height:${sizePx}px;border-radius:10px;object-fit:cover;background:#fff;border:1px solid #cbd5e1;" />`;
    }
    const monogram = (store.storeName || "ف").trim().slice(0, 2) || "ف";
    return `<div class="store-monogram" style="width:${sizePx}px;height:${sizePx}px;">${esc(monogram)}</div>`;
  }

  function renderSampleVariantSheetHtml(doc, tpl, interactiveSig = false, storeOverride = null) {
    const store = storeOverride || state?.store || {};
    const totals = calcTotals(doc);
    const showValidity = isDocumentValidityVisible(doc);
    const expiry = showValidity ? addShamsiDays(doc.issueDate, Number(doc.validityDays) || 7) : null;
    const v = tpl.sampleVariant;
    const storeName = store.storeName || "نام فروشگاه";
    const monogram = storeName.trim().slice(0, 1) || "ق";
    const logoBadge = doc.includeLogo
      ? (store.logoDataUrl
        ? `<img src="${esc(store.logoDataUrl)}" alt="لوگو" class="qp-lg-img" />`
        : `<div class="qp-lg">${esc(monogram)}</div>`)
      : "";
    const contactLine = [
      store.phone ? `تلفن: ${store.phone}` : "",
      store.mobile ? `همراه: ${store.mobile}` : ""
    ].filter(Boolean).join(" | ");

    const itemsRows = (doc.items || []).map((it, idx) => {
      const lineTotal = Math.max(0, Math.round((Number(it.quantity) || 0) * (Number(it.unitPrice) || 0)) - (Number(it.lineDiscount) || 0));
      return `
        <tr>
          <td>${toFaDigits(idx + 1)}</td>
          <td>${esc(it.title)}</td>
          <td>${toFaDigits(it.quantity)} ${esc(it.unit)}</td>
          <td dir="ltr">${formatToman(it.unitPrice, false)}</td>
          <td dir="ltr">${Number(it.lineDiscount) > 0 ? formatToman(it.lineDiscount, false) : "۰"}</td>
          <td dir="ltr">${formatToman(lineTotal, false)}</td>
        </tr>
      `;
    }).join("");

    const builtInSvgStamp = `<svg class="qp-st" viewBox="0 0 100 100" fill="none" stroke="currentColor"><circle cx="50" cy="50" r="46" stroke-width="3"/><circle cx="50" cy="50" r="39" stroke-width="1.2"/><path d="M32 52l12 11 24-27" stroke-width="5" stroke-linecap="round" stroke-linejoin="round"/><text x="50" y="26" style="font-size:8.5px" fill="currentColor" stroke="none" text-anchor="middle" font-weight="800">${esc(storeName.slice(0, 16))}</text><text x="50" y="86" style="font-size:7.5px" fill="currentColor" stroke="none" text-anchor="middle">QuotePro</text></svg>`;
    let stampVisual = "";
    if (doc.includeStamp) {
      if (store.stampDataUrl) {
        stampVisual = `<img src="${esc(store.stampDataUrl)}" alt="مهر فروشگاه" class="qp-stamp-img" />`;
      } else if (store.useBuiltInStamp && store.storeName) {
        stampVisual = builtInSvgStamp;
      }
    }
    const sellerSigVisual = store.sellerSignatureDataUrl
      ? `<img src="${esc(store.sellerSignatureDataUrl)}" alt="امضای فروشنده" class="qp-sig-img" />`
      : "";
    const sellerBoxBody = (stampVisual || sellerSigVisual)
      ? `<div class="qp-sig-media">${stampVisual}${sellerSigVisual}</div>`
      : `<span class="qp-ph">${doc.includeStamp ? "محل مهر و امضای فروشنده" : "بدون مهر"}</span>`;

    const buyerBoxBody = doc.signatureDataUrl
      ? `<div class="qp-sig-media"><img src="${esc(doc.signatureDataUrl)}" alt="امضای خریدار" class="qp-sig-img" /></div>`
      : `<span class="qp-ph">${interactiveSig ? "برای ثبت امضا کلیک کنید" : "محل مهر و امضای خریدار"}</span>`;

    const buyerTitle = doc.customer?.companyName
      ? `${doc.customer.companyName} (${doc.customer.fullName})`
      : (doc.customer?.fullName || "-");

    return `
      <div class="doc-sheet qp-sample qp-${v}" style="${esc(tpl.sampleTheme)}">
        <div class="qp-top">
          <header class="qp-hd">
            <div class="qp-brand">
              ${logoBadge}
              <div>
                <b>${esc(storeName)}</b>
                ${store.guildName ? `<small>صنف: ${esc(store.guildName)}</small>` : ""}
                ${contactLine ? `<small>${esc(contactLine)}</small>` : ""}
              </div>
            </div>
            <div class="qp-meta">
              <span class="qp-tag">${doc.type === "INVOICE" ? "فاکتور فروش" : "پیش‌فاکتور"}</span>
              <div><b>شماره: ${esc(doc.documentNumber)}</b></div>
              <div>تاریخ: ${formatShamsi(doc.issueDate)}</div>
            </div>
          </header>
          <section class="qp-parties">
            <div class="qp-box">
              <h4>مشخصات فروشنده</h4>
              <p>
                <b>${esc(storeName)}</b>
                ${store.economicCode ? `کد اقتصادی: ${esc(store.economicCode)}<br>` : ""}
                ${esc(store.address || "-")}
              </p>
            </div>
            <div class="qp-box">
              <h4>مشخصات خریدار</h4>
              <p>
                <b>${esc(buyerTitle)}</b>
                ${showValidity ? `اعتبار تا: ${formatShamsi(expiry)}` : ""}
                ${doc.customer?.phone ? `${showValidity ? "<br>" : ""}تماس: ${esc(doc.customer.phone)}` : ""}
                ${doc.customer?.address ? `${showValidity || doc.customer?.phone ? "<br>" : ""}${esc(doc.customer.address)}` : ""}
              </p>
            </div>
          </section>
        </div>

        <div class="qp-main">
          <div class="qp-table-wrap">
            <table class="qp-table">
              <thead>
                <tr>
                  <th>ردیف</th>
                  <th>شرح کالا / خدمت</th>
                  <th>تعداد</th>
                  <th>فی (تومان)</th>
                  <th>تخفیف</th>
                  <th>جمع کل</th>
                </tr>
              </thead>
              <tbody>${itemsRows || `<tr><td colspan="6" style="text-align:center;opacity:0.65;">آیتمی ثبت نشده است</td></tr>`}</tbody>
            </table>
          </div>

          <div class="qp-tot">
            <div><span>جمع اقلام:</span><span>${formatToman(totals.subAfterLine)}</span></div>
            ${totals.invDisc > 0 ? `<div><span>تخفیف کل:</span><span>- ${formatToman(totals.invDisc)}</span></div>` : ""}
            ${doc.taxPercent > 0 ? `<div><span>مالیات و عوارض (${toFaDigits(doc.taxPercent)}٪):</span><span>${formatToman(totals.taxAmount)}</span></div>` : ""}
            ${totals.extraFee > 0 ? `<div><span>هزینه جانبی:</span><span>${formatToman(totals.extraFee)}</span></div>` : ""}
            <div class="qp-g"><span>مبلغ نهایی قابل پرداخت:</span><span>${formatToman(totals.grandTotal)}</span></div>
          </div>

          <div class="qp-sig">
            <div class="qp-sg">
              <b>مهر و امضای فروشنده</b>
              ${sellerBoxBody}
              <em>${esc(store.ownerName || storeName)}</em>
            </div>
            <div class="qp-sg" ${interactiveSig ? `data-action="open-sig" style="cursor:pointer;"` : ""}>
              <b>مهر و امضای خریدار</b>
              ${buyerBoxBody}
              <em>${doc.signerName ? `${esc(doc.signerName)} (${esc(doc.signedAt)})` : esc(doc.customer?.fullName || "")}</em>
            </div>
          </div>

          ${doc.notes ? `<p class="qp-note">${esc(doc.notes)}</p>` : ""}
        </div>
      </div>
    `;
  }

  function renderDocumentSheetHtml(doc, template, interactiveSig = false, storeOverride = null) {
    const store = storeOverride || state?.store || {};
    const tpl = template || TEMPLATES[0];
    if (tpl.sampleVariant) {
      return renderSampleVariantSheetHtml(doc, tpl, interactiveSig, store);
    }
    const totals = calcTotals(doc);
    const showValidity = isDocumentValidityVisible(doc);
    const expiry = showValidity ? addShamsiDays(doc.issueDate, Number(doc.validityDays) || 7) : null;
    const style = tpl.layout || "CLASSIC_NAVY";
    const isLuxury = tpl.cat === "لوکس";
    const isFormal = tpl.cat === "رسمی" || isLuxury;
    const hasDoubleFrame = style === "OFFICIAL_LEDGER" || style === "ROYAL_GOLD_FRAME" || style === "IMPERIAL_CERTIFICATE";
    const useTwinPartyCards = style === "EXECUTIVE_SPLIT" || style === "DIPLOMATIC_BORDER" || style === "IMPERIAL_CERTIFICATE";
    const useCenteredMedallionHeader = style === "OFFICIAL_LEDGER" || style === "IMPERIAL_CERTIFICATE";
    const useDarkTableHeader = style === "ROYAL_GOLD_FRAME" || style === "DIPLOMATIC_BORDER" || style === "IMPERIAL_CERTIFICATE" || style === "OFFICIAL_LEDGER";
    const useDarkTotalPlaque = style === "ROYAL_GOLD_FRAME" || style === "DIPLOMATIC_BORDER" || style === "IMPERIAL_CERTIFICATE";
    const useExecutiveStripe = style === "EXECUTIVE_SPLIT" || style === "DIPLOMATIC_BORDER";

    const themeClass = style === "OFFICIAL_LEDGER"
      ? "theme-parchment"
      : style === "ROYAL_GOLD_FRAME"
        ? "theme-ivory"
        : style === "IMPERIAL_CERTIFICATE"
          ? "theme-imperial"
          : style === "COMMERCE_LEDGER"
            ? "theme-commerce"
            : "";

    const headerBg = style === "DIPLOMATIC_BORDER"
      ? `background: linear-gradient(120deg, ${tpl.primary}, #0a3642, ${tpl.primary}); color: #fff;`
      : tpl.darkHeader
        ? `background: ${tpl.primary}; color: #fff;`
        : `background: linear-gradient(90deg, ${tpl.accent}88, #ffffff); color: #0f172a;`;
    const subColor = tpl.darkHeader ? "rgba(255,255,255,0.84)" : "#475569";

    const itemsRows = (doc.items || []).map((it, idx) => {
      const lineTotal = Math.max(0, Math.round((Number(it.quantity) || 0) * (Number(it.unitPrice) || 0)) - (Number(it.lineDiscount) || 0));
      return `
        <tr>
          <td style="text-align:center;width:44px;">${toFaDigits(idx + 1)}</td>
          <td>${esc(it.title)}</td>
          <td style="text-align:center;">${toFaDigits(it.quantity)} ${esc(it.unit)}</td>
          <td style="text-align:left;direction:ltr;">${formatToman(it.unitPrice, false)}</td>
          <td style="text-align:left;direction:ltr;color:#059669;">${Number(it.lineDiscount) > 0 ? formatToman(it.lineDiscount, false) : "۰"}</td>
          <td style="text-align:left;direction:ltr;"><strong>${formatToman(lineTotal, false)}</strong></td>
        </tr>
      `;
    }).join("");

    const logoHtml = doc.includeLogo ? renderStoreLogoHtml(store, 54) : "";

    let stampHtml = "";
    if (doc.includeStamp) {
      if (store.stampDataUrl) {
        stampHtml = `<img src="${esc(store.stampDataUrl)}" alt="مهر فروشگاه" style="max-width:82px;max-height:80px;object-fit:contain;transform:rotate(-6deg);" />`;
      } else if (store.useBuiltInStamp && store.storeName) {
        stampHtml = `<div class="stamp-box"><span>${esc(store.storeName.slice(0, 18))}</span>${store.guildName ? `<span style="font-size:0.56rem;margin-top:2px;">${esc(store.guildName.slice(0, 14))}</span>` : ""}</div>`;
      }
    }

    const sellerSigHtml = store.sellerSignatureDataUrl
      ? `<img src="${esc(store.sellerSignatureDataUrl)}" alt="امضای فروشنده" style="max-height:74px;max-width:140px;object-fit:contain;" />`
      : "";

    const sellerVisualHtml = (stampHtml || sellerSigHtml)
      ? `<div class="doc-seller-visual">${stampHtml}${sellerSigHtml}</div>`
      : `<div style="height:86px;display:flex;align-items:center;justify-content:center;color:#94a3b8;font-size:0.78rem;">${doc.includeStamp ? "محل مهر و امضای فروشنده" : "بدون مهر"}</div>`;

    const buyerSigHtml = doc.signatureDataUrl
      ? `<img src="${esc(doc.signatureDataUrl)}" alt="امضای خریدار" style="max-height:82px;max-width:100%;object-fit:contain;" />`
      : `<div style="height:86px;display:flex;align-items:center;justify-content:center;color:#94a3b8;font-size:0.78rem;">${interactiveSig ? "برای ثبت امضا کلیک کنید" : "محل مهر و امضای خریدار"}</div>`;

    const contactParts = [
      store.phone ? `تلفن: ${store.phone}` : "",
      store.mobile ? `همراه: ${store.mobile}` : ""
    ].filter(Boolean).join(" | ");

    const badgeBg = tpl.darkHeader ? tpl.accent : tpl.primary;
    const badgeTextColor = hexLuminance(badgeBg) > 0.55
      ? (isLuxury || style === "OFFICIAL_LEDGER" ? "#0F172A" : tpl.primary)
      : "#FFFFFF";

    const topAccentHtml = (isLuxury || style === "OFFICIAL_LEDGER")
      ? `<div class="doc-ornamental-bar"><span style="flex:2;background:${tpl.accent};"></span><span style="flex:1;background:${tpl.primary};"></span><span style="flex:2;background:${tpl.accent};"></span></div>`
      : isFormal
        ? `<div class="doc-top-bar" style="background:${tpl.primary};"></div>`
        : "";

    const headerHtml = useCenteredMedallionHeader
      ? `
        <div class="doc-sheet-header centered-header" style="${headerBg}border-bottom-color:${tpl.accent};">
          ${logoHtml}
          <div style="font-size:1.08rem;font-weight:800;">${esc(store.storeName || "نام فروشگاه")}</div>
          ${store.guildName ? `<div style="font-size:0.8rem;font-weight:700;color:${tpl.accent};">صنف: ${esc(store.guildName)}</div>` : ""}
          ${contactParts ? `<div style="font-size:0.76rem;color:${subColor};">${esc(contactParts)}</div>` : ""}
          <div class="doc-medallion-pill" style="background:${badgeBg};color:${badgeTextColor};">
            <span>${doc.type === "INVOICE" ? "فاکتور فروش" : "پیش‌فاکتور"}</span>
            <span>•</span>
            <span>شماره: ${esc(doc.documentNumber)}</span>
            <span>•</span>
            <span>تاریخ: ${formatShamsi(doc.issueDate)}</span>
          </div>
        </div>
      `
      : `
        <div class="doc-sheet-header" style="${headerBg}border-bottom-color:${isLuxury ? tpl.accent : "#cbd5e1"};${useExecutiveStripe ? `border-right:6px solid ${tpl.accent};` : ""}">
          <div style="display:flex;align-items:center;gap:12px;">
            ${logoHtml}
            <div>
              <div style="font-size:1.05rem;font-weight:800;">${esc(store.storeName || "نام فروشگاه")}</div>
              ${store.guildName ? `<div style="font-size:0.8rem;font-weight:700;color:${tpl.darkHeader && (isLuxury || useExecutiveStripe) ? tpl.accent : subColor};">صنف: ${esc(store.guildName)}</div>` : ""}
              ${contactParts ? `<div style="font-size:0.76rem;color:${subColor};">${esc(contactParts)}</div>` : ""}
            </div>
          </div>
          <div style="text-align:left;">
            <span class="badge" style="border-radius:6px;padding:4px 12px;background:${badgeBg};color:${badgeTextColor};">
              ${doc.type === "INVOICE" ? "فاکتور فروش" : "پیش‌فاکتور"}
            </span>
            <div style="font-weight:700;margin-top:6px;font-size:0.86rem;">شماره: ${esc(doc.documentNumber)}</div>
            <div style="font-size:0.76rem;color:${subColor};">تاریخ: ${formatShamsi(doc.issueDate)}</div>
          </div>
        </div>
      `;

    const partyHtml = useTwinPartyCards
      ? `
        <div class="twin-party-grid">
          <div class="twin-party-card">
            <div class="twin-card-head" style="background:${tpl.primary}18;color:${tpl.primary};">مشخصات فروشنده</div>
            <div class="twin-card-body">
              <strong>${esc(store.storeName || "-")}</strong>
              ${store.economicCode ? `<div style="font-size:0.76rem;color:#475569;">کد اقتصادی: ${esc(store.economicCode)}</div>` : ""}
              ${store.address ? `<div style="font-size:0.76rem;color:#475569;">${esc(store.address)}</div>` : ""}
            </div>
          </div>
          <div class="twin-party-card" style="border-color:${tpl.accent}aa;">
            <div class="twin-card-head" style="background:${tpl.accent}44;color:#0f172a;">مشخصات خریدار</div>
            <div class="twin-card-body">
              <strong>${esc(doc.customer?.companyName ? `${doc.customer.companyName} (${doc.customer.fullName})` : doc.customer?.fullName || "-")}</strong>
              ${showValidity ? `<div style="font-size:0.78rem;color:${tpl.primary};font-weight:700;">اعتبار تا: ${formatShamsi(expiry)}</div>` : ""}
              ${doc.customer?.phone ? `<div style="font-size:0.76rem;color:#475569;">تماس: ${esc(doc.customer.phone)}</div>` : ""}
              ${doc.customer?.address ? `<div style="font-size:0.76rem;color:#475569;">${esc(doc.customer.address)}</div>` : ""}
            </div>
          </div>
        </div>
      `
      : `
        <div class="doc-party-box">
          <div class="doc-seller-row">
            <div class="row-between">
              <strong style="color:${tpl.primary};font-size:0.86rem;">فروشنده: ${esc(store.storeName || "-")}</strong>
              ${store.economicCode ? `<span style="font-size:0.78rem;color:#475569;">کد اقتصادی: ${esc(store.economicCode)}</span>` : ""}
            </div>
            ${store.address ? `<div style="font-size:0.78rem;color:#475569;margin-top:2px;">نشانی فروشنده: ${esc(store.address)}</div>` : ""}
          </div>
          <div class="doc-buyer-row">
            <div class="row-between">
              <strong style="font-size:0.88rem;">خریدار: ${esc(doc.customer?.companyName ? `${doc.customer.companyName} (${doc.customer.fullName})` : doc.customer?.fullName || "-")}</strong>
              ${showValidity ? `<span style="font-size:0.8rem;color:${tpl.primary};font-weight:700;">اعتبار تا: ${formatShamsi(expiry)}</span>` : ""}
            </div>
            ${doc.customer?.phone ? `<div style="font-size:0.78rem;color:#475569;margin-top:2px;">شماره تماس: ${esc(doc.customer.phone)}</div>` : ""}
            ${doc.customer?.address ? `<div style="font-size:0.78rem;color:#475569;">نشانی خریدار: ${esc(doc.customer.address)}</div>` : ""}
          </div>
        </div>
      `;

    const theadBg = useDarkTableHeader ? tpl.primary : `${tpl.primary}18`;
    const theadFg = useDarkTableHeader
      ? (isLuxury || style === "OFFICIAL_LEDGER" ? tpl.accent : "#ffffff")
      : tpl.primary;

    const totalsBoxStyle = useDarkTotalPlaque
      ? `background:${tpl.primary};color:#ffffff;border-color:${tpl.accent};`
      : `background:#f8fafc;border-color:${isFormal ? `${tpl.primary}55` : "#cbd5e1"};`;
    const totalsLabelDivider = useDarkTotalPlaque ? `rgba(255,255,255,0.22)` : "#cbd5e1";
    const grandTotalColor = useDarkTotalPlaque ? tpl.accent : tpl.primary;

    return `
      <div class="doc-sheet ${isFormal ? "is-formal" : ""} ${hasDoubleFrame ? "has-double-frame" : ""} ${themeClass}" style="border-color:${hasDoubleFrame || isLuxury ? tpl.accent : tpl.primary};">
        <div class="doc-inner-frame" style="${hasDoubleFrame ? `border-color:${tpl.primary}55;` : ""}">
          ${topAccentHtml}
          ${headerHtml}

          <div class="doc-sheet-body">
            ${partyHtml}

            <div class="doc-table-wrap" style="border-color:${isFormal ? `${tpl.primary}66` : "#cbd5e1"};">
              <table class="doc-table">
                <thead style="background:${theadBg};color:${theadFg};">
                  <tr>
                    <th style="text-align:center;width:44px;">ردیف</th>
                    <th>شرح کالا / خدمت</th>
                    <th style="text-align:center;">تعداد</th>
                    <th style="text-align:left;">فی (تومان)</th>
                    <th style="text-align:left;">تخفیف</th>
                    <th style="text-align:left;">جمع کل</th>
                  </tr>
                </thead>
                <tbody>${itemsRows || `<tr><td colspan="6" style="text-align:center;color:#94a3b8;">آیتمی ثبت نشده است</td></tr>`}</tbody>
              </table>
            </div>

            <div class="doc-totals-box ${useDarkTotalPlaque ? "dark-plaque" : ""}" style="${totalsBoxStyle}">
              <div class="row-between"><span>جمع اقلام:</span><span>${formatToman(totals.subAfterLine)}</span></div>
              ${totals.invDisc > 0 ? `<div class="row-between" style="color:${useDarkTotalPlaque ? "#6ee7b7" : "#059669"};"><span>تخفیف کل:</span><span>- ${formatToman(totals.invDisc)}</span></div>` : ""}
              ${doc.taxPercent > 0 ? `<div class="row-between"><span>مالیات و عوارض (${toFaDigits(doc.taxPercent)}٪):</span><span>${formatToman(totals.taxAmount)}</span></div>` : ""}
              ${totals.extraFee > 0 ? `<div class="row-between"><span>هزینه جانبی:</span><span>${formatToman(totals.extraFee)}</span></div>` : ""}
              <hr style="border:none;border-top:1px solid ${totalsLabelDivider};margin:8px 0;" />
              <div class="row-between" style="font-size:0.98rem;font-weight:800;color:${grandTotalColor};">
                <span>مبلغ نهایی قابل پرداخت:</span>
                <span>${formatToman(totals.grandTotal)}</span>
              </div>
            </div>

            ${doc.notes ? `<div class="doc-notes-box" style="border-color:${hasDoubleFrame ? `${tpl.accent}99` : "#e2e8f0"};"><strong style="color:${tpl.primary};">توضیحات:</strong> ${esc(doc.notes)}</div>` : ""}

            <div class="grid-2 doc-signatures-grid">
              <div class="doc-sig-box" style="border-color:${hasDoubleFrame ? `${tpl.accent}aa` : "#cbd5e1"};">
                <div style="font-size:0.78rem;font-weight:700;color:#334155;">مهر و امضای فروشنده</div>
                ${sellerVisualHtml}
                <div style="font-size:0.76rem;color:#334155;">${esc(store.ownerName || store.storeName)}</div>
              </div>
              <div class="doc-sig-box" ${interactiveSig ? `data-action="open-sig"` : ""} style="border-color:${doc.signatureDataUrl ? tpl.primary : (hasDoubleFrame ? `${tpl.accent}aa` : "#cbd5e1")};${interactiveSig ? "cursor:pointer;" : ""}">
                <div style="font-size:0.78rem;font-weight:700;color:#334155;">مهر و امضای خریدار</div>
                ${buyerSigHtml}
                <div style="font-size:0.76rem;color:#334155;">${doc.signerName ? `${esc(doc.signerName)} (${esc(doc.signedAt)})` : esc(doc.customer?.fullName || "")}</div>
              </div>
            </div>
          </div>
        </div>
      </div>
    `;
  }

  function triggerDocumentPdfPrint(doc) {
    const prevTitle = document.title;
    const safeNum = toEnDigits(doc?.documentNumber || "Document").replace(/[^\w\-]+/g, "-");
    document.title = `QuotePro-${safeNum}`;
    const restore = () => {
      document.title = prevTitle;
      window.removeEventListener("afterprint", restore);
    };
    window.addEventListener("afterprint", restore);
    window.print();
    setTimeout(restore, 1500);
  }

  async function publishPublicDocument(doc) {
    if (!doc || !state) return { ok: false, fallbackUrl: encodeCompactShareUrl(doc, state.store) };
    const shareId = ensureDocShareId(doc);
    const shortUrl = buildShortShareUrl(doc);
    const token = localStorage.getItem(AUTH_TOKEN_KEY);
    if (!token) {
      return { ok: false, reason: "no_token", shareId, url: encodeCompactShareUrl(doc, state.store) };
    }
    try {
      const res = await fetch("/api/public-doc", {
        method: "POST",
        headers: {
          "Content-Type": "application/json",
          "Authorization": `Bearer ${token}`
        },
        body: JSON.stringify({ shareId, doc, store: state.store })
      });
      const data = await res.json().catch(() => ({}));
      if (res.ok && data?.ok) {
        doc.sharePublishedAt = Date.now();
        saveState(true);
        return { ok: true, shareId, url: shortUrl };
      }
      return { ok: false, reason: data?.code || "server_error", shareId, url: encodeCompactShareUrl(doc, state.store) };
    } catch (_) {
      return { ok: false, reason: "network", shareId, url: encodeCompactShareUrl(doc, state.store) };
    }
  }

  async function loadPublicShare(shareId) {
    try {
      const res = await fetch(`/api/public-doc?id=${encodeURIComponent(shareId)}`);
      const data = await res.json().catch(() => ({}));
      if (res.ok && data?.ok && data.doc) {
        if (ui.publicShare && ui.publicShare.shareId === shareId) {
          ui.publicShare.loading = false;
          ui.publicShare.error = null;
          ui.publicShare.doc = data.doc;
          ui.publicShare.store = data.store || {};
          render();
        }
        return;
      }
      if (ui.publicShare && ui.publicShare.shareId === shareId && !ui.publicShare.doc) {
        ui.publicShare.loading = false;
        ui.publicShare.error = data?.error || "سند مورد نظر یافت نشد یا هنوز منتشر نشده است.";
        render();
      }
    } catch (_) {
      if (ui.publicShare && ui.publicShare.shareId === shareId && !ui.publicShare.doc) {
        ui.publicShare.loading = false;
        ui.publicShare.error = "خطا در ارتباط با سرور برای دریافت فاکتور.";
        render();
      }
    }
  }

  function renderPublicShareView() {
    const ps = ui.publicShare;
    const isLoggedIn = Boolean(state && state.session);
    const exitLabel = isLoggedIn ? "بازگشت به پنل من" : "ورود / ساخت فاکتور با QuotePro";

    if (ps.loading && !ps.doc) {
      return `
        <div class="public-share-shell">
          <div class="public-share-toolbar card no-print">
            <div class="public-share-brand">
              <img src="./assets/icon.png" alt="QuotePro" />
              <div>
                <strong>QuotePro</strong>
                <div class="page-sub">مشاهده آنلاین فاکتور و پیش‌فاکتور رسمی</div>
              </div>
            </div>
            <button type="button" class="btn btn-outline" data-action="exit-public-share">${exitLabel}</button>
          </div>
          <div class="card stack" style="text-align:center;padding:34px 20px;">
            <strong>در حال دریافت اطلاعات فاکتور...</strong>
            <div class="page-sub">لطفاً چند لحظه صبر کنید.</div>
          </div>
        </div>
      `;
    }

    if (ps.error && !ps.doc) {
      return `
        <div class="public-share-shell">
          <div class="public-share-toolbar card no-print">
            <div class="public-share-brand">
              <img src="./assets/icon.png" alt="QuotePro" />
              <div>
                <strong>QuotePro</strong>
                <div class="page-sub">نمایش عمومی سند</div>
              </div>
            </div>
            <button type="button" class="btn btn-primary" data-action="exit-public-share">${exitLabel}</button>
          </div>
          <div class="card stack" style="text-align:center;padding:32px 20px;">
            <strong style="color:#fecaca;">امکان نمایش فاکتور وجود ندارد</strong>
            <div class="page-sub">${esc(ps.error)}</div>
            <div style="display:flex;justify-content:center;gap:10px;flex-wrap:wrap;margin-top:6px;">
              ${ps.shareId ? `<button type="button" class="btn btn-outline" data-action="retry-public-share">تلاش مجدد</button>` : ""}
              <button type="button" class="btn btn-primary" data-action="exit-public-share">${exitLabel}</button>
            </div>
          </div>
        </div>
      `;
    }

    const doc = ps.doc;
    const store = ps.store || {};
    const tpl = getTemplateById(doc.templateId);
    const totals = calcTotals(doc);
    return `
      <div class="public-share-shell">
        <div class="public-share-toolbar card no-print">
          <div class="public-share-brand">
            <img src="./assets/icon.png" alt="QuotePro" />
            <div>
              <strong>${esc(store.storeName || "QuotePro")}</strong>
              <div class="page-sub">
                ${doc.type === "INVOICE" ? "فاکتور فروش" : "پیش‌فاکتور"} شماره ${esc(doc.documentNumber || "-")}
                • مبلغ کل: ${formatToman(totals.grandTotal)}
                ${statusBadgeHtml(doc.status)}
              </div>
            </div>
          </div>
          <div class="public-share-actions">
            <button type="button" class="btn btn-navy" data-action="print-public-doc">چاپ / دانلود PDF فارسی</button>
            <button type="button" class="btn btn-outline" data-action="copy-public-share-url">کپی لینک فاکتور</button>
            <button type="button" class="btn btn-primary" data-action="exit-public-share">${exitLabel}</button>
          </div>
        </div>

        <div class="public-share-sheet-wrap">
          ${renderDocumentSheetHtml(doc, tpl, false, store)}
        </div>
      </div>
    `;
  }

  // --- رندر صفحات ---
  function renderAuth() {
    const isReg = ui.authRegisterMode;
    const af = ui.authForm || {};
    const passVal = af.password || "";
    const hasSavedCreds = hasRememberedAuthCredentials();
    return `
      <div class="auth-wrap">
        <div class="auth-stage">
          <div class="auth-glass auth-card stack">
            <div class="auth-brand-row">
              <div class="auth-brand-left">
                <img src="./assets/icon.png" alt="QuotePro" class="auth-brand-logo" />
                <div>
                  <h1 class="auth-brand-name">QuotePro</h1>
                  <p class="auth-brand-sub">صدور پیش‌فاکتور و فاکتور رسمی</p>
                </div>
              </div>
              <span class="auth-pill-badge">وب و اندروید</span>
            </div>

            ${ui.expiredNotice ? `
              <div class="notice-warn" id="auth-expired-notice">
                <span>${esc(ui.expiredNotice)}</span>
                <button type="button" class="auth-glass-btn" style="min-height:30px;padding:2px 10px;font-size:0.74rem;" data-action="dismiss-expired-notice">بستن</button>
              </div>
            ` : ""}

            <div class="auth-tabs" role="tablist" aria-label="حالت احراز هویت">
              <button type="button" class="auth-tab-btn ${!isReg ? "active" : ""}" data-action="auth-mode" data-mode="login">ورود به حساب</button>
              <button type="button" class="auth-tab-btn ${isReg ? "active" : ""}" data-action="auth-mode" data-mode="register">ثبت‌نام فروشگاه</button>
            </div>

            <form id="auth-form" class="stack" method="post" autocomplete="on">
              ${isReg ? `
                <div class="field">
                  <label>نام و نام خانوادگی مدیر *</label>
                  <input class="input" name="fullName" autocomplete="name" value="${esc(af.fullName || "")}" placeholder="نام مدیر یا مسئول فروش" required />
                </div>
                <div class="field">
                  <label>نام فروشگاه یا شرکت *</label>
                  <input class="input" name="storeName" autocomplete="organization" value="${esc(af.storeName || "")}" placeholder="نام کسب‌وکار شما" required />
                </div>
                <div class="field">
                  <label>نام صنف / رسته شغلی *</label>
                  <input class="input" name="guildName" value="${esc(af.guildName || "")}" placeholder="مثلاً: تجهیزات اداری، تأسیسات، پوشاک..." required />
                </div>
              ` : ""}
              <div class="field">
                <label for="auth-username-input">شماره موبایل یا ایمیل *</label>
                <input class="input" id="auth-username-input" type="text" name="phoneOrEmail" autocomplete="username" inputmode="email" value="${esc(af.phoneOrEmail || "")}" placeholder="۰۹۱۲..." required />
              </div>
              <div class="field">
                <label for="auth-password-input">رمز عبور قوی *</label>
                <div class="auth-pwd-wrap">
                  <input class="input" id="auth-password-input" type="password" name="password" autocomplete="${isReg ? "new-password" : "current-password"}" value="${esc(passVal)}" placeholder="حداقل ۸ کاراکتر، حروف بزرگ و کوچک، عدد و نماد" required />
                  <button type="button" class="auth-pwd-toggle" data-action="toggle-auth-pwd" data-target="auth-password-input">نمایش</button>
                </div>
              </div>
              <div id="auth-pwd-checklist">
                ${(isReg || passVal.length > 0)
                  ? renderPasswordChecklistHtml(passVal)
                  : `<div class="page-sub">الزام رمز عبور قوی: حداقل ۸ کاراکتر شامل حروف بزرگ و کوچک انگلیسی، عدد و نماد (مثل @ # $ ! %).</div>`}
              </div>
              ${isReg ? `
                <div class="field">
                  <label for="auth-confirm-password-input">تکرار رمز عبور *</label>
                  <div class="auth-pwd-wrap">
                    <input class="input" id="auth-confirm-password-input" type="password" name="confirmPassword" autocomplete="new-password" value="${esc(af.confirmPassword || "")}" placeholder="رمز عبور را مجدداً وارد کنید" required />
                    <button type="button" class="auth-pwd-toggle" data-action="toggle-auth-pwd" data-target="auth-confirm-password-input">نمایش</button>
                  </div>
                </div>
              ` : ""}
              <div class="auth-cred-bar">
                <label class="auth-remember-label" for="auth-remember-cb">
                  <input type="checkbox" id="auth-remember-cb" name="rememberCredentials" ${af.rememberCredentials !== false ? "checked" : ""} />
                  <span>ذخیره شماره تماس / ایمیل و رمز عبور</span>
                </label>
                <div class="auth-cred-btns">
                  <button type="button" class="auth-mini-btn" data-action="save-auth-creds">ذخیره مشخصات</button>
                  ${hasSavedCreds ? `<button type="button" class="auth-mini-btn is-danger" data-action="clear-auth-creds">حذف ذخیره</button>` : ""}
                </div>
              </div>
              <button type="submit" class="btn btn-lg auth-submit-btn" ${ui.authLoading ? "disabled" : ""}>
                ${ui.authLoading ? "در حال اتصال به سرور..." : (isReg ? "ثبت‌نام و ساخت پروفایل اختصاصی" : "ورود به پنل فروش")}
              </button>
            </form>

            <div class="page-sub" style="line-height:1.6;">
              ${isReg
                ? "با ثبت‌نام، پروفایل اختصاصی فروشگاه شما ذخیره می‌شود و با همین شماره تماس یا ایمیل و رمز عبور می‌توانید در اپلیکیشن اندروید QuotePro نیز وارد شوید. حساب‌های بدون ورود به مدت ۱ سال (۳۶۵ روز) به‌صورت خودکار حذف می‌شوند."
                : "اگر قبلاً در وب‌سایت یا اپلیکیشن اندروید ثبت‌نام کرده‌اید، با همان شماره تماس یا ایمیل و رمز عبور قوی وارد شوید."}
            </div>

            <div class="auth-secondary-links">
              <a href="./quotepro.apk" class="auth-glass-btn" download="QuotePro.apk">دانلود نسخه اندروید (APK)</a>
              <a href="/blog/" class="auth-glass-btn">وبلاگ و آموزش‌ها</a>
            </div>
          </div>

          <section class="auth-glass auth-features-card" aria-label="امکانات QuotePro">
            <div>
              <span class="auth-pill-badge">ساخت پیش‌فاکتور رایگان بدون نصب نرم‌افزار</span>
              <h2 class="auth-hero-title" style="margin-top:10px;">ابزار آنلاین محاسبه و صدور فاکتور و پیش‌فاکتور</h2>
              <p class="auth-hero-desc" style="margin-top:6px;">QuotePro یک نرم‌افزار صدور فاکتور برای کسب‌وکارهای کوچک است که امکان صدور پیش‌فاکتور آنلاین، مدیریت مشتریان و دریافت خروجی PDF فارسی را روی موبایل و دسکتاپ فراهم می‌کند.</p>
            </div>
            <div class="auth-feature-grid">
              <div class="auth-feature-item">
                <strong>ساخت فاکتور با لوگوی شرکت و مهر</strong>
                طراحی فاکتور با مهر و امضا، درج لوگوی فروشگاه و انتخاب قالب‌های رسمی متنوع.
              </div>
              <div class="auth-feature-item">
                <strong>محاسبه خودکار مبلغ فاکتور</strong>
                ثبت کالا یا ساخت پیش‌فاکتور برای فروش خدمات با محاسبه خودکار تخفیف، مالیات و جمع کل.
              </div>
              <div class="auth-feature-item">
                <strong>ساخت فاکتور PDF فارسی</strong>
                دریافت فوری خروجی PDF فارسی با تقویم شمسی و اشتراک‌گذاری سریع برای مشتری.
              </div>
              <div class="auth-feature-item">
                <strong>همگام‌سازی ابری وب و اندروید</strong>
                دسترسی یکپارچه به اسناد، کالاها و مشتریان با همان حساب کاربری در گوشی و مرورگر.
              </div>
            </div>
            <div class="auth-guide-links">
              <a href="/blog/create-online-proforma-invoice/" class="auth-guide-chip">چگونه پیش‌فاکتور آنلاین بسازیم؟</a>
              <a href="/blog/professional-invoice-design/" class="auth-guide-chip">چگونه فاکتور فروش طراحی کنیم؟</a>
              <a href="/blog/digital-stamp-and-signature-on-invoice/" class="auth-guide-chip">طراحی فاکتور با مهر و امضا</a>
              <a href="/blog/sample-proforma-invoice-goods-services/" class="auth-guide-chip">دانلود نمونه پیش‌فاکتور فروش کالا</a>
            </div>
          </section>
        </div>
      </div>
    `;
  }

  function isApprovedDocument(doc) {
    return Boolean(doc && (doc.status === "APPROVED" || doc.status === "CONVERTED"));
  }

  function formatCompactToman(amount) {
    const val = Math.round(Number(amount) || 0);
    if (val >= 1000000000) {
      const b = (val / 1000000000).toFixed(val % 1000000000 === 0 ? 0 : 1).replace(/\.0$/, "");
      return `${toFaDigits(b)} م‌ت`;
    }
    if (val >= 1000000) {
      const m = (val / 1000000).toFixed(val % 1000000 === 0 ? 0 : 1).replace(/\.0$/, "");
      return `${toFaDigits(m)} م`;
    }
    if (val >= 1000) {
      const k = Math.round(val / 1000);
      return `${toFaDigits(k)} ه‍`;
    }
    return toFaDigits(val);
  }

  function computeApprovedInvoiceStats(docs, period = "ALL") {
    const today = shamsiOffset(0);
    const matchesPeriod = (d) => {
      if (period === "TODAY") return sameShamsi(d?.issueDate, today);
      if (period === "MONTH") {
        return d?.issueDate && d.issueDate.year === today.year && d.issueDate.month === today.month;
      }
      return true;
    };

    const periodDocs = docs.filter(matchesPeriod);
    const approvedDocs = periodDocs.filter(isApprovedDocument);
    const pendingDocs = periodDocs.filter((d) => !isApprovedDocument(d));

    let approvedTotal = 0;
    let approvedSubTotal = 0;
    let approvedTaxTotal = 0;
    let approvedDiscountTotal = 0;
    let approvedExtraTotal = 0;
    let approvedInvoicesCount = 0;
    let approvedProformasCount = 0;

    const customerMap = new Map();
    approvedDocs.forEach((d) => {
      const t = calcTotals(d);
      const lineDiscSum = (d.items || []).reduce((acc, it) => acc + Math.max(0, Number(it.lineDiscount) || 0), 0);
      approvedTotal += t.grandTotal;
      approvedSubTotal += t.subAfterLine;
      approvedTaxTotal += t.taxAmount;
      approvedDiscountTotal += t.invDisc + lineDiscSum;
      approvedExtraTotal += t.extraFee;
      if (d.type === "INVOICE") approvedInvoicesCount += 1;
      else approvedProformasCount += 1;

      const custName = (d.customer?.companyName || d.customer?.fullName || "مشتری حضوری").trim();
      const prev = customerMap.get(custName) || { name: custName, count: 0, total: 0 };
      prev.count += 1;
      prev.total += t.grandTotal;
      customerMap.set(custName, prev);
    });

    const pendingTotal = pendingDocs.reduce((acc, d) => acc + calcTotals(d).grandTotal, 0);
    const periodGrandTotal = approvedTotal + pendingTotal;
    const approvedAverage = approvedDocs.length ? Math.round(approvedTotal / approvedDocs.length) : 0;
    const approvalRateCount = periodDocs.length ? Math.round((approvedDocs.length / periodDocs.length) * 100) : 0;
    const approvalRateAmount = periodGrandTotal > 0 ? Math.round((approvedTotal / periodGrandTotal) * 100) : 0;

    // روند ماهانه کلیه فاکتورهای تأییدشده (تا ۶ ماه شمسی اخیر)
    const monthMap = new Map();
    docs.filter(isApprovedDocument).forEach((d) => {
      const y = Number(d?.issueDate?.year) || today.year;
      const m = Number(d?.issueDate?.month) || today.month;
      const key = `${y}-${String(m).padStart(2, "0")}`;
      const existing = monthMap.get(key) || {
        key,
        year: y,
        month: m,
        shortLabel: PERSIAN_MONTHS[m - 1] || toFaDigits(m),
        fullLabel: `${PERSIAN_MONTHS[m - 1] || toFaDigits(m)} ${toFaDigits(y)}`,
        count: 0,
        total: 0
      };
      existing.count += 1;
      existing.total += calcTotals(d).grandTotal;
      monthMap.set(key, existing);
    });

    const monthlyTrend = Array.from(monthMap.values())
      .sort((a, b) => a.key.localeCompare(b.key))
      .slice(-6);
    const maxMonthTotal = monthlyTrend.reduce((mx, m) => Math.max(mx, m.total), 0);
    monthlyTrend.forEach((m) => {
      m.pct = maxMonthTotal > 0 ? Math.max(10, Math.round((m.total / maxMonthTotal) * 100)) : 0;
    });

    const topCustomers = Array.from(customerMap.values())
      .sort((a, b) => b.total - a.total)
      .slice(0, 3);
    const maxCustTotal = topCustomers[0]?.total || 0;
    topCustomers.forEach((c) => {
      c.pct = maxCustTotal > 0 ? Math.max(12, Math.round((c.total / maxCustTotal) * 100)) : 0;
    });

    return {
      period,
      periodDocs,
      approvedDocs,
      pendingDocs,
      approvedTotal,
      approvedSubTotal,
      approvedTaxTotal,
      approvedDiscountTotal,
      approvedExtraTotal,
      pendingTotal,
      periodGrandTotal,
      approvedAverage,
      approvedInvoicesCount,
      approvedProformasCount,
      approvalRateCount,
      approvalRateAmount,
      monthlyTrend,
      topCustomers
    };
  }

  function renderApprovedAnalyticsSection(docs) {
    const period = ui.statsPeriod || "ALL";
    const stats = computeApprovedInvoiceStats(docs, period);
    const radius = 44;
    const circumference = 2 * Math.PI * radius;
    const filledLen = (Math.min(100, Math.max(0, stats.approvalRateAmount)) / 100) * circumference;
    const periodLabel = period === "TODAY" ? "امروز" : period === "MONTH" ? "ماه جاری" : "کل دوره";

    return `
      <section id="approved-analytics-section" class="card analytics-card stack" aria-label="آمار فاکتورهای تأییدشده مشتری">
        <div class="analytics-header">
          <div class="analytics-title-wrap">
            <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
              <h2 class="analytics-title">آمار و جمع کل فاکتورهای تأییدشده مشتری</h2>
              <span class="analytics-live-pill">محاسبه خودکار</span>
            </div>
            <p class="page-sub">گزارش لحظه‌ای فروش قطعی پس از ثبت «تأیید مشتری» روی فاکتورها و پیش‌فاکتورها (${esc(periodLabel)})</p>
          </div>
          <div class="analytics-period-tabs" role="tablist" aria-label="بازه زمانی آمار">
            ${[["ALL", "کل دوره"], ["MONTH", "ماه جاری"], ["TODAY", "امروز"]].map(([key, label]) => `
              <button
                type="button"
                class="analytics-period-btn ${period === key ? "active" : ""}"
                data-stats-period="${key}"
                aria-selected="${period === key ? "true" : "false"}"
              >${label}</button>
            `).join("")}
          </div>
        </div>

        <div class="analytics-hero-grid">
          <div class="analytics-hero-total">
            <span class="analytics-hero-kicker">جمع کل فاکتورهای تأییدشده (${esc(periodLabel)})</span>
            <div class="analytics-hero-value">${formatToman(stats.approvedTotal)}</div>
            <div class="analytics-hero-meta">
              <span class="analytics-meta-chip is-emerald">${toFaDigits(stats.approvedDocs.length)} سند تأییدشده</span>
              <span class="analytics-meta-chip">${toFaDigits(stats.approvedInvoicesCount)} فاکتور فروش</span>
              <span class="analytics-meta-chip">${toFaDigits(stats.approvedProformasCount)} پیش‌فاکتور</span>
              <span class="analytics-meta-chip">میانگین هر سند: ${formatToman(stats.approvedAverage)}</span>
            </div>
          </div>

          <div class="analytics-gauge-card">
            <div class="analytics-ring-wrap">
              <svg class="analytics-ring-svg" viewBox="0 0 110 110" aria-hidden="true">
                <defs>
                  <linearGradient id="qpApprovedGrad" x1="0%" y1="0%" x2="100%" y2="100%">
                    <stop offset="0%" stop-color="#34d399" />
                    <stop offset="100%" stop-color="#38bdf8" />
                  </linearGradient>
                </defs>
                <circle cx="55" cy="55" r="${radius}" class="analytics-ring-track" />
                <circle
                  cx="55"
                  cy="55"
                  r="${radius}"
                  class="analytics-ring-fill"
                  stroke="url(#qpApprovedGrad)"
                  stroke-dasharray="${filledLen.toFixed(1)} ${circumference.toFixed(1)}"
                />
              </svg>
              <div class="analytics-ring-center">
                <strong>${toFaDigits(stats.approvalRateAmount)}٪</strong>
                <span>سهم ریالی</span>
              </div>
            </div>
            <div class="analytics-gauge-info">
              <strong>نرخ تأیید مشتری</strong>
              <div class="page-sub">${toFaDigits(stats.approvedDocs.length)} از ${toFaDigits(stats.periodDocs.length)} سند (${toFaDigits(stats.approvalRateCount)}٪)</div>
              <div class="analytics-gauge-pending">در انتظار تأیید: ${formatToman(stats.pendingTotal)}</div>
            </div>
          </div>
        </div>

        <div class="analytics-kpi-strip">
          <div class="analytics-mini-tile">
            <span class="analytics-mini-label">خالص اقلام تأییدشده</span>
            <strong class="analytics-mini-val">${formatToman(stats.approvedSubTotal)}</strong>
          </div>
          <div class="analytics-mini-tile">
            <span class="analytics-mini-label">مالیات محاسبه‌شده</span>
            <strong class="analytics-mini-val">${formatToman(stats.approvedTaxTotal)}</strong>
          </div>
          <div class="analytics-mini-tile">
            <span class="analytics-mini-label">تخفیف‌های اعمال‌شده</span>
            <strong class="analytics-mini-val">${formatToman(stats.approvedDiscountTotal)}</strong>
          </div>
          <div class="analytics-mini-tile is-amber">
            <span class="analytics-mini-label">در انتظار تأیید (${toFaDigits(stats.pendingDocs.length)} سند)</span>
            <strong class="analytics-mini-val">${formatToman(stats.pendingTotal)}</strong>
          </div>
        </div>

        ${stats.approvedDocs.length > 0 || stats.monthlyTrend.length > 0 ? `
          <div class="analytics-insights-grid">
            <div class="analytics-subcard">
              <div class="row-between" style="margin-bottom:10px;">
                <strong style="font-size:0.88rem;">روند ماهانه فروش تأییدشده</strong>
                <span class="page-sub">${toFaDigits(stats.monthlyTrend.length)} ماه فعال</span>
              </div>
              ${stats.monthlyTrend.length ? `
                <div class="analytics-bars">
                  ${stats.monthlyTrend.map((m) => `
                    <div class="analytics-bar-col" title="${esc(m.fullLabel)}: ${formatToman(m.total)} (${toFaDigits(m.count)} سند)">
                      <div class="analytics-bar-val">${formatCompactToman(m.total)}</div>
                      <div class="analytics-bar-track">
                        <div class="analytics-bar-fill" style="height:${m.pct}%;"></div>
                      </div>
                      <div class="analytics-bar-label">${esc(m.shortLabel)}</div>
                      <div class="analytics-bar-count">${toFaDigits(m.count)} سند</div>
                    </div>
                  `).join("")}
                </div>
              ` : `<div class="page-sub">داده‌ای برای نمایش نمودار ماهانه ثبت نشده است.</div>`}
            </div>

            <div class="analytics-subcard">
              <div class="row-between" style="margin-bottom:10px;">
                <strong style="font-size:0.88rem;">برترین مشتریان تأییدشده</strong>
                <span class="page-sub">${esc(periodLabel)}</span>
              </div>
              ${stats.topCustomers.length ? `
                <div class="analytics-customer-list">
                  ${stats.topCustomers.map((c, idx) => `
                    <div class="analytics-customer-row">
                      <div class="row-between" style="gap:8px;">
                        <div style="display:flex;align-items:center;gap:8px;min-width:0;">
                          <span class="analytics-rank-badge">${toFaDigits(idx + 1)}</span>
                          <span class="analytics-cust-name">${esc(c.name)}</span>
                        </div>
                        <strong class="analytics-cust-total">${formatToman(c.total)}</strong>
                      </div>
                      <div class="analytics-cust-bar-wrap">
                        <div class="analytics-cust-bar-fill" style="width:${c.pct}%;"></div>
                      </div>
                      <div class="page-sub" style="font-size:0.72rem;">${toFaDigits(c.count)} سند تأییدشده</div>
                    </div>
                  `).join("")}
                </div>
              ` : `<div class="page-sub" style="padding:12px 0;">در بازه «${esc(periodLabel)}» سندی با وضعیت تأیید مشتری ثبت نشده است.</div>`}
            </div>
          </div>
        ` : `
          <div class="analytics-empty-box">
            <strong>هنوز فاکتوری توسط مشتری تأیید نشده است</strong>
            <p class="page-sub">با زدن دکمه «تأیید مشتری» در بخش اسناد یا جزئیات هر فاکتور، جمع کل فاکتورهای تأییدشده، نمودار فروش ماهانه و رتبه‌بندی مشتریان به‌صورت خودکار اینجا محاسبه و نمایش داده می‌شود.</p>
          </div>
        `}

        <div class="analytics-footer-actions">
          <button type="button" class="btn btn-green" data-open-approved-docs="true">مشاهده فاکتورهای تأییدشده (${toFaDigits(docs.filter(isApprovedDocument).length)})</button>
          ${stats.pendingDocs.length > 0 ? `
            <button type="button" class="btn btn-outline" data-nav="documents">مدیریت و تأیید اسناد در انتظار (${toFaDigits(stats.pendingDocs.length)})</button>
          ` : ""}
        </div>
      </section>
    `;
  }

  function renderDashboard() {
    const today = shamsiOffset(0);
    const docs = state.documents;
    const todayProformas = docs.filter((d) => d.type === "PROFORMA" && sameShamsi(d.issueDate, today)).length;
    const approvedDocsAll = docs.filter(isApprovedDocument);
    const approvedCount = approvedDocsAll.length;
    const approvedTotalAll = approvedDocsAll.reduce((acc, d) => acc + calcTotals(d).grandTotal, 0);
    const totalAmount = docs.reduce((acc, d) => acc + calcTotals(d).grandTotal, 0);
    const sub = state.subscription;
    const rem = Math.max(0, sub.dailyFreeLimit - sub.finalizedToday);

    return `
      <div class="stack">
        <div class="hero-card stack">
          <div class="row-between">
            <div style="display:flex;align-items:center;gap:12px;">
              ${renderStoreLogoHtml(state.store, 50)}
              <div>
                <div style="font-size:1.05rem;font-weight:800;color:var(--navy);">${esc(state.store.storeName || "فروشگاه شما")}</div>
                <div class="page-sub">
                  ${state.store.guildName ? `صنف: ${esc(state.store.guildName)} • ` : ""}امروز ${formatShamsi(today, true)}
                </div>
              </div>
            </div>
            <div class="hero-account-actions">
              <button class="btn btn-outline" data-nav="account">
                ${sub.plan === "FREE" ? "حساب پایه" : sub.plan === "MONTHLY" ? "اشتراک ماهانه" : "اشتراک سالانه"}
              </button>
              <a class="btn btn-outline mobile-only-btn mobile-apk-btn" href="./quotepro.apk" download="QuotePro.apk">دانلود نسخه اندروید (APK)</a>
            </div>
          </div>
          <div class="row-between" style="background:var(--muted);padding:10px 12px;border-radius:10px;font-size:0.82rem;">
            <span>${sub.plan === "FREE" ? `سهمیه نهایی‌سازی امروز: ${toFaDigits(rem)} از ۱ سند باقیمانده` : "نهایی‌سازی اسناد در حساب شما نامحدود است"}</span>
            <button class="btn btn-outline" style="min-height:34px;padding:4px 10px;font-size:0.78rem;" data-nav="store">پنل لوگو، مهر و امضا</button>
          </div>
        </div>

        <button class="btn btn-primary btn-lg" data-action="new-quote">+ ایجاد پیش‌فاکتور یا فاکتور جدید</button>

        <div class="grid-4">
          <div class="card">
            <div style="font-size:1.35rem;font-weight:800;color:var(--blue);">${toFaDigits(docs.length)}</div>
            <div class="page-sub">تعداد کل اسناد</div>
          </div>
          <div class="card">
            <div style="font-size:1.35rem;font-weight:800;color:var(--amber);">${toFaDigits(todayProformas)}</div>
            <div class="page-sub">پیش‌فاکتورهای امروز</div>
          </div>
          <div class="card" style="cursor:pointer;" data-open-approved-docs="true" title="مشاهده فاکتورهای تأییدشده">
            <div style="font-size:1.35rem;font-weight:800;color:var(--green);">${toFaDigits(approvedCount)}</div>
            <div class="page-sub">اسناد تأییدشده مشتری</div>
            <div class="kpi-approved-sub">${formatToman(approvedTotalAll)}</div>
          </div>
          <div class="card">
            <div style="font-size:1rem;font-weight:800;color:var(--navy);">${formatToman(totalAmount)}</div>
            <div class="page-sub">مجموع کل اسناد صادرشده</div>
          </div>
        </div>

        ${renderApprovedAnalyticsSection(docs)}

        <div class="row-between">
          <h2 style="font-size:1rem;color:var(--navy);">آخرین اسناد ثبت‌شده</h2>
          <button class="btn btn-outline" style="min-height:36px;padding:4px 12px;" data-nav="documents">مشاهده همه</button>
        </div>

        <div class="stack">
          ${docs.slice(0, 5).map((d) => `
            <div class="card" style="cursor:pointer;" data-open-doc="${esc(d.id)}">
              <div class="row-between">
                <div style="display:flex;gap:8px;align-items:center;">
                  <span class="badge ${d.type === "INVOICE" ? "badge-final" : "badge-draft"}">${d.type === "INVOICE" ? "فاکتور" : "پیش‌فاکتور"}</span>
                  <strong>${esc(d.documentNumber)}</strong>
                </div>
                ${statusBadgeHtml(d.status)}
              </div>
              <div class="row-between" style="margin-top:8px;">
                <div>
                  <div>${esc(d.customer?.companyName || d.customer?.fullName || "مشتری")}</div>
                  <div class="page-sub">تاریخ: ${formatShamsi(d.issueDate)}</div>
                </div>
                <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
                  ${d.status === "DRAFT" ? `<button type="button" class="btn btn-outline doc-quick-edit-btn" data-edit-doc="${esc(d.id)}">✎ ویرایش کامل</button>` : ""}
                  <strong style="color:var(--blue);">${formatToman(calcTotals(d).grandTotal)}</strong>
                </div>
              </div>
            </div>
          `).join("") || `
            <div class="card stack" style="text-align:center;padding:24px;">
              <strong>هنوز سندی ثبت نشده است</strong>
              <p class="page-sub">از بخش «فروشگاه» صنف، لوگو، مهر و امضای خود را ذخیره کنید و اولین سند رسمی را صادر نمایید.</p>
            </div>
          `}
        </div>
      </div>
    `;
  }

  function renderStoreProfile() {
    const s = state.store;
    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <h1 class="page-title">پنل فروشگاه، صنف، لوگو، مهر و امضا</h1>
            <p class="page-sub">اطلاعات این بخش برای حساب شما ذخیره شده و در تمام فاکتورها اعمال می‌شود</p>
          </div>
          <button class="btn btn-outline" data-nav="dashboard">بازگشت</button>
        </div>

        <div class="grid-2">
          <div class="card stack">
            <strong>لوگوی فروشگاه</strong>
            <div style="display:flex;align-items:center;gap:14px;">
              ${renderStoreLogoHtml(s, 68)}
              <div class="stack" style="gap:8px;flex:1;">
                <input type="file" id="logo-file-input" accept="image/*" />
                ${s.logoDataUrl ? `<button type="button" class="btn btn-outline" style="min-height:34px;" data-action="clear-logo">حذف لوگو</button>` : ""}
              </div>
            </div>
          </div>

          <div class="card stack">
            <strong>مهر فروشگاه</strong>
            <div style="display:flex;align-items:center;gap:14px;">
              ${s.stampDataUrl
                ? `<img src="${esc(s.stampDataUrl)}" style="width:78px;height:78px;object-fit:contain;border:1px solid var(--border);border-radius:10px;padding:4px;" />`
                : s.useBuiltInStamp && s.storeName
                  ? `<div class="stamp-box"><span>${esc(s.storeName.slice(0, 18))}</span>${s.guildName ? `<span style="font-size:0.56rem;">${esc(s.guildName.slice(0, 14))}</span>` : ""}</div>`
                  : `<div style="width:78px;height:78px;border:1px dashed var(--border);border-radius:10px;display:flex;align-items:center;justify-content:center;font-size:0.75rem;color:#94a3b8;">بدون مهر</div>`}
              <div class="stack" style="gap:8px;flex:1;">
                <input type="file" id="stamp-file-input" accept="image/png,image/*" />
                <div style="display:flex;gap:6px;flex-wrap:wrap;">
                  <button type="button" class="btn btn-outline" style="min-height:34px;font-size:0.8rem;" data-action="toggle-builtin-stamp">${s.useBuiltInStamp ? "غیرفعال کردن مهر خودکار" : "ساخت مهر خودکار"}</button>
                  ${s.stampDataUrl ? `<button type="button" class="btn btn-outline" style="min-height:34px;font-size:0.8rem;" data-action="clear-stamp">حذف تصویر مهر</button>` : ""}
                </div>
              </div>
            </div>
          </div>
        </div>

        <div class="card stack">
          <div class="row-between">
            <strong>امضای فروشنده / مدیر</strong>
            <div style="display:flex;gap:8px;flex-wrap:wrap;">
              <button type="button" class="btn btn-primary" style="min-height:36px;" data-action="open-seller-sig">${s.sellerSignatureDataUrl ? "ترسیم مجدد امضا" : "رسم امضای فروشنده"}</button>
              <label class="btn btn-outline" style="min-height:36px;cursor:pointer;">
                آپلود تصویر امضا
                <input type="file" id="seller-sig-file-input" accept="image/png,image/*" style="display:none;" />
              </label>
              ${s.sellerSignatureDataUrl ? `<button type="button" class="btn btn-danger" style="min-height:36px;" data-action="clear-seller-sig">حذف امضا</button>` : ""}
            </div>
          </div>
          <div class="sig-preview-box">
            ${s.sellerSignatureDataUrl
              ? `<img src="${esc(s.sellerSignatureDataUrl)}" alt="امضای فروشنده" style="max-height:70px;max-width:100%;object-fit:contain;" />`
              : `<span style="color:#64748b;font-size:0.82rem;">هنوز امضایی برای فروشنده ثبت نشده است</span>`}
          </div>
        </div>

        <form id="store-form" class="card stack">
          <div class="grid-2">
            <div class="field"><label>نام فروشگاه / شرکت *</label><input class="input" name="storeName" value="${esc(s.storeName)}" required /></div>
            <div class="field"><label>نام صنف / رسته شغلی *</label><input class="input" name="guildName" placeholder="مثلاً: تجهیزات اداری، تأسیسات..." value="${esc(s.guildName)}" required /></div>
            <div class="field"><label>نام مدیر / فروشنده</label><input class="input" name="ownerName" value="${esc(s.ownerName)}" /></div>
            <div class="field"><label>تلفن ثابت</label><input class="input" name="phone" value="${esc(s.phone)}" /></div>
            <div class="field"><label>شماره همراه</label><input class="input" name="mobile" value="${esc(s.mobile)}" /></div>
            <div class="field"><label>کد اقتصادی</label><input class="input" name="economicCode" value="${esc(s.economicCode)}" /></div>
            <div class="field"><label>شناسه ملی</label><input class="input" name="nationalId" value="${esc(s.nationalId)}" /></div>
            <div class="field"><label>مالیات پیش‌فرض (٪)</label><input class="input" name="defaultTaxPercent" type="number" min="0" max="100" step="0.5" value="${esc(resolveStoreDefaultTax(s))}" /></div>
            <div class="field validity-setting-field">
              <label class="validity-toggle-label" for="store-validity-enabled">
                <input type="checkbox" id="store-validity-enabled" name="defaultValidityEnabled" ${resolveStoreValidityEnabled(s) ? "checked" : ""} />
                <span>اعتبار پیش‌فرض (روز)</span>
              </label>
              <input class="input" id="store-validity-days" name="defaultValidityDays" type="number" min="1" max="365" value="${esc(resolveStoreDefaultValidityDays(s))}" ${resolveStoreValidityEnabled(s) ? "" : "disabled"} />
              <span class="page-sub" id="store-validity-hint" style="font-size:0.74rem;">${resolveStoreValidityEnabled(s) ? "فعال — تاریخ اعتبار در فاکتور نمایش داده می‌شود." : "غیرفعال — فقط در صورت تیک زدن در فاکتور ظاهر می‌شود."}</span>
            </div>
          </div>
          <div class="field"><label>نشانی کامل</label><input class="input" name="address" value="${esc(s.address)}" /></div>
          <div class="field"><label>توضیحات پیش‌فرض پایین سند (اختیاری)</label><textarea class="textarea" name="defaultNotes" rows="2" placeholder="در صورت خالی ماندن، هنگام صدور سند هر متن دلخواه را تایپ کنید">${esc(s.defaultNotes)}</textarea></div>
          <button type="submit" class="btn btn-primary btn-lg">ذخیره اطلاعات فروشگاه</button>
        </form>
      </div>
    `;
  }

  function renderCustomers() {
    const q = ui.custSearch.trim().toLowerCase();
    const list = state.customers.filter((c) =>
      !q || c.fullName.toLowerCase().includes(q) || c.companyName.toLowerCase().includes(q) || c.phone.includes(q)
    );
    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <h1 class="page-title">مدیریت مشتریان</h1>
            <p class="page-sub">${toFaDigits(state.customers.length)} مشتری ثبت‌شده</p>
          </div>
          <button class="btn btn-primary" data-action="open-customer-modal">+ افزودن مشتری</button>
        </div>

        <input class="input" id="cust-search-input" placeholder="جستجو بر اساس نام، شرکت یا موبایل..." value="${esc(ui.custSearch)}" />

        <div class="grid-2">
          ${list.map((c) => `
            <div class="card stack" style="gap:8px;">
              <div class="row-between">
                <div>
                  <strong>${esc(c.fullName)}</strong>
                  ${c.companyName ? `<div style="font-size:0.82rem;color:var(--blue);">${esc(c.companyName)}</div>` : ""}
                </div>
                <div style="display:flex;gap:6px;">
                  <button class="btn btn-outline" style="min-height:36px;padding:4px 10px;" data-edit-cust="${esc(c.id)}">ویرایش</button>
                  <button class="btn btn-danger" style="min-height:36px;padding:4px 10px;" data-del-cust="${esc(c.id)}">حذف</button>
                </div>
              </div>
              <div class="page-sub">تلفن: ${esc(c.phone)} ${c.code ? `• کد ملی/اقتصادی: ${esc(c.code)}` : ""}</div>
              ${c.address ? `<div class="page-sub">${esc(c.address)}</div>` : ""}
            </div>
          `).join("") || `<div class="card">هنوز مشتری ثبت نشده است.</div>`}
        </div>
      </div>
    `;
  }

  function renderCatalog() {
    const q = ui.catSearch.trim().toLowerCase();
    const list = state.catalog.filter((it) => {
      const mType = ui.catFilter === "ALL" || it.type === ui.catFilter;
      const mQ = !q || it.title.toLowerCase().includes(q) || it.sku.toLowerCase().includes(q);
      return mType && mQ;
    });
    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <h1 class="page-title">کالاها و خدمات</h1>
            <p class="page-sub">${toFaDigits(state.catalog.length)} مورد ثبت‌شده</p>
          </div>
          <button class="btn btn-primary" data-action="open-catalog-modal">+ افزودن کالا / خدمت</button>
        </div>

        <div class="row-between">
          <input class="input" id="cat-search-input" style="max-width:420px;" placeholder="جستجوی نام یا کد SKU..." value="${esc(ui.catSearch)}" />
          <div style="display:flex;gap:8px;">
            <button class="btn ${ui.catFilter === "ALL" ? "btn-primary" : "btn-outline"}" data-cat-filter="ALL">همه</button>
            <button class="btn ${ui.catFilter === "PRODUCT" ? "btn-primary" : "btn-outline"}" data-cat-filter="PRODUCT">کالاها</button>
            <button class="btn ${ui.catFilter === "SERVICE" ? "btn-primary" : "btn-outline"}" data-cat-filter="SERVICE">خدمات</button>
          </div>
        </div>

        <div class="grid-2">
          ${list.map((it) => `
            <div class="card stack" style="gap:8px;">
              <div class="row-between">
                <div>
                  <strong>${esc(it.title)}</strong>
                  <div class="page-sub">${it.type === "SERVICE" ? "خدمت" : "کالا"} • واحد: ${esc(it.unit)} ${it.sku ? `• کد ${esc(it.sku)}` : ""}</div>
                </div>
                <div style="display:flex;gap:6px;">
                  <button class="btn btn-outline" style="min-height:36px;padding:4px 10px;" data-edit-cat="${esc(it.id)}">ویرایش</button>
                  <button class="btn btn-danger" style="min-height:36px;padding:4px 10px;" data-del-cat="${esc(it.id)}">حذف</button>
                </div>
              </div>
              ${it.desc ? `<div class="page-sub">${esc(it.desc)}</div>` : ""}
              <div style="font-weight:800;color:var(--blue);">${formatToman(it.unitPrice)}</div>
            </div>
          `).join("") || `<div class="card">هنوز کالا یا خدمتی در کاتالوگ ثبت نشده است.</div>`}
        </div>
      </div>
    `;
  }

  function renderCreateQuote() {
    if (!ui.draft) initNewDraft();
    const d = ui.draft;
    const customer = resolveDraftCustomer(d);
    const previewDoc = { ...d, customer };
    const totals = calcTotals(previewDoc);
    const selectedDraftTpl = getTemplateById(d.templateId);
    const unlockedTplCount = TEMPLATES.filter((t) => isTemplateUnlocked(t)).length;
    const isEditing = Boolean(d.editingDocId);
    const isEditingDraft = isEditing && d.originalStatus === "DRAFT";

    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
              <h1 class="page-title">${isEditing ? (isEditingDraft ? "ویرایش کامل پیش‌نویس" : "ویرایش کامل سند") : "ساخت پیش‌فاکتور یا فاکتور جدید"}</h1>
              ${isEditing ? statusBadgeHtml(d.originalStatus) : ""}
            </div>
            <p class="page-sub">شماره سند: ${esc(d.documentNumber)} • تاریخ: ${formatShamsi(d.issueDate, true)}</p>
          </div>
          ${isEditing ? `<button type="button" class="btn btn-outline" data-action="cancel-draft-edit">بازگشت به سند</button>` : ""}
        </div>

        <div class="card stack">
          <div class="${state.customers.length > 0 ? "grid-3" : "grid-2"}">
            <div class="field">
              <label>نوع سند</label>
              <select class="select" id="draft-type">
                <option value="PROFORMA" ${d.type === "PROFORMA" ? "selected" : ""}>پیش‌فاکتور</option>
                <option value="INVOICE" ${d.type === "INVOICE" ? "selected" : ""}>فاکتور فروش</option>
              </select>
            </div>
            <div class="field">
              <label>شماره یکتای سند</label>
              <input class="input" id="draft-number" value="${esc(d.documentNumber)}" />
            </div>
            ${state.customers.length > 0 ? `
              <div class="field">
                <label>انتخاب از لیست مشتریان یا ورود دستی</label>
                <select class="select" id="draft-customer">
                  <option value="manual" ${d.customerId === "manual" ? "selected" : ""}>ورود دستی مشخصات مشتری</option>
                  ${state.customers.map((c) => `<option value="${esc(c.id)}" ${c.id === d.customerId ? "selected" : ""}>${esc(c.companyName ? `${c.companyName} (${c.fullName})` : c.fullName)}</option>`).join("")}
                </select>
              </div>
            ` : ""}
          </div>

          <div style="border-top:1px solid var(--border);padding-top:12px;">
            <div class="page-sub" style="margin-bottom:8px;">مشخصات مشتری (قابل تایپ مستقیم):</div>
            <div class="grid-4">
              <div class="field">
                <label>نام مشتری / خریدار *</label>
                <input class="input" id="draft-customer-name" list="draft-customers-datalist" placeholder="نام مشتری را تایپ کنید..." value="${esc(d.customerName ?? "")}" />
                <datalist id="draft-customers-datalist">
                  ${state.customers.map((c) => `<option value="${esc(c.fullName)}">${esc(c.companyName ? `${c.companyName} - ${c.phone}` : c.phone)}</option>`).join("")}
                </datalist>
              </div>
              <div class="field">
                <label>نام شرکت / فروشگاه (اختیاری)</label>
                <input class="input" id="draft-customer-company" placeholder="مثلاً شرکت..." value="${esc(d.customerCompany ?? "")}" />
              </div>
              <div class="field">
                <label>شماره تماس</label>
                <input class="input" id="draft-customer-phone" placeholder="۰۹۱۲..." value="${esc(d.customerPhone ?? "")}" />
              </div>
              <div class="field">
                <label>نشانی (اختیاری)</label>
                <input class="input" id="draft-customer-address" placeholder="نشانی خریدار..." value="${esc(d.customerAddress ?? "")}" />
              </div>
            </div>
          </div>
        </div>

        <div class="card stack">
          <div class="row-between">
            <strong>اقلام کالا و خدمات</strong>
            <div style="display:flex;gap:8px;flex-wrap:wrap;">
              ${state.catalog.length > 0 ? `
                <select class="select" id="quick-add-catalog" style="width:auto;min-width:200px;">
                  <option value="">+ افزودن از کاتالوگ...</option>
                  ${state.catalog.map((it) => `<option value="${esc(it.id)}">${esc(it.title)} (${formatToman(it.unitPrice)})</option>`).join("")}
                </select>
              ` : ""}
              <button type="button" class="btn btn-outline" data-action="add-custom-line">+ ردیف خالی</button>
            </div>
          </div>

          <div class="quick-add-box">
            <div class="page-sub" style="margin-bottom:8px;">افزودن ردیف با تایپ دستی:</div>
            <div class="quick-add-grid">
              <div class="field quick-title-field">
                <label>شرح کالا یا خدمت *</label>
                <input class="input" id="quick-manual-title" list="draft-catalog-datalist" placeholder="نام کالا یا خدمت را تایپ کنید..." value="${esc(d.quickItemTitle || "")}" />
                <datalist id="draft-catalog-datalist">
                  ${state.catalog.map((it) => `<option value="${esc(it.title)}">${formatToman(it.unitPrice)} / ${esc(it.unit)}</option>`).join("")}
                </datalist>
              </div>
              <div class="field">
                <label>تعداد</label>
                <input class="input" id="quick-manual-qty" type="number" step="0.5" min="0.5" value="${esc(d.quickItemQty ?? 1)}" />
              </div>
              <div class="field">
                <label>واحد</label>
                <input class="input" id="quick-manual-unit" placeholder="عدد" value="${esc(d.quickItemUnit || "عدد")}" />
              </div>
              <div class="field quick-price-field">
                <label>فی / قیمت واحد (تومان)</label>
                <div style="display:flex;gap:6px;">
                  <input class="input money-input" id="quick-manual-price" type="text" inputmode="numeric" placeholder="0" value="${esc(formatMoneyInput(d.quickItemPrice ?? ""))}" />
                  <button type="button" class="btn btn-primary" data-action="add-typed-line" style="white-space:nowrap;">+ افزودن</button>
                </div>
              </div>
            </div>
          </div>

          <div class="stack">
            ${d.items.map((it, idx) => `
              <div class="line-item-card">
                <div class="row-between" style="margin-bottom:8px;">
                  <span class="badge badge-draft">ردیف ${toFaDigits(idx + 1)}</span>
                  <button type="button" class="btn btn-danger" style="min-height:32px;padding:2px 10px;" data-remove-line="${esc(it.id)}">حذف</button>
                </div>
                <div class="grid-2" style="margin-bottom:8px;">
                  <div class="field"><label>شرح کالا / خدمت</label><input class="input line-edit" data-id="${esc(it.id)}" data-field="title" value="${esc(it.title)}" /></div>
                  <div class="field"><label>واحد</label><input class="input line-edit" data-id="${esc(it.id)}" data-field="unit" value="${esc(it.unit)}" /></div>
                </div>
                <div class="grid-4">
                  <div class="field"><label>تعداد</label><input class="input line-edit" data-id="${esc(it.id)}" data-field="quantity" type="number" step="0.5" value="${esc(it.quantity)}" /></div>
                  <div class="field"><label>فی (تومان)</label><input class="input money-input line-edit" data-id="${esc(it.id)}" data-field="unitPrice" type="text" inputmode="numeric" value="${esc(formatMoneyInput(it.unitPrice || ""))}" /></div>
                  <div class="field"><label>تخفیف ردیف (تومان)</label><input class="input money-input line-edit" data-id="${esc(it.id)}" data-field="lineDiscount" type="text" inputmode="numeric" value="${esc(formatMoneyInput(it.lineDiscount || ""))}" /></div>
                  <div class="field"><label>جمع خالص</label><div class="line-net-total" data-id="${esc(it.id)}" style="padding:10px 4px;font-weight:800;color:var(--blue);">${formatToman(Math.max(0, Math.round(it.quantity * it.unitPrice) - (it.lineDiscount || 0)))}</div></div>
                </div>
              </div>
            `).join("") || `<div class="page-sub">هنوز کالا یا خدمتی به این سند اضافه نشده است.</div>`}
          </div>
        </div>

        <div class="card stack">
          <div class="grid-3">
            <div class="field"><label>تخفیف کل (تومان)</label><input class="input money-input" id="draft-discount" type="text" inputmode="numeric" placeholder="0" value="${esc(formatMoneyInput(d.invoiceDiscount || ""))}" /></div>
            <div class="field"><label>مالیات (٪)</label><input class="input" id="draft-tax" type="number" min="0" max="100" step="0.5" placeholder="0" value="${esc(d.taxPercent)}" /></div>
            <div class="field"><label>هزینه جانبی (تومان)</label><input class="input money-input" id="draft-fee" type="text" inputmode="numeric" placeholder="0" value="${esc(formatMoneyInput(d.extraFee || ""))}" /></div>
          </div>

          <div class="create-tpl-section">
            <div class="row-between">
              <div>
                <div class="create-tpl-title">انتخاب قالب سند</div>
                <div class="page-sub">${toFaDigits(unlockedTplCount)} از ${toFaDigits(TEMPLATES.length)} قالب برای حساب شما فعال است</div>
              </div>
              <div class="create-tpl-active-pill" id="create-tpl-active-pill">
                <span class="create-tpl-dot" style="background:${esc(selectedDraftTpl.accent || selectedDraftTpl.primary)};"></span>
                <span>قالب فعال: <strong>${esc(selectedDraftTpl.nameFa)}</strong></span>
              </div>
            </div>

            <div class="create-tpl-grid" role="radiogroup" aria-label="انتخاب قالب سند">
              ${TEMPLATES.map((t) => {
                const selected = t.id === selectedDraftTpl.id;
                const unlocked = isTemplateUnlocked(t);
                const meta = templateTierMeta(t.tier);
                return `
                  <button type="button"
                    class="create-tpl-card ${selected ? "is-selected" : ""} ${!unlocked ? "is-locked" : ""}"
                    data-select-draft-tpl="${t.id}"
                    role="radio"
                    aria-checked="${selected ? "true" : "false"}">
                    ${renderTemplateMiniWireframeHtml(t)}
                    <div class="create-tpl-info">
                      <div class="create-tpl-name">${esc(t.nameFa)}</div>
                      <div class="create-tpl-cat">${esc(t.badgeTagFa || t.cat)}</div>
                      <div class="create-tpl-status ${selected ? "is-active" : unlocked ? "is-open" : "is-locked"}">
                        ${selected ? "✓ انتخاب‌شده" : unlocked ? meta.label : `🔒 ${meta.label}`}
                      </div>
                    </div>
                  </button>
                `;
              }).join("")}
            </div>
          </div>

          <div class="field">
            <label>توضیحات</label>
            <textarea class="textarea" id="draft-notes" rows="2" placeholder="توضیحات دلخواه خود را وارد کنید...">${esc(d.notes)}</textarea>
          </div>

          <div class="row-between">
            <div style="display:flex;align-items:center;gap:14px;flex-wrap:wrap;">
              <label style="display:flex;align-items:center;gap:6px;"><input type="checkbox" id="draft-logo" ${d.includeLogo ? "checked" : ""} /> درج لوگوی فروشگاه</label>
              <label style="display:flex;align-items:center;gap:6px;"><input type="checkbox" id="draft-stamp" ${d.includeStamp ? "checked" : ""} /> درج مهر فروشگاه</label>
              <label style="display:flex;align-items:center;gap:6px;"><input type="checkbox" id="draft-include-validity" ${d.includeValidity ? "checked" : ""} /> درج اعتبار در فاکتور</label>
              <span id="draft-validity-days-wrap" style="display:${d.includeValidity ? "inline-flex" : "none"};align-items:center;gap:6px;">
                <input class="input" id="draft-validity-days" type="number" min="1" max="365" value="${esc(d.validityDays || 7)}" style="width:74px;padding:6px 8px;" />
                <span class="page-sub" style="font-size:0.78rem;">روز</span>
              </span>
            </div>
            <div style="display:flex;gap:8px;flex-wrap:wrap;">
              <button type="button" class="btn btn-outline" data-action="open-seller-sig">${state.store.sellerSignatureDataUrl ? "ویرایش امضای فروشنده" : "ثبت امضای فروشنده"}</button>
              <button type="button" class="btn btn-outline" data-action="draft-sig">${d.signatureDataUrl ? "ویرایش امضای مشتری" : "ثبت امضای مشتری"}</button>
            </div>
          </div>
        </div>

        <div class="card quote-summary-card">
          <div class="row-between"><span>جمع اقلام:</span><strong id="draft-sub-total">${formatToman(totals.subAfterLine)}</strong></div>
          <div class="row-between"><span id="draft-tax-label">مالیات (${toFaDigits(d.taxPercent)}٪):</span><strong id="draft-tax-total">${formatToman(totals.taxAmount)}</strong></div>
          <div class="row-between" style="font-size:1.05rem;color:var(--navy);margin-top:6px;">
            <strong>مبلغ نهایی قابل پرداخت:</strong>
            <strong id="draft-grand-total">${formatToman(totals.grandTotal)}</strong>
          </div>
        </div>

        <div class="create-quote-actions stack">
          ${isEditing && !isEditingDraft ? `
            <div class="grid-2">
              <button type="button" class="btn btn-primary btn-lg" data-save-doc="keep">ذخیره تغییرات سند</button>
              <button type="button" class="btn btn-navy btn-lg" data-action="preview-draft">پیش‌نمایش سند</button>
            </div>
            <button type="button" class="btn btn-outline btn-lg" data-action="cancel-draft-edit">انصراف و بازگشت</button>
          ` : `
            <div class="grid-2">
              <button type="button" class="btn btn-outline btn-lg" data-save-doc="draft">${isEditing ? "ذخیره تغییرات پیش‌نویس" : "ذخیره به عنوان پیش‌نویس"}</button>
              <button type="button" class="btn btn-primary btn-lg" data-save-doc="final">نهایی‌سازی و ثبت سند</button>
            </div>
            <div class="grid-2">
              <button type="button" class="btn btn-navy btn-lg" data-action="preview-draft">پیش‌نمایش سند</button>
              <button type="button" class="btn btn-outline btn-lg" data-action="cancel-draft-edit">انصراف</button>
            </div>
          `}
        </div>
      </div>
    `;
  }

  function renderDocuments() {
    const q = ui.docSearch.trim().toLowerCase();
    const list = state.documents.filter((d) => {
      const mFilter = ui.docFilter === "ALL"
        || (ui.docFilter === "PROFORMA" && d.type === "PROFORMA")
        || (ui.docFilter === "INVOICE" && d.type === "INVOICE")
        || (ui.docFilter === "APPROVED" && isApprovedDocument(d))
        || (ui.docFilter === "DRAFT" && d.status === "DRAFT");
      const mQ = !q || d.documentNumber.toLowerCase().includes(q)
        || (d.customer?.fullName || "").toLowerCase().includes(q)
        || (d.customer?.companyName || "").toLowerCase().includes(q);
      return mFilter && mQ;
    });

    const approvedAll = state.documents.filter(isApprovedDocument);
    const approvedTotal = approvedAll.reduce((acc, d) => acc + calcTotals(d).grandTotal, 0);
    const filteredTotal = list.reduce((acc, d) => acc + calcTotals(d).grandTotal, 0);

    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <h1 class="page-title">فهرست پیش‌فاکتورها و فاکتورها</h1>
            <p class="page-sub">${toFaDigits(state.documents.length)} سند ثبت‌شده</p>
          </div>
          <div class="doc-header-actions">
            <button class="btn btn-primary" data-action="new-quote">+ پیش‌فاکتور جدید</button>
            <a
              class="btn btn-green mobile-only-btn mobile-excel-btn"
              href="https://drive.google.com/drive/folders/1PEVepl-1tMHBIf4kGcep9QyTKehKKOjA?usp=drive_link"
              target="_blank"
              rel="noopener noreferrer"
            >دانلود فایل خام اکسل فاکتور</a>
          </div>
        </div>

        <input class="input" id="doc-search-input" placeholder="جستجو با شماره سند، نام مشتری یا شرکت..." value="${esc(ui.docSearch)}" />

        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          ${[["ALL", "همه"], ["PROFORMA", "پیش‌فاکتورها"], ["INVOICE", "فاکتورها"], ["APPROVED", "تأییدشده"], ["DRAFT", "پیش‌نویس"]].map(([k, l]) => `
            <button class="btn ${ui.docFilter === k ? "btn-primary" : "btn-outline"}" style="min-height:38px;" data-doc-filter="${k}">${l}</button>
          `).join("")}
        </div>

        <div class="card approved-summary-strip">
          <div class="approved-summary-info">
            <span class="approved-summary-label">جمع کل فاکتورهای تأییدشده مشتری (${toFaDigits(approvedAll.length)} سند):</span>
            <strong class="approved-summary-amount">${formatToman(approvedTotal)}</strong>
          </div>
          <div class="approved-summary-actions">
            ${(ui.docFilter !== "ALL" || q) ? `<span class="page-sub">جمع نتایج فیلتر (${toFaDigits(list.length)}): ${formatToman(filteredTotal)}</span>` : ""}
            ${ui.docFilter !== "APPROVED" ? `<button type="button" class="btn btn-outline" style="min-height:34px;padding:4px 10px;font-size:0.78rem;" data-doc-filter="APPROVED">نمایش تأییدشده‌ها</button>` : ""}
          </div>
        </div>

        <div class="stack">
          ${list.map((d) => `
            <div class="card" style="cursor:pointer;" data-open-doc="${esc(d.id)}">
              <div class="row-between">
                <div style="display:flex;gap:8px;align-items:center;">
                  <span class="badge ${d.type === "INVOICE" ? "badge-final" : "badge-draft"}">${d.type === "INVOICE" ? "فاکتور" : "پیش‌فاکتور"}</span>
                  <strong>${esc(d.documentNumber)}</strong>
                </div>
                ${statusBadgeHtml(d.status)}
              </div>
              <div class="row-between" style="margin-top:8px;">
                <div>
                  <strong>${esc(d.customer?.companyName || d.customer?.fullName)}</strong>
                  <div class="page-sub">تاریخ: ${formatShamsi(d.issueDate)} • ${toFaDigits((d.items || []).length)} ردیف ${d.signatureDataUrl ? "• امضاشده" : ""}</div>
                </div>
                <div style="display:flex;align-items:center;gap:8px;flex-wrap:wrap;">
                  ${d.status === "DRAFT" ? `<button type="button" class="btn btn-outline doc-quick-edit-btn" data-edit-doc="${esc(d.id)}">✎ ویرایش کامل</button>` : ""}
                  ${!isApprovedDocument(d) ? `<button type="button" class="btn btn-green doc-quick-approve-btn" data-quick-approve="${esc(d.id)}">✓ تأیید مشتری</button>` : ""}
                  <strong style="color:var(--blue);">${formatToman(calcTotals(d).grandTotal)}</strong>
                </div>
              </div>
            </div>
          `).join("") || `<div class="card">سندی یافت نشد.</div>`}
        </div>
      </div>
    `;
  }

  function renderDocumentDetail() {
    const doc = state.documents.find((d) => d.id === ui.selectedDocId);
    if (!doc) return `<div class="card">سند یافت نشد. <button class="btn btn-outline" data-nav="documents">بازگشت</button></div>`;
    const tpl = TEMPLATES.find((t) => t.id === doc.templateId) || TEMPLATES[0];
    return `
      <div class="stack">
        <div class="page-header no-print">
          <div>
            <h1 class="page-title">${esc(doc.documentNumber)}</h1>
            <p class="page-sub">قالب فعال: ${esc(tpl.nameFa)}</p>
          </div>
          <div style="display:flex;gap:8px;flex-wrap:wrap;">
            <button class="btn btn-primary" data-edit-doc="${esc(doc.id)}">${doc.status === "DRAFT" ? "✎ ویرایش کامل پیش‌نویس" : "✎ ویرایش کامل سند"}</button>
            <button class="btn btn-primary" data-action="open-doc-qr">QR کد و اشتراک‌گذاری</button>
            <button class="btn btn-navy" data-action="print-doc">چاپ / ذخیره PDF فارسی</button>
            <button class="btn btn-outline" data-nav="documents">بازگشت به فهرست</button>
          </div>
        </div>

        ${renderDocumentSheetHtml(doc, tpl, true)}

        <div class="card stack no-print">
          <strong>عملیات سند</strong>
          <div style="display:flex;gap:10px;flex-wrap:wrap;">
            <button class="btn btn-primary" data-edit-doc="${esc(doc.id)}">${doc.status === "DRAFT" ? "✎ ویرایش کامل پیش‌نویس" : "✎ ویرایش کامل سند"}</button>
            <button class="btn btn-outline" data-action="open-sig">${doc.signatureDataUrl ? "ویرایش امضای مشتری" : "ثبت امضای مشتری با ماوس/انگشت"}</button>
            <button class="btn btn-outline" data-action="pick-template-for-doc">تغییر قالب سند</button>
            ${doc.status === "DRAFT" ? `<button class="btn btn-primary" data-doc-action="finalize">نهایی‌سازی سند</button>` : ""}
            ${doc.status !== "APPROVED" && doc.status !== "CONVERTED" ? `<button class="btn btn-green" data-doc-action="approve">تأیید مشتری</button>` : ""}
            ${doc.type === "PROFORMA" ? `<button class="btn btn-navy" data-doc-action="convert">تبدیل به فاکتور فروش</button>` : ""}
            <button class="btn btn-primary" data-action="open-doc-qr">ایجاد QR کد و ارسال فاکتور</button>
            <button class="btn btn-primary" data-action="ai-customer-msg" ${ui.aiLoading ? "disabled" : ""}>${ui.aiLoading ? "در حال نگارش پیام..." : "نگارش پیام مشتری با هوش مصنوعی"}</button>
            <button class="btn btn-danger" data-doc-action="delete">حذف سند</button>
          </div>
        </div>
      </div>
    `;
  }

  function buildStructuralTemplateSampleDoc() {
    return {
      documentNumber: toFaDigits("QP-1405-1001"),
      type: "PROFORMA",
      customer: {
        fullName: "خریدار",
        companyName: "",
        phone: "",
        address: ""
      },
      issueDate: shamsiOffset(0),
      includeValidity: resolveStoreValidityEnabled(state.store),
      validityDays: resolveStoreDefaultValidityDays(state.store),
      items: [
        { id: "s1", title: "کالا / خدمت شماره ۱", unit: "عدد", quantity: 1, unitPrice: 1000000, lineDiscount: 0 }
      ],
      invoiceDiscount: 0,
      taxPercent: resolveStoreDefaultTax(state.store),
      extraFee: 0,
      notes: state.store.defaultNotes || "",
      includeLogo: true,
      includeStamp: true,
      signatureDataUrl: "",
      signerName: ""
    };
  }

  function renderTemplates() {
    const targetDoc = state.documents.find((d) => d.id === ui.templateTargetDocId) || state.documents[0] || buildStructuralTemplateSampleDoc();
    const currentTplId = ui.selectedTemplatePreviewId || targetDoc?.templateId || TEMPLATES[0].id;
    const activeTpl = getTemplateById(currentTplId);
    const activeUnlocked = isTemplateUnlocked(activeTpl);
    const activeTierMeta = templateTierMeta(activeTpl.tier);

    const unlockedCount = TEMPLATES.filter((t) => isTemplateUnlocked(t)).length;
    const filter = ui.templateTierFilter || "ALL";
    const visibleTemplates = filter === "ALL" ? TEMPLATES : TEMPLATES.filter((t) => t.tier === filter);
    const hasCloudToken = Boolean(localStorage.getItem(AUTH_TOKEN_KEY));

    return `
      <div class="stack">
        <div class="page-header no-print">
          <div>
            <h1 class="page-title">قالب‌های رسمی و تشریفاتی اسناد</h1>
            <p class="page-sub">طراحی‌های متمایز سازمانی، بازرگانی و VIP با پیش‌نمایش زنده</p>
          </div>
          <button class="btn btn-outline" data-nav="${ui.templateTargetDocId ? "detail" : "dashboard"}">بازگشت</button>
        </div>

        <div class="tpl-showcase-banner no-print">
          <div class="row-between">
            <div>
              <div style="font-size:1.05rem;font-weight:800;">گالری ${toFaDigits(TEMPLATES.length)} قالب رسمی و حرفه‌ای QuotePro</div>
              <div style="font-size:0.84rem;opacity:0.9;margin-top:2px;">
                اکنون <strong>${toFaDigits(unlockedCount)} از ${toFaDigits(TEMPLATES.length)} قالب</strong> برای حساب شما فعال است. پیش‌نمایش زنده همه قالب‌ها را ببینید و اشتراک دلخواه را فعال کنید.
              </div>
            </div>
            ${unlockedCount < TEMPLATES.length ? `
              <button type="button" class="btn" style="background:#fbbf24;color:#0f172a;font-weight:800;" data-nav="account">ارتقای اشتراک و باز کردن قفل‌ها</button>
            ` : `<span class="tpl-stat-pill" style="background:rgba(16,185,129,0.28);border-color:#6ee7b7;">تمام ${toFaDigits(TEMPLATES.length)} قالب فعال است</span>`}
          </div>
          <div class="tpl-showcase-stats">
            <span class="tpl-stat-pill">رایگان: ${toFaDigits(TEMPLATES.filter((t) => t.tier === "FREE").length)} قالب پایه</span>
            <span class="tpl-stat-pill">اشتراک ماهانه (۰.۶۷ دلار): ${toFaDigits(TEMPLATES.filter((t) => t.tier !== "YEARLY").length)} قالب رسمی و ستونی</span>
            <span class="tpl-stat-pill">اشتراک سالانه (۵ دلار): تمام ${toFaDigits(TEMPLATES.length)} قالب + قالب‌های VIP</span>
          </div>
        </div>

        <div class="tpl-filter-bar no-print">
          ${[
            ["ALL", `همه (${toFaDigits(TEMPLATES.length)})`],
            ["FREE", `رایگان (${toFaDigits(TEMPLATES.filter((t) => t.tier === "FREE").length)})`],
            ["MONTHLY", `ماهانه (${toFaDigits(TEMPLATES.filter((t) => t.tier === "MONTHLY").length)})`],
            ["YEARLY", `ویژه سالانه (${toFaDigits(TEMPLATES.filter((t) => t.tier === "YEARLY").length)})`]
          ].map(([key, label]) => `
            <button type="button" class="btn ${filter === key ? "btn-primary" : "btn-outline"}" style="min-height:38px;padding:4px 12px;" data-tpl-filter="${key}">${label}</button>
          `).join("")}
        </div>

        <div class="grid-2 no-print">
          ${visibleTemplates.map((t) => {
            const selected = activeTpl.id === t.id;
            const unlocked = isTemplateUnlocked(t);
            const meta = templateTierMeta(t.tier);
            return `
              <div class="tpl-card ${selected ? "is-selected" : ""}" data-preview-tpl="${t.id}">
                ${renderTemplateMiniWireframeHtml(t)}
                <div class="stack" style="gap:6px;flex:1;min-width:0;">
                  <div class="row-between" style="gap:6px;">
                    <strong style="font-size:0.94rem;">${esc(t.nameFa)}</strong>
                    <span class="tpl-tier-pill ${meta.cls}">${meta.label}</span>
                  </div>
                  <div class="page-sub" style="line-height:1.5;">${esc(t.desc)}</div>
                  <div class="row-between" style="margin-top:auto;">
                    <span class="badge badge-draft">${esc(t.badgeTagFa || t.cat)}</span>
                    <span class="tpl-lock-pill ${unlocked ? "unlocked" : "locked"}">${unlocked ? "✓ فعال برای شما" : "🔒 پیش‌نمایش قفل‌دار"}</span>
                  </div>
                </div>
              </div>
            `;
          }).join("")}
        </div>

        ${!activeUnlocked ? `
          <div class="tpl-conversion-banner no-print">
            <div class="row-between">
              <div>
                <strong style="color:#fef3c7;font-size:0.98rem;">پیش‌نمایش قالب «${esc(activeTpl.nameFa)}»</strong>
                <div style="font-size:0.84rem;color:#fde68a;margin-top:3px;">${esc(activeTierMeta.promoMsg)} پرداخت آنی با USDT (شبکه Tron TRC20) انجام می‌شود.</div>
              </div>
              <span class="tpl-tier-pill ${activeTierMeta.cls}">${activeTierMeta.label}</span>
            </div>
            <div style="display:flex;gap:8px;flex-wrap:wrap;">
              ${hasCloudToken && activeTierMeta.requiredPlan
                ? `<button type="button" class="btn btn-primary" data-pay-plan="${activeTierMeta.requiredPlan}" ${ui.paymentLoading ? "disabled" : ""}>${ui.paymentLoading ? "در حال انتقال به درگاه پرداخت..." : activeTierMeta.upgradeLabel}</button>`
                : ""}
              <button type="button" class="btn btn-outline" data-nav="account">مقایسه اشتراک ماهانه و سالانه</button>
            </div>
          </div>
        ` : ""}

        ${ui.templateTargetDocId ? (
          activeUnlocked
            ? `<button class="btn btn-primary btn-lg no-print" data-apply-tpl="${activeTpl.id}">اعمال قالب «${esc(activeTpl.nameFa)}» روی سند</button>`
            : `<button class="btn btn-outline btn-lg no-print" data-nav="account">برای اعمال قالب «${esc(activeTpl.nameFa)}» اشتراک خود را ارتقا دهید</button>`
        ) : ""}

        <div class="row-between no-print" style="margin-top:6px;">
          <h3>پیش‌نمایش زنده ساختار چاپی «${esc(activeTpl.nameFa)}»</h3>
          <div style="display:flex;gap:8px;flex-wrap:wrap;">
            ${!ui.templateTargetDocId && activeUnlocked
              ? `<button class="btn btn-primary" data-use-tpl-in-new="${activeTpl.id}">ساخت سند با این قالب</button>`
              : ""}
            ${activeUnlocked
              ? `<button class="btn btn-navy" data-action="print-template-doc">خروجی PDF / چاپ این قالب</button>`
              : `<button class="btn btn-outline" data-nav="account">🔒 خروجی PDF نیازمند ${esc(activeTierMeta.label)}</button>`}
          </div>
        </div>
        ${renderDocumentSheetHtml(targetDoc, activeTpl, false)}
      </div>
    `;
  }

  function renderAccount() {
    if (enforceSubscriptionExpiry(state)) {
      saveState(true);
    }
    const sub = state.subscription;
    const rem = Math.max(0, sub.dailyFreeLimit - sub.finalizedToday);
    const plans = [
      {
        id: "FREE",
        title: "پلن پایه",
        price: "۰ تومان",
        priceShort: "رایگان",
        desc: "مناسب آشنایی اولیه و استفاده محدود روزانه",
        features: [
          "نهایی‌سازی روزانه حداکثر ۱ سند",
          `دسترسی به ${toFaDigits(TEMPLATES.filter((t) => t.tier === "FREE").length)} قالب پایه و مدرن + پیش‌نمایش همه ${toFaDigits(TEMPLATES.length)} قالب`,
          "مدیریت مشتریان، کاتالوگ کالا و خروجی PDF استاندارد"
        ]
      },
      {
        id: "MONTHLY",
        title: "اشتراک ماهانه",
        price: "۰.۶۷ دلار",
        priceShort: "۰.۶۷ دلار",
        desc: `دسترسی نامحدود و ${toFaDigits(TEMPLATES.filter((t) => t.tier !== "YEARLY").length)} قالب حرفه‌ای برای ۳۰ روز`,
        features: [
          "صدور و نهایی‌سازی نامحدود پیش‌فاکتور و فاکتور",
          `باز شدن قالب‌های رسمی ماهانه (جمعاً ${toFaDigits(TEMPLATES.filter((t) => t.tier !== "YEARLY").length)} قالب) + QR، مهر و امضا`,
          "دستیار هوش مصنوعی (AI) برای اقلام و متن پیام",
          "همگام‌سازی ابری بین وب‌سایت و اپلیکیشن اندروید",
          "فعال‌سازی آنی و غیرفعال‌سازی خودکار پس از ۳۰ روز"
        ]
      },
      {
        id: "YEARLY",
        title: "اشتراک سالانه (تخفیف ویژه)",
        price: "۵ دلار",
        priceShort: "۵ دلار",
        desc: `تمام ${toFaDigits(TEMPLATES.length)} قالب رسمی و VIP سالانه برای ۳۶۵ روز با ۳۸٪ صرفه‌جویی`,
        features: [
          `دسترسی کامل به تمام ${toFaDigits(TEMPLATES.length)} قالب رسمی و تشریفاتی VIP (از جمله مشکی و طلایی)`,
          "نهایی‌سازی نامحدود و تمام امکانات اشتراک ماهانه برای ۱ سال کامل",
          "۳۸٪ تخفیف ویژه (۵ دلار به‌جای ۸.۰۴ دلار برای ۱۲ ماه)",
          "همگام‌سازی کامل ابری بین وب و اندروید",
          "فعال‌سازی آنی و غیرفعال‌سازی خودکار پس از ۳۶۵ روز"
        ]
      }
    ];

    const hasCloudToken = Boolean(localStorage.getItem(AUTH_TOKEN_KEY));

    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <h1 class="page-title">تنظیمات حساب و اشتراک</h1>
            <p class="page-sub">${esc(state.session?.fullName)} (${esc(state.session?.phoneOrEmail)}) • ${esc(state.store.storeName)} ${state.store.guildName ? `(${esc(state.store.guildName)})` : ""}</p>
            <p class="page-sub">
              ${state.createdAtShamsi ? `تاریخ ثبت‌نام: ${esc(state.createdAtShamsi)} • ` : ""}${state.lastLoginAtShamsi ? `آخرین ورود: ${esc(state.lastLoginAtShamsi)} • ` : ""}${state.session?.isAdmin ? "نگهداری دائمی (حساب مدیر سیستم)" : "پروفایل اختصاصی ذخیره شده است (حذف خودکار در صورت عدم ورود به مدت ۱ سال)"}
            </p>
          </div>
          <div style="display:flex;gap:8px;flex-wrap:wrap;">
            <button class="btn btn-danger" data-action="logout">خروج از حساب</button>
          </div>
        </div>

        ${!hasCloudToken ? `
          <div class="card stack glass-warn-banner">
            <strong style="color:#fef3c7;">اتصال ابری این نشست هنوز فعال نشده است</strong>
            <div class="page-sub" style="color:#fde68a;">
              این حساب از نسخه قبلی روی مرورگر باقی مانده است. برای اتصال به درگاه پرداخت تتر (BluPay) و همگام‌سازی ابری با اپلیکیشن، یک‌بار خارج شوید و دوباره وارد شوید (یا ثبت‌نام کنید).
            </div>
            <div>
              <button type="button" class="btn btn-primary" data-action="logout">خروج و ورود مجدد برای فعال‌سازی پرداخت</button>
            </div>
          </div>
        ` : ""}

        <div class="card stack">
          <div class="row-between">
            <strong style="font-size:1.05rem;">وضعیت حساب: ${plans.find((p) => p.id === sub.plan)?.title}</strong>
            <span class="badge badge-approved">فعال</span>
          </div>
          <div style="font-size:0.88rem;color:var(--text-sec);">
            ${sub.plan === "FREE"
              ? `تعداد اسناد باقیمانده امروز: ${toFaDigits(rem)} از ۱ سند`
              : `نهایی‌سازی اسناد در حساب شما نامحدود است.${sub.planExpiryShamsi ? ` • اعتبار تا: ${esc(sub.planExpiryShamsi)}` : ""}`}
          </div>
          ${sub.plan === "FREE" && sub.lastExpiredPlan ? `
            <div class="notice-warn">
              <span>مدت ${sub.lastExpiredPlan === "YEARLY" ? "اشتراک سالانه" : "اشتراک ماهانه"} قبلی شما به پایان رسید و به‌صورت خودکار به پلن پایه بازگشت.</span>
            </div>
          ` : ""}
          <div class="page-sub glass-info-banner">
            <strong>نکته مهم پرداخت (درگاه مستقیم تتر BluPay - USDT TRC20):</strong> با کلیک روی «انتخاب این طرح و پرداخت» مستقیماً به دکمه پرداخت BluPay با مبلغ دقیق و ارز <strong>USDT در شبکه Tron (TRC20)</strong> منتقل می‌شوید؛ بلافاصله پس از تایید، اشتراک شما برای مدت ۳۰ روز یا ۱ سال فعال شده و پس از پایان دوره به‌صورت خودکار غیرفعال می‌شود.
          </div>
        </div>

        ${ui.pendingPayment ? `
          <div class="card stack" style="border:2px solid var(--blue);">
            <div class="row-between">
              <strong>سفارش پرداخت در انتظار تایید BluPay</strong>
              ${ui.pendingPayment.amountUsd ? `<span class="badge badge-final">${esc(ui.pendingPayment.amountUsd)} دلار</span>` : ""}
            </div>
            <div class="page-sub">شناسه سفارش: <code>${esc(ui.pendingPayment.orderId)}</code></div>
            <div class="page-sub">لطفاً پرداخت را با <strong>USDT (شبکه Tron TRC20)</strong> انجام دهید؛ پس از تکمیل پرداخت، وضعیت به‌صورت خودکار بررسی و اشتراک فعال می‌شود:</div>
            <div style="display:flex;gap:8px;flex-wrap:wrap;">
              ${ui.pendingPayment.checkoutUrl ? `<a class="btn btn-primary" href="${esc(ui.pendingPayment.checkoutUrl)}">ادامه پرداخت در BluPay</a>` : ""}
              <button type="button" class="btn btn-navy" data-action="check-payment" ${ui.paymentChecking ? "disabled" : ""}>
                ${ui.paymentChecking ? "در حال بررسی..." : "بررسی و فعال‌سازی اشتراک"}
              </button>
              <button type="button" class="btn btn-outline" data-action="dismiss-payment">بستن</button>
            </div>
          </div>
        ` : ""}

        <div class="grid-2">
          ${plans.map((p) => `
            <div class="card stack" style="border:${sub.plan === p.id ? "2px solid var(--blue)" : "1px solid var(--border)"};">
              <div class="row-between">
                <strong>${p.title}</strong>
                <span class="badge badge-final">${p.price}</span>
              </div>
              <div class="page-sub" style="font-weight:600;color:var(--text-main);">${p.desc}</div>
              <ul style="margin:0;padding:0 18px 0 0;display:flex;flex-direction:column;gap:5px;font-size:0.84rem;color:var(--text-sec);line-height:1.55;">
                ${p.features.map((feat) => `<li>${esc(feat)}</li>`).join("")}
              </ul>
              ${sub.plan === p.id
                ? `<span style="color:var(--green);font-weight:700;">طرح فعال فعلی${sub.plan !== "FREE" && sub.planExpiryShamsi ? ` (تا ${esc(sub.planExpiryShamsi)})` : ""}</span>`
                : p.id === "FREE"
                  ? `<span class="page-sub">طرح پایه پیش‌فرض سیستم</span>`
                  : `<button class="btn btn-primary" data-pay-plan="${p.id}" ${ui.paymentLoading ? "disabled" : ""}>${ui.paymentLoading ? "در حال انتقال به درگاه پرداخت..." : `انتخاب این طرح و پرداخت (${p.priceShort})`}</button>`}
            </div>
          `).join("")}
        </div>

        <div class="card row-between">
          <div>
            <strong>نسخه اندروید QuotePro</strong>
            <div class="page-sub">دریافت فایل نصبی اندروید با تمام امکانات رسمی صدور فاکتور</div>
          </div>
          <a class="btn btn-navy" href="./quotepro.apk" download="QuotePro.apk">دانلود فایل نصبی اندروید (.apk)</a>
        </div>
      </div>
    `;
  }

  function renderAdminPanel() {
    if (!state.session?.isAdmin) {
      return `
        <div class="card stack">
          <strong>دسترسی غیرمجاز</strong>
          <p class="page-sub">این بخش فقط مخصوص مدیر سیستم است.</p>
          <button class="btn btn-outline" data-nav="dashboard">بازگشت به داشبورد</button>
        </div>
      `;
    }

    const { remaining: localAccounts } = purgeInactiveAccounts(loadAccounts(), Date.now(), state.userId);
    const accounts = Array.isArray(ui.cloudAccounts) ? ui.cloudAccounts : localAccounts;
    const q = normalizeIdentity(ui.adminSearch || "");
    const filtered = accounts.filter((acc) => {
      if (!q) return true;
      return normalizeIdentity(acc.phoneOrEmail).includes(q)
        || normalizeIdentity(acc.store?.storeName).includes(q)
        || normalizeIdentity(acc.store?.guildName).includes(q)
        || normalizeIdentity(acc.session?.fullName).includes(q);
    });
    const paidCount = accounts.filter((a) => a.subscription?.plan === "MONTHLY" || a.subscription?.plan === "YEARLY").length;
    const totalDocs = accounts.reduce((sum, a) => sum + (a.documents?.length || 0), 0);

    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <h1 class="page-title">پنل مدیریت سیستم و اشتراک کاربران</h1>
            <p class="page-sub">مدیریت فروشگاه‌ها، فعال‌سازی اشتراک ماهانه/سالانه و بازنشانی سهمیه روزانه</p>
          </div>
          <button class="btn btn-danger" data-action="logout">خروج از حساب</button>
        </div>

        <div class="grid-4">
          <div class="card">
            <div style="font-size:1.35rem;font-weight:800;color:var(--blue);">${toFaDigits(accounts.length)}</div>
            <div class="page-sub">تعداد کل حساب‌ها</div>
          </div>
          <div class="card">
            <div style="font-size:1.35rem;font-weight:800;color:var(--green);">${toFaDigits(paidCount)}</div>
            <div class="page-sub">اشتراک‌های پولی فعال</div>
          </div>
          <div class="card">
            <div style="font-size:1.35rem;font-weight:800;color:var(--navy);">${toFaDigits(totalDocs)}</div>
            <div class="page-sub">کل اسناد صادرشده</div>
          </div>
          <div class="card">
            <div style="font-size:1.1rem;font-weight:800;color:var(--amber);">فعال</div>
            <div class="page-sub">وضعیت پنل ادمین</div>
          </div>
        </div>

        <input class="input" id="admin-search-input" placeholder="جستجوی نام فروشگاه، صنف، مدیر یا شماره تماس..." value="${esc(ui.adminSearch || "")}" />

        <div class="stack">
          ${filtered.map((acc) => {
            const plan = acc.subscription?.plan || "FREE";
            const planLabel = plan === "YEARLY" ? "سالانه" : plan === "MONTHLY" ? "ماهانه" : "رایگان";
            const planCls = plan === "FREE" ? "badge-draft" : "badge-approved";
            const isSystemAdmin = acc.identity === ADMIN_IDENTITY;
            return `
              <div class="card stack">
                <div class="row-between">
                  <div>
                    <strong>${esc(acc.store?.storeName || "بدون نام فروشگاه")}</strong>
                    ${isSystemAdmin ? `<span class="badge badge-final">ادمین</span>` : ""}
                    <div class="page-sub">${esc(acc.session?.fullName || "-")} • <span dir="ltr">${esc(acc.phoneOrEmail)}</span> ${acc.store?.guildName ? `• صنف: ${esc(acc.store.guildName)}` : ""}</div>
                  </div>
                  <span class="badge ${planCls}">طرح فعلی: ${planLabel}</span>
                </div>

                <div class="row-between" style="font-size:0.82rem;color:var(--text-sec);">
                  <span>اسناد: ${toFaDigits((acc.documents || []).length)} • مشتریان: ${toFaDigits((acc.customers || []).length)}</span>
                  <span>سهمیه مصرف‌شده امروز: ${toFaDigits(acc.subscription?.finalizedToday || 0)} از ${toFaDigits(acc.subscription?.dailyFreeLimit || 1)}</span>
                </div>
                <div class="page-sub">
                  ثبت‌نام: ${esc(acc.createdAtShamsi || "-")} • آخرین ورود: ${esc(acc.lastLoginAtShamsi || "-")}
                </div>

                <div style="display:flex;gap:8px;flex-wrap:wrap;">
                  <button type="button" class="btn ${plan === "FREE" ? "btn-primary" : "btn-outline"}" style="min-height:36px;" data-admin-plan="FREE" data-user-id="${esc(acc.userId)}">رایگان</button>
                  <button type="button" class="btn ${plan === "MONTHLY" ? "btn-primary" : "btn-outline"}" style="min-height:36px;" data-admin-plan="MONTHLY" data-user-id="${esc(acc.userId)}">فعال‌سازی ماهانه</button>
                  <button type="button" class="btn ${plan === "YEARLY" ? "btn-primary" : "btn-outline"}" style="min-height:36px;" data-admin-plan="YEARLY" data-user-id="${esc(acc.userId)}">فعال‌سازی سالانه</button>
                  <button type="button" class="btn btn-outline" style="min-height:36px;" data-admin-reset-quota="${esc(acc.userId)}">بازنشانی سهمیه امروز</button>
                </div>
              </div>
            `;
          }).join("") || `<div class="card">حسابی با این مشخصات یافت نشد.</div>`}
        </div>
      </div>
    `;
  }

  function renderModal() {
    if (!ui.modal) return "";
    if (ui.modal.type === "customer") {
      const c = ui.modal.customer || {};
      return `
        <div class="modal-backdrop">
          <div class="modal-box stack">
            <h3>${c.id ? "ویرایش مشتری" : "افزودن مشتری جدید"}</h3>
            <form id="customer-modal-form" class="stack">
              <div class="field"><label>نام و نام خانوادگی *</label><input class="input" name="fullName" value="${esc(c.fullName || "")}" required /></div>
              <div class="field"><label>نام شرکت (اختیاری)</label><input class="input" name="companyName" value="${esc(c.companyName || "")}" /></div>
              <div class="field"><label>شماره تماس *</label><input class="input" name="phone" value="${esc(c.phone || "")}" required /></div>
              <div class="field"><label>کد ملی / اقتصادی</label><input class="input" name="code" value="${esc(c.code || "")}" /></div>
              <div class="field"><label>نشانی</label><input class="input" name="address" value="${esc(c.address || "")}" /></div>
              <div class="row-between">
                <button type="button" class="btn btn-outline" data-action="close-modal">انصراف</button>
                <button type="submit" class="btn btn-primary">ذخیره مشتری</button>
              </div>
            </form>
          </div>
        </div>
      `;
    }

    if (ui.modal.type === "catalog") {
      const it = ui.modal.item || {};
      return `
        <div class="modal-backdrop">
          <div class="modal-box stack">
            <h3>${it.id ? "ویرایش کالا / خدمت" : "افزودن کالا یا خدمت"}</h3>
            <form id="catalog-modal-form" class="stack">
              <div class="field">
                <label>نوع</label>
                <select class="select" name="type">
                  <option value="PRODUCT" ${it.type !== "SERVICE" ? "selected" : ""}>کالا</option>
                  <option value="SERVICE" ${it.type === "SERVICE" ? "selected" : ""}>خدمت</option>
                </select>
              </div>
              <div class="field"><label>عنوان *</label><input class="input" name="title" value="${esc(it.title || "")}" required /></div>
              <div class="grid-2">
                <div class="field"><label>قیمت واحد (تومان) *</label><input class="input money-input" id="catalog-unit-price-input" name="unitPrice" type="text" inputmode="numeric" value="${esc(formatMoneyInput(it.unitPrice || ""))}" required /></div>
                <div class="field"><label>واحد</label><input class="input" name="unit" value="${esc(it.unit || "عدد")}" /></div>
              </div>
              <div class="field"><label>کد SKU</label><input class="input" name="sku" value="${esc(it.sku || "")}" /></div>
              <div class="field"><label>توضیحات</label><input class="input" name="desc" value="${esc(it.desc || "")}" /></div>
              <div class="row-between">
                <button type="button" class="btn btn-outline" data-action="close-modal">انصراف</button>
                <button type="submit" class="btn btn-primary">ذخیره</button>
              </div>
            </form>
          </div>
        </div>
      `;
    }

    if (ui.modal.type === "preview-draft") {
      const d = ui.draft;
      const customer = resolveDraftCustomer(d);
      const tpl = TEMPLATES.find((t) => t.id === d.templateId) || TEMPLATES[0];
      return `
        <div class="modal-backdrop">
          <div class="modal-box modal-preview">
            <div class="modal-preview-header row-between no-print">
              <h3>پیش‌نمایش سند</h3>
              <div class="modal-preview-actions">
                <button type="button" class="btn btn-navy" data-action="print-draft-doc">خروجی PDF / چاپ</button>
                <button type="button" class="btn btn-outline" data-action="close-modal">بستن</button>
              </div>
            </div>
            <div class="modal-preview-body">
              ${renderDocumentSheetHtml({ ...d, customer }, tpl, false)}
            </div>
          </div>
        </div>
      `;
    }

    if (ui.modal.type === "signature") {
      const isSeller = ui.modal.target === "seller";
      return `
        <div class="modal-backdrop">
          <div class="modal-box stack">
            <h3>${isSeller ? "ثبت امضای فروشنده / مدیر" : "ثبت امضای مشتری"}</h3>
            <p class="page-sub">با انگشت یا ماوس داخل کادر زیر امضا کنید.</p>
            ${isSeller ? "" : `<div class="field"><label>نام امضاکننده</label><input class="input" id="sig-signer-input" value="${esc(ui.modal.signerName || "")}" /></div>`}
            <canvas id="sig-pad-canvas" class="sig-canvas" width="560" height="190"></canvas>
            <div class="row-between">
              <button type="button" class="btn btn-outline" id="sig-clear-btn">پاک کردن</button>
              <div style="display:flex;gap:8px;">
                <button type="button" class="btn btn-outline" data-action="close-modal">انصراف</button>
                <button type="button" class="btn btn-primary" id="sig-save-btn">ثبت امضا</button>
              </div>
            </div>
          </div>
        </div>
      `;
    }

    if (ui.modal.type === "ai-quote") {
      const samples = [
        "تجهیز دفتر کار با ۲ لپ‌تاپ، ۱ چاپگر لیزری و نصب شبکه",
        "پکیج پشتیبانی فنی ۳ ماهه سرور و ۵۰ متر کابل‌کشی شبکه",
        "فروش ۳ عدد مانیتور ۲۷ اینچ همراه با ارسال و نصب"
      ];
      return `
        <div class="modal-backdrop">
          <div class="modal-box stack">
            <h3>تکمیل هوشمند پیش‌فاکتور</h3>
            <p class="page-sub">سفارش مشتری را کوتاه توضیح دهید تا ردیف‌های کالا/خدمت و قیمت برآوردی پیشنهاد شود.</p>
            <form id="ai-quote-form" class="stack">
              <div class="field">
                <label>شرح سفارش مشتری</label>
                <textarea class="textarea" id="ai-quote-prompt-input" rows="3" placeholder="مثلاً: ۲ دستگاه لپ‌تاپ مهندسی و راه‌اندازی شبکه..." required>${esc(ui.modal.prompt || "")}</textarea>
              </div>
              <div style="display:flex;gap:6px;flex-wrap:wrap;">
                ${samples.map((s) => `<button type="button" class="btn btn-outline" style="font-size:0.78rem;min-height:34px;padding:4px 10px;" data-ai-sample="${esc(s)}">${esc(s)}</button>`).join("")}
              </div>
              <div class="row-between">
                <button type="button" class="btn btn-outline" data-action="close-modal">انصراف</button>
                <button type="submit" class="btn btn-primary" ${ui.aiLoading ? "disabled" : ""}>${ui.aiLoading ? "در حال تولید..." : "تولید اقلام"}</button>
              </div>
            </form>
          </div>
        </div>
      `;
    }

    if (ui.modal.type === "ai-message") {
      return `
        <div class="modal-backdrop">
          <div class="modal-box stack">
            <h3>پیام آماده ارسال به مشتری</h3>
            <textarea class="textarea" id="ai-generated-message-box" rows="7" readonly>${esc(ui.modal.message || "")}</textarea>
            <div class="row-between">
              <button type="button" class="btn btn-outline" data-action="close-modal">بستن</button>
              <button type="button" class="btn btn-primary" data-action="copy-ai-msg">کپی متن پیام</button>
            </div>
          </div>
        </div>
      `;
    }

    if (ui.modal.type === "doc-qr") {
      const doc = state.documents.find((d) => d.id === ui.modal.docId);
      if (!doc) return "";
      const totals = calcTotals(doc);
      const qState = ui.qrShareState?.docId === doc.id ? ui.qrShareState : null;
      const shareUrl = qState?.url || (doc.sharePublishedAt ? buildShortShareUrl(doc) : encodeCompactShareUrl(doc, state.store));
      const statusText = qState?.loading
        ? "در حال آماده‌سازی لینک عمومی آنلاین..."
        : qState?.mode === "cloud"
          ? "✓ لینک مستقیم فعال است — هر کاربر یا مهمان با اسکن QR کل فاکتور را می‌بیند"
          : "✓ کد آفلاین آماده است — بدون نیاز به ورود با دوربین گوشی قابل اسکن است";
      return `
        <div class="modal-backdrop">
          <div class="modal-box stack">
            <div class="row-between">
              <h3>QR کد و ارسال فاکتور ${esc(doc.documentNumber)}</h3>
              <button type="button" class="btn btn-outline" data-action="close-modal">بستن</button>
            </div>
            <div class="qr-canvas-wrap">
              <canvas id="doc-qr-canvas" width="320" height="320"></canvas>
              <div style="text-align:center;">
                <strong>${esc(state.store.storeName || "فروشگاه")}</strong>
                <div class="page-sub">خریدار: ${esc(doc.customer?.fullName || "مشتری")} • مبلغ نهایی: ${formatToman(totals.grandTotal)}</div>
                <div class="qr-share-status ${qState?.loading ? "is-loading" : ""}">${esc(statusText)}</div>
              </div>
            </div>
            <div class="qr-link-row">
              <input class="input" id="qr-share-url-input" dir="ltr" readonly value="${esc(shareUrl)}" />
              <button type="button" class="btn btn-outline" data-action="copy-qr-url">کپی لینک</button>
              <button type="button" class="btn btn-outline" data-action="open-public-preview">پیش‌نمایش لینک</button>
            </div>
            <div class="grid-2">
              <button type="button" class="btn btn-primary" data-action="share-qr-image">ارسال / اشتراک‌گذاری تصویر QR</button>
              <button type="button" class="btn btn-navy" data-action="download-qr-image">دانلود تصویر QR</button>
            </div>
            <button type="button" class="btn btn-outline" data-action="copy-qr-payload">کپی متن خلاصه فاکتور</button>
          </div>
        </div>
      `;
    }
    return "";
  }

  function ensureAuthVideoLayer(show) {
    const existing = document.getElementById("auth-video-backdrop");
    if (!show) {
      if (existing) existing.remove();
      return;
    }
    if (!existing) {
      const layer = document.createElement("div");
      layer.id = "auth-video-backdrop";
      layer.className = "auth-video-backdrop";
      layer.setAttribute("aria-hidden", "true");
      layer.innerHTML = `
        <video class="auth-bg-video" autoplay loop muted playsinline preload="auto">
          <source src="./assets/motionsites-background.mp4" type="video/mp4" />
        </video>
        <div class="auth-bg-scrim"></div>
      `;
      document.body.prepend(layer);
      const vid = layer.querySelector("video");
      if (vid && typeof vid.play === "function") {
        vid.muted = true;
        vid.play().catch(() => {});
      }
    }
  }

  function render() {
    const root = document.getElementById("app");
    ensureAuthVideoLayer(true);
    if (ui.publicShare) {
      document.body.classList.remove("modal-open");
      root.innerHTML = renderPublicShareView() + (ui.toast ? `<div class="toast no-print">${esc(ui.toast)}</div>` : "");
      bindEvents();
      return;
    }
    if (!state || !state.session) {
      document.body.classList.remove("modal-open");
      root.innerHTML = renderAuth() + (ui.toast ? `<div class="toast no-print">${esc(ui.toast)}</div>` : "");
      bindEvents();
      return;
    }
    document.body.classList.toggle("modal-open", Boolean(ui.modal));

    if (state.session?.isAdmin) {
      if (state.identity !== ADMIN_IDENTITY) {
        state.session.isAdmin = false;
      } else {
        ui.route = "admin";
        root.innerHTML = `
          <div style="max-width:1100px;margin:0 auto;padding:24px 18px;">
            ${renderAdminPanel()}
          </div>
          ${ui.toast ? `<div class="toast">${esc(ui.toast)}</div>` : ""}
        `;
        bindEvents();
        return;
      }
    }

    const navItems = [
      ["dashboard", "داشبورد"],
      ["documents", "اسناد"],
      ["customers", "مشتریان"],
      ["catalog", "کالاها"],
      ["templates", "قالب‌ها"],
      ["store", "فروشگاه"],
      ["account", "حساب"]
    ];

    const mobileNavItems = [
      ["dashboard", "داشبورد"],
      ["documents", "اسناد"],
      ["store", "فروشگاه"],
      ["catalog", "کالاها"],
      ["account", "حساب"]
    ];

    let bodyHtml = "";
    switch (ui.route) {
      case "dashboard": bodyHtml = renderDashboard(); break;
      case "store": bodyHtml = renderStoreProfile(); break;
      case "customers": bodyHtml = renderCustomers(); break;
      case "catalog": bodyHtml = renderCatalog(); break;
      case "create": bodyHtml = renderCreateQuote(); break;
      case "documents": bodyHtml = renderDocuments(); break;
      case "detail": bodyHtml = renderDocumentDetail(); break;
      case "templates": bodyHtml = renderTemplates(); break;
      case "account": bodyHtml = renderAccount(); break;
      default: bodyHtml = renderDashboard();
    }

    root.innerHTML = `
      <div class="app-shell">
        <aside class="sidebar">
          <div class="brand">
            <img src="./assets/icon.png" alt="QuotePro" />
            <div>
              <div class="brand-title">QuotePro</div>
              <div class="brand-sub">${esc(state.store.guildName || "صدور پیش‌فاکتور و فاکتور")}</div>
            </div>
          </div>
          ${navItems.map(([id, label]) => `
            <button class="nav-btn ${ui.route === id ? "active" : ""}" data-nav="${id}">${label}</button>
          `).join("")}
          <div class="sidebar-footer">
            <a class="apk-download-btn excel-sidebar-btn" href="https://drive.google.com/drive/folders/1PEVepl-1tMHBIf4kGcep9QyTKehKKOjA?usp=drive_link" target="_blank" rel="noopener noreferrer">دانلود فایل خام اکسل فاکتور</a>
            <a class="apk-download-btn" href="/blog/">وبلاگ و آموزش‌ها</a>
            <a class="apk-download-btn" href="./quotepro.apk" download="QuotePro.apk">دانلود نسخه اندروید (APK)</a>
          </div>
        </aside>

        <main class="main-area">${bodyHtml}</main>
      </div>

      <nav class="mobile-nav">
        ${mobileNavItems.map(([id, label]) => `
          <button class="${ui.route === id ? "active" : ""}" data-nav="${id}">${label}</button>
        `).join("")}
      </nav>
      ${renderModal()}
      ${ui.toast ? `<div class="toast no-print">${esc(ui.toast)}</div>` : ""}
    `;
    bindEvents();
  }

  function setupSignatureCanvas() {
    const canvas = document.getElementById("sig-pad-canvas");
    if (!canvas) return;
    const ctx = canvas.getContext("2d");
    ctx.strokeStyle = "#0F2744";
    ctx.lineWidth = 3;
    ctx.lineCap = "round";
    ctx.lineJoin = "round";

    let drawing = false;
    let hasInk = false;

    const getPos = (e) => {
      const rect = canvas.getBoundingClientRect();
      const clientX = e.touches ? e.touches[0].clientX : e.clientX;
      const clientY = e.touches ? e.touches[0].clientY : e.clientY;
      return {
        x: ((clientX - rect.left) / rect.width) * canvas.width,
        y: ((clientY - rect.top) / rect.height) * canvas.height
      };
    };

    const start = (e) => {
      e.preventDefault();
      drawing = true;
      hasInk = true;
      const p = getPos(e);
      ctx.beginPath();
      ctx.moveTo(p.x, p.y);
    };
    const move = (e) => {
      if (!drawing) return;
      e.preventDefault();
      const p = getPos(e);
      ctx.lineTo(p.x, p.y);
      ctx.stroke();
    };
    const end = () => { drawing = false; };

    canvas.addEventListener("mousedown", start);
    canvas.addEventListener("mousemove", move);
    window.addEventListener("mouseup", end);
    canvas.addEventListener("touchstart", start, { passive: false });
    canvas.addEventListener("touchmove", move, { passive: false });
    canvas.addEventListener("touchend", end);

    document.getElementById("sig-clear-btn")?.addEventListener("click", () => {
      ctx.clearRect(0, 0, canvas.width, canvas.height);
      hasInk = false;
    });

    document.getElementById("sig-save-btn")?.addEventListener("click", () => {
      const dataUrl = hasInk ? canvas.toDataURL("image/png") : "";
      if (ui.modal.target === "seller") {
        if (!hasInk) return showToast("لطفاً امضا را داخل کادر رسم کنید.");
        state.store.sellerSignatureDataUrl = dataUrl;
        saveState();
        ui.modal = null;
        showToast("امضای فروشنده ذخیره شد.");
        return;
      }
      const signer = document.getElementById("sig-signer-input")?.value?.trim() || "مشتری";
      if (ui.modal.target === "draft" && ui.draft) {
        ui.draft.signatureDataUrl = dataUrl;
        ui.draft.signerName = signer;
        ui.draft.signedAt = formatShamsi(shamsiOffset(0));
      } else if (ui.modal.target === "doc") {
        const doc = state.documents.find((d) => d.id === ui.selectedDocId);
        if (doc) {
          doc.signatureDataUrl = dataUrl;
          doc.signerName = signer;
          doc.signedAt = formatShamsi(shamsiOffset(0));
          saveState();
          if (doc.shareId) publishPublicDocument(doc);
        }
      }
      ui.modal = null;
      showToast("امضای مشتری ثبت شد.");
    });
  }

  function bindEvents() {
    document.querySelector("[data-action='exit-public-share']")?.addEventListener("click", () => {
      ui.publicShare = null;
      try {
        const p = new URLSearchParams(window.location.search);
        p.delete("share");
        p.delete("d");
        const q = p.toString();
        window.history.replaceState({}, "", window.location.pathname + (q ? `?${q}` : "") + window.location.hash);
      } catch (_) {}
      render();
      if (!state) hydrateRememberedAuthForm(false);
    });

    document.querySelector("[data-action='retry-public-share']")?.addEventListener("click", () => {
      if (!ui.publicShare?.shareId) return;
      ui.publicShare.loading = true;
      ui.publicShare.error = null;
      render();
      loadPublicShare(ui.publicShare.shareId);
    });

    document.querySelector("[data-action='print-public-doc']")?.addEventListener("click", () => {
      if (ui.publicShare?.doc) triggerDocumentPdfPrint(ui.publicShare.doc);
    });

    document.querySelector("[data-action='copy-public-share-url']")?.addEventListener("click", async () => {
      try {
        await navigator.clipboard.writeText(window.location.href);
        showToast("لینک مشاهده فاکتور کپی شد.");
      } catch (_) {
        showToast("کپی خودکار پشتیبانی نشد.");
      }
    });

    document.querySelectorAll("[data-nav]").forEach((el) => {
      el.addEventListener("click", () => {
        const target = el.getAttribute("data-nav");
        if (target === "templates" && ui.route !== "detail") ui.templateTargetDocId = null;
        ui.route = target;
        if (target === "admin") refreshAdminCloudAccounts();
        render();
      });
    });

    document.querySelectorAll("[data-open-doc]").forEach((el) => {
      el.addEventListener("click", () => {
        ui.selectedDocId = el.getAttribute("data-open-doc");
        ui.route = "detail";
        render();
      });
    });

    document.querySelector("[data-action='dismiss-expired-notice']")?.addEventListener("click", () => {
      ui.expiredNotice = null;
      render();
    });

    document.querySelectorAll("#auth-form input").forEach((inp) => {
      const syncAuthField = (e) => {
        const name = e.target.name;
        if (name && ui.authForm) {
          ui.authForm[name] = e.target.type === "checkbox" ? Boolean(e.target.checked) : e.target.value;
        }
        if (name === "password") {
          const checklistEl = document.getElementById("auth-pwd-checklist");
          if (checklistEl) {
            const val = e.target.value;
            checklistEl.innerHTML = (ui.authRegisterMode || val.length > 0)
              ? renderPasswordChecklistHtml(val)
              : `<div class="page-sub">الزام رمز عبور قوی: حداقل ۸ کاراکتر شامل حروف بزرگ و کوچک انگلیسی، عدد و نماد (مثل @ # $ ! %).</div>`;
          }
        }
      };
      inp.addEventListener("input", syncAuthField);
      if (inp.type === "checkbox") {
        inp.addEventListener("change", syncAuthField);
      }
    });

    document.querySelector("[data-action='save-auth-creds']")?.addEventListener("click", async () => {
      const userEl = document.getElementById("auth-username-input");
      const pwdEl = document.getElementById("auth-password-input");
      const phoneOrEmail = String(userEl?.value ?? ui.authForm?.phoneOrEmail ?? "").trim();
      const password = String(pwdEl?.value ?? ui.authForm?.password ?? "");
      if (!phoneOrEmail) return showToast("ابتدا شماره موبایل یا ایمیل را وارد کنید.");
      if (!password) return showToast("ابتدا رمز عبور را وارد کنید.");
      const ok = await saveRememberedAuthCredentials(phoneOrEmail, password);
      if (ui.authForm) {
        ui.authForm.phoneOrEmail = phoneOrEmail;
        ui.authForm.password = password;
        ui.authForm.rememberCredentials = true;
      }
      persistBrowserCredential(phoneOrEmail, password, ui.authForm?.storeName || ui.authForm?.fullName || phoneOrEmail);
      if (ok) showToast("شماره تماس / ایمیل و رمز عبور در این دستگاه ذخیره شد.");
      else showToast("امکان ذخیره‌سازی محلی در این مرورگر فعال نیست.");
    });

    document.querySelector("[data-action='clear-auth-creds']")?.addEventListener("click", () => {
      clearRememberedAuthCredentials();
      if (ui.authForm) {
        ui.authForm.rememberCredentials = false;
      }
      showToast("اطلاعات ورود ذخیره‌شده پاک شد.");
    });

    document.querySelectorAll("[data-action='auth-mode']").forEach((el) => {
      el.addEventListener("click", () => {
        ui.authRegisterMode = el.getAttribute("data-mode") === "register";
        render();
      });
    });

    document.querySelectorAll("[data-action='toggle-auth-pwd']").forEach((el) => {
      el.addEventListener("click", () => {
        const targetId = el.getAttribute("data-target");
        const inp = targetId ? document.getElementById(targetId) : null;
        if (!inp) return;
        const nextType = inp.type === "password" ? "text" : "password";
        inp.type = nextType;
        el.textContent = nextType === "text" ? "مخفی" : "نمایش";
      });
    });

    document.getElementById("auth-form")?.addEventListener("submit", async (e) => {
      e.preventDefault();
      if (ui.authLoading) return;
      const fd = new FormData(e.target);
      const phoneOrEmail = String(fd.get("phoneOrEmail") || "").trim();
      const pass = String(fd.get("password") || "");
      const confirmPass = String(fd.get("confirmPassword") || "");
      const rememberCreds = Boolean(document.getElementById("auth-remember-cb")?.checked);
      const identity = normalizeIdentity(phoneOrEmail);

      if (ui.authForm) {
        ui.authForm.fullName = String(fd.get("fullName") ?? ui.authForm.fullName ?? "");
        ui.authForm.storeName = String(fd.get("storeName") ?? ui.authForm.storeName ?? "");
        ui.authForm.guildName = String(fd.get("guildName") ?? ui.authForm.guildName ?? "");
        ui.authForm.phoneOrEmail = phoneOrEmail;
        ui.authForm.password = pass;
        ui.authForm.confirmPassword = confirmPass;
        ui.authForm.rememberCredentials = rememberCreds;
      }

      if (!identity) return showToast("لطفاً شماره موبایل یا ایمیل را وارد کنید.");
      const pwdEval = evaluatePasswordStrength(pass);
      if (!pwdEval.isStrong) return showToast(pwdEval.firstError);

      const fullName = String(fd.get("fullName") || "").trim();
      const storeName = String(fd.get("storeName") || "").trim();
      const guildName = String(fd.get("guildName") || "").trim();

      if (ui.authRegisterMode) {
        if (identity === ADMIN_IDENTITY) {
          return showToast("این شماره متعلق به حساب مدیریت سیستم است و امکان ثبت‌نام آن وجود ندارد.");
        }
        if (!fullName || !storeName || !guildName) {
          return showToast("نام مدیر، نام فروشگاه و نام صنف الزامی است.");
        }
        if (pass !== confirmPass) {
          return showToast("رمز عبور و تکرار آن یکسان نیستند.");
        }
      }

      const clearAuthFormState = () => {
        ui.expiredNotice = null;
        ui.authForm = {
          fullName: "",
          storeName: "",
          guildName: "",
          phoneOrEmail: "",
          password: "",
          confirmPassword: "",
          rememberCredentials: rememberCreds
        };
      };

      ui.authLoading = true;
      render();

      let cloudFallbackReason = null;
      try {
        const res = await callAuthApi(
          ui.authRegisterMode ? "register" : "login",
          ui.authRegisterMode
            ? { fullName, storeName, guildName, phoneOrEmail, password: pass }
            : { phoneOrEmail, password: pass },
          null
        );

        ui.authLoading = false;
        if (res.ok && res.data?.workspace && res.data?.token) {
          await finalizeCredentialMemory(
            rememberCreds,
            phoneOrEmail,
            pass,
            res.data.workspace.store?.storeName || res.data.workspace.session?.fullName || phoneOrEmail
          );
          localStorage.setItem(AUTH_TOKEN_KEY, res.data.token);
          state = res.data.workspace;
          clearAuthFormState();
          saveState(true);
          if (state.session?.isAdmin) {
            ui.route = "admin";
            ui.draft = null;
            ui.postAuthAction = null;
            refreshAdminCloudAccounts();
          } else if (ui.postAuthAction === "new-quote") {
            initNewDraft();
            ui.route = "create";
            ui.postAuthAction = null;
          } else if (ui.postAuthAction && ["templates", "account", "store"].includes(ui.postAuthAction)) {
            ui.route = ui.postAuthAction;
            ui.draft = null;
            ui.postAuthAction = null;
          } else {
            ui.route = "dashboard";
            ui.draft = null;
            ui.postAuthAction = null;
          }
          showToast(
            ui.authRegisterMode
              ? "پروفایل اختصاصی فروشگاه شما ساخته شد و با اپلیکیشن اندروید نیز همگام است."
              : state.session?.isAdmin
                ? "خوش آمدید، ورود مدیر سیستم با موفقیت انجام شد."
                : "ورود با موفقیت انجام شد."
          );
          return;
        }

        if (res.status === 503 && res.data?.code === "storage_not_configured") {
          cloudFallbackReason = "kv_unbound";
        } else {
          if (!ui.authRegisterMode && res.status === 404) {
            const localAccounts = loadAccounts();
            const localAcc = localAccounts.find((a) => a.identity === identity);
            const passHash = await hashPassword(pass);
            if (localAcc && localAcc.passwordHash === passHash) {
              const migRes = await callAuthApi(
                "register",
                {
                  fullName: localAcc.session?.fullName || "کاربر QuotePro",
                  storeName: localAcc.store?.storeName || "فروشگاه QuotePro",
                  guildName: localAcc.store?.guildName || "صنف",
                  phoneOrEmail: localAcc.phoneOrEmail || phoneOrEmail,
                  password: pass
                },
                null
              );
              if (migRes.ok && migRes.data?.workspace && migRes.data?.token) {
                const migratedWs = {
                  ...migRes.data.workspace,
                  store: localAcc.store || migRes.data.workspace.store,
                  customers: localAcc.customers || [],
                  catalog: localAcc.catalog || [],
                  documents: localAcc.documents || []
                };
                const syncRes = await callAuthApi("sync_save", { workspace: migratedWs }, migRes.data.token).catch(() => null);
                await finalizeCredentialMemory(
                  rememberCreds,
                  phoneOrEmail,
                  pass,
                  localAcc.store?.storeName || localAcc.session?.fullName || phoneOrEmail
                );
                localStorage.setItem(AUTH_TOKEN_KEY, migRes.data.token);
                state = (syncRes?.ok && syncRes?.data?.workspace) ? syncRes.data.workspace : migratedWs;
                clearAuthFormState();
                saveState(true);
                if (ui.postAuthAction === "new-quote") {
                  initNewDraft();
                  ui.route = "create";
                } else {
                  ui.route = "dashboard";
                  ui.draft = null;
                }
                ui.postAuthAction = null;
                showToast("حساب قبلی شما با موفقیت به سرور ابری منتقل و همگام شد.");
                return;
              }
            }
          }
          if (res.status === 410 || res.data?.code === "account_expired") {
            const pruned = loadAccounts().filter((a) => a.identity !== identity);
            saveAccounts(pruned);
          }
          return showToast(res.data?.error || "خطا در احراز هویت.");
        }
      } catch (_) {
        ui.authLoading = false;
        cloudFallbackReason = "offline";
      }

      // پشتیبان محلی (فقط در صورت آفلاین بودن یا متصل نبودن QUOTEPRO_KV)
      const nowMs = Date.now();
      const rawAccounts = loadAccounts();
      const candidateBeforePurge = rawAccounts.find((a) => a.identity === identity);
      const wasExpired = Boolean(
        candidateBeforePurge &&
        !(candidateBeforePurge.identity === ADMIN_IDENTITY && candidateBeforePurge.session?.isAdmin === true) &&
        (nowMs - (candidateBeforePurge.lastLoginAtMillis || candidateBeforePurge.createdAtMillis || nowMs) >= INACTIVITY_EXPIRY_MS)
      );
      const { remaining: accounts } = purgeInactiveAccounts(rawAccounts, nowMs, null);
      const passwordHash = await hashPassword(pass);

      if (ui.authRegisterMode) {
        if (accounts.some((a) => a.identity === identity)) {
          return showToast("حسابی با این شماره موبایل یا ایمیل قبلاً ثبت شده است.");
        }
        const newWorkspace = createEmptyWorkspace({
          userId: `usr_${Date.now()}`,
          fullName,
          storeName,
          guildName,
          phoneOrEmail,
          passwordHash,
          isAdmin: false,
          plan: "FREE"
        });
        await finalizeCredentialMemory(rememberCreds, phoneOrEmail, pass, storeName || fullName || phoneOrEmail);
        state = newWorkspace;
        clearAuthFormState();
        saveState(true);
        if (ui.postAuthAction === "new-quote") {
          initNewDraft();
          ui.route = "create";
        } else {
          ui.route = "dashboard";
          ui.draft = null;
        }
        ui.postAuthAction = null;
        showToast(
          cloudFallbackReason === "kv_unbound"
            ? "پروفایل روی مرورگر ذخیره شد. برای ورود در اپلیکیشن اندروید، QUOTEPRO_KV را در کلودفلر متصل کنید."
            : "حساب به صورت آفلاین در مرورگر ذخیره شد."
        );
      } else {
        if (identity === ADMIN_IDENTITY) {
          if (passwordHash !== ADMIN_PASSWORD_HASH) {
            return showToast("رمز عبور مدیر سیستم نادرست است.");
          }
          let adminWorkspace = accounts.find((a) => a.identity === ADMIN_IDENTITY);
          if (!adminWorkspace) {
            adminWorkspace = createEmptyWorkspace({
              userId: "usr_admin_mehrdadmxi",
              fullName: "مدیریت سیستم QuotePro",
              storeName: "مدیریت QuotePro",
              guildName: "پنل مدیریت",
              phoneOrEmail: ADMIN_IDENTITY,
              passwordHash: ADMIN_PASSWORD_HASH,
              isAdmin: true,
              plan: "YEARLY"
            });
          } else {
            adminWorkspace.session.isAdmin = true;
            adminWorkspace.passwordHash = ADMIN_PASSWORD_HASH;
          }
          await finalizeCredentialMemory(rememberCreds, phoneOrEmail, pass, "مدیریت QuotePro");
          state = adminWorkspace;
          clearAuthFormState();
          saveState(true);
          ui.route = "admin";
          ui.draft = null;
          showToast("خوش آمدید، ورود مدیر سیستم با موفقیت انجام شد.");
          return;
        }

        if (wasExpired) {
          return showToast("حساب کاربری شما به دلیل عدم ورود به مدت یک سال (۳۶۵ روز) حذف شده است. لطفاً مجدداً ثبت‌نام کنید.");
        }

        const existing = accounts.find((a) => a.identity === identity);
        if (!existing) {
          return showToast(
            cloudFallbackReason === "offline"
              ? "حسابی به صورت محلی یافت نشد؛ برای ورود از سرور اتصال اینترنت را بررسی کنید."
              : "حسابی با این مشخصات یافت نشد. ابتدا ثبت‌نام کنید."
          );
        }
        if (existing.passwordHash !== passwordHash) {
          return showToast("رمز عبور نادرست است.");
        }
        if (existing.session) existing.session.isAdmin = false;
        await finalizeCredentialMemory(
          rememberCreds,
          phoneOrEmail,
          pass,
          existing.store?.storeName || existing.session?.fullName || phoneOrEmail
        );
        state = existing;
        clearAuthFormState();
        saveState(true);
        if (ui.postAuthAction === "new-quote") {
          initNewDraft();
          ui.route = "create";
        } else {
          ui.route = "dashboard";
          ui.draft = null;
        }
        ui.postAuthAction = null;
        render();
      }
    });

    document.querySelector("[data-action='logout']")?.addEventListener("click", () => {
      localStorage.removeItem(ACTIVE_USER_KEY);
      localStorage.removeItem(AUTH_TOKEN_KEY);
      savePendingPayment(null);
      stopPendingPaymentPolling();
      state = null;
      ui.pendingPayment = null;
      ui.cloudAccounts = null;
      ui.draft = null;
      ui.selectedDocId = null;
      ui.modal = null;
      render();
      hydrateRememberedAuthForm(true);
    });

    document.querySelectorAll("[data-action='new-quote']").forEach((el) => {
      el.addEventListener("click", () => {
        initNewDraft();
        ui.route = "create";
        render();
      });
    });

    // آپلود و مدیریت لوگو، مهر و امضای فروشنده
    document.getElementById("logo-file-input")?.addEventListener("change", (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        state.store.logoDataUrl = String(reader.result || "");
        saveState();
        showToast("لوگوی فروشگاه ذخیره شد.");
      };
      reader.readAsDataURL(file);
    });

    document.querySelector("[data-action='clear-logo']")?.addEventListener("click", () => {
      state.store.logoDataUrl = "";
      saveState();
      showToast("لوگو حذف شد.");
    });

    document.getElementById("stamp-file-input")?.addEventListener("change", (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        state.store.stampDataUrl = String(reader.result || "");
        saveState();
        showToast("تصویر مهر فروشگاه ذخیره شد.");
      };
      reader.readAsDataURL(file);
    });

    document.querySelector("[data-action='toggle-builtin-stamp']")?.addEventListener("click", () => {
      state.store.stampDataUrl = "";
      state.store.useBuiltInStamp = !state.store.useBuiltInStamp;
      saveState();
      showToast(state.store.useBuiltInStamp ? "مهر خودکار با نام فروشگاه و صنف فعال شد." : "مهر خودکار غیرفعال شد.");
    });

    document.querySelector("[data-action='clear-stamp']")?.addEventListener("click", () => {
      state.store.stampDataUrl = "";
      saveState();
      showToast("تصویر مهر حذف شد.");
    });

    document.querySelector("[data-action='open-seller-sig']")?.addEventListener("click", () => {
      ui.modal = { type: "signature", target: "seller" };
      render();
    });

    document.getElementById("seller-sig-file-input")?.addEventListener("change", (e) => {
      const file = e.target.files?.[0];
      if (!file) return;
      const reader = new FileReader();
      reader.onload = () => {
        state.store.sellerSignatureDataUrl = String(reader.result || "");
        saveState();
        showToast("تصویر امضای فروشنده ذخیره شد.");
      };
      reader.readAsDataURL(file);
    });

    document.querySelector("[data-action='clear-seller-sig']")?.addEventListener("click", () => {
      state.store.sellerSignatureDataUrl = "";
      saveState();
      showToast("امضای فروشنده حذف شد.");
    });

    document.getElementById("store-validity-enabled")?.addEventListener("change", (e) => {
      const enabled = Boolean(e.target.checked);
      const daysInput = document.getElementById("store-validity-days");
      const hint = document.getElementById("store-validity-hint");
      if (daysInput) daysInput.disabled = !enabled;
      if (hint) {
        hint.textContent = enabled
          ? "فعال — تاریخ اعتبار در فاکتور نمایش داده می‌شود."
          : "غیرفعال — فقط در صورت تیک زدن در فاکتور ظاهر می‌شود.";
      }
    });

    document.getElementById("store-form")?.addEventListener("submit", (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      state.store.storeName = String(fd.get("storeName") || "").trim();
      state.store.guildName = String(fd.get("guildName") || "").trim();
      state.store.ownerName = String(fd.get("ownerName") || "").trim();
      state.store.phone = String(fd.get("phone") || "").trim();
      state.store.mobile = String(fd.get("mobile") || "").trim();
      state.store.economicCode = String(fd.get("economicCode") || "").trim();
      state.store.nationalId = String(fd.get("nationalId") || "").trim();
      state.store.defaultTaxPercent = Math.min(100, Math.max(0, Number(toEnDigits(fd.get("defaultTaxPercent") ?? "0")) || 0));
      state.store.taxCustomized = true;
      const validityEnabled = Boolean(document.getElementById("store-validity-enabled")?.checked);
      state.store.defaultValidityEnabled = validityEnabled;
      if (validityEnabled) {
        const rawDays = Number(toEnDigits(fd.get("defaultValidityDays") ?? "7"));
        state.store.defaultValidityDays = Number.isFinite(rawDays) && rawDays >= 1 ? Math.min(365, Math.round(rawDays)) : 7;
      } else {
        state.store.defaultValidityDays = resolveStoreDefaultValidityDays(state.store);
      }
      state.store.address = String(fd.get("address") || "").trim();
      state.store.defaultNotes = String(fd.get("defaultNotes") || "").trim();
      saveState();
      showToast("اطلاعات فروشگاه و صنف ذخیره شد.");
    });

    // مشتریان
    document.getElementById("cust-search-input")?.addEventListener("input", (e) => {
      ui.custSearch = e.target.value;
      render();
      const el = document.getElementById("cust-search-input");
      if (el) { el.focus(); el.setSelectionRange(el.value.length, el.value.length); }
    });
    document.querySelector("[data-action='open-customer-modal']")?.addEventListener("click", () => {
      ui.modal = { type: "customer", customer: null };
      render();
    });
    document.querySelectorAll("[data-edit-cust]").forEach((el) => {
      el.addEventListener("click", () => {
        const c = state.customers.find((x) => x.id === el.getAttribute("data-edit-cust"));
        ui.modal = { type: "customer", customer: c };
        render();
      });
    });
    document.querySelectorAll("[data-del-cust]").forEach((el) => {
      el.addEventListener("click", () => {
        const id = el.getAttribute("data-del-cust");
        state.customers = state.customers.filter((c) => c.id !== id);
        saveState();
        showToast("مشتری حذف شد.");
      });
    });
    document.getElementById("customer-modal-form")?.addEventListener("submit", (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      const existing = ui.modal.customer;
      const item = {
        id: existing?.id || `cust_${Date.now()}`,
        fullName: String(fd.get("fullName") || "").trim(),
        companyName: String(fd.get("companyName") || "").trim(),
        phone: String(fd.get("phone") || "").trim(),
        code: String(fd.get("code") || "").trim(),
        address: String(fd.get("address") || "").trim()
      };
      if (existing) {
        state.customers = state.customers.map((c) => (c.id === existing.id ? item : c));
      } else {
        state.customers.unshift(item);
      }
      saveState();
      ui.modal = null;
      showToast("اطلاعات مشتری ذخیره شد.");
    });

    // کاتالوگ
    document.getElementById("cat-search-input")?.addEventListener("input", (e) => {
      ui.catSearch = e.target.value;
      render();
      const el = document.getElementById("cat-search-input");
      if (el) { el.focus(); el.setSelectionRange(el.value.length, el.value.length); }
    });
    document.querySelectorAll("[data-cat-filter]").forEach((el) => {
      el.addEventListener("click", () => {
        ui.catFilter = el.getAttribute("data-cat-filter");
        render();
      });
    });
    document.querySelector("[data-action='open-catalog-modal']")?.addEventListener("click", () => {
      ui.modal = { type: "catalog", item: null };
      render();
    });
    document.querySelectorAll("[data-edit-cat]").forEach((el) => {
      el.addEventListener("click", () => {
        const it = state.catalog.find((x) => x.id === el.getAttribute("data-edit-cat"));
        ui.modal = { type: "catalog", item: it };
        render();
      });
    });
    document.querySelectorAll("[data-del-cat]").forEach((el) => {
      el.addEventListener("click", () => {
        const id = el.getAttribute("data-del-cat");
        state.catalog = state.catalog.filter((x) => x.id !== id);
        saveState();
        showToast("آیتم حذف شد.");
      });
    });
    document.getElementById("catalog-modal-form")?.addEventListener("submit", (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      const existing = ui.modal.item;
      const obj = {
        id: existing?.id || `cat_${Date.now()}`,
        type: String(fd.get("type") || "PRODUCT"),
        title: String(fd.get("title") || "").trim(),
        unitPrice: parseMoneyInput(fd.get("unitPrice") || "0"),
        unit: String(fd.get("unit") || "عدد").trim(),
        sku: String(fd.get("sku") || "").trim(),
        desc: String(fd.get("desc") || "").trim()
      };
      if (existing) {
        state.catalog = state.catalog.map((x) => (x.id === existing.id ? obj : x));
      } else {
        state.catalog.unshift(obj);
      }
      saveState();
      ui.modal = null;
      showToast("کالا/خدمت ذخیره شد.");
    });

    // ساخت پیش‌فاکتور
    document.getElementById("draft-type")?.addEventListener("change", (e) => {
      ui.draft.type = e.target.value;
      ui.draft.documentNumber = ui.draft.type === "INVOICE"
        ? ui.draft.documentNumber.replace("QP-", "INV-")
        : ui.draft.documentNumber.replace("INV-", "QP-");
      render();
    });
    document.getElementById("draft-number")?.addEventListener("input", (e) => { ui.draft.documentNumber = e.target.value; });
    document.getElementById("draft-customer")?.addEventListener("change", (e) => {
      const val = e.target.value;
      ui.draft.customerId = val;
      if (val === "manual") {
        ui.draft.customerName = "";
        ui.draft.customerCompany = "";
        ui.draft.customerPhone = "";
        ui.draft.customerAddress = "";
      } else {
        const c = state.customers.find((x) => x.id === val);
        if (c) {
          ui.draft.customerName = c.fullName || "";
          ui.draft.customerCompany = c.companyName || "";
          ui.draft.customerPhone = c.phone || "";
          ui.draft.customerAddress = c.address || "";
        }
      }
      render();
    });
    document.getElementById("draft-customer-name")?.addEventListener("input", (e) => {
      const val = e.target.value;
      ui.draft.customerName = val;
      const matched = state.customers.find((c) => c.fullName === val.trim());
      if (matched) {
        ui.draft.customerId = matched.id;
        ui.draft.customerCompany = matched.companyName || "";
        ui.draft.customerPhone = matched.phone || "";
        ui.draft.customerAddress = matched.address || "";
        render();
      } else {
        ui.draft.customerId = "manual";
      }
    });
    document.getElementById("draft-customer-company")?.addEventListener("input", (e) => {
      ui.draft.customerCompany = e.target.value;
    });
    document.getElementById("draft-customer-phone")?.addEventListener("input", (e) => {
      ui.draft.customerPhone = e.target.value;
    });
    document.getElementById("draft-customer-address")?.addEventListener("input", (e) => {
      ui.draft.customerAddress = e.target.value;
    });
    document.getElementById("quick-add-catalog")?.addEventListener("change", (e) => {
      const cat = state.catalog.find((x) => x.id === e.target.value);
      if (!cat) return;
      const ex = ui.draft.items.find((l) => l.catalogId === cat.id);
      if (ex) ex.quantity += 1;
      else ui.draft.items.push({ id: `li_${Date.now()}`, catalogId: cat.id, title: cat.title, unit: cat.unit, quantity: 1, unitPrice: cat.unitPrice, lineDiscount: 0 });
      render();
    });
    const attachLiveMoneyInput = (el, onChange) => {
      if (!el) return;
      el.addEventListener("input", () => {
        const raw = el.value;
        const pos = el.selectionStart ?? raw.length;
        const digitsBefore = sanitizeMoneyDigits(raw.slice(0, pos)).length;
        const formatted = formatMoneyInput(raw);
        el.value = formatted;

        let newPos = 0;
        let seenDigits = 0;
        while (newPos < formatted.length && seenDigits < digitsBefore) {
          if (/\d/.test(formatted[newPos])) seenDigits++;
          newPos++;
        }
        try { el.setSelectionRange(newPos, newPos); } catch (_) {}
        onChange(parseMoneyInput(formatted), formatted);
      });
    };

    const refreshDraftTotalsDom = () => {
      if (!ui.draft) return;
      const totals = calcTotals(ui.draft);
      const subEl = document.getElementById("draft-sub-total");
      const taxLabelEl = document.getElementById("draft-tax-label");
      const taxEl = document.getElementById("draft-tax-total");
      const grandEl = document.getElementById("draft-grand-total");
      if (subEl) subEl.textContent = formatToman(totals.subAfterLine);
      if (taxLabelEl) taxLabelEl.textContent = `مالیات (${toFaDigits(ui.draft.taxPercent)}٪):`;
      if (taxEl) taxEl.textContent = formatToman(totals.taxAmount);
      if (grandEl) grandEl.textContent = formatToman(totals.grandTotal);
    };

    attachLiveMoneyInput(document.getElementById("catalog-unit-price-input"), () => {});

    document.getElementById("quick-manual-title")?.addEventListener("input", (e) => {
      const val = e.target.value;
      ui.draft.quickItemTitle = val;
      const matched = state.catalog.find((x) => x.title === val.trim());
      if (matched) {
        ui.draft.quickItemUnit = matched.unit || "عدد";
        ui.draft.quickItemPrice = String(matched.unitPrice);
        const unitEl = document.getElementById("quick-manual-unit");
        const priceEl = document.getElementById("quick-manual-price");
        if (unitEl) unitEl.value = ui.draft.quickItemUnit;
        if (priceEl) priceEl.value = formatMoneyInput(ui.draft.quickItemPrice);
      }
    });
    document.getElementById("quick-manual-qty")?.addEventListener("input", (e) => {
      ui.draft.quickItemQty = Number(toEnDigits(e.target.value)) || 1;
    });
    document.getElementById("quick-manual-unit")?.addEventListener("input", (e) => {
      ui.draft.quickItemUnit = e.target.value;
    });
    attachLiveMoneyInput(document.getElementById("quick-manual-price"), (numVal) => {
      ui.draft.quickItemPrice = numVal > 0 ? String(numVal) : "";
    });
    document.querySelector("[data-action='add-typed-line']")?.addEventListener("click", () => {
      const title = String(document.getElementById("quick-manual-title")?.value || ui.draft.quickItemTitle || "").trim();
      const unit = String(document.getElementById("quick-manual-unit")?.value || ui.draft.quickItemUnit || "عدد").trim() || "عدد";
      const qty = Number(toEnDigits(document.getElementById("quick-manual-qty")?.value || ui.draft.quickItemQty || "1")) || 1;
      const price = parseMoneyInput(document.getElementById("quick-manual-price")?.value || ui.draft.quickItemPrice || "0");
      if (!title) return showToast("لطفاً شرح کالا یا خدمت را وارد کنید.");
      const matchedCat = state.catalog.find((x) => x.title === title);
      ui.draft.items.push({
        id: `li_${Date.now()}`,
        catalogId: matchedCat?.id || null,
        title,
        unit,
        quantity: Math.max(0.5, qty),
        unitPrice: Math.max(0, price),
        lineDiscount: 0
      });
      ui.draft.quickItemTitle = "";
      ui.draft.quickItemUnit = "عدد";
      ui.draft.quickItemQty = 1;
      ui.draft.quickItemPrice = "";
      render();
    });
    document.querySelector("[data-action='add-custom-line']")?.addEventListener("click", () => {
      ui.draft.items.push({ id: `li_${Date.now()}`, title: "", unit: "عدد", quantity: 1, unitPrice: 0, lineDiscount: 0 });
      render();
    });
    document.querySelectorAll("[data-remove-line]").forEach((el) => {
      el.addEventListener("click", () => {
        const id = el.getAttribute("data-remove-line");
        ui.draft.items = ui.draft.items.filter((x) => x.id !== id);
        render();
      });
    });
    document.querySelectorAll(".line-edit").forEach((el) => {
      const field = el.getAttribute("data-field");
      const id = el.getAttribute("data-id");
      if (field === "title" || field === "unit") {
        el.addEventListener("input", (e) => {
          const line = ui.draft.items.find((x) => x.id === id);
          if (line) line[field] = e.target.value;
        });
      } else if (field === "unitPrice" || field === "lineDiscount") {
        attachLiveMoneyInput(el, (numVal) => {
          const line = ui.draft.items.find((x) => x.id === id);
          if (line) {
            line[field] = numVal;
            const netEl = document.querySelector(`.line-net-total[data-id="${id}"]`);
            if (netEl) {
              netEl.textContent = formatToman(Math.max(0, Math.round(line.quantity * line.unitPrice) - (line.lineDiscount || 0)));
            }
            refreshDraftTotalsDom();
          }
        });
      } else {
        el.addEventListener("change", (e) => {
          const line = ui.draft.items.find((x) => x.id === id);
          if (line) {
            line[field] = Number(toEnDigits(e.target.value)) || 0;
            render();
          }
        });
      }
    });
    attachLiveMoneyInput(document.getElementById("draft-discount"), (numVal) => {
      ui.draft.invoiceDiscount = numVal;
      refreshDraftTotalsDom();
    });
    const draftTaxInput = document.getElementById("draft-tax");
    const applyDraftTax = (rawValue) => {
      const cleaned = toEnDigits(rawValue).trim();
      const num = cleaned === "" ? 0 : Number(cleaned);
      ui.draft.taxPercent = Number.isFinite(num) ? Math.min(100, Math.max(0, num)) : 0;
      refreshDraftTotalsDom();
    };
    draftTaxInput?.addEventListener("input", (e) => applyDraftTax(e.target.value));
    draftTaxInput?.addEventListener("change", (e) => {
      applyDraftTax(e.target.value);
      e.target.value = String(ui.draft.taxPercent);
    });
    attachLiveMoneyInput(document.getElementById("draft-fee"), (numVal) => {
      ui.draft.extraFee = numVal;
      refreshDraftTotalsDom();
    });
    document.querySelectorAll("[data-select-draft-tpl]").forEach((btn) => {
      btn.addEventListener("click", () => {
        const nextTpl = getTemplateById(btn.getAttribute("data-select-draft-tpl"));
        if (!isTemplateUnlocked(nextTpl)) {
          const meta = templateTierMeta(nextTpl.tier);
          return showToast(`قالب «${nextTpl.nameFa}» ویژه ${meta.label} است؛ از بخش «حساب» اشتراک خود را ارتقا دهید.`);
        }
        ui.draft.templateId = nextTpl.id;
        document.querySelectorAll("[data-select-draft-tpl]").forEach((card) => {
          const cardTpl = getTemplateById(card.getAttribute("data-select-draft-tpl"));
          const isSel = cardTpl.id === nextTpl.id;
          const cardUnlocked = isTemplateUnlocked(cardTpl);
          const cardMeta = templateTierMeta(cardTpl.tier);
          card.classList.toggle("is-selected", isSel);
          card.setAttribute("aria-checked", isSel ? "true" : "false");
          const statusEl = card.querySelector(".create-tpl-status");
          if (statusEl) {
            statusEl.className = `create-tpl-status ${isSel ? "is-active" : cardUnlocked ? "is-open" : "is-locked"}`;
            statusEl.textContent = isSel ? "✓ انتخاب‌شده" : cardUnlocked ? cardMeta.label : `🔒 ${cardMeta.label}`;
          }
        });
        const activePill = document.getElementById("create-tpl-active-pill");
        if (activePill) {
          activePill.innerHTML = `<span class="create-tpl-dot" style="background:${esc(nextTpl.accent || nextTpl.primary)};"></span><span>قالب فعال: <strong>${esc(nextTpl.nameFa)}</strong></span>`;
        }
      });
    });
    document.getElementById("draft-notes")?.addEventListener("input", (e) => { ui.draft.notes = e.target.value; });
    document.getElementById("draft-logo")?.addEventListener("change", (e) => { ui.draft.includeLogo = e.target.checked; });
    document.getElementById("draft-stamp")?.addEventListener("change", (e) => { ui.draft.includeStamp = e.target.checked; });
    document.getElementById("draft-include-validity")?.addEventListener("change", (e) => {
      ui.draft.includeValidity = Boolean(e.target.checked);
      const wrap = document.getElementById("draft-validity-days-wrap");
      if (wrap) wrap.style.display = ui.draft.includeValidity ? "inline-flex" : "none";
    });
    document.getElementById("draft-validity-days")?.addEventListener("input", (e) => {
      const num = Number(toEnDigits(e.target.value));
      if (Number.isFinite(num) && num >= 1) ui.draft.validityDays = Math.min(365, Math.round(num));
    });
    document.querySelector("[data-action='preview-draft']")?.addEventListener("click", () => {
      ui.modal = { type: "preview-draft" };
      render();
    });
    document.querySelector("[data-action='draft-sig']")?.addEventListener("click", () => {
      const cust = resolveDraftCustomer(ui.draft);
      ui.modal = { type: "signature", target: "draft", signerName: ui.draft.signerName || cust.fullName || "" };
      render();
    });
    document.querySelectorAll("[data-action='cancel-draft-edit']").forEach((el) => {
      el.addEventListener("click", () => {
        const editingId = ui.draft?.editingDocId || null;
        ui.draft = null;
        if (editingId && state.documents.some((d) => d.id === editingId)) {
          ui.selectedDocId = editingId;
          ui.route = "detail";
        } else {
          ui.route = "dashboard";
        }
        render();
      });
    });
    document.querySelectorAll("[data-edit-doc]").forEach((el) => {
      el.addEventListener("click", (e) => {
        e.stopPropagation();
        const docId = el.getAttribute("data-edit-doc");
        const doc = state.documents.find((d) => d.id === docId);
        if (!doc) return;
        loadDocIntoDraft(doc);
        ui.selectedDocId = doc.id;
        ui.route = "create";
        render();
        window.scrollTo({ top: 0, behavior: "smooth" });
      });
    });
    document.querySelectorAll("[data-save-doc]").forEach((el) => {
      el.addEventListener("click", () => {
        const saveMode = el.getAttribute("data-save-doc") || "draft";
        const isFinal = saveMode === "final";
        const editingId = ui.draft?.editingDocId || null;
        const existingIdx = editingId ? state.documents.findIndex((x) => x.id === editingId) : -1;
        const existingDoc = existingIdx >= 0 ? state.documents[existingIdx] : null;
        if (!ui.draft.items.length) return showToast("حداقل یک کالا یا خدمت اضافه کنید.");
        const invalidItem = ui.draft.items.find((it) => !String(it.title || "").trim());
        if (invalidItem) return showToast("لطفاً عنوان تمام ردیف‌های کالا یا خدمت را وارد کنید.");
        const chosenTpl = getTemplateById(ui.draft.templateId);
        if (!isTemplateUnlocked(chosenTpl)) {
          const meta = templateTierMeta(chosenTpl.tier);
          return showToast(`قالب انتخاب‌شده نیازمند ${meta.label} است؛ لطفاً قالب رایگان را انتخاب کنید یا اشتراک را فعال نمایید.`);
        }
        const consumesQuota = isFinal && (!existingDoc || existingDoc.status === "DRAFT");
        if (consumesQuota) {
          if (enforceSubscriptionExpiry(state)) {
            saveState(true);
            showToast("مدت اشتراک شما به پایان رسیده و حساب به پلن رایگان بازگشته است.");
          }
          if (state.subscription.plan === "FREE" && state.subscription.finalizedToday >= state.subscription.dailyFreeLimit) {
            return showToast("سهمیه نهایی‌سازی رایگان امروز (۱ سند) تکمیل شده است. به عنوان پیش‌نویس ذخیره کنید یا اشتراک را تمدید کنید.");
          }
          if (state.subscription.plan === "FREE") state.subscription.finalizedToday += 1;
        }
        const cust = resolveDraftCustomer(ui.draft);
        const {
          editingDocId: _edId,
          originalStatus: _origSt,
          quickItemTitle: _qt,
          quickItemUnit: _qu,
          quickItemQty: _qq,
          quickItemPrice: _qp,
          ...cleanDraft
        } = ui.draft;
        const signedAtVal = cleanDraft.signatureDataUrl
          ? (cleanDraft.signedAt || formatShamsi(shamsiOffset(0)))
          : "";

        if (existingDoc) {
          const nextStatus = saveMode === "final"
            ? "FINALIZED"
            : saveMode === "keep"
              ? existingDoc.status
              : "DRAFT";
          const updatedDoc = {
            ...existingDoc,
            ...cleanDraft,
            id: existingDoc.id,
            shareId: ensureDocShareId(existingDoc),
            status: nextStatus,
            customer: cust,
            signedAt: signedAtVal
          };
          state.documents[existingIdx] = updatedDoc;
          saveState();
          if (nextStatus !== "DRAFT" && updatedDoc.shareId) {
            publishPublicDocument(updatedDoc);
          }
          ui.draft = null;
          ui.selectedDocId = updatedDoc.id;
          ui.route = "detail";
          showToast(
            saveMode === "final"
              ? "سند ویرایش و نهایی‌سازی شد."
              : saveMode === "keep"
                ? "تغییرات سند با موفقیت ذخیره شد."
                : "تغییرات پیش‌نویس ذخیره شد."
          );
          return;
        }

        const newId = `doc_${Date.now()}`;
        const shareId = ensureDocShareId(cleanDraft);
        const createdDoc = {
          ...cleanDraft,
          id: newId,
          shareId,
          status: isFinal ? "FINALIZED" : "DRAFT",
          customer: cust,
          signedAt: signedAtVal
        };
        state.documents.unshift(createdDoc);
        state.nextSeq += 1;
        saveState();
        if (isFinal) publishPublicDocument(createdDoc);
        ui.draft = null;
        ui.selectedDocId = newId;
        ui.route = "detail";
        showToast(isFinal ? "سند با موفقیت نهایی‌سازی شد." : "پیش‌نویس ذخیره شد.");
      });
    });

    // فهرست و جزئیات اسناد
    document.getElementById("doc-search-input")?.addEventListener("input", (e) => {
      ui.docSearch = e.target.value;
      render();
      const el = document.getElementById("doc-search-input");
      if (el) { el.focus(); el.setSelectionRange(el.value.length, el.value.length); }
    });
    document.querySelectorAll("[data-doc-filter]").forEach((el) => {
      el.addEventListener("click", () => { ui.docFilter = el.getAttribute("data-doc-filter"); render(); });
    });

    document.querySelector("[data-action='print-doc']")?.addEventListener("click", () => {
      const doc = state.documents.find((d) => d.id === ui.selectedDocId);
      triggerDocumentPdfPrint(doc);
    });
    document.querySelector("[data-action='print-draft-doc']")?.addEventListener("click", () => {
      triggerDocumentPdfPrint(ui.draft);
    });
    document.querySelector("[data-action='print-template-doc']")?.addEventListener("click", () => {
      const targetDoc = state.documents.find((d) => d.id === ui.templateTargetDocId) || state.documents[0] || buildStructuralTemplateSampleDoc();
      const activeTpl = getTemplateById(ui.selectedTemplatePreviewId || targetDoc?.templateId);
      if (!isTemplateUnlocked(activeTpl)) {
        const meta = templateTierMeta(activeTpl.tier);
        return showToast(`خروجی PDF قالب «${activeTpl.nameFa}» ویژه ${meta.label} است.`);
      }
      triggerDocumentPdfPrint(targetDoc);
    });
    document.querySelector("[data-action='open-sig']")?.addEventListener("click", () => {
      const doc = state.documents.find((d) => d.id === ui.selectedDocId);
      ui.modal = { type: "signature", target: "doc", signerName: doc?.signerName || doc?.customer?.fullName || "" };
      render();
    });
    document.querySelector("[data-action='pick-template-for-doc']")?.addEventListener("click", () => {
      ui.templateTargetDocId = ui.selectedDocId;
      ui.selectedTemplatePreviewId = null;
      ui.route = "templates";
      render();
    });
    document.querySelectorAll("[data-stats-period]").forEach((el) => {
      el.addEventListener("click", () => {
        ui.statsPeriod = el.getAttribute("data-stats-period") || "ALL";
        render();
      });
    });
    document.querySelectorAll("[data-open-approved-docs]").forEach((el) => {
      el.addEventListener("click", () => {
        ui.docFilter = "APPROVED";
        ui.route = "documents";
        render();
      });
    });
    document.querySelectorAll("[data-quick-approve]").forEach((el) => {
      el.addEventListener("click", (e) => {
        e.stopPropagation();
        const docId = el.getAttribute("data-quick-approve");
        const doc = state.documents.find((d) => d.id === docId);
        if (!doc) return;
        doc.status = "APPROVED";
        doc.approvedAtShamsi = formatShamsi(shamsiOffset(0));
        saveState();
        if (doc.shareId) publishPublicDocument(doc);
        showToast(`سند «${doc.documentNumber}» تأیید شد و به جمع کل فاکتورهای تأییدشده اضافه گردید.`);
      });
    });
    document.querySelectorAll("[data-doc-action]").forEach((el) => {
      el.addEventListener("click", () => {
        const act = el.getAttribute("data-doc-action");
        const doc = state.documents.find((d) => d.id === ui.selectedDocId);
        if (!doc) return;
        if (act === "finalize") {
          if (enforceSubscriptionExpiry(state)) {
            saveState(true);
            showToast("مدت اشتراک شما به پایان رسیده و حساب به پلن رایگان بازگشته است.");
          }
          if (state.subscription.plan === "FREE" && state.subscription.finalizedToday >= state.subscription.dailyFreeLimit) {
            return showToast("سهمیه رایگان امروز به پایان رسیده است.");
          }
          if (state.subscription.plan === "FREE") state.subscription.finalizedToday += 1;
          doc.status = "FINALIZED";
        } else if (act === "approve") {
          doc.status = "APPROVED";
          doc.approvedAtShamsi = formatShamsi(shamsiOffset(0));
        } else if (act === "convert") {
          doc.type = "INVOICE";
          doc.status = "CONVERTED";
          doc.approvedAtShamsi = doc.approvedAtShamsi || formatShamsi(shamsiOffset(0));
          doc.documentNumber = doc.documentNumber.replace("QP-", "INV-");
        } else if (act === "delete") {
          state.documents = state.documents.filter((d) => d.id !== doc.id);
          ui.route = "documents";
        }
        saveState();
        if (act !== "delete" && doc.shareId) {
          publishPublicDocument(doc);
        }
        if (act === "approve") {
          showToast("تأیید مشتری ثبت شد و مبلغ سند به جمع کل فاکتورهای تأییدشده اضافه گردید.");
        } else {
          render();
        }
      });
    });

    // قالب‌ها
    document.querySelectorAll("[data-tpl-filter]").forEach((el) => {
      el.addEventListener("click", () => {
        ui.templateTierFilter = el.getAttribute("data-tpl-filter") || "ALL";
        render();
      });
    });
    document.querySelectorAll("[data-preview-tpl]").forEach((el) => {
      el.addEventListener("click", () => {
        ui.selectedTemplatePreviewId = el.getAttribute("data-preview-tpl");
        render();
      });
    });
    document.querySelector("[data-use-tpl-in-new]")?.addEventListener("click", (e) => {
      const tplId = e.currentTarget.getAttribute("data-use-tpl-in-new");
      const chosen = getTemplateById(tplId);
      if (!isTemplateUnlocked(chosen)) {
        const meta = templateTierMeta(chosen.tier);
        return showToast(`قالب «${chosen.nameFa}» نیازمند ${meta.label} است.`);
      }
      if (!ui.draft) initNewDraft();
      ui.draft.templateId = chosen.id;
      ui.route = "create";
      render();
    });
    document.querySelector("[data-apply-tpl]")?.addEventListener("click", (e) => {
      const tplId = e.currentTarget.getAttribute("data-apply-tpl");
      const chosen = getTemplateById(tplId);
      if (!isTemplateUnlocked(chosen)) {
        const meta = templateTierMeta(chosen.tier);
        return showToast(`قالب «${chosen.nameFa}» نیازمند ${meta.label} است.`);
      }
      const doc = state.documents.find((d) => d.id === ui.templateTargetDocId);
      if (doc) {
        doc.templateId = chosen.id;
        saveState();
        if (doc.shareId) publishPublicDocument(doc);
        ui.route = "detail";
        showToast("قالب سند تغییر یافت.");
      }
    });

    document.querySelectorAll("[data-action='open-doc-qr']").forEach((el) => {
      el.addEventListener("click", async () => {
        if (!ui.selectedDocId) return;
        const doc = state.documents.find((d) => d.id === ui.selectedDocId);
        if (!doc) return;
        const hadShare = Boolean(doc.shareId);
        ensureDocShareId(doc);
        if (!hadShare) saveState();
        const shortUrl = buildShortShareUrl(doc);
        const fallbackUrl = encodeCompactShareUrl(doc, state.store);
        const hasToken = Boolean(localStorage.getItem(AUTH_TOKEN_KEY));
        ui.modal = { type: "doc-qr", docId: doc.id };
        ui.qrShareState = {
          docId: doc.id,
          loading: hasToken,
          mode: doc.sharePublishedAt && hasToken ? "cloud" : "fallback",
          url: doc.sharePublishedAt && hasToken ? shortUrl : fallbackUrl
        };
        render();
        if (hasToken) {
          const pub = await publishPublicDocument(doc);
          if (ui.modal?.type === "doc-qr" && ui.modal.docId === doc.id) {
            ui.qrShareState = {
              docId: doc.id,
              loading: false,
              mode: pub.ok ? "cloud" : "fallback",
              url: pub.url || fallbackUrl
            };
            render();
          }
        }
      });
    });

    const qrCanvas = document.getElementById("doc-qr-canvas");
    if (qrCanvas && ui.modal?.type === "doc-qr") {
      const doc = state.documents.find((d) => d.id === ui.modal.docId);
      if (doc) {
        const activeQrUrl = (ui.qrShareState?.docId === doc.id && ui.qrShareState.url)
          ? ui.qrShareState.url
          : encodeCompactShareUrl(doc, state.store);
        const matrix = QrCodeGen.generateMatrix(activeQrUrl);
        const quiet = 4;
        const totalMod = matrix.size + quiet * 2;
        const scale = Math.max(4, Math.floor(340 / totalMod));
        const pxSize = totalMod * scale;
        qrCanvas.width = pxSize;
        qrCanvas.height = pxSize;
        const qctx = qrCanvas.getContext("2d");
        qctx.imageSmoothingEnabled = false;
        qctx.fillStyle = "#FFFFFF";
        qctx.fillRect(0, 0, pxSize, pxSize);
        qctx.fillStyle = "#000000";
        for (let r = 0; r < matrix.size; r++) {
          for (let c = 0; c < matrix.size; c++) {
            if (matrix.modules[r][c]) {
              qctx.fillRect((c + quiet) * scale, (r + quiet) * scale, scale, scale);
            }
          }
        }
      }
    }

    document.querySelector("[data-action='copy-qr-url']")?.addEventListener("click", async () => {
      const val = document.getElementById("qr-share-url-input")?.value || "";
      if (!val) return;
      try {
        await navigator.clipboard.writeText(val);
        showToast("لینک مشاهده عمومی فاکتور کپی شد.");
      } catch (_) {
        showToast("کپی خودکار پشتیبانی نشد.");
      }
    });

    document.querySelector("[data-action='open-public-preview']")?.addEventListener("click", () => {
      const doc = state.documents.find((d) => d.id === ui.modal?.docId);
      if (!doc) return;
      ui.modal = null;
      ui.publicShare = {
        mode: "preview",
        loading: false,
        error: null,
        shareId: doc.shareId || null,
        doc: JSON.parse(JSON.stringify(doc)),
        store: JSON.parse(JSON.stringify(state.store || {}))
      };
      render();
    });

    document.querySelector("[data-action='download-qr-image']")?.addEventListener("click", () => {
      const canvas = document.getElementById("doc-qr-canvas");
      const doc = state.documents.find((d) => d.id === ui.modal?.docId);
      if (!canvas || !doc) return;
      const a = document.createElement("a");
      const safeNum = toEnDigits(doc.documentNumber || "doc").replace(/[^\w\-]+/g, "-");
      a.href = canvas.toDataURL("image/png");
      a.download = `QuotePro-QR-${safeNum}.png`;
      a.click();
      showToast("تصویر QR کد دانلود شد.");
    });

    document.querySelector("[data-action='share-qr-image']")?.addEventListener("click", async () => {
      const canvas = document.getElementById("doc-qr-canvas");
      const doc = state.documents.find((d) => d.id === ui.modal?.docId);
      if (!canvas || !doc) return;
      const shareUrl = document.getElementById("qr-share-url-input")?.value || buildShortShareUrl(doc);
      const safeNum = toEnDigits(doc.documentNumber || "doc").replace(/[^\w\-]+/g, "-");
      try {
        if (navigator.share) {
          const blob = await new Promise((resolve) => canvas.toBlob(resolve, "image/png"));
          if (blob) {
            const file = new File([blob], `QuotePro-QR-${safeNum}.png`, { type: "image/png" });
            if (navigator.canShare && navigator.canShare({ files: [file] })) {
              await navigator.share({
                title: `فاکتور ${doc.documentNumber}`,
                text: `مشاهده آنلاین فاکتور:\n${shareUrl}`,
                url: shareUrl,
                files: [file]
              });
              return;
            }
          }
          await navigator.share({
            title: `فاکتور ${doc.documentNumber}`,
            text: `مشاهده آنلاین فاکتور:\n${shareUrl}`,
            url: shareUrl
          });
          return;
        }
      } catch (_) {}
      const a = document.createElement("a");
      a.href = canvas.toDataURL("image/png");
      a.download = `QuotePro-QR-${safeNum}.png`;
      a.click();
      showToast("تصویر QR کد ذخیره شد؛ می‌توانید در واتساپ یا تلگرام ارسال کنید.");
    });

    document.querySelector("[data-action='copy-qr-payload']")?.addEventListener("click", async () => {
      const doc = state.documents.find((d) => d.id === ui.modal?.docId);
      if (!doc) return;
      const payload = buildInvoiceQrPayload(doc, state.store);
      try {
        await navigator.clipboard.writeText(payload);
        showToast("خلاصه سند در حافظه کپی شد.");
      } catch (_) {
        showToast("کپی خودکار پشتیبانی نشد.");
      }
    });

    // اشتراک و پرداخت آنلاین BluPay (انتقال مستقیم به صفحه پرداخت)
    document.querySelectorAll("[data-pay-plan]").forEach((el) => {
      el.addEventListener("click", async () => {
        const plan = el.getAttribute("data-pay-plan");
        const token = localStorage.getItem(AUTH_TOKEN_KEY);
        if (!token) {
          return showToast("برای پرداخت و فعال‌سازی آنی اشتراک، اتصال ابری حساب لازم است؛ لطفاً با اینترنت مجدداً وارد شوید.");
        }
        if (ui.paymentLoading) return;
        ui.paymentLoading = true;
        render();
        try {
          const res = await callPaymentApi("create_checkout", { plan });
          if (res.ok && res.data?.checkoutUrl) {
            ui.pendingPayment = res.data;
            savePendingPayment(res.data);
            window.location.assign(res.data.checkoutUrl);
            return;
          } else {
            showToast(res.data?.error || "خطا در ایجاد سفارش پرداخت BluPay.");
          }
        } catch (_) {
          showToast("خطا در برقراری ارتباط با سرویس پرداخت.");
        } finally {
          ui.paymentLoading = false;
          render();
        }
      });
    });

    document.querySelector("[data-action='check-payment']")?.addEventListener("click", () => {
      checkPendingBluPayOrder(false);
    });

    document.querySelector("[data-action='dismiss-payment']")?.addEventListener("click", () => {
      ui.pendingPayment = null;
      savePendingPayment(null);
      stopPendingPaymentPolling();
      render();
    });

    // پنل مدیریت (ادمین)
    document.getElementById("admin-search-input")?.addEventListener("input", (e) => {
      ui.adminSearch = e.target.value;
      render();
      const inp = document.getElementById("admin-search-input");
      if (inp) { inp.focus(); inp.setSelectionRange(inp.value.length, inp.value.length); }
    });

    document.querySelectorAll("[data-admin-plan]").forEach((el) => {
      el.addEventListener("click", async () => {
        if (!state.session?.isAdmin) return;
        const userId = el.getAttribute("data-user-id");
        const plan = el.getAttribute("data-admin-plan");
        const token = localStorage.getItem(AUTH_TOKEN_KEY);
        if (token) {
          try {
            const res = await callAuthApi("admin_update_plan", { targetUserId: userId, plan }, token);
            if (!res.ok && res.data?.error && res.status !== 503) {
              return showToast(res.data.error);
            }
          } catch (_) {}
        }
        const nowMs = Date.now();
        const expiryDays = plan === "YEARLY" ? 365 : 30;
        const applyLocalPlan = (subObj) => {
          subObj.plan = plan;
          if (plan === "FREE") {
            subObj.planStartedAtMillis = null;
            subObj.planExpiresAtMillis = null;
            subObj.planExpiryShamsi = "نامحدود (رایگان)";
          } else {
            subObj.planStartedAtMillis = nowMs;
            subObj.planExpiresAtMillis = nowMs + (PLAN_DURATION_MS[plan] || PLAN_DURATION_MS.MONTHLY);
            subObj.planExpiryShamsi = formatShamsi(shamsiOffset(expiryDays));
            delete subObj.lastExpiredPlan;
            delete subObj.expiredAtMillis;
          }
        };
        const accounts = loadAccounts();
        const target = accounts.find((a) => a.userId === userId);
        if (target) {
          target.subscription = target.subscription || { plan: "FREE", dailyFreeLimit: 1, finalizedToday: 0 };
          applyLocalPlan(target.subscription);
          saveAccounts(accounts);
        }
        if (Array.isArray(ui.cloudAccounts)) {
          const cTarget = ui.cloudAccounts.find((a) => a.userId === userId);
          if (cTarget) {
            cTarget.subscription = cTarget.subscription || { plan: "FREE", dailyFreeLimit: 1, finalizedToday: 0 };
            applyLocalPlan(cTarget.subscription);
          }
        }
        if (state.userId === userId) applyLocalPlan(state.subscription);
        showToast("طرح اشتراک کاربر با موفقیت به‌روزرسانی شد.");
      });
    });

    document.querySelectorAll("[data-admin-reset-quota]").forEach((el) => {
      el.addEventListener("click", async () => {
        if (!state.session?.isAdmin) return;
        const userId = el.getAttribute("data-admin-reset-quota");
        const token = localStorage.getItem(AUTH_TOKEN_KEY);
        if (token) {
          try {
            const res = await callAuthApi("admin_reset_quota", { targetUserId: userId }, token);
            if (!res.ok && res.data?.error && res.status !== 503) {
              return showToast(res.data.error);
            }
          } catch (_) {}
        }
        const todayStr = formatShamsi(shamsiOffset(0));
        const accounts = loadAccounts();
        const target = accounts.find((a) => a.userId === userId);
        if (target) {
          target.subscription = target.subscription || { plan: "FREE", dailyFreeLimit: 1, finalizedToday: 0 };
          target.subscription.finalizedToday = 0;
          target.subscription.lastQuotaDay = todayStr;
          saveAccounts(accounts);
        }
        if (Array.isArray(ui.cloudAccounts)) {
          const cTarget = ui.cloudAccounts.find((a) => a.userId === userId);
          if (cTarget) {
            cTarget.subscription = cTarget.subscription || { plan: "FREE", dailyFreeLimit: 1, finalizedToday: 0 };
            cTarget.subscription.finalizedToday = 0;
            cTarget.subscription.lastQuotaDay = todayStr;
          }
        }
        if (state.userId === userId) state.subscription.finalizedToday = 0;
        showToast("سهمیه روزانه کاربر بازنشانی شد.");
      });
    });

    document.querySelector("[data-action='open-ai-quote']")?.addEventListener("click", () => {
      ui.modal = { type: "ai-quote", prompt: "" };
      render();
    });

    document.querySelectorAll("[data-ai-sample]").forEach((el) => {
      el.addEventListener("click", () => {
        const input = document.getElementById("ai-quote-prompt-input");
        if (input) input.value = el.getAttribute("data-ai-sample") || "";
      });
    });

    document.getElementById("ai-quote-form")?.addEventListener("submit", async (e) => {
      e.preventDefault();
      const prompt = document.getElementById("ai-quote-prompt-input")?.value?.trim() || "";
      if (prompt.length < 3 || ui.aiLoading) return;
      ui.aiLoading = true;
      ui.modal = null;
      render();
      try {
        const res = await fetch("/api/ai-quote", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ mode: "quote", prompt, storeName: state.store.storeName })
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.error || "خطا در سرویس هوش مصنوعی");
        const added = (data.items || []).map((it, idx) => ({
          id: `li_${Date.now()}_${idx}`,
          title: it.title,
          unit: it.unit || "عدد",
          quantity: Number(it.quantity) || 1,
          unitPrice: Number(it.unitPrice) || 0,
          lineDiscount: 0
        }));
        if (ui.draft) {
          ui.draft.items = ui.draft.items.concat(added);
          if (data.notes) ui.draft.notes = data.notes;
        }
        showToast(`پیشنهاد هوشمند (${toFaDigits(added.length)} ردیف) اضافه شد.`);
      } catch (err) {
        showToast(err.message || "خطا در ارتباط با سرویس هوش مصنوعی");
      } finally {
        ui.aiLoading = false;
        render();
      }
    });

    document.querySelector("[data-action='ai-customer-msg']")?.addEventListener("click", async () => {
      const doc = state.documents.find((d) => d.id === ui.selectedDocId);
      if (!doc || ui.aiLoading) return;
      ui.aiLoading = true;
      render();
      try {
        const totals = calcTotals(doc);
        const showValidity = isDocumentValidityVisible(doc);
        const expiry = showValidity ? addShamsiDays(doc.issueDate, Number(doc.validityDays) || 7) : null;
        const docSummary = [
          `نام فروشگاه: ${state.store.storeName}`,
          `شماره تلفن فروشگاه: ${state.store.phone}`,
          `نوع سند: ${doc.type === "INVOICE" ? "فاکتور فروش" : "پیش‌فاکتور"}`,
          `شماره سند: ${doc.documentNumber}`,
          `نام مشتری: ${doc.customer?.fullName || ""} (${doc.customer?.companyName || ""})`,
          `تاریخ صدور شمسی: ${formatShamsi(doc.issueDate)}`,
          showValidity ? `اعتبار تا: ${formatShamsi(expiry)}` : "",
          `تعداد اقلام: ${(doc.items || []).length}`,
          `مبلغ نهایی قابل پرداخت: ${formatToman(totals.grandTotal)}`,
          `توضیحات: ${doc.notes || ""}`
        ].filter(Boolean).join("\n");
        const res = await fetch("/api/ai-quote", {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ mode: "message", documentSummary: docSummary })
        });
        const data = await res.json().catch(() => ({}));
        if (!res.ok) throw new Error(data.error || "خطا در تولید پیام");
        ui.modal = { type: "ai-message", message: data.message };
      } catch (err) {
        showToast(err.message || "خطا در ارتباط با سرویس هوش مصنوعی");
      } finally {
        ui.aiLoading = false;
        render();
      }
    });

    document.querySelector("[data-action='copy-ai-msg']")?.addEventListener("click", async () => {
      const text = document.getElementById("ai-generated-message-box")?.value || "";
      try {
        await navigator.clipboard.writeText(text);
        ui.modal = null;
        showToast("متن پیام در حافظه کپی شد.");
      } catch (_) {
        showToast("متن پیام آماده کپی است؛ دستی کپی کنید.");
      }
    });

    document.querySelectorAll("[data-action='close-modal']").forEach((el) => {
      el.addEventListener("click", () => { ui.modal = null; render(); });
    });
    document.querySelectorAll(".modal-backdrop").forEach((el) => {
      el.addEventListener("click", (e) => {
        if (e.target === el) {
          ui.modal = null;
          render();
        }
      });
    });

    setupSignatureCanvas();
  }

  const urlParams = new URLSearchParams(window.location.search);
  const urlShareId = urlParams.get("share");
  const urlCompactData = urlParams.get("d");
  const urlOrder = urlParams.get("payment_order");
  const urlAction = urlParams.get("action");
  const urlRoute = urlParams.get("route");
  const savedPending = loadPendingPayment();
  if (urlShareId) {
    const localMatch = state?.documents?.find((d) => d.shareId === urlShareId) || null;
    ui.publicShare = {
      mode: "share",
      loading: true,
      error: null,
      shareId: urlShareId,
      doc: localMatch ? JSON.parse(JSON.stringify(localMatch)) : null,
      store: localMatch && state?.store ? JSON.parse(JSON.stringify(state.store)) : null
    };
  } else if (urlCompactData) {
    const decoded = decodeCompactSharePayload(urlCompactData);
    ui.publicShare = {
      mode: "inline",
      loading: false,
      error: decoded ? null : "لینک فاکتور نامعتبر است یا ناقص باز شده است.",
      shareId: null,
      doc: decoded?.doc || null,
      store: decoded?.store || null
    };
  } else if (urlOrder && state) {
    ui.route = "account";
    ui.pendingPayment = {
      ...(savedPending && savedPending.orderId === urlOrder ? savedPending : {}),
      orderId: urlOrder
    };
    savePendingPayment(ui.pendingPayment);
    try {
      urlParams.delete("payment_order");
      const cleanQuery = urlParams.toString();
      window.history.replaceState({}, "", window.location.pathname + (cleanQuery ? `?${cleanQuery}` : "") + window.location.hash);
    } catch (_) {}
  } else if (urlAction === "new-quote" || urlRoute === "create") {
    if (state && state.session && !state.session.isAdmin) {
      initNewDraft();
      ui.route = "create";
    } else if (!state) {
      ui.postAuthAction = "new-quote";
    }
    try {
      urlParams.delete("action");
      urlParams.delete("route");
      const cleanQuery = urlParams.toString();
      window.history.replaceState({}, "", window.location.pathname + (cleanQuery ? `?${cleanQuery}` : "") + window.location.hash);
    } catch (_) {}
  } else if (urlRoute && ["templates", "account", "store"].includes(urlRoute)) {
    if (state && state.session && !state.session.isAdmin) {
      ui.route = urlRoute;
    } else if (!state) {
      ui.postAuthAction = urlRoute;
    }
    try {
      urlParams.delete("route");
      const cleanQuery = urlParams.toString();
      window.history.replaceState({}, "", window.location.pathname + (cleanQuery ? `?${cleanQuery}` : "") + window.location.hash);
    } catch (_) {}
  } else if (savedPending && state) {
    ui.route = "account";
    ui.pendingPayment = savedPending;
  }

  window.addEventListener("focus", () => {
    if (ui.pendingPayment && state) {
      checkPendingBluPayOrder(true);
    }
  });

  render();
  if (urlShareId) {
    loadPublicShare(urlShareId);
  }
  if (!state && !ui.publicShare) {
    hydrateRememberedAuthForm(false);
  }
  if (initialPlanExpiredToast && state && !ui.publicShare) {
    showToast(initialPlanExpiredToast);
  }
  syncActiveWorkspaceFromCloud().then(async () => {
    if (state?.session?.isAdmin && state.identity === ADMIN_IDENTITY) {
      refreshAdminCloudAccounts();
      return;
    }
    if (ui.pendingPayment && state) {
      await checkPendingBluPayOrder(!urlOrder);
      if (ui.pendingPayment && state) {
        startPendingPaymentPolling();
      }
    }
  });
})();

