package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.CreditCard
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.SubscriptionPlan
import com.example.ui.components.QuoteProTopBar
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoyalBlue
import com.example.ui.viewmodel.SubscriptionViewModel

/**
 * صفحه ۱۰: پنل حساب کاربری، وضعیت سهمیه و دسترسی به تنظیمات فروشگاه.
 */
@Composable
fun AccountSubscriptionScreen(
    viewModel: SubscriptionViewModel,
    onOpenStoreProfile: () -> Unit,
    onOpenTemplates: () -> Unit,
    onOpenAdminPanel: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            QuoteProTopBar(
                title = "حساب کاربری",
                subtitle = "مدیریت پنل فروشگاه و اشتراک"
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // کارت مشخصات کاربر و صنف
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Outlined.Person,
                                        contentDescription = "پروفایل کاربر",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = state.userSession?.fullName ?: "مدیر فروشگاه",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = state.userSession?.phoneOrEmail.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            OutlinedButton(
                                onClick = viewModel::signOut,
                                modifier = Modifier.testTag("account_logout_button")
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Logout, contentDescription = null)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("خروج")
                            }
                        }

                        if (state.storeProfile.storeName.isNotBlank() || state.storeProfile.guildName.isNotBlank()) {
                            Text(
                                text = listOfNotNull(
                                    state.storeProfile.storeName.takeIf { it.isNotBlank() },
                                    state.storeProfile.guildName.takeIf { it.isNotBlank() }?.let { "صنف: $it" }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Medium
                            )
                        }

                        val createdDate = state.userSession?.createdAtShamsi.orEmpty()
                        val lastLoginDate = state.userSession?.lastLoginAtShamsi.orEmpty()
                        if (createdDate.isNotBlank() || lastLoginDate.isNotBlank()) {
                            Text(
                                text = listOfNotNull(
                                    createdDate.takeIf { it.isNotBlank() }?.let {
                                        "تاریخ ثبت‌نام: ${ShamsiDateUtils.toPersianDigits(it)}"
                                    },
                                    lastLoginDate.takeIf { it.isNotBlank() }?.let {
                                        "آخرین ورود: ${ShamsiDateUtils.toPersianDigits(it)}"
                                    }
                                ).joinToString(" • "),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Text(
                            text = if (state.userSession?.isAdmin == true) {
                                "پروفایل مدیر سیستم (نگهداری دائمی و بدون انقضای غیرفعالی)"
                            } else {
                                "پروفایل اختصاصی ذخیره شده است • در صورت ورود نکردن به مدت یک سال (۳۶۵ روز)، حساب کاربری به‌صورت خودکار حذف می‌شود."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // میانبرهای پنل فروشگاه و گالری قالب‌ها
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = onOpenStoreProfile,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("account_store_profile_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Outlined.Storefront, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("لوگو، مهر و امضا")
                        }
                        OutlinedButton(
                            onClick = onOpenTemplates,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("account_templates_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Outlined.Palette, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("قالب‌های فاکتور")
                        }
                    }

                    if (state.userSession?.isAdmin == true) {
                        Button(
                            onClick = onOpenAdminPanel,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("account_admin_panel_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Icon(Icons.Outlined.AdminPanelSettings, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("ورود به پنل مدیریت کاربران و اشتراک‌ها")
                        }
                    }
                }
            }

            // وضعیت فعلی اشتراک
            item {
                val sub = state.subscriptionState
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "وضعیت فعلی: ${sub.activePlan.titleFa}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = EmeraldSoft
                            ) {
                                Text(
                                    text = "فعال",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = EmeraldSuccess,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }

                        if (sub.activePlan == SubscriptionPlan.FREE) {
                            val remaining = ShamsiDateUtils.toPersianDigits(sub.remainingDailyQuota.toString())
                            Text(
                                text = "تعداد اسناد نهایی رایگان باقیمانده امروز: $remaining از ۱ سند",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            LinearProgressIndicator(
                                progress = { sub.remainingDailyQuota / sub.dailyFreeLimit.toFloat() },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(RoundedCornerShape(50))
                            )
                        } else {
                            Text(
                                text = "نهایی‌سازی اسناد در اشتراک شما نامحدود است.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "پلن‌های اشتراک",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "اشتراک‌های ماهانه و سالانه صرفاً پس از پرداخت آنلاین فعال می‌شوند.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SubscriptionPlan.entries.forEach { plan ->
                item(key = plan.name) {
                    val isCurrent = state.subscriptionState.activePlan == plan
                    SubscriptionPlanCard(
                        plan = plan,
                        isCurrent = isCurrent,
                        isPaymentConnected = state.isPaymentGatewayConnected,
                        onRequestCheckout = { viewModel.requestOnlineCheckout(plan) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun SubscriptionPlanCard(
    plan: SubscriptionPlan,
    isCurrent: Boolean,
    isPaymentConnected: Boolean,
    onRequestCheckout: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isCurrent) 2.dp else 1.dp,
            color = if (isCurrent) RoyalBlue else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = plan.titleFa,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = plan.periodFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = plan.priceFa,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = plan.descriptionFa,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (isCurrent) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.CheckCircle,
                        contentDescription = null,
                        tint = EmeraldSuccess,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "پلن فعال فعلی",
                        style = MaterialTheme.typography.labelLarge,
                        color = EmeraldSuccess
                    )
                }
            } else if (plan != SubscriptionPlan.FREE) {
                OutlinedButton(
                    onClick = onRequestCheckout,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("subscription_pay_button_${plan.name}")
                ) {
                    Icon(
                        imageVector = if (isPaymentConnected) Icons.Outlined.CreditCard else Icons.Outlined.Lock,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (isPaymentConnected) "پرداخت و فعال‌سازی اشتراک"
                        else "فعال‌سازی با پرداخت آنلاین (به‌زودی)"
                    )
                }
            }
        }
    }
}
