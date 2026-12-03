package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.LockOpen
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.WorkspacePremium
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.print.AndroidDocumentPdfExporter
import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.Customer
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.DocumentType
import com.example.domain.model.QuoteDocument
import com.example.domain.model.SubscriptionPlan
import com.example.domain.model.TemplateLayoutStyle
import com.example.domain.model.TemplateTier
import com.example.ui.components.DocumentRenderPreview
import com.example.ui.components.QuoteProTopBar
import com.example.ui.theme.EmeraldSoft
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoyalBlue
import com.example.ui.viewmodel.DocumentsViewModel
import kotlinx.coroutines.launch

private enum class TemplateGalleryFilter(val labelFa: String) {
    ALL("همه (۸)"),
    FREE("رایگان (۲)"),
    MONTHLY("ماهانه (۳)"),
    YEARLY("اختصاصی سالانه (۳)")
}

/**
 * صفحه ۹: گالری قالب‌های رسمی، شرکتی و تشریفاتی فاکتور با پیش‌نمایش زنده و نمایش سطوح اشتراک.
 */
@Composable
fun TemplatesScreen(
    viewModel: DocumentsViewModel,
    targetDocumentId: String?,
    onBackClick: () -> Unit,
    onUpgradeSubscriptionClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val activePlan = state.subscriptionState.activePlan
    val isAdmin = state.isAdmin
    var tierFilter by remember { mutableStateOf(TemplateGalleryFilter.ALL) }

    val targetOrLayoutDoc = remember(state.allDocuments, targetDocumentId, state.storeProfile) {
        val existing = if (targetDocumentId != null) {
            state.allDocuments.firstOrNull { it.id == targetDocumentId }
        } else {
            state.allDocuments.firstOrNull()
        }
        existing ?: QuoteDocument(
            id = "layout_preview",
            documentNumber = ShamsiDateUtils.toPersianDigits("QP-${ShamsiDateUtils.today().year}-1001"),
            type = DocumentType.PROFORMA,
            status = DocumentStatus.DRAFT,
            customer = Customer(
                id = "c_preview",
                fullName = "مهندس رضایی",
                companyName = "گروه صنعتی نمونه",
                phone = "۰۹۱۲۰۰۰۰۰۰۰"
            ),
            issueDateShamsi = ShamsiDateUtils.today(),
            validityDays = state.storeProfile.defaultValidityDays,
            items = listOf(
                DocumentLineItem(
                    id = "li_preview_1",
                    title = "طراحی و اجرای سامانه مدیریت فروش",
                    unit = "پروژه",
                    quantity = 1.0,
                    unitPrice = 4_500_000L
                ),
                DocumentLineItem(
                    id = "li_preview_2",
                    title = "پشتیبانی و آموزش تخصصی",
                    unit = "ماه",
                    quantity = 3.0,
                    unitPrice = 1_200_000L
                )
            ),
            taxPercent = state.storeProfile.defaultTaxPercent,
            notes = state.storeProfile.defaultNotes
        )
    }

    var previewTemplate by remember(state.templates, targetOrLayoutDoc) {
        mutableStateOf(
            state.templates.firstOrNull { it.id == targetOrLayoutDoc.templateId }
                ?: state.templates.first()
        )
    }

    val filteredTemplates = remember(state.templates, tierFilter) {
        when (tierFilter) {
            TemplateGalleryFilter.ALL -> state.templates
            TemplateGalleryFilter.FREE -> state.templates.filter { it.tier == TemplateTier.FREE }
            TemplateGalleryFilter.MONTHLY -> state.templates.filter { it.tier == TemplateTier.MONTHLY }
            TemplateGalleryFilter.YEARLY -> state.templates.filter { it.tier == TemplateTier.YEARLY }
        }
    }

    val unlockedCount = remember(state.templates, activePlan, isAdmin) {
        state.templates.count { it.tier.isUnlockedFor(activePlan, isAdmin) }
    }
    val isPreviewUnlocked = previewTemplate.tier.isUnlockedFor(activePlan, isAdmin)

    LaunchedEffect(Unit) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            QuoteProTopBar(
                title = "قالب‌های فاکتور",
                subtitle = if (targetDocumentId != null) "پیش‌نمایش و اعمال قالب روی سند" else "قالب‌های رسمی، شرکتی و تشریفاتی VIP",
                onBackClick = onBackClick,
                useNavyStyle = false
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // بنر ترغیب‌کننده وضعیت دسترسی قالب‌ها و اشتراک‌ها
            item {
                val hasAllUnlocked = unlockedCount == state.templates.size
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (hasAllUnlocked) EmeraldSoft else Color(0xFF0F2744),
                    border = BorderStroke(
                        1.dp,
                        if (hasAllUnlocked) EmeraldSuccess.copy(alpha = 0.45f) else Color(0xFFC99A2E).copy(alpha = 0.65f)
                    )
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
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.WorkspacePremium,
                                    contentDescription = null,
                                    tint = if (hasAllUnlocked) EmeraldSuccess else Color(0xFFFBBF24)
                                )
                                Text(
                                    text = if (hasAllUnlocked) {
                                        "تمام ${ShamsiDateUtils.toPersianDigits(state.templates.size.toString())} قالب برای شما فعال است"
                                    } else {
                                        "${ShamsiDateUtils.toPersianDigits(unlockedCount.toString())} از ${ShamsiDateUtils.toPersianDigits(state.templates.size.toString())} قالب در حساب شما فعال است"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasAllUnlocked) Color(0xFF065F46) else Color.White
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = if (hasAllUnlocked) EmeraldSuccess else Color(0xFFC99A2E)
                            ) {
                                Text(
                                    text = activePlan.titleFa,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (hasAllUnlocked) Color.White else Color(0xFF111827),
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            text = if (hasAllUnlocked) {
                                "می‌توانید از تمامی قالب‌های رایگان، ماهانه و تشریفاتی VIP سالانه برای صدور سند و خروجی PDF استفاده کنید."
                            } else {
                                "تمامی قالب‌ها را می‌توانید در همین صفحه با مشخصات فروشگاه خود پیش‌نمایش بگیرید. با اشتراک ماهانه ۵ قالب و با اشتراک سالانه تمام ۸ قالب لوکس و VIP فعال می‌شوند."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (hasAllUnlocked) Color(0xFF065F46) else Color.White.copy(alpha = 0.86f)
                        )

                        if (!hasAllUnlocked) {
                            Button(
                                onClick = onUpgradeSubscriptionClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFFC99A2E),
                                    contentColor = Color(0xFF111827)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp)
                                    .testTag("templates_banner_upgrade_button")
                            ) {
                                Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (activePlan == SubscriptionPlan.FREE) {
                                        "خرید اشتراک ماهانه (۰.۶۷$) یا سالانه همه‌کاره (۵$)"
                                    } else {
                                        "ارتقا به اشتراک سالانه و باز کردن تمام ۸ قالب VIP"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // فیلتر بر اساس سطح اشتراک قالب
            item {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    TemplateGalleryFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = tierFilter == filter,
                            onClick = { tierFilter = filter },
                            label = { Text(filter.labelFa) },
                            modifier = Modifier.testTag("templates_filter_${filter.name}")
                        )
                    }
                }
            }

            items(filteredTemplates, key = { it.id }) { template ->
                val isUnlocked = template.tier.isUnlockedFor(activePlan, isAdmin)
                TemplateSelectionCard(
                    template = template,
                    isSelected = previewTemplate.id == template.id,
                    isUnlocked = isUnlocked,
                    onClick = { previewTemplate = template }
                )
            }

            // بخش عملیات یا دعوت به ارتقای اشتراک برای قالب انتخابی
            item {
                if (isPreviewUnlocked) {
                    if (targetDocumentId != null) {
                        Button(
                            onClick = { viewModel.applyTemplateToDocument(targetDocumentId, previewTemplate) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("templates_apply_button"),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Text("اعمال قالب «${previewTemplate.nameFa}» روی سند")
                        }
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFFFFBEB),
                        border = BorderStroke(1.5.dp, Color(0xFFD97706))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Lock,
                                    contentDescription = null,
                                    tint = Color(0xFFB45309)
                                )
                                Text(
                                    text = if (previewTemplate.tier == TemplateTier.YEARLY) {
                                        "قالب «${previewTemplate.nameFa}» اختصاصی اشتراک سالانه است"
                                    } else {
                                        "قالب «${previewTemplate.nameFa}» نیازمند اشتراک ماهانه یا سالانه است"
                                    },
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF92400E)
                                )
                            }
                            Text(
                                text = if (previewTemplate.tier == TemplateTier.YEARLY) {
                                    "با فعال‌سازی اشتراک سالانه (۵ دلار با ۳۸٪ تخفیف)، این قالب تشریفاتی و هر ۷ قالب دیگر به‌صورت نامحدود برای یک سال کامل آزاد می‌شوند."
                                } else {
                                    "همین حالا می‌توانید نمای واقعی سند خود را در این قالب ببینید و با تهیه اشتراک ماهانه (۰.۶۷ دلار) یا سالانه (۵ دلار) از آن برای صدور و خروجی PDF استفاده کنید."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF78350F)
                            )
                            Button(
                                onClick = onUpgradeSubscriptionClick,
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("templates_unlock_upgrade_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Outlined.WorkspacePremium, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (previewTemplate.tier == TemplateTier.YEARLY) {
                                        "ارتقا به اشتراک سالانه (۵ دلار) و فعال‌سازی"
                                    } else {
                                        "ارتقای اشتراک و فعال‌سازی این قالب"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // پیش‌نمایش زنده کامل سند با قالب انتخابی
            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "پیش‌نمایش زنده: «${previewTemplate.nameFa}»",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        if (!isPreviewUnlocked) {
                            Text(
                                text = "حالت نمایش آزمایشی • برای چاپ و اعمال روی فاکتور اشتراک را فعال کنید",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFB45309)
                            )
                        }
                    }

                    if (isPreviewUnlocked) {
                        OutlinedButton(
                            onClick = {
                                AndroidDocumentPdfExporter.exportDocumentToPdf(
                                    context = context,
                                    document = targetOrLayoutDoc,
                                    store = state.storeProfile,
                                    template = previewTemplate,
                                    onError = { err ->
                                        coroutineScope.launch { snackbarHostState.showSnackbar(err) }
                                    }
                                )
                            },
                            modifier = Modifier.testTag("templates_export_pdf_button")
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("خروجی PDF")
                        }
                    } else {
                        OutlinedButton(
                            onClick = onUpgradeSubscriptionClick,
                            modifier = Modifier.testTag("templates_preview_locked_pdf_button")
                        ) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("قفل • خرید اشتراک")
                        }
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                DocumentRenderPreview(
                    document = targetOrLayoutDoc,
                    store = state.storeProfile,
                    template = previewTemplate
                )
            }
        }
    }
}

