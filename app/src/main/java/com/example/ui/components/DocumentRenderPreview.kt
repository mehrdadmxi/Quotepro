package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.QuoteDocument
import com.example.domain.model.StoreProfile
import com.example.domain.model.TemplateCategory

/**
 * پیش‌نمایش و رندر رسمی سند پیش‌فاکتور یا فاکتور مطابق با قالب انتخابی، لوگو، مهر و امضای مشتری.
 */
@Composable
fun DocumentRenderPreview(
    document: QuoteDocument,
    store: StoreProfile,
    template: DocumentTemplate,
    modifier: Modifier = Modifier,
    onSignatureAreaClick: (() -> Unit)? = null
) {
    val primaryColor = Color(template.primaryHex)
    val accentColor = Color(template.accentHex)
    val isLuxury = template.category == TemplateCategory.LUXURY
    val totals = document.totals

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = Color.White,
        shadowElevation = 3.dp,
        border = BorderStroke(
            width = if (isLuxury) 1.8.dp else 1.dp,
            color = if (isLuxury) accentColor.copy(alpha = 0.65f) else Color(0xFFDCE3EE)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // سربرگ سند متناسب با قالب انتخابی
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = if (template.isDarkHeader) {
                            Brush.horizontalGradient(listOf(primaryColor, primaryColor.copy(alpha = 0.88f)))
                        } else {
                            Brush.horizontalGradient(listOf(accentColor.copy(alpha = 0.45f), Color.White))
                        }
                    )
                    .padding(16.dp)
            ) {
                val headerTextColor = if (template.isDarkHeader) Color.White else Color(0xFF0F172A)
                val headerMutedColor = if (template.isDarkHeader) Color.White.copy(alpha = 0.8f) else Color(0xFF475569)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        if (document.includeLogo) {
                            StoreLogoView(store = store, size = 50.dp)
                            Spacer(modifier = Modifier.width(10.dp))
                        }
                        Column {
                            Text(
                                text = store.storeName,
                                style = MaterialTheme.typography.titleMedium,
                                color = headerTextColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "تلفن: ${store.phone} | همراه: ${store.mobile}",
                                style = MaterialTheme.typography.labelSmall,
                                color = headerMutedColor
                            )
                            if (store.economicCode.isNotBlank()) {
                                Text(
                                    text = "کد اقتصادی: ${ShamsiDateUtils.toPersianDigits(store.economicCode)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = headerMutedColor
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (template.isDarkHeader) accentColor else primaryColor
                        ) {
                            Text(
                                text = document.type.labelFa,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isLuxury && template.isDarkHeader) Color(0xFF0F172A) else Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "شماره: ${document.documentNumber}",
                            style = MaterialTheme.typography.labelMedium,
                            color = headerTextColor,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "تاریخ: ${document.issueDateShamsi.toNumericString()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = headerMutedColor
                        )
                    }
                }
            }

            if (isLuxury) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(accentColor)
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // مشخصات خریدار و اعتبار سند
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "خریدار: ${document.customer.displayTitle}",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                text = "اعتبار تا: ${document.expiryDateShamsi.toNumericString()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = primaryColor,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Text(
                            text = "تماس: ${ShamsiDateUtils.toPersianDigits(document.customer.phone)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569)
                        )
                        if (document.customer.address.isNotBlank()) {
                            Text(
                                text = "نشانی: ${document.customer.address}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF475569)
                            )
                        }
                    }
                }

                // جدول اقلام کالا و خدمات
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                        .clip(RoundedCornerShape(12.dp))
                ) {
                    // سرستون جدول
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(primaryColor.copy(alpha = 0.08f))
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "شرح کالا / خدمت",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(2.3f)
                        )
                        Text(
                            text = "تعداد",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.75f)
                        )
                        Text(
                            text = "فی (تومان)",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.25f)
                        )
                        Text(
                            text = "جمع کل",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.35f)
                        )
                    }

                    document.items.forEachIndexed { index, item ->
                        if (index > 0) {
                            HorizontalDivider(color = Color(0xFFEEF2F6))
                        }
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(2.3f)) {
                                Text(
                                    text = "${ShamsiDateUtils.toPersianDigits((index + 1).toString())}. ${item.title}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Medium
                                )
                                if (item.lineDiscount > 0L) {
                                    Text(
                                        text = "تخفیف ردیف: ${ShamsiDateUtils.formatToman(item.lineDiscount)}",
                                        fontSize = 10.sp,
                                        color = Color(0xFF059669)
                                    )
                                }
                            }
                            val qtyStr = if (item.quantity % 1.0 == 0.0) {
                                item.quantity.toInt().toString()
                            } else {
                                item.quantity.toString()
                            }
                            Text(
                                text = "${ShamsiDateUtils.toPersianDigits(qtyStr)} ${item.unit}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF334155),
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(0.75f)
                            )
                            Text(
                                text = ShamsiDateUtils.formatToman(item.unitPrice, includeUnit = false),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF334155),
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.25f)
                            )
                            Text(
                                text = ShamsiDateUtils.formatToman(item.lineTotal, includeUnit = false),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF0F172A),
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.35f)
                            )
                        }
                    }
                }

                // خلاصه محاسبات مالی
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        PreviewAmountLine(
                            "جمع اقلام",
                            ShamsiDateUtils.formatToman(totals.subtotalAfterLineDiscounts)
                        )
                        if (totals.invoiceDiscountAmount > 0L) {
                            PreviewAmountLine(
                                "تخفیف کل سند",
                                "- ${ShamsiDateUtils.formatToman(totals.invoiceDiscountAmount)}",
                                valueColor = Color(0xFF059669)
                            )
                        }
                        if (document.taxPercent > 0.0) {
                            val taxPctText = ShamsiDateUtils.toPersianDigits(
                                if (document.taxPercent % 1.0 == 0.0) document.taxPercent.toInt().toString()
                                else document.taxPercent.toString()
                            )
                            PreviewAmountLine(
                                "مالیات و عوارض ($taxPctText٪)",
                                ShamsiDateUtils.formatToman(totals.taxAmount)
                            )
                        }
                        if (totals.extraFee > 0L) {
                            PreviewAmountLine(
                                "هزینه جانبی / حمل و نصب",
                                ShamsiDateUtils.formatToman(totals.extraFee)
                            )
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 6.dp),
                            color = Color(0xFFCBD5E1)
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "مبلغ قابل پرداخت:",
                                style = MaterialTheme.typography.titleSmall,
                                color = Color(0xFF0F172A),
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = ShamsiDateUtils.formatToman(totals.grandTotal),
                                style = MaterialTheme.typography.titleMedium,
                                color = primaryColor,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                // توضیحات سند
                if (document.notes.isNotBlank()) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "توضیحات و شرایط:",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFF334155),
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = document.notes,
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF475569)
                        )
                    }
                }

                HorizontalDivider(color = Color(0xFFE2E8F0))

                // جایگاه رسمی مهر فروشگاه و امضای مشتری
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // جایگاه مهر فروشگاه
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "مهر و تأیید فروشنده",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF475569),
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (document.includeStamp) {
                            StoreStampView(store = store, size = 84.dp)
                        } else {
                            Box(
                                modifier = Modifier.height(84.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "بدون مهر",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                        Text(
                            text = store.ownerName,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF334155)
                        )
                    }

                    // جایگاه امضای مشتری
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .border(
                                width = 1.dp,
                                color = if (document.hasSignature) primaryColor.copy(alpha = 0.45f) else Color(0xFFE2E8F0),
                                shape = RoundedCornerShape(12.dp)
                            )
                            .then(
                                if (onSignatureAreaClick != null) {
                                    Modifier.clickable(onClick = onSignatureAreaClick)
                                } else {
                                    Modifier
                                }
                            )
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "امضا و تأیید خریدار",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF475569),
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            if (document.hasSignature) {
                                SignatureRenderer(
                                    strokes = document.signatureStrokes,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(76.dp),
                                    inkColor = primaryColor
                                )
                            } else {
                                Text(
                                    text = if (onSignatureAreaClick != null) "لمس کنید و امضا بگیرید" else "جایگاه امضای مشتری",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8),
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                        Text(
                            text = if (document.signerName.isNotBlank()) {
                                "${document.signerName} (${document.signedAtShamsi})"
                            } else {
                                document.customer.fullName
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF334155),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreviewAmountLine(
    label: String,
    value: String,
    valueColor: Color = Color(0xFF0F172A)
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = Color(0xFF475569)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = valueColor
        )
    }
}
