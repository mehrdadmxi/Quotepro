package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.SubscriptionPlan
import com.example.domain.repository.PaymentCheckoutSession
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
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.openUrlEvents.collect { url ->
            if (url.startsWith("https://")) {
                runCatching {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    context.startActivity(intent)
                }.onFailure {
                    snackbarHostState.showSnackbar("امکان باز کردن مرورگر وجود ندارد؛ از دکمه صفحه پرداخت استفاده کنید.")
                }
            }
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                viewModel.checkPendingPaymentOnResume()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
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
                            sub.lastExpiredPlan?.let { expiredPlan ->
                                Text(
                                    text = "مدت ${expiredPlan.titleFa} قبلی شما به پایان رسید و حساب به‌طور خودکار به پلن رایگان بازگشت.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        } else {
                            val expiryText = sub.planExpiryShamsi.takeIf { it.isNotBlank() }
                                ?.let { " • اعتبار تا: ${ShamsiDateUtils.toPersianDigits(it)}" }
                                .orEmpty()
                            Text(
                                text = "نهایی‌سازی اسناد در اشتراک شما نامحدود است$expiryText",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            state.pendingCheckout?.let { pending ->
                item(key = "pending_blupay_checkout") {
                    PendingBluPayCheckoutCard(
                        checkout = pending,
                        isChecking = state.isCheckingPayment,
                        onReopenUrl = viewModel::reopenPendingCheckout,
                        onCheckPayment = { viewModel.checkPendingPayment(silent = false) },
                        onDismiss = viewModel::dismissPendingCheckout
                    )
                }
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "پلن‌های اشتراک (درگاه BluPay POS)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        border = BorderStroke(1.dp, RoyalBlue.copy(alpha = 0.4f))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "راهنمای مهم پرداخت با تتر (USDT):",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = RoyalBlue
                            )
                            Text(
                                text = "لطفاً هنگام پرداخت در درگاه BluPay، حتماً ارز USDT را روی شبکه Tron (TRC20) انتخاب و ارسال کنید. بلافاصله پس از تایید پرداخت، اشتراک فعال و در پایان دوره به‌صورت خودکار غیرفعال می‌شود.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            SubscriptionPlan.entries.forEach { plan ->
                item(key = plan.name) {
                    val isCurrent = state.subscriptionState.activePlan == plan
                    SubscriptionPlanCard(
                        plan = plan,
                        isCurrent = isCurrent,
                        isPaymentConnected = state.isPaymentGatewayConnected,
                        isInitiatingPayment = state.isInitiatingPayment,
                        onRequestCheckout = { viewModel.requestOnlineCheckout(plan) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun PendingBluPayCheckoutCard(
    checkout: PaymentCheckoutSession,
    isChecking: Boolean,
    onReopenUrl: () -> Unit,
    onCheckPayment: () -> Unit,
    onDismiss: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f),
        border = BorderStroke(1.5.dp, RoyalBlue)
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
                    text = "سفارش پرداخت آماده در BluPay",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${ShamsiDateUtils.toPersianDigits(checkout.amountUsd)} دلار",
                    style = MaterialTheme.typography.labelLarge,
                    color = RoyalBlue,
                    fontWeight = FontWeight.Bold
                )
            }
            if (checkout.orderId.isNotBlank()) {
                Text(
                    text = "کد سفارش: ${checkout.orderId}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "پس از تکمیل پرداخت در صفحه BluPay، به برنامه برگردید یا دکمه بررسی را بزنید.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onCheckPayment,
                    enabled = !isChecking,
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("blupay_check_status_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isChecking) "در حال بررسی..." else "بررسی و فعال‌سازی")
                }
                OutlinedButton(
                    onClick = onReopenUrl,
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("blupay_reopen_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Outlined.OpenInBrowser, contentDescription = "باز کردن صفحه پرداخت")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("بستن")
                }
            }
        }
    }
}

@Composable
private fun SubscriptionPlanCard(
    plan: SubscriptionPlan,
    isCurrent: Boolean,
    isPaymentConnected: Boolean,
    isInitiatingPayment: Boolean,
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

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                plan.featuresFa.forEach { feature ->
                    Row(
                        verticalAlignment = Alignment.Top,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CheckCircle,
                            contentDescription = null,
                            tint = if (plan == SubscriptionPlan.FREE) MaterialTheme.colorScheme.onSurfaceVariant else RoyalBlue,
                            modifier = Modifier
                                .padding(top = 2.dp)
                                .size(15.dp)
                        )
                        Text(
                            text = feature,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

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
                Button(
                    onClick = onRequestCheckout,
                    enabled = !isInitiatingPayment,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("subscription_pay_button_${plan.name}"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (isPaymentConnected) Icons.Outlined.CreditCard else Icons.Outlined.Lock,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (isInitiatingPayment) "در حال انتقال به درگاه پرداخت..."
                        else if (isPaymentConnected) "انتخاب این طرح و پرداخت (${plan.priceFa})"
                        else "فعال‌سازی با پرداخت آنلاین (به‌زودی)"
                    )
                }
            }
        }
    }
}