@Composable
private fun TemplateSelectionCard(
    template: DocumentTemplate,
    isSelected: Boolean,
    isUnlocked: Boolean,
    onClick: () -> Unit
) {
    val primaryColor = Color(template.primaryHex)
    val accentColor = Color(template.accentHex)

    val (tierLabel, tierBg, tierFg) = when (template.tier) {
        TemplateTier.FREE -> Triple("رایگان", Color(0xFFECFDF5), Color(0xFF065F46))
        TemplateTier.MONTHLY -> Triple("اشتراک ماهانه", Color(0xFFEFF6FF), Color(0xFF1D4ED8))
        TemplateTier.YEARLY -> Triple("اختصاصی سالانه", Color(0xFFFEF3C7), Color(0xFF92400E))
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag("template_card_${template.id}"),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // مینیاتور ساختاری واقعی از چیدمان قالب
            TemplateMiniThumbnail(
                template = template,
                primaryColor = primaryColor,
                accentColor = accentColor
            )

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = template.nameFa,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = tierBg
                    ) {
                        Text(
                            text = tierLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = tierFg,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                    if (template.badgeTagFa.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = template.badgeTagFa,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Text(
                    text = template.descriptionFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = when {
                        isSelected -> Icons.Outlined.CheckCircle
                        isUnlocked -> Icons.Outlined.LockOpen
                        else -> Icons.Outlined.Lock
                    },
                    contentDescription = if (isUnlocked) "قابل استفاده" else "نیازمند اشتراک",
                    tint = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        isUnlocked -> EmeraldSuccess
                        else -> Color(0xFFB45309)
                    },
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = when {
                        isSelected -> "نمایش"
                        isUnlocked -> "فعال"
                        else -> "قفل"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = when {
                        isSelected -> MaterialTheme.colorScheme.primary
                        isUnlocked -> EmeraldSuccess
                        else -> Color(0xFFB45309)
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TemplateMiniThumbnail(
    template: DocumentTemplate,
    primaryColor: Color,
    accentColor: Color
) {
    val style = template.layoutStyle
    val hasDoubleFrame = style == TemplateLayoutStyle.OFFICIAL_LEDGER ||
        style == TemplateLayoutStyle.ROYAL_GOLD_FRAME ||
        style == TemplateLayoutStyle.IMPERIAL_CERTIFICATE
    val isTwin = style == TemplateLayoutStyle.EXECUTIVE_SPLIT ||
        style == TemplateLayoutStyle.DIPLOMATIC_BORDER ||
        style == TemplateLayoutStyle.IMPERIAL_CERTIFICATE

    Box(
        modifier = Modifier
            .size(width = 52.dp, height = 66.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .border(
                width = if (hasDoubleFrame) 2.dp else 1.dp,
                color = if (hasDoubleFrame) accentColor else primaryColor.copy(alpha = 0.45f),
                shape = RoundedCornerShape(8.dp)
            )
            .padding(3.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            // مینیاتور سربرگ
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(if (style == TemplateLayoutStyle.OFFICIAL_LEDGER || style == TemplateLayoutStyle.IMPERIAL_CERTIFICATE) 18.dp else 14.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(
                        if (template.isDarkHeader) {
                            Brush.horizontalGradient(listOf(primaryColor, primaryColor.copy(alpha = 0.85f)))
                        } else {
                            Brush.horizontalGradient(listOf(accentColor, Color.White))
                        }
                    )
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = 3.dp)
                        .size(width = 12.dp, height = 4.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (template.isDarkHeader) accentColor else primaryColor)
                )
            }

            // مینیاتور مشخصات دوطرفه یا تک‌ستونه
            if (isTwin) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(primaryColor.copy(alpha = 0.14f))
                    )
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(10.dp)
                            .clip(RoundedCornerShape(2.dp))
                            .background(accentColor.copy(alpha = 0.35f))
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(9.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color(0xFFF1F5F9))
                )
            }

            // خطوط مینیاتور جدول
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(primaryColor.copy(alpha = 0.25f))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color(0xFFE2E8F0))
            )
            Box(
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .height(4.dp)
                    .background(Color(0xFFE2E8F0))
            )

            Spacer(modifier = Modifier.weight(1f))

            // نوار پایینی پلاک مبلغ
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(
                        if (template.category == com.example.domain.model.TemplateCategory.LUXURY) primaryColor
                        else primaryColor.copy(alpha = 0.2f)
                    )
            )
        }
    }
}
