package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.domain.model.StoreProfile
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RoyalBlue

/**
 * نمایش لوگوی فروشگاه (لوگوی بارگذاری‌شده کاربر یا مونوگرام نام فروشگاه).
 */
@Composable
fun StoreLogoView(
    store: StoreProfile,
    size: Dp = 56.dp,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(14.dp),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0))
    ) {
        if (!store.logoUri.isNullOrBlank()) {
            AsyncImage(
                model = store.logoUri,
                contentDescription = "لوگوی فروشگاه ${store.storeName}",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(14.dp))
            )
        } else {
            val monogram = store.storeName.trim().take(2).ifBlank { "ف" }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(RoyalBlue.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = monogram,
                    style = MaterialTheme.typography.titleMedium,
                    color = NavyPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

/**
 * نمایش مهر فروشگاه (تصویر PNG بارگذاری‌شده یا مهر برداری ساخته‌شده از نام فروشگاه و صنف).
 */
@Composable
fun StoreStampView(
    store: StoreProfile,
    size: Dp = 88.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        when {
            !store.stampUri.isNullOrBlank() -> {
                AsyncImage(
                    model = store.stampUri,
                    contentDescription = "مهر فروشگاه",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(-6f)
                )
            }
            store.useBuiltInStamp && store.storeName.isNotBlank() -> {
                val stampBlue = Color(0xFF1D4ED8).copy(alpha = 0.85f)
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(-8f),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = this.size.minDimension / 2f - 4f
                        val center = Offset(this.size.width / 2f, this.size.height / 2f)
                        drawCircle(
                            color = stampBlue,
                            radius = radius,
                            center = center,
                            style = Stroke(width = 3.5f)
                        )
                        drawCircle(
                            color = stampBlue,
                            radius = radius - 7f,
                            center = center,
                            style = Stroke(width = 1.5f)
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(10.dp)
                    ) {
                        Text(
                            text = store.storeName.take(16),
                            fontSize = 9.sp,
                            lineHeight = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = stampBlue,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (store.guildName.isNotBlank()) {
                            Text(
                                text = store.guildName.take(14),
                                fontSize = 7.5.sp,
                                color = stampBlue,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "محل مهر",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF94A3B8)
                    )
                }
            }
        }
    }
}

/**
 * نمایش امضای ذخیره‌شده فروشنده (تصویر آپلودی یا خطوط ترسیم‌شده).
 */
@Composable
fun SellerSignatureView(
    store: StoreProfile,
    modifier: Modifier = Modifier,
    inkColor: Color = NavyPrimary
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(64.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            !store.sellerSignatureUri.isNullOrBlank() -> {
                AsyncImage(
                    model = store.sellerSignatureUri,
                    contentDescription = "امضای فروشنده",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize()
                )
            }
            store.sellerSignatureStrokes.isNotEmpty() -> {
                SignatureRenderer(
                    strokes = store.sellerSignatureStrokes,
                    modifier = Modifier.fillMaxSize(),
                    inkColor = inkColor
                )
            }
            else -> {
                Text(
                    text = "امضای فروشنده",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color(0xFF94A3B8)
                )
            }
        }
    }
}
