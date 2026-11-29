package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material3.Button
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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
import com.example.ui.components.DocumentRenderPreview
import com.example.ui.components.QuoteProTopBar
import com.example.ui.viewmodel.DocumentsViewModel
import kotlinx.coroutines.launch

/**
 * صفحه ۹: گالری قالب‌های رسمی و تجاری فاکتور و پیش‌فاکتور.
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
                fullName = "نام مشتری / خریدار",
                phone = "۰۹۱۲۰۰۰۰۰۰۰"
            ),
            issueDateShamsi = ShamsiDateUtils.today(),
            validityDays = state.storeProfile.defaultValidityDays,
            items = listOf(
                DocumentLineItem(
                    id = "li_preview_1",
                    title = "شرح کالا یا خدمت اول",
                    unit = "عدد",
                    quantity = 1.0,
                    unitPrice = 1_000_000L
                )
            ),
            taxPercent = state.storeProfile.defaultTaxPercent,
            notes = ""
        )
    }

    var previewTemplate by remember(state.templates, targetOrLayoutDoc) {
        mutableStateOf(
            state.templates.firstOrNull { it.id == targetOrLayoutDoc.templateId }
                ?: state.templates.first()
        )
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
                title = "قالب‌های فاکتور",
                subtitle = if (targetDocumentId != null) "اعمال قالب روی سند" else "انتخاب و بررسی قالب‌های رسمی و تشریفاتی",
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
            item {
                Text(
                    text = "قالب مورد نظر را انتخاب کنید:",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            items(state.templates, key = { it.id }) { template ->
                TemplateSelectionCard(
                    template = template,
                    isSelected = previewTemplate.id == template.id,
                    onClick = { previewTemplate = template }
                )
            }

            if (targetDocumentId != null) {
                item {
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
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "نمایش ساختار قالب «${previewTemplate.nameFa}»",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f)
                    )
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
    onClick: () -> Unit
) {
    val primaryColor = Color(template.primaryHex)
    val accentColor = Color(template.accentHex)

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
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(primaryColor),
                contentAlignment = Alignment.BottomEnd
            ) {
                Box(
                    modifier = Modifier
                        .padding(6.dp)
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }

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
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant
                    ) {
                        Text(
                            text = template.category.labelFa,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Text(
                    text = template.descriptionFa,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.width(8.dp))

            if (isSelected) {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = "انتخاب‌شده",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
