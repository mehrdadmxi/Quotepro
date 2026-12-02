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
 * رندر رسمی و تشریفاتی سند پیش‌فاکتور یا فاکتور مطابق با قالب انتخابی، نام صنف، لوگو، مهر و امضای فروشنده و مشتری.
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
    val isFormal = template.category == TemplateCategory.FORMAL || isLuxury
    val totals = document.totals

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        shadowElevation = 2.dp,
        border = BorderStroke(
            width = if (isFormal) 1.6.dp else 1.dp,
            color = if (isLuxury) accentColor else primaryColor.copy(alpha = 0.4f)
        )
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // نوار تزئینی بالای قالب‌های رسمی و تشریفاتی
            if (isFormal) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .background(if (isLuxury) accentColor else primaryColor)
                )
            }

            // سربرگ رسمی سند
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = if (template.isDarkHeader) {
                            Brush.horizontalGradient(listOf(primaryColor, primaryColor.copy(alpha = 0.9f)))
                        } else {
                            Brush.horizontalGradient(listOf(accentColor.copy(alpha = 0.35f), Color.White))
                        }
                    )
                    .padding(horizontal = 14.dp, vertical = 14.dp)
            ) {
                val headerTextColor = if (template.isDarkHeader) Color.White else Color(0xFF0F172A)
                val headerMutedColor = if (template.isDarkHeader) Color.White.copy(alpha = 0.84f) else Color(0xFF475569)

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
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = store.storeName.ifBlank { "نام فروشگاه ثبت نشده" },
                                style = MaterialTheme.typography.titleMedium,
                                color = headerTextColor,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (store.guildName.isNotBlank()) {
                                Text(
                                    text = "صنف: ${store.guildName}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (template.isDarkHeader && isLuxury) accentColor else headerMutedColor,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            val contactLine = listOfNotNull(
                                store.phone.takeIf { it.isNotBlank() }?.let { "تلفن: ${ShamsiDateUtils.toPersianDigits(it)}" },
                                store.mobile.takeIf { it.isNotBlank() }?.let { "همراه: ${ShamsiDateUtils.toPersianDigits(it)}" }
                            ).joinToString(" | ")
                            if (contactLine.isNotBlank()) {
                                Text(
                                    text = contactLine,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = headerMutedColor
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    Column(horizontalAlignment = Alignment.End) {
                        val badgeBgColor = if (template.isDarkHeader) accentColor else primaryColor
                        val badgeLum = 0.299f * badgeBgColor.red + 0.587f * badgeBgColor.green + 0.114f * badgeBgColor.blue
                        val badgeTextColor = if (badgeLum > 0.55f) {
                            if (isLuxury) Color(0xFF0F172A) else primaryColor
                        } else {
                            Color.White
                        }
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = badgeBgColor
                        ) {
                            Text(
                                text = document.type.labelFa,
                                style = MaterialTheme.typography.labelLarge,
                                color = badgeTextColor,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "شماره: ${document.documentNumber}",
                            style = MaterialTheme.typography.labelMedium,
                            color = headerTextColor,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "تاریخ: ${document.issueDateShamsi.toNumericString()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = headerMutedColor
                        )
                    }
                }
            }

            HorizontalDivider(
                thickness = if (isLuxury) 2.dp else 1.dp,
                color = if (isLuxury) accentColor else primaryColor.copy(alpha = 0.25f)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // باکس رسمی مشخصات فروشنده و خریدار
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1))
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // مشخصات فروشنده
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "فروشنده: ${store.storeName.ifBlank { "-" }}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = primaryColor,
                                    fontWeight = FontWeight.Bold
                                )
                                if (store.economicCode.isNotBlank()) {
                                    Text(
                                        text = "کد اقتصادی: ${ShamsiDateUtils.toPersianDigits(store.economicCode)}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF475569)
                                    )
                                }
                            }
                            if (store.address.isNotBlank()) {
                                Text(
                                    text = "نشانی فروشنده: ${store.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                            }
                        }

                        HorizontalDivider(color = Color(0xFFCBD5E1))

                        // مشخصات خریدار
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color.White)
                                .padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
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
                            if (document.customer.phone.isNotBlank()) {
                                Text(
                                    text = "شماره تماس: ${ShamsiDateUtils.toPersianDigits(document.customer.phone)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                            }
                            if (document.customer.address.isNotBlank()) {
                                Text(
                                    text = "نشانی خریدار: ${document.customer.address}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF475569)
                                )
                            }
                        }
                    }
                }

                // جدول رسمی اقلام کالا و خدمات
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
                        .clip(RoundedCornerShape(10.dp))
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(primaryColor.copy(alpha = 0.1f))
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "ردیف",
                            style = MaterialTheme.typography.labelSmall,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(0.42f)
                        )
                        Text(
                            text = "شرح کالا / خدمت",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(2.15f)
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
                            text = "فی",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.1f)
                        )
                        Text(
                            text = "جمع کل",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryColor,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(1.25f)
                        )
                    }

                    document.items.forEachIndexed { index, item ->
                        HorizontalDivider(color = Color(0xFFE2E8F0))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(if (index % 2 == 1) Color(0xFFF8FAFC) else Color.White)
                                .padding(horizontal = 8.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = ShamsiDateUtils.toPersianDigits((index + 1).toString()),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF475569),
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(0.42f)
                            )
                            Column(modifier = Modifier.weight(2.15f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Medium
                                )
                                if (item.lineDiscount > 0L) {
                                    Text(
                                        text = "تخفیف: ${ShamsiDateUtils.formatToman(item.lineDiscount)}",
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
                                modifier = Modifier.weight(1.1f)
                            )
                            Text(
                                text = ShamsiDateUtils.formatToman(item.lineTotal, includeUnit = false),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF0F172A),
                                textAlign = TextAlign.End,
                                modifier = Modifier.weight(1.25f)
                            )
                        }
                    }
                }

                // خلاصه محاسبات مالی
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, Color(0xFFCBD5E1))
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

                // توضیحات سند (صرفاً در صورت تایپ شدن توسط کاربر)
                if (document.notes.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color.White,
                        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = "توضیحات:",
                                style = MaterialTheme.typography.labelMedium,
                                color = primaryColor,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = document.notes,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF334155)
                            )
                        }
                    }
                }

                // جایگاه رسمی مهر و امضای فروشنده و امضای خریدار
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // جایگاه مهر و امضای فروشنده
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "مهر و امضای فروشنده",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF334155),
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(84.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (document.includeStamp && (!store.stampUri.isNullOrBlank() || store.useBuiltInStamp)) {
                                StoreStampView(store = store, size = 76.dp)
                            }
                            if (store.hasSellerSignature) {
                                SellerSignatureView(
                                    store = store,
                                    modifier = Modifier.weight(1f),
                                    inkColor = primaryColor
                                )
                            } else if (!document.includeStamp || (store.stampUri.isNullOrBlank() && !store.useBuiltInStamp)) {
                                Text(
                                    text = if (document.includeStamp) "محل مهر و امضا" else "بدون مهر",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color(0xFF94A3B8)
                                )
                            }
                        }
                        Text(
                            text = store.ownerName.ifBlank { store.storeName },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF334155),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    // جایگاه امضای خریدار
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(10.dp))
                            .border(
                                width = 1.dp,
                                color = if (document.hasSignature) primaryColor.copy(alpha = 0.6f) else Color(0xFFCBD5E1),
                                shape = RoundedCornerShape(10.dp)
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
                            text = "مهر و امضای خریدار",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF334155),
                            fontWeight = FontWeight.Bold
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
                                    text = if (onSignatureAreaClick != null) "لمس کنید و امضا بگیرید" else "جایگاه امضای خریدار",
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
