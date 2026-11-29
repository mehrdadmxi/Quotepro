package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.domain.model.StoreProfile
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.RoyalBlue

/**
 * نمایش لوگوی فروشگاه (لوگوی انتخاب‌شده کاربر، لوگوی نمونه یا مونوگرام).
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
        when {
            !store.logoUri.isNullOrBlank() -> {
                AsyncImage(
                    model = store.logoUri,
                    contentDescription = "لوگوی فروشگاه ${store.storeName}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(14.dp))
                )
            }
            store.useSampleLogo -> {
                Image(
                    painter = painterResource(id = R.drawable.img_sample_store_logo),
                    contentDescription = "لوگوی نمونه فروشگاه",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(4.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(RoyalBlue.copy(alpha = 0.1f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = store.storeName.take(2),
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

/**
 * نمایش مهر فروشگاه (تصویر PNG بارگذاری‌شده یا مهر برداری رسمی داخلی).
 */
@Composable
fun StoreStampView(
    store: StoreProfile,
    size: Dp = 92.dp,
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
                    contentDescription = "مهر فروشگاه با فرمت PNG",
                    contentScale = ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .rotate(-6f)
                )
            }
            store.useBuiltInStamp -> {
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
                        Text(
                            text = "مهر معتبر",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = stampBlue,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .border(0.8.dp, stampBlue, RoundedCornerShape(4.dp))
                                .padding(horizontal = 4.dp, vertical = 1.dp)
                        )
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
