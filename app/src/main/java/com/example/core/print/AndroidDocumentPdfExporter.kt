package com.example.core.print

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.util.Base64
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.R
import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.QuoteDocument
import com.example.domain.model.StoreProfile
import com.example.domain.model.TemplateCategory
import java.util.Locale

/**
 * سرویس بومی خروجی PDF فارسی و چاپ سند با استفاده از WebView، CSS تخصصی @media print و PrintManager اندروید.
 */
object AndroidDocumentPdfExporter {

    // نگه‌داری ارجاع موقت به WebView تا زمان اتمام رندر و تحویل به PrintManager
    private var activePrintWebView: WebView? = null
    private var cachedFontDataUri: String? = null

    fun exportDocumentToPdf(
        context: Context,
        document: QuoteDocument,
        store: StoreProfile,
        template: DocumentTemplate,
        onError: (String) -> Unit = {}
    ) {
        val mainHandler = Handler(Looper.getMainLooper())
        mainHandler.post {
            try {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                if (printManager == null) {
                    onError("سرویس چاپ و خروجی PDF در این دستگاه در دسترس نیست.")
                    return@post
                }

                val fontUri = getOrLoadVazirmatnDataUri(context)
                val logoUri = if (document.includeLogo) resolveLogoDataUri(context, store) else null
                val stampUri = if (document.includeStamp && !store.stampUri.isNullOrBlank()) {
                    readUriAsDataUri(context, store.stampUri)
                } else {
                    null
                }

                val html = buildDocumentHtml(
                    document = document,
                    store = store,
                    template = template,
                    fontDataUri = fontUri,
                    logoDataUri = logoUri,
                    stampDataUri = stampUri
                )

                val webView = WebView(context).apply {
                    settings.javaScriptEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                }
                activePrintWebView = webView

                val safeNum = ShamsiDateUtils.toEnglishDigits(document.documentNumber)
                    .replace(Regex("[^\\w\\-]+"), "-")
                    .trim('-')
                    .ifBlank { "Document" }
                val jobName = "QuotePro-$safeNum"

                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView?, url: String?) {
                        if (view == null) return
                        val adapter = view.createPrintDocumentAdapter(jobName)
                        val attributes = PrintAttributes.Builder()
                            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
                            .build()
                        printManager.print(jobName, adapter, attributes)
                    }
                }

                webView.loadDataWithBaseURL(
                    null,
                    html,
                    "text/html",
                    "UTF-8",
                    null
                )
            } catch (e: Exception) {
                onError("امکان آماده‌سازی خروجی PDF وجود نداشت: ${e.message ?: "خطای ناشناخته"}")
            }
        }
    }

    /**
     * تولید HTML استاندارد راست‌به‌چپ فارسی با CSS تخصصی چاپ (@page و @media print) قابل استفاده در پیش‌نمایش و تست واحد.
     */
    fun buildDocumentHtml(
        document: QuoteDocument,
        store: StoreProfile,
        template: DocumentTemplate,
        fontDataUri: String? = null,
        logoDataUri: String? = null,
        stampDataUri: String? = null
    ): String {
        val primaryCss = toCssHex(template.primaryHex)
        val accentCss = toCssHex(template.accentHex)
        val isLuxury = template.category == TemplateCategory.LUXURY
        val totals = document.totals

        val headerBg = if (template.isDarkHeader) {
            "background: linear-gradient(90deg, $primaryCss, #16365D); color: #ffffff;"
        } else {
            "background: linear-gradient(90deg, ${accentCss}55, #ffffff); color: #0f172a;"
        }
        val headerSubColor = if (template.isDarkHeader) "rgba(255,255,255,0.84)" else "#475569"
        val badgeBg = if (template.isDarkHeader) accentCss else primaryCss
        val badgeFg = if (isLuxury && template.isDarkHeader) "#0f172a" else "#ffffff"

        val fontFaceCss = if (!fontDataUri.isNullOrBlank()) {
            """
            @font-face {
              font-family: 'Vazirmatn';
              src: url('$fontDataUri') format('truetype');
              font-weight: 100 900;
              font-style: normal;
            }
            """.trimIndent()
        } else {
            ""
        }

        val logoHtml = when {
            !document.includeLogo -> ""
            !logoDataUri.isNullOrBlank() ->
                """<img src="$logoDataUri" alt="لوگوی فروشگاه" class="store-logo" />"""
            else ->
                """<div class="store-logo-fallback">${escapeHtml(store.storeName.take(2))}</div>"""
        }

        val rowsHtml = if (document.items.isEmpty()) {
            """<tr><td colspan="4" class="empty-cell">آیتمی ثبت نشده است</td></tr>"""
        } else {
            document.items.mapIndexed { index, item ->
                val qtyStr = if (item.quantity % 1.0 == 0.0) {
                    item.quantity.toInt().toString()
                } else {
                    item.quantity.toString()
                }
                val discountNote = if (item.lineDiscount > 0L) {
                    """<div class="line-discount">تخفیف ردیف: ${escapeHtml(ShamsiDateUtils.formatToman(item.lineDiscount))}</div>"""
                } else {
                    ""
                }
                """
                <tr>
                  <td>${escapeHtml(ShamsiDateUtils.toPersianDigits((index + 1).toString()))}. ${escapeHtml(item.title)}$discountNote</td>
                  <td class="center">${escapeHtml(ShamsiDateUtils.toPersianDigits(qtyStr))} ${escapeHtml(item.unit)}</td>
                  <td class="num">${escapeHtml(ShamsiDateUtils.formatToman(item.unitPrice, includeUnit = false))}</td>
                  <td class="num bold">${escapeHtml(ShamsiDateUtils.formatToman(item.lineTotal, includeUnit = false))}</td>
                </tr>
                """.trimIndent()
            }.joinToString("\n")
        }

        val stampHtml = when {
            !document.includeStamp ->
                """<div class="placeholder-box">بدون مهر</div>"""
            !stampDataUri.isNullOrBlank() ->
                """<img src="$stampDataUri" alt="مهر فروشگاه" class="stamp-img" />"""
            store.useBuiltInStamp ->
                buildBuiltInStampSvg(store.storeName)
            else ->
                """<div class="placeholder-box">محل مهر</div>"""
        }

        val signatureHtml = if (document.hasSignature) {
            buildSignatureSvg(document, primaryCss)
        } else {
            """<div class="placeholder-box">محل امضای مشتری</div>"""
        }

        val taxPctText = ShamsiDateUtils.toPersianDigits(
            if (document.taxPercent % 1.0 == 0.0) document.taxPercent.toInt().toString()
            else document.taxPercent.toString()
        )

        val signerCaption = if (document.signerName.isNotBlank()) {
            "${document.signerName} (${document.signedAtShamsi})"
        } else {
            document.customer.fullName
        }

        return """
        <!DOCTYPE html>
        <html lang="fa" dir="rtl">
        <head>
          <meta charset="UTF-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0" />
          <title>QuotePro - ${escapeHtml(document.documentNumber)}</title>
          <style>
            $fontFaceCss
            @page {
              size: A4 portrait;
              margin: 12mm;
            }
            * {
              box-sizing: border-box;
              margin: 0;
              padding: 0;
              font-family: 'Vazirmatn', Tahoma, sans-serif;
              -webkit-print-color-adjust: exact !important;
              print-color-adjust: exact !important;
            }
            body {
              background: #ffffff;
              color: #0f172a;
              direction: rtl;
              line-height: 1.65;
              font-size: 13px;
            }
            .doc-sheet {
              width: 100%;
              border: ${if (isLuxury) "1.8px solid $accentCss" else "1px solid #dce3ee"};
              border-radius: 14px;
              overflow: hidden;
              background: #ffffff;
            }
            .doc-header {
              $headerBg
              padding: 16px 20px;
              display: flex;
              justify-content: space-between;
              align-items: center;
              gap: 12px;
              break-inside: avoid;
              page-break-inside: avoid;
            }
            .brand-row {
              display: flex;
              align-items: center;
              gap: 12px;
            }
            .store-logo {
              width: 54px;
              height: 54px;
              border-radius: 12px;
              object-fit: cover;
              background: #ffffff;
              border: 1px solid #e2e8f0;
            }
            .store-logo-fallback {
              width: 54px;
              height: 54px;
              border-radius: 12px;
              background: #ffffff;
              color: #0f2744;
              font-weight: 800;
              font-size: 16px;
              display: flex;
              align-items: center;
              justify-content: center;
            }
            .store-title {
              font-size: 16px;
              font-weight: 800;
            }
            .header-meta {
              font-size: 11px;
              color: $headerSubColor;
            }
            .doc-badge {
              display: inline-block;
              background: $badgeBg;
              color: $badgeFg;
              padding: 3px 10px;
              border-radius: 8px;
              font-weight: 700;
              font-size: 12px;
            }
            .doc-number {
              font-weight: 700;
              margin-top: 6px;
              font-size: 13px;
            }
            .luxury-bar {
              height: 3px;
              background: $accentCss;
            }
            .doc-body {
              padding: 16px 20px;
              display: flex;
              flex-direction: column;
              gap: 14px;
            }
            .box {
              background: #f8fafc;
              border: 1px solid #e2e8f0;
              border-radius: 10px;
              padding: 12px;
              break-inside: avoid;
              page-break-inside: avoid;
            }
            .row-between {
              display: flex;
              justify-content: space-between;
              align-items: center;
              gap: 8px;
            }
            .table-wrap {
              border: 1px solid #e2e8f0;
              border-radius: 10px;
              overflow: hidden;
            }
            table {
              width: 100%;
              border-collapse: collapse;
              font-size: 12px;
            }
            thead {
              background: ${primaryCss}18;
              color: $primaryCss;
              display: table-header-group;
            }
            th, td {
              padding: 9px 10px;
              border-bottom: 1px solid #e2e8f0;
              text-align: right;
            }
            tr {
              break-inside: avoid;
              page-break-inside: avoid;
            }
            .center { text-align: center; }
            .num { text-align: left; direction: ltr; }
            .bold { font-weight: 700; }
            .line-discount { font-size: 10.5px; color: #059669; margin-top: 2px; }
            .empty-cell { text-align: center; color: #94a3b8; padding: 16px; }
            .totals-divider {
              border: none;
              border-top: 1px solid #cbd5e1;
              margin: 8px 0;
            }
            .grand-total {
              font-size: 14.5px;
              font-weight: 800;
              color: $primaryCss;
            }
            .notes {
              font-size: 11.5px;
              color: #475569;
            }
            .sign-grid {
              display: grid;
              grid-template-columns: 1fr 1fr;
              gap: 12px;
              break-inside: avoid;
              page-break-inside: avoid;
            }
            .sign-card {
              border: 1px solid #e2e8f0;
              border-radius: 10px;
              padding: 10px;
              text-align: center;
            }
            .sign-title {
              font-size: 11px;
              font-weight: 700;
              color: #475569;
              margin-bottom: 6px;
            }
            .placeholder-box {
              height: 84px;
              display: flex;
              align-items: center;
              justify-content: center;
              color: #94a3b8;
              font-size: 11px;
            }
            .stamp-img {
              max-width: 96px;
              max-height: 84px;
              object-fit: contain;
              transform: rotate(-6deg);
            }
            .sign-caption {
              font-size: 11px;
              color: #334155;
              margin-top: 4px;
            }
            @media print {
              body { margin: 0; padding: 0; }
              .no-print { display: none !important; }
            }
          </style>
        </head>
        <body>
          <div class="doc-sheet">
            <div class="doc-header">
              <div class="brand-row">
                $logoHtml
                <div>
                  <div class="store-title">${escapeHtml(store.storeName)}</div>
                  <div class="header-meta">تلفن: ${escapeHtml(store.phone)} | همراه: ${escapeHtml(store.mobile)}</div>
                  ${if (store.economicCode.isNotBlank()) """<div class="header-meta">کد اقتصادی: ${escapeHtml(ShamsiDateUtils.toPersianDigits(store.economicCode))}</div>""" else ""}
                </div>
              </div>
              <div style="text-align:left;">
                <span class="doc-badge">${escapeHtml(document.type.labelFa)}</span>
                <div class="doc-number">شماره: ${escapeHtml(document.documentNumber)}</div>
                <div class="header-meta">تاریخ: ${escapeHtml(document.issueDateShamsi.toNumericString())}</div>
              </div>
            </div>
            ${if (isLuxury) """<div class="luxury-bar"></div>""" else ""}
            <div class="doc-body">
              <div class="box">
                <div class="row-between">
                  <strong>خریدار: ${escapeHtml(document.customer.displayTitle)}</strong>
                  <span style="color:$primaryCss;font-weight:700;font-size:12px;">اعتبار تا: ${escapeHtml(document.expiryDateShamsi.toNumericString())}</span>
                </div>
                <div class="notes" style="margin-top:4px;">تماس: ${escapeHtml(ShamsiDateUtils.toPersianDigits(document.customer.phone))}</div>
                ${if (document.customer.address.isNotBlank()) """<div class="notes">نشانی: ${escapeHtml(document.customer.address)}</div>""" else ""}
              </div>

              <div class="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th>شرح کالا / خدمت</th>
                      <th class="center">تعداد</th>
                      <th class="num">فی (تومان)</th>
                      <th class="num">جمع کل</th>
                    </tr>
                  </thead>
                  <tbody>
                    $rowsHtml
                  </tbody>
                </table>
              </div>

              <div class="box">
                <div class="row-between"><span>جمع اقلام:</span><span>${escapeHtml(ShamsiDateUtils.formatToman(totals.subtotalAfterLineDiscounts))}</span></div>
                ${if (totals.invoiceDiscountAmount > 0L) """<div class="row-between" style="color:#059669;"><span>تخفیف کل سند:</span><span>- ${escapeHtml(ShamsiDateUtils.formatToman(totals.invoiceDiscountAmount))}</span></div>""" else ""}
                ${if (document.taxPercent > 0.0) """<div class="row-between"><span>مالیات و عوارض ($taxPctText٪):</span><span>${escapeHtml(ShamsiDateUtils.formatToman(totals.taxAmount))}</span></div>""" else ""}
                ${if (totals.extraFee > 0L) """<div class="row-between"><span>هزینه جانبی / حمل و نصب:</span><span>${escapeHtml(ShamsiDateUtils.formatToman(totals.extraFee))}</span></div>""" else ""}
                <hr class="totals-divider" />
                <div class="row-between grand-total">
                  <span>مبلغ قابل پرداخت:</span>
                  <span>${escapeHtml(ShamsiDateUtils.formatToman(totals.grandTotal))}</span>
                </div>
              </div>

              ${if (document.notes.isNotBlank()) """<div class="notes"><strong>توضیحات و شرایط:</strong> ${escapeHtml(document.notes)}</div>""" else ""}

              <div class="sign-grid">
                <div class="sign-card">
                  <div class="sign-title">مهر و تأیید فروشنده</div>
                  $stampHtml
                  <div class="sign-caption">${escapeHtml(store.ownerName)}</div>
                </div>
                <div class="sign-card">
                  <div class="sign-title">امضا و تأیید خریدار</div>
                  $signatureHtml
                  <div class="sign-caption">${escapeHtml(signerCaption)}</div>
                </div>
              </div>
            </div>
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    private fun buildBuiltInStampSvg(storeName: String): String {
        val label = escapeHtml(storeName.take(18))
        return """
        <svg viewBox="0 0 110 110" width="84" height="84" style="transform:rotate(-8deg);display:block;margin:0 auto;">
          <circle cx="55" cy="55" r="49" fill="none" stroke="#1D4ED8" stroke-width="3" opacity="0.88" />
          <circle cx="55" cy="55" r="42" fill="none" stroke="#1D4ED8" stroke-width="1.3" opacity="0.88" />
          <text x="55" y="49" text-anchor="middle" fill="#1D4ED8" font-size="9" font-weight="bold">$label</text>
          <rect x="31" y="58" width="48" height="16" rx="4" fill="none" stroke="#1D4ED8" stroke-width="1" />
          <text x="55" y="69" text-anchor="middle" fill="#1D4ED8" font-size="8" font-weight="bold">مهر معتبر</text>
        </svg>
        """.trimIndent()
    }

    private fun buildSignatureSvg(document: QuoteDocument, strokeColor: String): String {
        val paths = document.signatureStrokes.mapNotNull { stroke ->
            if (stroke.points.isEmpty()) return@mapNotNull null
            val d = buildString {
                stroke.points.forEachIndexed { idx, pt ->
                    val x = String.format(Locale.US, "%.2f", pt.x.coerceIn(0f, 1f) * 200f)
                    val y = String.format(Locale.US, "%.2f", pt.y.coerceIn(0f, 1f) * 80f)
                    append(if (idx == 0) "M $x $y " else "L $x $y ")
                }
            }.trim()
            """<path d="$d" fill="none" stroke="$strokeColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round" />"""
        }.joinToString("\n")
        return """
        <svg viewBox="0 0 200 80" width="180" height="84" style="display:block;margin:0 auto;">
          $paths
        </svg>
        """.trimIndent()
    }

    private fun toCssHex(colorHex: Long): String {
        val rgb = (colorHex and 0x00FFFFFFL).toInt()
        return String.format(Locale.US, "#%06X", rgb)
    }

    private fun escapeHtml(text: String): String {
        return buildString(text.length) {
            text.forEach { ch ->
                when (ch) {
                    '&' -> append("&amp;")
                    '<' -> append("&lt;")
                    '>' -> append("&gt;")
                    '"' -> append("&quot;")
                    '\'' -> append("&#39;")
                    else -> append(ch)
                }
            }
        }
    }

    private fun getOrLoadVazirmatnDataUri(context: Context): String? {
        cachedFontDataUri?.let { return it }
        return runCatching {
            context.resources.openRawResource(R.font.vazirmatn).use { input ->
                val bytes = input.readBytes()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                "data:font/ttf;base64,$b64".also { cachedFontDataUri = it }
            }
        }.getOrNull()
    }

    private fun resolveLogoDataUri(context: Context, store: StoreProfile): String? {
        if (!store.logoUri.isNullOrBlank()) {
            readUriAsDataUri(context, store.logoUri)?.let { return it }
        }
        if (store.useSampleLogo) {
            return runCatching {
                context.resources.openRawResource(R.drawable.img_sample_store_logo).use { input ->
                    val bytes = input.readBytes()
                    "data:image/jpeg;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
                }
            }.getOrNull()
        }
        return null
    }

    private fun readUriAsDataUri(context: Context, uriString: String): String? {
        return runCatching {
            val uri = Uri.parse(uriString)
            val mime = context.contentResolver.getType(uri) ?: "image/png"
            context.contentResolver.openInputStream(uri)?.use { input ->
                val bytes = input.readBytes()
                "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
            }
        }.getOrNull()
    }
}
