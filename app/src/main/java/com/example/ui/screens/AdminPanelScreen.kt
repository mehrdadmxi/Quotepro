package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Logout
import androidx.compose.material.icons.outlined.AdminPanelSettings
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.SubscriptionPlan
import com.example.domain.repository.AdminAccountSummary
import com.example.ui.components.QuoteProEmptyState
import com.example.ui.components.QuoteProTopBar
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.InfoBlueSoft
import com.example.ui.theme.InfoBlueText
import com.example.ui.viewmodel.AdminViewModel

/**
 * پنل مدیریت سیستم (ادمین) برای نظارت بر فروشگاه‌ها و فعال‌سازی اشتراک ماهانه/سالانه کاربران.
 */
@Composable
fun AdminPanelScreen(
    viewModel: AdminViewModel,
    onBackClick: (() -> Unit)? = null,
    onSignOutClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.isAdminAuthorized) {
        if (state.isAdminAuthorized) {
            viewModel.refreshAccounts()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            QuoteProTopBar(
                title = "پنل مدیریت QuotePro",
                subtitle = "مدیریت کاربران، فروشگاه‌ها و اشتراک‌ها",
                onBackClick = onBackClick,
                useNavyStyle = true,
                actions = {
                    if (onSignOutClick != null) {
                        IconButton(
                            onClick = onSignOutClick,
                            modifier = Modifier.testTag("admin_logout_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Logout,
                                contentDescription = "خروج از حساب ادمین",
                                tint = Color.White
                            )
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        if (!state.isAdminAuthorized) {
            QuoteProEmptyState(
                icon = Icons.Outlined.AdminPanelSettings,
                title = "دسترسی غیرمجاز",
                description = "این بخش صرفاً برای حساب مدیر سیستم در دسترس است.",
                modifier = Modifier.padding(innerPadding)
            )
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // آمار کلی پلتفرم
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AdminStatCard(
                        title = "فروشگاه‌ها",
                        value = ShamsiDateUtils.toPersianDigits(state.totalUsersCount.toString()),
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatCard(
                        title = "اشتراک فعال",
                        value = ShamsiDateUtils.toPersianDigits(state.paidUsersCount.toString()),
                        modifier = Modifier.weight(1f)
                    )
                    AdminStatCard(
                        title = "کل اسناد",
                        value = ShamsiDateUtils.toPersianDigits(state.totalDocumentsCount.toString()),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            item {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::onSearchQueryChange,
                    placeholder = { Text("جستجو با نام فروشگاه، صنف، مدیر یا موبایل...") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_search_input")
                )
            }

            if (state.accounts.isEmpty()) {
                item {
                    QuoteProEmptyState(
                        icon = Icons.Outlined.AdminPanelSettings,
                        title = "حسابی یافت نشد",
                        description = "کاربری با این مشخصات در سیستم ثبت نشده است."
                    )
                }
            } else {
                items(state.accounts, key = { it.userId }) { account ->
                    AdminAccountCard(
                        account = account,
                        onPlanSelected = { plan -> viewModel.setUserPlan(account.userId, plan) },
                        onResetQuota = { viewModel.resetUserQuota(account.userId) }
                    )
                }
            }

            item { Spacer(modifier = Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun AdminStatCard(
    title: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AdminAccountCard(
    account: AdminAccountSummary,
    onPlanSelected: (SubscriptionPlan) -> Unit,
    onResetQuota: () -> Unit
) {
    val activePlan = account.subscriptionState.activePlan
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = account.storeName.ifBlank { account.fullName },
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${account.fullName} • ${account.phoneOrEmail}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (account.guildName.isNotBlank()) {
                        Text(
                            text = "صنف: ${account.guildName}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (activePlan == SubscriptionPlan.FREE) InfoBlueSoft else EmeraldSoft
                ) {
                    Text(
                        text = if (account.isAdmin) "ادمین" else activePlan.titleFa,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (activePlan == SubscriptionPlan.FREE) InfoBlueText else EmeraldSuccess,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = "اسناد: ${ShamsiDateUtils.toPersianDigits(account.documentsCount.toString())} • مشتریان: ${ShamsiDateUtils.toPersianDigits(account.customersCount.toString())} • مصرف امروز: ${ShamsiDateUtils.toPersianDigits(account.subscriptionState.finalizedTodayCount.toString())}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = "ثبت‌نام: ${ShamsiDateUtils.toPersianDigits(account.createdAtShamsi.ifBlank { "-" })} • آخرین ورود: ${ShamsiDateUtils.toPersianDigits(account.lastLoginAtShamsi.ifBlank { "-" })}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!account.isAdmin) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SubscriptionPlan.entries.forEach { plan ->
                        val selected = activePlan == plan
                        if (selected) {
                            Button(
                                onClick = {},
                                enabled = false,
                                modifier = Modifier.weight(1f),
                                colors = ButtonDefaults.buttonColors(
                                    disabledContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    disabledContentColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            ) {
                                Text(
                                    text = when (plan) {
                                        SubscriptionPlan.FREE -> "رایگان"
                                        SubscriptionPlan.MONTHLY -> "ماهانه"
                                        SubscriptionPlan.YEARLY -> "سالانه"
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onPlanSelected(plan) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("admin_set_plan_${account.userId}_${plan.name}")
                            ) {
                                Text(
                                    text = when (plan) {
                                        SubscriptionPlan.FREE -> "رایگان"
                                        SubscriptionPlan.MONTHLY -> "ماهانه"
                                        SubscriptionPlan.YEARLY -> "سالانه"
                                    },
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                }

                if (account.subscriptionState.finalizedTodayCount > 0) {
                    OutlinedButton(
                        onClick = onResetQuota,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Outlined.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ریست سهمیه روزانه")
                    }
                }
            }
        }
    }
}
