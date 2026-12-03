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
import com.example.domain.model.SignatureStroke
import com.example.domain.model.StoreProfile
import com.example.domain.model.TemplateCategory
import java.io.File
import java.util.Locale

/**
 * سرویس بومی خروجی PDF فارسی و چاپ سند با استفاده از WebView، CSS تخصصی @media print و PrintManager اندروید.
 */
object AndroidDocumentPdfExporter {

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

                val fontUri = getOrLoadPersianFontDataUri(context)
                val logoUri = if (document.includeLogo) resolveUriDataUri(context, store.logoUri) else null
                val stampUri = if (document.includeStamp) resolveUriDataUri(context, store.stampUri) else null
                val sellerSigUri = resolveUriDataUri(context, store.sellerSignatureUri)

                val html = buildDocumentHtml(
                    document = document,
                    store = store,
                    template = template,
                    fontDataUri = fontUri,
                    logoDataUri = logoUri,
                    stampDataUri = stampUri,
                    sellerSignatureDataUri = sellerSigUri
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
     * تولید HTML رسمی راست‌به‌چپ فارسی با CSS تخصصی چاپ (@page و @media print).
     */
    fun buildDocumentHtml(
        document: QuoteDocument,
        store: StoreProfile,
        template: DocumentTemplate,
        fontDataUri: String? = null,
        logoDataUri: String? = null,
        stampDataUri: String? = null,
        sellerSignatureDataUri: String? = null
    ): String {
        val primaryCss = toCssHex(template.primaryHex)
        val accentCss = toCssHex(template.accentHex)
        val isLuxury = template.category == TemplateCategory.LUXURY
        val isFormal = template.category == TemplateCategory.FORMAL || isLuxury
        val totals = document.totals

        val headerBg = if (template.isDarkHeader) {
            "background: $primaryCss; color: #ffffff;"
        } else {
            "background: linear-gradient(90deg, ${accentCss}66, #ffffff); color: #0f172a;"
        }
        val headerSubColor = if (template.isDarkHeader) "rgba(255,255,255,0.85)" else "#475569"
        val badgeBgHex = if (template.isDarkHeader) template.accentHex else template.primaryHex
        val badgeBg = if (template.isDarkHeader) accentCss else primaryCss
        val badgeLum = run {
            val r = ((badgeBgHex shr 16) and 0xFF) / 255.0
            val g = ((badgeBgHex shr 8) and 0xFF) / 255.0
            val b = (badgeBgHex and 0xFF) / 255.0
            0.299 * r + 0.587 * g + 0.114 * b
        }
        val badgeFg = if (badgeLum > 0.55) {
            if (isLuxury) "#0f172a" else primaryCss
        } else {
            "#ffffff"
        }

        val fontFaceCss = if (!fontDataUri.isNullOrBlank()) {
            """
            @font-face {
              font-family: 'Estedad';
              src: url('$fontDataUri') format('truetype');
              font-weight: 100 900;
              font-style: normal;
            }
            """.trimIndent()
        } else {
            ""
        }

        val monogram = store.storeName.trim().take(2).ifBlank { "ف" }
        val logoHtml = when {
            !document.includeLogo -> ""
            !logoDataUri.isNullOrBlank() ->
                """<img src="$logoDataUri" alt="لوگوی فروشگاه" class="store-logo" />"""
            else ->
                """<div class="store-logo-fallback">${escapeHtml(monogram)}</div>"""
        }

        val rowsHtml = if (document.items.isEmpty()) {
            """<tr><td colspan="6" class="empty-cell">آیتمی ثبت نشده است</td></tr>"""
        } else {
            document.items.mapIndexed { index, item ->
                val qtyStr = if (item.quantity % 1.0 == 0.0) {
                    item.quantity.toInt().toString()
                } else {
                    item.quantity.toString()
                }
                """
                <tr>
                  <td class="center">${escapeHtml(ShamsiDateUtils.toPersianDigits((index + 1).toString()))}</td>
                  <td>${escapeHtml(item.title)}</td>
                  <td class="center">${escapeHtml(ShamsiDateUtils.toPersianDigits(qtyStr))} ${escapeHtml(item.unit)}</td>
                  <td class="num">${escapeHtml(ShamsiDateUtils.formatToman(item.unitPrice, includeUnit = false))}</td>
                  <td class="num" style="color:#059669;">${if (item.lineDiscount > 0L) escapeHtml(ShamsiDateUtils.formatToman(item.lineDiscount, includeUnit = false)) else "۰"}</td>
                  <td class="num bold">${escapeHtml(ShamsiDateUtils.formatToman(item.lineTotal, includeUnit = false))}</td>
                </tr>
                """.trimIndent()
            }.joinToString("\n")
        }

        val stampHtml = when {
            !document.includeStamp -> ""
            !stampDataUri.isNullOrBlank() ->
                """<img src="$stampDataUri" alt="مهر فروشگاه" class="stamp-img" />"""
            store.useBuiltInStamp && store.storeName.isNotBlank() ->
                buildBuiltInStampSvg(store.storeName, store.guildName)
            else -> ""
        }

        val sellerSigHtml = when {
            !sellerSignatureDataUri.isNullOrBlank() ->
                """<img src="$sellerSignatureDataUri" alt="امضای فروشنده" class="seller-sig-img" />"""
            store.sellerSignatureStrokes.isNotEmpty() ->
                buildStrokesSvg(store.sellerSignatureStrokes, primaryCss, width = 150, height = 74)
            else -> ""
        }

        val sellerVisualContent = if (stampHtml.isBlank() && sellerSigHtml.isBlank()) {
            """<div class="placeholder-box">${if (document.includeStamp) "محل مهر و امضای فروشنده" else "امضای فروشنده"}</div>"""
        } else {
            """<div class="seller-visual-row">$stampHtml$sellerSigHtml</div>"""
        }

        val buyerSignatureHtml = if (document.hasSignature) {
            buildStrokesSvg(document.signatureStrokes, primaryCss, width = 180, height = 80)
        } else {
            """<div class="placeholder-box">محل مهر و امضای خریدار</div>"""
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

        val contactSummary = listOfNotNull(
            store.phone.takeIf { it.isNotBlank() }?.let { "تلفن: ${ShamsiDateUtils.toPersianDigits(it)}" },
            store.mobile.takeIf { it.isNotBlank() }?.let { "همراه: ${ShamsiDateUtils.toPersianDigits(it)}" }
        ).joinToString(" | ")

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
              margin: 10mm;
            }
            * {
              box-sizing: border-box;
              margin: 0;
              padding: 0;
              font-family: 'IRANSansX', 'IRANSans', 'Estedad', Tahoma, sans-serif;
              -webkit-print-color-adjust: exact !important;
              print-color-adjust: exact !important;
            }
            body {
              background: #ffffff;
              color: #0f172a;
              direction: rtl;
              line-height: 1.6;
              font-size: 12.5px;
            }
            .doc-sheet {
              width: 100%;
              border: ${if (isFormal) "1.8px solid " + (if (isLuxury) accentCss else primaryCss) else "1px solid #cbd5e1"};
              border-radius: 12px;
              overflow: hidden;
              background: #ffffff;
            }
            .top-accent-bar {
              height: 4px;
              background: ${if (isLuxury) accentCss else primaryCss};
            }
            .doc-header {
              $headerBg
              padding: 15px 18px;
              display: flex;
              justify-content: space-between;
              align-items: center;
              gap: 12px;
              break-inside: avoid;
              page-break-inside: avoid;
              border-bottom: ${if (isLuxury) "2px solid $accentCss" else "1px solid #cbd5e1"};
            }
            .brand-row {
              display: flex;
              align-items: center;
              gap: 12px;
            }
            .store-logo {
              width: 54px;
              height: 54px;
              border-radius: 10px;
              object-fit: cover;
              background: #ffffff;
              border: 1px solid #e2e8f0;
            }
            .store-logo-fallback {
              width: 54px;
              height: 54px;
              border-radius: 10px;
              background: #ffffff;
              color: #0f2744;
              font-weight: 800;
              font-size: 16px;
              display: flex;
              align-items: center;
              justify-content: center;
              border: 1px solid #e2e8f0;
            }
            .store-title {
              font-size: 16px;
              font-weight: 800;
            }
            .guild-title {
              font-size: 11.5px;
              font-weight: 700;
              color: ${if (template.isDarkHeader && isLuxury) accentCss else headerSubColor};
              margin-top: 2px;
            }
            .header-meta {
              font-size: 11px;
              color: $headerSubColor;
            }
            .doc-badge {
              display: inline-block;
              background: $badgeBg;
              color: $badgeFg;
              padding: 4px 12px;
              border-radius: 6px;
              font-weight: 800;
              font-size: 12px;
            }
            .doc-number {
              font-weight: 700;
              margin-top: 6px;
              font-size: 12.5px;
            }
            .doc-body {
              padding: 14px 18px;
              display: flex;
              flex-direction: column;
              gap: 12px;
            }
            .party-box {
              border: 1px solid #cbd5e1;
              border-radius: 10px;
              overflow: hidden;
              break-inside: avoid;
              page-break-inside: avoid;
            }
            .seller-row {
              background: #f8fafc;
              padding: 9px 12px;
              border-bottom: 1px solid #cbd5e1;
            }
            .buyer-row {
              background: #ffffff;
              padding: 9px 12px;
            }
            .row-between {
              display: flex;
              justify-content: space-between;
              align-items: center;
              gap: 8px;
            }
            .table-wrap {
              border: 1px solid #cbd5e1;
              border-radius: 10px;
              overflow: hidden;
            }
            table {
              width: 100%;
              border-collapse: collapse;
              font-size: 11.5px;
            }
            thead {
              background: ${primaryCss}18;
              color: $primaryCss;
              display: table-header-group;
            }
            th, td {
              padding: 8px 9px;
              border-bottom: 1px solid #cbd5e1;
              border-left: 1px solid #e2e8f0;
              text-align: right;
            }
            th:last-child, td:last-child {
              border-left: none;
            }
            tbody tr:nth-child(even) {
              background: #f8fafc;
            }
            tr {
              break-inside: avoid;
              page-break-inside: avoid;
            }
            .center { text-align: center; }
            .num { text-align: left; direction: ltr; }
            .bold { font-weight: 700; }
            .empty-cell { text-align: center; color: #94a3b8; padding: 14px; }
            .totals-box {
              background: #f8fafc;
              border: 1px solid #cbd5e1;
              border-radius: 10px;
              padding: 11px 14px;
              break-inside: avoid;
              page-break-inside: avoid;
            }
            .totals-divider {
              border: none;
              border-top: 1px solid #cbd5e1;
              margin: 7px 0;
            }
            .grand-total {
              font-size: 14px;
              font-weight: 800;
              color: $primaryCss;
            }
            .notes-box {
              border: 1px solid #e2e8f0;
              border-radius: 10px;
              padding: 9px 12px;
              font-size: 11.5px;
              color: #334155;
              break-inside: avoid;
              page-break-inside: avoid;
            }
            .notes {
              font-size: 11px;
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
              border: 1px solid #cbd5e1;
              border-radius: 10px;
              padding: 10px;
              text-align: center;
            }
            .sign-title {
              font-size: 11px;
              font-weight: 700;
              color: #334155;
              margin-bottom: 6px;
            }
            .seller-visual-row {
              height: 84px;
              display: flex;
              align-items: center;
              justify-content: center;
              gap: 8px;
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
              max-width: 82px;
              max-height: 80px;
              object-fit: contain;
              transform: rotate(-6deg);
            }
            .seller-sig-img {
              max-width: 130px;
              max-height: 76px;
              object-fit: contain;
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
            ${if (isFormal) """<div class="top-accent-bar"></div>""" else ""}
            <div class="doc-header">
              <div class="brand-row">
                $logoHtml
                <div>
                  <div class="store-title">${escapeHtml(store.storeName.ifBlank { "نام فروشگاه" })}</div>
                  ${if (store.guildName.isNotBlank()) """<div class="guild-title">صنف: ${escapeHtml(store.guildName)}</div>""" else ""}
                  ${if (contactSummary.isNotBlank()) """<div class="header-meta">${escapeHtml(contactSummary)}</div>""" else ""}
                </div>
              </div>
              <div style="text-align:left;">
                <span class="doc-badge">${escapeHtml(document.type.labelFa)}</span>
                <div class="doc-number">شماره: ${escapeHtml(document.documentNumber)}</div>
                <div class="header-meta">تاریخ: ${escapeHtml(document.issueDateShamsi.toNumericString())}</div>
              </div>
            </div>
            <div class="doc-body">
              <div class="party-box">
                <div class="seller-row">
                  <div class="row-between">
                    <strong style="color:$primaryCss;">فروشنده: ${escapeHtml(store.storeName.ifBlank { "-" })}</strong>
                    ${if (store.economicCode.isNotBlank()) """<span class="notes">کد اقتصادی: ${escapeHtml(ShamsiDateUtils.toPersianDigits(store.economicCode))}</span>""" else ""}
                  </div>
                  ${if (store.address.isNotBlank()) """<div class="notes" style="margin-top:2px;">نشانی فروشنده: ${escapeHtml(store.address)}</div>""" else ""}
                </div>
                <div class="buyer-row">
                  <div class="row-between">
                    <strong>خریدار: ${escapeHtml(document.customer.displayTitle)}</strong>
                    <span style="color:$primaryCss;font-weight:700;font-size:11.5px;">اعتبار تا: ${escapeHtml(document.expiryDateShamsi.toNumericString())}</span>
                  </div>
                  ${if (document.customer.phone.isNotBlank()) """<div class="notes" style="margin-top:2px;">شماره تماس: ${escapeHtml(ShamsiDateUtils.toPersianDigits(document.customer.phone))}</div>""" else ""}
                  ${if (document.customer.address.isNotBlank()) """<div class="notes">نشانی خریدار: ${escapeHtml(document.customer.address)}</div>""" else ""}
                </div>
              </div>

              <div class="table-wrap">
                <table>
                  <thead>
                    <tr>
                      <th class="center" style="width:42px;">ردیف</th>
                      <th>شرح کالا / خدمت</th>
                      <th class="center">تعداد</th>
                      <th class="num">فی (تومان)</th>
                      <th class="num">تخفیف</th>
                      <th class="num">جمع کل</th>
                    </tr>
                  </thead>
                  <tbody>
                    $rowsHtml
                  </tbody>
                </table>
              </div>

              <div class="totals-box">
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

              ${if (document.notes.isNotBlank()) """<div class="notes-box"><strong style="color:$primaryCss;">توضیحات:</strong> ${escapeHtml(document.notes)}</div>""" else ""}

              <div class="sign-grid">
                <div class="sign-card">
                  <div class="sign-title">مهر و امضای فروشنده</div>
                  $sellerVisualContent
                  <div class="sign-caption">${escapeHtml(store.ownerName.ifBlank { store.storeName })}</div>
                </div>
                <div class="sign-card">
                  <div class="sign-title">مهر و امضای خریدار</div>
                  $buyerSignatureHtml
                  <div class="sign-caption">${escapeHtml(signerCaption)}</div>
                </div>
              </div>
            </div>
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    private fun buildBuiltInStampSvg(storeName: String, guildName: String): String {
        val label = escapeHtml(storeName.take(18))
        val sub = escapeHtml(guildName.take(16).ifBlank { "مهر معتبر" })
        return """
        <svg viewBox="0 0 110 110" width="76" height="76" style="transform:rotate(-8deg);display:block;">
          <circle cx="55" cy="55" r="49" fill="none" stroke="#1D4ED8" stroke-width="3" opacity="0.88" />
          <circle cx="55" cy="55" r="42" fill="none" stroke="#1D4ED8" stroke-width="1.3" opacity="0.88" />
          <text x="55" y="48" text-anchor="middle" fill="#1D4ED8" font-size="9" font-weight="bold">$label</text>
          <text x="55" y="67" text-anchor="middle" fill="#1D4ED8" font-size="8" font-weight="bold">$sub</text>
        </svg>
        """.trimIndent()
    }

    private fun buildStrokesSvg(
        strokes: List<SignatureStroke>,
        strokeColor: String,
        width: Int,
        height: Int
    ): String {
        val paths = strokes.mapNotNull { stroke ->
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
        <svg viewBox="0 0 200 80" width="$width" height="$height" style="display:block;margin:0 auto;">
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

    private fun getOrLoadPersianFontDataUri(context: Context): String? {
        cachedFontDataUri?.let { return it }
        return runCatching {
            context.resources.openRawResource(R.font.estedad_regular).use { input ->
                val bytes = input.readBytes()
                val b64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
                "data:font/ttf;base64,$b64".also { cachedFontDataUri = it }
            }
        }.getOrNull()
    }

    private fun resolveUriDataUri(context: Context, uriString: String?): String? {
        if (uriString.isNullOrBlank()) return null
        return runCatching {
            if (uriString.startsWith("file://")) {
                val file = File(Uri.parse(uriString).path ?: return@runCatching null)
                if (!file.exists()) return@runCatching null
                val bytes = file.readBytes()
                val mime = if (file.extension.equals("png", true)) "image/png" else "image/jpeg"
                "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
            } else {
                val uri = Uri.parse(uriString)
                val mime = context.contentResolver.getType(uri) ?: "image/png"
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val bytes = input.readBytes()
                    "data:$mime;base64,${Base64.encodeToString(bytes, Base64.NO_WRAP)}"
                }
            }
        }.getOrNull()
    }
}
