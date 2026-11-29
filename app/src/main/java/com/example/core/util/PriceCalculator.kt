package com.example.core.util

import com.example.domain.model.DocumentLineItem
import kotlin.math.max
import kotlin.math.roundToLong

/**
 * خروجی محاسبات مالی دقیق یک پیش‌فاکتور یا فاکتور.
 */
data class DocumentTotals(
    val subtotalBeforeDiscount: Long,
    val lineDiscountsTotal: Long,
    val subtotalAfterLineDiscounts: Long,
    val invoiceDiscountAmount: Long,
    val taxableAmount: Long,
    val taxAmount: Long,
    val extraFee: Long,
    val grandTotal: Long
)

/**
 * موتور محاسبه خودکار مبالغ اقلام، تخفیف، مالیات قابل تنظیم و هزینه جانبی.
 */
object PriceCalculator {

    /**
     * محاسبه جمع خالص هر ردیف کالا/خدمت با کسر تخفیف ردیفی.
     */
    fun calculateLineTotal(item: DocumentLineItem): Long {
        val gross = (item.quantity * item.unitPrice).roundToLong()
        return max(0L, gross - item.lineDiscount)
    }

    /**
     * محاسبه کل مبالغ سند شامل جمع جزء، تخفیف فاکتور، مالیات بر ارزش افزوده، هزینه جانبی و مبلغ نهایی.
     */
    fun calculateDocumentTotals(
        items: List<DocumentLineItem>,
        invoiceDiscount: Long,
        taxPercent: Double,
        extraFee: Long
    ): DocumentTotals {
        val subtotalBeforeDiscount = items.sumOf { (it.quantity * it.unitPrice).roundToLong() }
        val lineDiscountsTotal = items.sumOf { max(0L, it.lineDiscount) }
        val subtotalAfterLineDiscounts = max(0L, subtotalBeforeDiscount - lineDiscountsTotal)
        val safeInvoiceDiscount = invoiceDiscount.coerceIn(0L, subtotalAfterLineDiscounts)
        val taxableAmount = max(0L, subtotalAfterLineDiscounts - safeInvoiceDiscount)
        val safeTaxPercent = taxPercent.coerceIn(0.0, 100.0)
        val taxAmount = ((taxableAmount * safeTaxPercent) / 100.0).roundToLong()
        val safeExtraFee = max(0L, extraFee)
        val grandTotal = taxableAmount + taxAmount + safeExtraFee

        return DocumentTotals(
            subtotalBeforeDiscount = subtotalBeforeDiscount,
            lineDiscountsTotal = lineDiscountsTotal,
            subtotalAfterLineDiscounts = subtotalAfterLineDiscounts,
            invoiceDiscountAmount = safeInvoiceDiscount,
            taxableAmount = taxableAmount,
            taxAmount = taxAmount,
            extraFee = safeExtraFee,
            grandTotal = grandTotal
        )
    }
}
