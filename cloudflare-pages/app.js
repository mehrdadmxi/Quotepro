/**
 * QuotePro Web App - نسخه آماده اجرا روی Cloudflare Pages
 * معماری چندکاربره واقعی با ذخیره‌سازی مجزای هر حساب، پنل صنف/لوگو/مهر/امضای فروشنده،
 * تقویم شمسی دقیق، قالب‌های رسمی فاکتور، خروجی PDF و تکمیل هوشمند با AI.
 */
(function () {
  "use strict";

  const ACCOUNTS_KEY = "quotepro_accounts_v2";
  const ACTIVE_USER_KEY = "quotepro_active_user_v2";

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

  function normalizeIdentity(val) {
    return toEnDigits(String(val || "").trim().toLowerCase());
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

  // --- کاتالوگ قالب‌های رسمی و جذاب فاکتور و پیش‌فاکتور ---
  const TEMPLATES = [
    { id: "tpl_formal", nameFa: "رسمی سرمه‌ای کلاسیک", desc: "کادربندی رسمی دو ستونه با جدول شماره ردیف اداری", cat: "رسمی", primary: "#0F2744", accent: "#E2E8F0", darkHeader: true },
    { id: "tpl_simple", nameFa: "سفید رسمی مینیمال", desc: "طراحی روشن، تمیز و خوانا مناسب چاپ روزانه", cat: "ساده", primary: "#1D4ED8", accent: "#EFF6FF", darkHeader: false },
    { id: "tpl_royal_blue", nameFa: "سازمانی آبی لاجوردی", desc: "سربرگ رسمی آبی لاجوردی مناسب شرکت‌ها و سازمان‌ها", cat: "رسمی", primary: "#1E3A8A", accent: "#DBEAFE", darkHeader: true },
    { id: "tpl_emerald_trade", nameFa: "تجاری سبز زمردی", desc: "سبک رسمی بازرگانی با تفکیک دقیق ستون‌های مالی", cat: "رسمی", primary: "#065F46", accent: "#D1FAE5", darkHeader: true },
    { id: "tpl_luxury", nameFa: "تشریفاتی زغالی و طلایی", desc: "کادر دوخطی رسمی با نوار طلایی ویژه برندهای ممتاز", cat: "لوکس", primary: "#111827", accent: "#C99A2E", darkHeader: true }
  ];

  function createEmptyWorkspace({ userId, fullName, storeName, guildName, phoneOrEmail, passwordHash }) {
    const today = shamsiOffset(0);
    return {
      userId,
      identity: normalizeIdentity(phoneOrEmail),
      phoneOrEmail: String(phoneOrEmail || "").trim(),
      passwordHash,
      session: { userId, fullName, phoneOrEmail: String(phoneOrEmail || "").trim() },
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
        defaultTaxPercent: 9,
        defaultValidityDays: 7,
        defaultNotes: ""
      },
      customers: [],
      catalog: [],
      documents: [],
      nextSeq: 1001,
      subscription: {
        plan: "FREE",
        dailyFreeLimit: 1,
        finalizedToday: 0,
        lastQuotaDay: formatShamsi(today)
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

  function loadActiveWorkspace() {
    const activeId = localStorage.getItem(ACTIVE_USER_KEY);
    if (!activeId) return null;
    const accounts = loadAccounts();
    const acc = accounts.find((a) => a.userId === activeId);
    if (!acc) return null;
    const todayStr = formatShamsi(shamsiOffset(0));
    if (acc.subscription && acc.subscription.lastQuotaDay !== todayStr) {
      acc.subscription.finalizedToday = 0;
      acc.subscription.lastQuotaDay = todayStr;
      saveAccounts(accounts);
    }
    return acc;
  }

  let state = loadActiveWorkspace();

  let ui = {
    route: "dashboard", // dashboard | documents | customers | catalog | create | detail | templates | store | account
    selectedDocId: null,
    templateTargetDocId: null,
    selectedTemplatePreviewId: null,
    authRegisterMode: false,
    docSearch: "",
    docFilter: "ALL",
    custSearch: "",
    catSearch: "",
    catFilter: "ALL",
    draft: null,
    modal: null,
    aiLoading: false,
    toast: null
  };

  function saveState() {
    if (!state) return;
    const accounts = loadAccounts();
    const idx = accounts.findIndex((a) => a.userId === state.userId);
    if (idx >= 0) accounts[idx] = state;
    else accounts.push(state);
    saveAccounts(accounts);
    localStorage.setItem(ACTIVE_USER_KEY, state.userId);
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
      validityDays: state.store.defaultValidityDays || 7,
      items: [],
      invoiceDiscount: 0,
      taxPercent: state.store.defaultTaxPercent ?? 9,
      extraFee: 0,
      notes: state.store.defaultNotes || "",
      templateId: "tpl_formal",
      includeLogo: true,
      includeStamp: true,
      signatureDataUrl: "",
      signerName: ""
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

  function renderDocumentSheetHtml(doc, template, interactiveSig = false) {
    const totals = calcTotals(doc);
    const expiry = addShamsiDays(doc.issueDate, Number(doc.validityDays) || 7);
    const isLuxury = template.cat === "لوکس";
    const isFormal = template.cat === "رسمی" || isLuxury;
    const headerBg = template.darkHeader
      ? `background: ${template.primary}; color: #fff;`
      : `background: linear-gradient(90deg, ${template.accent}, #ffffff); color: #0f172a;`;
    const subColor = template.darkHeader ? "rgba(255,255,255,0.84)" : "#475569";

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

    const logoHtml = doc.includeLogo ? renderStoreLogoHtml(state.store, 54) : "";

    let stampHtml = "";
    if (doc.includeStamp) {
      if (state.store.stampDataUrl) {
        stampHtml = `<img src="${esc(state.store.stampDataUrl)}" alt="مهر فروشگاه" style="max-width:82px;max-height:80px;object-fit:contain;transform:rotate(-6deg);" />`;
      } else if (state.store.useBuiltInStamp && state.store.storeName) {
        stampHtml = `<div class="stamp-box"><span>${esc(state.store.storeName.slice(0, 18))}</span>${state.store.guildName ? `<span style="font-size:0.56rem;margin-top:2px;">${esc(state.store.guildName.slice(0, 14))}</span>` : ""}</div>`;
      }
    }

    const sellerSigHtml = state.store.sellerSignatureDataUrl
      ? `<img src="${esc(state.store.sellerSignatureDataUrl)}" alt="امضای فروشنده" style="max-height:74px;max-width:140px;object-fit:contain;" />`
      : "";

    const sellerVisualHtml = (stampHtml || sellerSigHtml)
      ? `<div class="doc-seller-visual">${stampHtml}${sellerSigHtml}</div>`
      : `<div style="height:86px;display:flex;align-items:center;justify-content:center;color:#94a3b8;font-size:0.78rem;">${doc.includeStamp ? "محل مهر و امضای فروشنده" : "بدون مهر"}</div>`;

    const buyerSigHtml = doc.signatureDataUrl
      ? `<img src="${esc(doc.signatureDataUrl)}" alt="امضای خریدار" style="max-height:82px;max-width:100%;object-fit:contain;" />`
      : `<div style="height:86px;display:flex;align-items:center;justify-content:center;color:#94a3b8;font-size:0.78rem;">${interactiveSig ? "برای ثبت امضا کلیک کنید" : "محل مهر و امضای خریدار"}</div>`;

    const contactParts = [
      state.store.phone ? `تلفن: ${state.store.phone}` : "",
      state.store.mobile ? `همراه: ${state.store.mobile}` : ""
    ].filter(Boolean).join(" | ");

    return `
      <div class="doc-sheet ${isFormal ? "is-formal" : ""}" style="border-color:${isLuxury ? template.accent : template.primary};">
        ${isFormal ? `<div class="doc-top-bar" style="background:${isLuxury ? template.accent : template.primary};"></div>` : ""}
        <div class="doc-sheet-header" style="${headerBg}border-bottom-color:${isLuxury ? template.accent : "#cbd5e1"};">
          <div style="display:flex;align-items:center;gap:12px;">
            ${logoHtml}
            <div>
              <div style="font-size:1.05rem;font-weight:800;">${esc(state.store.storeName || "نام فروشگاه")}</div>
              ${state.store.guildName ? `<div style="font-size:0.8rem;font-weight:700;color:${template.darkHeader && isLuxury ? template.accent : subColor};">صنف: ${esc(state.store.guildName)}</div>` : ""}
              ${contactParts ? `<div style="font-size:0.76rem;color:${subColor};">${esc(contactParts)}</div>` : ""}
            </div>
          </div>
          <div style="text-align:left;">
            <span class="badge" style="border-radius:6px;padding:4px 12px;background:${template.darkHeader ? template.accent : template.primary};color:${isLuxury && template.darkHeader ? "#0f172a" : "#fff"};">
              ${doc.type === "INVOICE" ? "فاکتور فروش" : "پیش‌فاکتور"}
            </span>
            <div style="font-weight:700;margin-top:6px;font-size:0.86rem;">شماره: ${esc(doc.documentNumber)}</div>
            <div style="font-size:0.76rem;color:${subColor};">تاریخ: ${formatShamsi(doc.issueDate)}</div>
          </div>
        </div>

        <div class="doc-sheet-body">
          <div class="doc-party-box">
            <div class="doc-seller-row">
              <div class="row-between">
                <strong style="color:${template.primary};font-size:0.86rem;">فروشنده: ${esc(state.store.storeName || "-")}</strong>
                ${state.store.economicCode ? `<span style="font-size:0.78rem;color:#475569;">کد اقتصادی: ${esc(state.store.economicCode)}</span>` : ""}
              </div>
              ${state.store.address ? `<div style="font-size:0.78rem;color:#475569;margin-top:2px;">نشانی فروشنده: ${esc(state.store.address)}</div>` : ""}
            </div>
            <div class="doc-buyer-row">
              <div class="row-between">
                <strong style="font-size:0.88rem;">خریدار: ${esc(doc.customer?.companyName ? `${doc.customer.companyName} (${doc.customer.fullName})` : doc.customer?.fullName || "-")}</strong>
                <span style="font-size:0.8rem;color:${template.primary};font-weight:700;">اعتبار تا: ${formatShamsi(expiry)}</span>
              </div>
              ${doc.customer?.phone ? `<div style="font-size:0.78rem;color:#475569;margin-top:2px;">شماره تماس: ${esc(doc.customer.phone)}</div>` : ""}
              ${doc.customer?.address ? `<div style="font-size:0.78rem;color:#475569;">نشانی خریدار: ${esc(doc.customer.address)}</div>` : ""}
            </div>
          </div>

          <div class="doc-table-wrap">
            <table class="doc-table">
              <thead style="background:${template.primary}18;color:${template.primary};">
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

          <div class="doc-totals-box">
            <div class="row-between"><span>جمع اقلام:</span><span>${formatToman(totals.subAfterLine)}</span></div>
            ${totals.invDisc > 0 ? `<div class="row-between" style="color:#059669;"><span>تخفیف کل:</span><span>- ${formatToman(totals.invDisc)}</span></div>` : ""}
            ${doc.taxPercent > 0 ? `<div class="row-between"><span>مالیات و عوارض (${toFaDigits(doc.taxPercent)}٪):</span><span>${formatToman(totals.taxAmount)}</span></div>` : ""}
            ${totals.extraFee > 0 ? `<div class="row-between"><span>هزینه جانبی:</span><span>${formatToman(totals.extraFee)}</span></div>` : ""}
            <hr style="border:none;border-top:1px solid #cbd5e1;margin:8px 0;" />
            <div class="row-between" style="font-size:0.96rem;font-weight:800;color:${template.primary};">
              <span>مبلغ نهایی قابل پرداخت:</span>
              <span>${formatToman(totals.grandTotal)}</span>
            </div>
          </div>

          ${doc.notes ? `<div class="doc-notes-box"><strong style="color:${template.primary};">توضیحات:</strong> ${esc(doc.notes)}</div>` : ""}

          <div class="grid-2 doc-signatures-grid">
            <div class="doc-sig-box">
              <div style="font-size:0.78rem;font-weight:700;color:#334155;">مهر و امضای فروشنده</div>
              ${sellerVisualHtml}
              <div style="font-size:0.76rem;color:#334155;">${esc(state.store.ownerName || state.store.storeName)}</div>
            </div>
            <div class="doc-sig-box" ${interactiveSig ? `data-action="open-sig"` : ""} style="border-color:${doc.signatureDataUrl ? template.primary : "#cbd5e1"};${interactiveSig ? "cursor:pointer;" : ""}">
              <div style="font-size:0.78rem;font-weight:700;color:#334155;">مهر و امضای خریدار</div>
              ${buyerSigHtml}
              <div style="font-size:0.76rem;color:#334155;">${doc.signerName ? `${esc(doc.signerName)} (${esc(doc.signedAt)})` : esc(doc.customer?.fullName || "")}</div>
            </div>
          </div>
        </div>
      </div>
    `;
  }

  // --- رندر صفحات ---
  function renderAuth() {
    const isReg = ui.authRegisterMode;
    return `
      <div class="auth-wrap">
        <div class="card auth-card stack">
          <div style="display:flex;align-items:center;gap:12px;">
            <img src="./assets/icon.png" alt="QuotePro" style="width:48px;height:48px;border-radius:12px;border:1px solid var(--border);" />
            <div>
              <h1 style="font-size:1.25rem;color:var(--navy);">QuotePro</h1>
              <p class="page-sub">صدور پیش‌فاکتور و فاکتور رسمی</p>
            </div>
          </div>

          <div class="grid-2">
            <button type="button" class="btn ${!isReg ? "btn-primary" : "btn-outline"}" data-action="auth-mode" data-mode="login">ورود به حساب</button>
            <button type="button" class="btn ${isReg ? "btn-primary" : "btn-outline"}" data-action="auth-mode" data-mode="register">ثبت‌نام فروشگاه</button>
          </div>

          <form id="auth-form" class="stack">
            ${isReg ? `
              <div class="field">
                <label>نام و نام خانوادگی مدیر *</label>
                <input class="input" name="fullName" placeholder="نام مدیر یا مسئول فروش" required />
              </div>
              <div class="field">
                <label>نام فروشگاه یا شرکت *</label>
                <input class="input" name="storeName" placeholder="نام کسب‌وکار شما" required />
              </div>
              <div class="field">
                <label>نام صنف / رسته شغلی *</label>
                <input class="input" name="guildName" placeholder="مثلاً: تجهیزات اداری، تأسیسات، پوشاک..." required />
              </div>
            ` : ""}
            <div class="field">
              <label>شماره موبایل یا ایمیل *</label>
              <input class="input" name="phoneOrEmail" placeholder="۰۹۱۲..." required />
            </div>
            <div class="field">
              <label>رمز عبور *</label>
              <input class="input" type="password" name="password" placeholder="حداقل ۴ کاراکتر" required />
            </div>
            <button type="submit" class="btn btn-primary btn-lg">${isReg ? "ایجاد حساب و ورود به پنل" : "ورود به پنل فروش"}</button>
          </form>

          <a href="./quotepro.apk" class="btn btn-outline" download="QuotePro.apk">دانلود نسخه اندروید (QuotePro.apk)</a>
        </div>
      </div>
    `;
  }

  function renderDashboard() {
    const today = shamsiOffset(0);
    const docs = state.documents;
    const todayProformas = docs.filter((d) => d.type === "PROFORMA" && sameShamsi(d.issueDate, today)).length;
    const approvedCount = docs.filter((d) => d.status === "APPROVED" || d.status === "CONVERTED").length;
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
            <button class="btn btn-outline" data-nav="account">
              ${sub.plan === "FREE" ? "حساب پایه" : sub.plan === "MONTHLY" ? "اشتراک ماهانه" : "اشتراک سالانه"}
            </button>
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
          <div class="card">
            <div style="font-size:1.35rem;font-weight:800;color:var(--green);">${toFaDigits(approvedCount)}</div>
            <div class="page-sub">اسناد تأییدشده</div>
          </div>
          <div class="card">
            <div style="font-size:1rem;font-weight:800;color:var(--navy);">${formatToman(totalAmount)}</div>
            <div class="page-sub">مجموع مبلغ اسناد</div>
          </div>
        </div>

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
                <strong style="color:var(--blue);">${formatToman(calcTotals(d).grandTotal)}</strong>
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
          <div style="border:1px solid var(--border);border-radius:10px;padding:10px;min-height:76px;display:flex;align-items:center;justify-content:center;background:#fcfdff;">
            ${s.sellerSignatureDataUrl
              ? `<img src="${esc(s.sellerSignatureDataUrl)}" alt="امضای فروشنده" style="max-height:70px;max-width:100%;object-fit:contain;" />`
              : `<span class="page-sub">هنوز امضایی برای فروشنده ثبت نشده است</span>`}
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
            <div class="field"><label>مالیات پیش‌فرض (٪)</label><input class="input" name="defaultTaxPercent" type="number" step="0.5" value="${esc(s.defaultTaxPercent)}" /></div>
            <div class="field"><label>اعتبار پیش‌فرض (روز)</label><input class="input" name="defaultValidityDays" type="number" value="${esc(s.defaultValidityDays)}" /></div>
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
    const expiry = addShamsiDays(d.issueDate, Number(d.validityDays) || 7);

    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <h1 class="page-title">ساخت پیش‌فاکتور یا فاکتور جدید</h1>
            <p class="page-sub">شماره سند: ${esc(d.documentNumber)} • تاریخ: ${formatShamsi(d.issueDate, true)}</p>
          </div>
          <div style="display:flex;gap:8px;">
            <button class="btn btn-outline" data-action="preview-draft">پیش‌نمایش سند</button>
            <button class="btn btn-outline" data-nav="dashboard">انصراف</button>
          </div>
        </div>

        <div class="card stack">
          <div class="grid-2">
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
            <div class="field">
              <label>مدت اعتبار (تا ${formatShamsi(expiry)})</label>
              <div style="display:flex;gap:6px;">
                <input class="input" id="draft-validity" type="number" min="1" value="${esc(d.validityDays)}" />
                <button type="button" class="btn btn-outline" data-shift-date="-1">-۱ روز</button>
                <button type="button" class="btn btn-outline" data-shift-date="0">امروز</button>
                <button type="button" class="btn btn-outline" data-shift-date="1">+۱ روز</button>
              </div>
            </div>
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
              <button type="button" class="btn btn-primary" data-action="open-ai-quote" ${ui.aiLoading ? "disabled" : ""}>${ui.aiLoading ? "در حال تولید..." : "تکمیل هوشمند با AI"}</button>
            </div>
          </div>

          <div style="border:1px dashed var(--blue);border-radius:12px;padding:12px;background:#fafcff;">
            <div class="page-sub" style="margin-bottom:8px;">افزودن ردیف با تایپ دستی:</div>
            <div class="grid-4">
              <div class="field">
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
              <div class="field">
                <label>قیمت واحد (تومان)</label>
                <div style="display:flex;gap:6px;">
                  <input class="input" id="quick-manual-price" type="number" placeholder="۰" value="${esc(d.quickItemPrice ?? "")}" />
                  <button type="button" class="btn btn-primary" data-action="add-typed-line" style="white-space:nowrap;">+ افزودن</button>
                </div>
              </div>
            </div>
          </div>

          <div class="stack">
            ${d.items.map((it, idx) => `
              <div style="border:1px solid var(--border);border-radius:12px;padding:12px;background:#f8fafc;">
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
                  <div class="field"><label>قیمت واحد (تومان)</label><input class="input line-edit" data-id="${esc(it.id)}" data-field="unitPrice" type="number" value="${esc(it.unitPrice)}" /></div>
                  <div class="field"><label>تخفیف ردیف</label><input class="input line-edit" data-id="${esc(it.id)}" data-field="lineDiscount" type="number" value="${esc(it.lineDiscount)}" /></div>
                  <div class="field"><label>جمع خالص</label><div style="padding:10px 4px;font-weight:800;color:var(--blue);">${formatToman(Math.max(0, Math.round(it.quantity * it.unitPrice) - (it.lineDiscount || 0)))}</div></div>
                </div>
              </div>
            `).join("") || `<div class="page-sub">هنوز کالا یا خدمتی به این سند اضافه نشده است.</div>`}
          </div>
        </div>

        <div class="card stack">
          <div class="grid-4">
            <div class="field"><label>تخفیف کل (تومان)</label><input class="input" id="draft-discount" type="number" value="${esc(d.invoiceDiscount)}" /></div>
            <div class="field"><label>مالیات (٪)</label><input class="input" id="draft-tax" type="number" step="0.5" value="${esc(d.taxPercent)}" /></div>
            <div class="field"><label>هزینه جانبی (تومان)</label><input class="input" id="draft-fee" type="number" value="${esc(d.extraFee)}" /></div>
            <div class="field">
              <label>قالب رسمی سند</label>
              <select class="select" id="draft-template">
                ${TEMPLATES.map((t) => `<option value="${t.id}" ${t.id === d.templateId ? "selected" : ""}>${esc(t.nameFa)} (${t.cat})</option>`).join("")}
              </select>
            </div>
          </div>

          <div class="field">
            <label>توضیحات</label>
            <textarea class="textarea" id="draft-notes" rows="2" placeholder="توضیحات دلخواه خود را وارد کنید...">${esc(d.notes)}</textarea>
          </div>

          <div class="row-between">
            <label style="display:flex;align-items:center;gap:6px;"><input type="checkbox" id="draft-logo" ${d.includeLogo ? "checked" : ""} /> درج لوگوی فروشگاه</label>
            <label style="display:flex;align-items:center;gap:6px;"><input type="checkbox" id="draft-stamp" ${d.includeStamp ? "checked" : ""} /> درج مهر فروشگاه</label>
            <button type="button" class="btn btn-outline" data-action="draft-sig">${d.signatureDataUrl ? "ویرایش امضای مشتری" : "ثبت امضای مشتری"}</button>
          </div>
        </div>

        <div class="card" style="background:var(--blue-soft);border-color:#bfdbfe;">
          <div class="row-between"><span>جمع اقلام:</span><strong>${formatToman(totals.subAfterLine)}</strong></div>
          <div class="row-between"><span>مالیات (${toFaDigits(d.taxPercent)}٪):</span><strong>${formatToman(totals.taxAmount)}</strong></div>
          <div class="row-between" style="font-size:1.05rem;color:var(--navy);margin-top:6px;">
            <strong>مبلغ نهایی قابل پرداخت:</strong>
            <strong>${formatToman(totals.grandTotal)}</strong>
          </div>
        </div>

        <div class="grid-2">
          <button type="button" class="btn btn-outline btn-lg" data-save-doc="draft">ذخیره به عنوان پیش‌نویس</button>
          <button type="button" class="btn btn-primary btn-lg" data-save-doc="final">نهایی‌سازی و ثبت سند</button>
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
        || (ui.docFilter === "APPROVED" && (d.status === "APPROVED" || d.status === "CONVERTED"))
        || (ui.docFilter === "DRAFT" && d.status === "DRAFT");
      const mQ = !q || d.documentNumber.toLowerCase().includes(q)
        || (d.customer?.fullName || "").toLowerCase().includes(q)
        || (d.customer?.companyName || "").toLowerCase().includes(q);
      return mFilter && mQ;
    });

    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <h1 class="page-title">فهرست پیش‌فاکتورها و فاکتورها</h1>
            <p class="page-sub">${toFaDigits(state.documents.length)} سند ثبت‌شده</p>
          </div>
          <button class="btn btn-primary" data-action="new-quote">+ پیش‌فاکتور جدید</button>
        </div>

        <input class="input" id="doc-search-input" placeholder="جستجو با شماره سند، نام مشتری یا شرکت..." value="${esc(ui.docSearch)}" />

        <div style="display:flex;gap:8px;flex-wrap:wrap;">
          ${[["ALL", "همه"], ["PROFORMA", "پیش‌فاکتورها"], ["INVOICE", "فاکتورها"], ["APPROVED", "تأییدشده"], ["DRAFT", "پیش‌نویس"]].map(([k, l]) => `
            <button class="btn ${ui.docFilter === k ? "btn-primary" : "btn-outline"}" style="min-height:38px;" data-doc-filter="${k}">${l}</button>
          `).join("")}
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
                <strong style="color:var(--blue);">${formatToman(calcTotals(d).grandTotal)}</strong>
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
            <button class="btn btn-navy" data-action="print-doc">چاپ / ذخیره PDF فارسی</button>
            <button class="btn btn-outline" data-nav="documents">بازگشت به فهرست</button>
          </div>
        </div>

        ${renderDocumentSheetHtml(doc, tpl, true)}

        <div class="card stack no-print">
          <strong>عملیات سند</strong>
          <div style="display:flex;gap:10px;flex-wrap:wrap;">
            <button class="btn btn-outline" data-action="open-sig">${doc.signatureDataUrl ? "ویرایش امضای مشتری" : "ثبت امضای مشتری با ماوس/انگشت"}</button>
            <button class="btn btn-outline" data-action="pick-template-for-doc">تغییر قالب سند</button>
            ${doc.status === "DRAFT" ? `<button class="btn btn-primary" data-doc-action="finalize">نهایی‌سازی سند</button>` : ""}
            ${doc.status !== "APPROVED" && doc.status !== "CONVERTED" ? `<button class="btn btn-green" data-doc-action="approve">تأیید مشتری</button>` : ""}
            ${doc.type === "PROFORMA" ? `<button class="btn btn-navy" data-doc-action="convert">تبدیل به فاکتور فروش</button>` : ""}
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
      validityDays: state.store.defaultValidityDays || 7,
      items: [
        { id: "s1", title: "کالا / خدمت شماره ۱", unit: "عدد", quantity: 1, unitPrice: 1000000, lineDiscount: 0 }
      ],
      invoiceDiscount: 0,
      taxPercent: state.store.defaultTaxPercent ?? 9,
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
    const activeTpl = TEMPLATES.find((t) => t.id === currentTplId) || TEMPLATES[0];

    return `
      <div class="stack">
        <div class="page-header no-print">
          <div>
            <h1 class="page-title">قالب‌های رسمی فاکتور و پیش‌فاکتور</h1>
            <p class="page-sub">تمامی قالب‌ها رسمی و متناسب با اطلاعات صنفی و امضای شما طراحی شده‌اند</p>
          </div>
          <button class="btn btn-outline" data-nav="${ui.templateTargetDocId ? "detail" : "dashboard"}">بازگشت</button>
        </div>

        <div class="grid-2 no-print">
          ${TEMPLATES.map((t) => {
            const selected = activeTpl.id === t.id;
            return `
              <div class="card row-between" style="cursor:pointer;border:${selected ? "2px solid var(--blue)" : "1px solid var(--border)"};" data-preview-tpl="${t.id}">
                <div style="display:flex;align-items:center;gap:12px;">
                  <div style="width:40px;height:40px;border-radius:10px;background:${t.primary};border:3px solid ${t.accent};"></div>
                  <div>
                    <strong>${esc(t.nameFa)}</strong>
                    <div class="page-sub">${esc(t.desc)}</div>
                    <span class="badge badge-draft">${t.cat}</span>
                  </div>
                </div>
                <span style="font-size:0.82rem;font-weight:700;color:${selected ? "var(--blue)" : "var(--text-sec)"};">${selected ? "انتخاب‌شده" : "مشاهده"}</span>
              </div>
            `;
          }).join("")}
        </div>

        ${ui.templateTargetDocId ? `
          <button class="btn btn-primary btn-lg no-print" data-apply-tpl="${activeTpl.id}">اعمال قالب «${esc(activeTpl.nameFa)}» روی سند</button>
        ` : ""}

        <div class="row-between no-print" style="margin-top:6px;">
          <h3>ساختار چاپی قالب «${esc(activeTpl.nameFa)}»</h3>
          <button class="btn btn-navy" data-action="print-template-doc">خروجی PDF / چاپ این قالب</button>
        </div>
        ${renderDocumentSheetHtml(targetDoc, activeTpl, false)}
      </div>
    `;
  }

  function renderAccount() {
    const sub = state.subscription;
    const rem = Math.max(0, sub.dailyFreeLimit - sub.finalizedToday);
    const plans = [
      { id: "FREE", title: "پلن پایه", price: "۰ تومان", desc: "نهایی‌سازی روزانه ۱ سند با دسترسی کامل به قالب‌های رسمی" },
      { id: "MONTHLY", title: "اشتراک ماهانه", price: "۱۹۹٬۰۰۰ تومان", desc: "نهایی‌سازی نامحدود اسناد و خدمات پشتیبان" },
      { id: "YEARLY", title: "اشتراک سالانه (۳۵٪ تخفیف)", price: "۱٬۵۵۰٬۰۰۰ تومان", desc: "نهایی‌سازی نامحدود یک‌ساله با اولویت پشتیبانی" }
    ];

    return `
      <div class="stack">
        <div class="page-header">
          <div>
            <h1 class="page-title">تنظیمات حساب و اشتراک</h1>
            <p class="page-sub">${esc(state.session?.fullName)} (${esc(state.session?.phoneOrEmail)}) • ${esc(state.store.storeName)} ${state.store.guildName ? `(${esc(state.store.guildName)})` : ""}</p>
          </div>
          <button class="btn btn-danger" data-action="logout">خروج از حساب</button>
        </div>

        <div class="card stack">
          <div class="row-between">
            <strong style="font-size:1.05rem;">وضعیت حساب: ${plans.find((p) => p.id === sub.plan)?.title}</strong>
            <span class="badge badge-approved">فعال</span>
          </div>
          <div style="font-size:0.88rem;color:var(--text-sec);">
            ${sub.plan === "FREE"
              ? `تعداد اسناد باقیمانده امروز: ${toFaDigits(rem)} از ۱ سند`
              : "نهایی‌سازی اسناد در حساب شما نامحدود است."}
          </div>
        </div>

        <div class="grid-2">
          ${plans.map((p) => `
            <div class="card stack" style="border:${sub.plan === p.id ? "2px solid var(--blue)" : "1px solid var(--border)"};">
              <div class="row-between">
                <strong>${p.title}</strong>
                <span class="badge badge-final">${p.price}</span>
              </div>
              <div class="page-sub">${p.desc}</div>
              ${sub.plan === p.id
                ? `<span style="color:var(--green);font-weight:700;">طرح فعال فعلی</span>`
                : `<button class="btn btn-outline" data-switch-plan="${p.id}">انتخاب این طرح</button>`}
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
                <div class="field"><label>قیمت واحد (تومان) *</label><input class="input" name="unitPrice" type="number" value="${esc(it.unitPrice || "")}" required /></div>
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
          <div class="modal-box stack">
            <div class="row-between no-print">
              <h3>پیش‌نمایش سند</h3>
              <div style="display:flex;gap:8px;flex-wrap:wrap;">
                <button class="btn btn-navy" data-action="print-draft-doc">خروجی PDF / چاپ</button>
                <button class="btn btn-outline" data-action="close-modal">بستن</button>
              </div>
            </div>
            ${renderDocumentSheetHtml({ ...d, customer }, tpl, false)}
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
    return "";
  }

  function render() {
    const root = document.getElementById("app");
    if (!state || !state.session) {
      root.innerHTML = renderAuth() + (ui.toast ? `<div class="toast no-print">${esc(ui.toast)}</div>` : "");
      bindEvents();
      return;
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
            <a class="apk-download-btn" href="./quotepro.apk" download="QuotePro.apk">دانلود نسخه اندروید (APK)</a>
          </div>
        </aside>

        <main class="main-area">${bodyHtml}</main>
      </div>

      <nav class="mobile-nav">
        ${[["dashboard", "داشبورد"], ["documents", "اسناد"], ["store", "فروشگاه"], ["catalog", "کالاها"], ["account", "حساب"]].map(([id, label]) => `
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
      } else if (ui.modal.target === "doc") {
        const doc = state.documents.find((d) => d.id === ui.selectedDocId);
        if (doc) {
          doc.signatureDataUrl = dataUrl;
          doc.signerName = signer;
          doc.signedAt = formatShamsi(shamsiOffset(0));
          saveState();
        }
      }
      ui.modal = null;
      showToast("امضای مشتری ثبت شد.");
    });
  }

  function bindEvents() {
    document.querySelectorAll("[data-nav]").forEach((el) => {
      el.addEventListener("click", () => {
        const target = el.getAttribute("data-nav");
        if (target === "templates" && ui.route !== "detail") ui.templateTargetDocId = null;
        ui.route = target;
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

    document.querySelectorAll("[data-action='auth-mode']").forEach((el) => {
      el.addEventListener("click", () => {
        ui.authRegisterMode = el.getAttribute("data-mode") === "register";
        render();
      });
    });

    document.getElementById("auth-form")?.addEventListener("submit", async (e) => {
      e.preventDefault();
      const fd = new FormData(e.target);
      const phoneOrEmail = String(fd.get("phoneOrEmail") || "").trim();
      const pass = String(fd.get("password") || "");
      const identity = normalizeIdentity(phoneOrEmail);

      if (!identity) return showToast("لطفاً شماره موبایل یا ایمیل را وارد کنید.");
      if (pass.length < 4) return showToast("رمز عبور باید حداقل ۴ کاراکتر باشد.");

      const accounts = loadAccounts();
      const passwordHash = await hashPassword(pass);

      if (ui.authRegisterMode) {
        const fullName = String(fd.get("fullName") || "").trim();
        const storeName = String(fd.get("storeName") || "").trim();
        const guildName = String(fd.get("guildName") || "").trim();
        if (!fullName || !storeName || !guildName) {
          return showToast("نام مدیر، نام فروشگاه و نام صنف الزامی است.");
        }
        if (accounts.some((a) => a.identity === identity)) {
          return showToast("حسابی با این شماره موبایل یا ایمیل قبلاً ثبت شده است.");
        }
        const newWorkspace = createEmptyWorkspace({
          userId: `usr_${Date.now()}`,
          fullName,
          storeName,
          guildName,
          phoneOrEmail,
          passwordHash
        });
        state = newWorkspace;
        saveState();
        ui.route = "dashboard";
        ui.draft = null;
        showToast("حساب فروشگاه شما با موفقیت ساخته شد.");
      } else {
        const existing = accounts.find((a) => a.identity === identity);
        if (!existing) {
          return showToast("حسابی با این مشخصات یافت نشد. ابتدا ثبت‌نام کنید.");
        }
        if (existing.passwordHash !== passwordHash) {
          return showToast("رمز عبور نادرست است.");
        }
        state = existing;
        localStorage.setItem(ACTIVE_USER_KEY, existing.userId);
        ui.route = "dashboard";
        ui.draft = null;
        render();
      }
    });

    document.querySelector("[data-action='logout']")?.addEventListener("click", () => {
      localStorage.removeItem(ACTIVE_USER_KEY);
      state = null;
      ui.draft = null;
      ui.selectedDocId = null;
      ui.modal = null;
      render();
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
      state.store.defaultTaxPercent = Number(fd.get("defaultTaxPercent") ?? 9);
      state.store.defaultValidityDays = Number(fd.get("defaultValidityDays") || 7);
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
        unitPrice: Number(toEnDigits(fd.get("unitPrice") || "0")) || 0,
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
    document.getElementById("draft-validity")?.addEventListener("input", (e) => { ui.draft.validityDays = Number(e.target.value) || 1; render(); });
    document.querySelectorAll("[data-shift-date]").forEach((el) => {
      el.addEventListener("click", () => {
        const delta = Number(el.getAttribute("data-shift-date"));
        ui.draft.issueDate = delta === 0 ? shamsiOffset(0) : addShamsiDays(ui.draft.issueDate, delta);
        render();
      });
    });
    document.getElementById("quick-add-catalog")?.addEventListener("change", (e) => {
      const cat = state.catalog.find((x) => x.id === e.target.value);
      if (!cat) return;
      const ex = ui.draft.items.find((l) => l.catalogId === cat.id);
      if (ex) ex.quantity += 1;
      else ui.draft.items.push({ id: `li_${Date.now()}`, catalogId: cat.id, title: cat.title, unit: cat.unit, quantity: 1, unitPrice: cat.unitPrice, lineDiscount: 0 });
      render();
    });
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
        if (priceEl) priceEl.value = ui.draft.quickItemPrice;
      }
    });
    document.getElementById("quick-manual-qty")?.addEventListener("input", (e) => {
      ui.draft.quickItemQty = Number(toEnDigits(e.target.value)) || 1;
    });
    document.getElementById("quick-manual-unit")?.addEventListener("input", (e) => {
      ui.draft.quickItemUnit = e.target.value;
    });
    document.getElementById("quick-manual-price")?.addEventListener("input", (e) => {
      ui.draft.quickItemPrice = e.target.value;
    });
    document.querySelector("[data-action='add-typed-line']")?.addEventListener("click", () => {
      const title = String(document.getElementById("quick-manual-title")?.value || ui.draft.quickItemTitle || "").trim();
      const unit = String(document.getElementById("quick-manual-unit")?.value || ui.draft.quickItemUnit || "عدد").trim() || "عدد";
      const qty = Number(toEnDigits(document.getElementById("quick-manual-qty")?.value || ui.draft.quickItemQty || "1")) || 1;
      const price = Number(toEnDigits(document.getElementById("quick-manual-price")?.value || ui.draft.quickItemPrice || "0")) || 0;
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
      if (field === "title" || field === "unit") {
        el.addEventListener("input", (e) => {
          const id = el.getAttribute("data-id");
          const line = ui.draft.items.find((x) => x.id === id);
          if (line) line[field] = e.target.value;
        });
      } else {
        el.addEventListener("change", (e) => {
          const id = el.getAttribute("data-id");
          const line = ui.draft.items.find((x) => x.id === id);
          if (line) {
            line[field] = Number(toEnDigits(e.target.value)) || 0;
            render();
          }
        });
      }
    });
    document.getElementById("draft-discount")?.addEventListener("change", (e) => { ui.draft.invoiceDiscount = Number(e.target.value) || 0; render(); });
    document.getElementById("draft-tax")?.addEventListener("change", (e) => { ui.draft.taxPercent = Number(e.target.value) || 0; render(); });
    document.getElementById("draft-fee")?.addEventListener("change", (e) => { ui.draft.extraFee = Number(e.target.value) || 0; render(); });
    document.getElementById("draft-template")?.addEventListener("change", (e) => {
      ui.draft.templateId = e.target.value;
    });
    document.getElementById("draft-notes")?.addEventListener("input", (e) => { ui.draft.notes = e.target.value; });
    document.getElementById("draft-logo")?.addEventListener("change", (e) => { ui.draft.includeLogo = e.target.checked; });
    document.getElementById("draft-stamp")?.addEventListener("change", (e) => { ui.draft.includeStamp = e.target.checked; });
    document.querySelector("[data-action='preview-draft']")?.addEventListener("click", () => {
      ui.modal = { type: "preview-draft" };
      render();
    });
    document.querySelector("[data-action='draft-sig']")?.addEventListener("click", () => {
      const cust = resolveDraftCustomer(ui.draft);
      ui.modal = { type: "signature", target: "draft", signerName: ui.draft.signerName || cust.fullName || "" };
      render();
    });
    document.querySelectorAll("[data-save-doc]").forEach((el) => {
      el.addEventListener("click", () => {
        const isFinal = el.getAttribute("data-save-doc") === "final";
        if (!ui.draft.items.length) return showToast("حداقل یک کالا یا خدمت اضافه کنید.");
        const invalidItem = ui.draft.items.find((it) => !String(it.title || "").trim());
        if (invalidItem) return showToast("لطفاً عنوان تمام ردیف‌های کالا یا خدمت را وارد کنید.");
        if (isFinal && state.subscription.plan === "FREE" && state.subscription.finalizedToday >= state.subscription.dailyFreeLimit) {
          return showToast("سهمیه نهایی‌سازی رایگان امروز (۱ سند) تکمیل شده است. به عنوان پیش‌نویس ذخیره کنید یا اشتراک را تغییر دهید.");
        }
        if (isFinal && state.subscription.plan === "FREE") state.subscription.finalizedToday += 1;
        const cust = resolveDraftCustomer(ui.draft);
        const newId = `doc_${Date.now()}`;
        state.documents.unshift({
          ...ui.draft,
          id: newId,
          status: isFinal ? "FINALIZED" : "DRAFT",
          customer: cust,
          signedAt: ui.draft.signatureDataUrl ? formatShamsi(shamsiOffset(0)) : ""
        });
        state.nextSeq += 1;
        saveState();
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

    const triggerDocumentPdfPrint = (doc) => {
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
    };

    document.querySelector("[data-action='print-doc']")?.addEventListener("click", () => {
      const doc = state.documents.find((d) => d.id === ui.selectedDocId);
      triggerDocumentPdfPrint(doc);
    });
    document.querySelector("[data-action='print-draft-doc']")?.addEventListener("click", () => {
      triggerDocumentPdfPrint(ui.draft);
    });
    document.querySelector("[data-action='print-template-doc']")?.addEventListener("click", () => {
      const targetDoc = state.documents.find((d) => d.id === ui.templateTargetDocId) || state.documents[0] || buildStructuralTemplateSampleDoc();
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
    document.querySelectorAll("[data-doc-action]").forEach((el) => {
      el.addEventListener("click", () => {
        const act = el.getAttribute("data-doc-action");
        const doc = state.documents.find((d) => d.id === ui.selectedDocId);
        if (!doc) return;
        if (act === "finalize") {
          if (state.subscription.plan === "FREE" && state.subscription.finalizedToday >= state.subscription.dailyFreeLimit) {
            return showToast("سهمیه رایگان امروز به پایان رسیده است.");
          }
          if (state.subscription.plan === "FREE") state.subscription.finalizedToday += 1;
          doc.status = "FINALIZED";
        } else if (act === "approve") {
          doc.status = "APPROVED";
        } else if (act === "convert") {
          doc.type = "INVOICE";
          doc.status = "CONVERTED";
          doc.documentNumber = doc.documentNumber.replace("QP-", "INV-");
        } else if (act === "delete") {
          state.documents = state.documents.filter((d) => d.id !== doc.id);
          ui.route = "documents";
        }
        saveState();
        render();
      });
    });

    // قالب‌ها
    document.querySelectorAll("[data-preview-tpl]").forEach((el) => {
      el.addEventListener("click", () => {
        ui.selectedTemplatePreviewId = el.getAttribute("data-preview-tpl");
        render();
      });
    });
    document.querySelector("[data-apply-tpl]")?.addEventListener("click", (e) => {
      const tplId = e.target.getAttribute("data-apply-tpl");
      const doc = state.documents.find((d) => d.id === ui.templateTargetDocId);
      if (doc) {
        doc.templateId = tplId;
        saveState();
        ui.route = "detail";
        showToast("قالب سند تغییر یافت.");
      }
    });

    // اشتراک
    document.querySelectorAll("[data-switch-plan]").forEach((el) => {
      el.addEventListener("click", () => {
        state.subscription.plan = el.getAttribute("data-switch-plan");
        saveState();
        showToast("طرح اشتراک تغییر یافت.");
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
        const expiry = addShamsiDays(doc.issueDate, Number(doc.validityDays) || 7);
        const docSummary = [
          `نام فروشگاه: ${state.store.storeName}`,
          `شماره تلفن فروشگاه: ${state.store.phone}`,
          `نوع سند: ${doc.type === "INVOICE" ? "فاکتور فروش" : "پیش‌فاکتور"}`,
          `شماره سند: ${doc.documentNumber}`,
          `نام مشتری: ${doc.customer?.fullName || ""} (${doc.customer?.companyName || ""})`,
          `تاریخ صدور شمسی: ${formatShamsi(doc.issueDate)}`,
          `اعتبار تا: ${formatShamsi(expiry)}`,
          `تعداد اقلام: ${(doc.items || []).length}`,
          `مبلغ نهایی قابل پرداخت: ${formatToman(totals.grandTotal)}`,
          `توضیحات: ${doc.notes || ""}`
        ].join("\n");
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

    setupSignatureCanvas();
  }

  render();
})();
