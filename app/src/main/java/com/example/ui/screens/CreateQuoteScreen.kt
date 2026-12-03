package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonSearch
import androidx.compose.material.icons.outlined.Remove
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.NumericFormatUtils
import com.example.core.util.ShamsiDateUtils
import com.example.core.util.ThousandSeparatorVisualTransformation
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.DocumentType
import com.example.domain.model.SubscriptionPlan
import com.example.ui.components.KeyValueRow
import com.example.ui.components.QuoteProTopBar
import com.example.ui.components.SignaturePadDialog
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.theme.RoyalBlue
import com.example.ui.viewmodel.CreateQuoteEvent
import com.example.ui.viewmodel.CreateQuoteViewModel

/**
 * صفحه ۶: ساخت پیش‌فاکتور و فاکتور جدید با تاریخ شمسی، محاسبه خودکار و پیش‌نمایش سند.
 */
@Composable
fun CreateQuoteScreen(
    viewModel: CreateQuoteViewModel,
    onBackClick: () -> Unit,
    onDocumentCreated: (String) -> Unit,
    onUpgradeSubscriptionClick: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val draft = state.draft
    val totals = draft.totals
    val snackbarHostState = remember { SnackbarHostState() }

    var showCustomerPicker by remember { mutableStateOf(false) }
    var showCatalogPicker by remember { mutableStateOf(false) }
    var showCustomItemDialog by remember { mutableStateOf(false) }
    var editingLineItem by remember { mutableStateOf<DocumentLineItem?>(null) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var showPreviewDialog by remember { mutableStateOf(false) }
    var showAiPromptDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is CreateQuoteEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is CreateQuoteEvent.DocumentSaved -> onDocumentCreated(event.documentId)
            }
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            QuoteProTopBar(
                title = "صدور سند جدید",
                subtitle = draft.documentNumber,
                onBackClick = onBackClick,
                useNavyStyle = true,
                actions = {
                    IconButton(
                        onClick = { showPreviewDialog = true },
                        modifier = Modifier.testTag("create_quote_preview_action")
                    ) {
                        Icon(Icons.Outlined.Visibility, contentDescription = "پیش‌نمایش سند")
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // ۱. نوع سند و مشخصات شناسه‌ای
            SectionCard(title = "مشخصات پایه و تاریخ شمسی") {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = draft.type == DocumentType.PROFORMA,
                        onClick = { viewModel.setDocumentType(DocumentType.PROFORMA) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2)
                    ) { Text("پیش‌فاکتور") }
                    SegmentedButton(
                        selected = draft.type == DocumentType.INVOICE,
                        onClick = { viewModel.setDocumentType(DocumentType.INVOICE) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2)
                    ) { Text("فاکتور فروش") }
                }

                OutlinedTextField(
                    value = draft.documentNumber,
                    onValueChange = viewModel::setDocumentNumber,
                    label = { Text("شماره یکتای سند") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // انتخاب تاریخ شمسی
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("تاریخ صدور شمسی", style = MaterialTheme.typography.labelMedium)
                        Text(
                            text = draft.issueDateShamsi.toReadableString(),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedButton(onClick = { viewModel.shiftIssueDateDays(-1) }) { Text("-۱ روز") }
                        OutlinedButton(onClick = viewModel::resetIssueDateToToday) { Text("امروز") }
                        OutlinedButton(onClick = { viewModel.shiftIssueDateDays(1) }) { Text("+۱ روز") }
                    }
                }

                // مدت اعتبار پیش‌فاکتور
                Text(
                    text = "مدت اعتبار: ${ShamsiDateUtils.toPersianDigits(draft.validityDays.toString())} روز (تا ${
                        ShamsiDateUtils.addDays(draft.issueDateShamsi, draft.validityDays).toNumericString()
                    })",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(3, 7, 15, 30).forEach { days ->
                        FilterChip(
                            selected = draft.validityDays == days,
                            onClick = { viewModel.setValidityDays(days) },
                            label = { Text("${ShamsiDateUtils.toPersianDigits(days.toString())} روز") }
                        )
                    }
                }
            }

            // ۲. انتخاب یا تایپ دستی مشتری
            SectionCard(title = "مشتری / خریدار") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "انتخاب از فهرست یا تایپ مستقیم مشخصات",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedButton(
                        onClick = { showCustomerPicker = true },
                        modifier = Modifier.testTag("create_quote_pick_customer")
                    ) {
                        Icon(Icons.Outlined.PersonSearch, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("از فهرست مشتریان")
                    }
                }
                OutlinedTextField(
                    value = draft.customerNameInput,
                    onValueChange = { viewModel.updateManualCustomer(name = it) },
                    label = { Text("نام مشتری / خریدار *") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_quote_customer_name_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = draft.customerCompanyInput,
                        onValueChange = { viewModel.updateManualCustomer(company = it) },
                        label = { Text("شرکت (اختیاری)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draft.customerPhoneInput,
                        onValueChange = { viewModel.updateManualCustomer(phone = it) },
                        label = { Text("شماره تماس") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // ۳. اقلام کالا و خدمات
            SectionCard(title = "اقلام کالا و خدمات") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { showCatalogPicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("create_quote_add_catalog_item")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("از کاتالوگ")
                    }
                    OutlinedButton(
                        onClick = { showCustomItemDialog = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("create_quote_add_custom_item")
                    ) {
                        Text("آیتم دلخواه")
                    }
                }

                OutlinedButton(
                    onClick = { showAiPromptDialog = true },
                    enabled = !state.isGeneratingAi,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_quote_ai_draft_button")
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (state.isGeneratingAi) "در حال تکمیل پیش‌فاکتور با هوش مصنوعی..."
                        else "تکمیل هوشمند اقلام با هوش مصنوعی"
                    )
                }

                if (state.isGeneratingAi) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }

                // تایپ سریع کالا یا خدمت دلخواه با قالب‌بندی ۳ رقمی قیمت
                var quickTitle by remember { mutableStateOf("") }
                var quickPrice by remember { mutableStateOf("") }
                val commaTransformation = remember { ThousandSeparatorVisualTransformation() }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = quickTitle,
                        onValueChange = { quickTitle = it },
                        label = { Text("تایپ سریع نام کالا یا خدمت") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("create_quote_quick_item_title")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = quickPrice,
                            onValueChange = { quickPrice = NumericFormatUtils.sanitizeDigits(it) },
                            label = { Text("قیمت واحد (تومان)") },
                            placeholder = { Text("1,000,000") },
                            singleLine = true,
                            visualTransformation = commaTransformation,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("create_quote_quick_item_price")
                        )
                        Button(
                            onClick = {
                                val cleanTitle = quickTitle.trim()
                                val p = NumericFormatUtils.parseLong(quickPrice)
                                if (cleanTitle.isNotEmpty()) {
                                    viewModel.addCustomLineItem(cleanTitle, "عدد", 1.0, p, 0L)
                                    quickTitle = ""
                                    quickPrice = ""
                                }
                            },
                            enabled = quickTitle.isNotBlank(),
                            modifier = Modifier
                                .height(54.dp)
                                .testTag("create_quote_quick_item_add")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = "افزودن ردیف تایپ‌شده")
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("افزودن")
                        }
                    }
                }

                if (draft.items.isEmpty()) {
                    Text(
                        text = "هنوز کالا یا خدمتی اضافه نشده است.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        draft.items.forEach { item ->
                            LineItemRowCard(
                                item = item,
                                onDecrease = { viewModel.updateLineQuantity(item.id, item.quantity - 1.0) },
                                onIncrease = { viewModel.updateLineQuantity(item.id, item.quantity + 1.0) },
                                onEdit = { editingLineItem = item },
                                onRemove = { viewModel.removeLineItem(item.id) }
                            )
                        }
                    }
                }
            }

            // ۴. تخفیف، مالیات قابل تنظیم و هزینه جانبی
            SectionCard(title = "تخفیف، مالیات و هزینه جانبی") {
                val moneyTransformation = remember { ThousandSeparatorVisualTransformation() }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = draft.invoiceDiscountInput,
                        onValueChange = { viewModel.setInvoiceDiscountInput(NumericFormatUtils.sanitizeDigits(it)) },
                        label = { Text("تخفیف کل") },
                        placeholder = { Text("0") },
                        singleLine = true,
                        visualTransformation = moneyTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = draft.extraFeeInput,
                        onValueChange = { viewModel.setExtraFeeInput(NumericFormatUtils.sanitizeDigits(it)) },
                        label = { Text("هزینه جانبی") },
                        placeholder = { Text("0") },
                        singleLine = true,
                        visualTransformation = moneyTransformation,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = draft.taxPercentInput,
                    onValueChange = viewModel::setTaxPercentInput,
                    label = { Text("درصد مالیات قابل تنظیم") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("0" to "بدون مالیات", "9" to "۹٪ استاندارد", "10" to "۱۰٪").forEach { (pct, label) ->
                        FilterChip(
                            selected = draft.taxPercentInput == pct,
                            onClick = { viewModel.setTaxPercentInput(pct) },
                            label = { Text(label) }
                        )
                    }
                }

                OutlinedTextField(
                    value = draft.notes,
                    onValueChange = viewModel::setNotes,
                    label = { Text("توضیحات") },
                    placeholder = { Text("توضیحات دلخواه خود را وارد کنید...") },
                    minLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // ۵. قالب سند، لوگو، مهر و امضای مشتری
            SectionCard(title = "ظاهر سند، مهر و امضا") {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.templates.forEach { tpl ->
                        val unlocked = tpl.tier.isUnlockedFor(state.subscriptionState.activePlan, state.isAdmin)
                        FilterChip(
                            selected = draft.selectedTemplateId == tpl.id,
                            onClick = { viewModel.selectTemplate(tpl) },
                            leadingIcon = if (!unlocked) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Lock,
                                        contentDescription = "نیازمند ${tpl.tier.labelFa}",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    if (unlocked) tpl.nameFa
                                    else "${tpl.nameFa} (${tpl.tier.labelFa})"
                                )
                            }
                        )
                    }
                }
                if (state.templates.any { !it.tier.isUnlockedFor(state.subscriptionState.activePlan, state.isAdmin) }) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "برای باز شدن قالب‌های قفل‌دار اشتراک خود را ارتقا دهید.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onUpgradeSubscriptionClick) {
                            Text("مشاهده اشتراک‌ها")
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("درج لوگوی فروشگاه در سربرگ", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = draft.includeLogo, onCheckedChange = viewModel::setIncludeLogo)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("درج مهر رسمی فروشگاه در پایین سند", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = draft.includeStamp, onCheckedChange = viewModel::setIncludeStamp)
                }

                OutlinedButton(
                    onClick = { showSignaturePad = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("create_quote_signature_button")
                ) {
                    Icon(Icons.Outlined.Draw, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (draft.signatureStrokes.isNotEmpty()) "امضای مشتری ثبت شد (ویرایش)"
                        else "ثبت امضای مشتری با انگشت روی صفحه"
                    )
                }
            }

            // ۶. جمع‌بندی مالی زنده
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.25f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp)
                ) {
                    Text(
                        text = "خلاصه محاسبه خودکار",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow("جمع اقلام", ShamsiDateUtils.formatToman(totals.subtotalAfterLineDiscounts))
                    if (totals.invoiceDiscountAmount > 0L) {
                        KeyValueRow(
                            "تخفیف کل",
                            "- ${ShamsiDateUtils.formatToman(totals.invoiceDiscountAmount)}",
                            valueColor = EmeraldSuccess
                        )
                    }
                    KeyValueRow("مالیات", ShamsiDateUtils.formatToman(totals.taxAmount))
                    if (totals.extraFee > 0L) {
                        KeyValueRow("هزینه جانبی", ShamsiDateUtils.formatToman(totals.extraFee))
                    }
                    HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                    KeyValueRow(
                        label = "مبلغ نهایی قابل پرداخت",
                        value = ShamsiDateUtils.formatToman(totals.grandTotal),
                        valueColor = RoyalBlue,
                        isBold = true
                    )
                }
            }

            // ۷. دکمه‌های پیش‌نمایش و ثبت سند
            OutlinedButton(
                onClick = { showPreviewDialog = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp)
                    .testTag("create_quote_preview_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Outlined.Visibility, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("نمایش پیش‌نمایش سند")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { viewModel.saveDocument(finalize = false) },
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("create_quote_save_draft_button"),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(Icons.Outlined.Save, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("پیش‌نویس")
                }

                Button(
                    onClick = { viewModel.saveDocument(finalize = true) },
                    modifier = Modifier
                        .weight(1.35f)
                        .height(52.dp)
                        .testTag("create_quote_finalize_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalBlue)
                ) {
                    Icon(Icons.Outlined.TaskAlt, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("نهایی‌سازی و ثبت")
                }
            }

            if (state.subscriptionState.activePlan == SubscriptionPlan.FREE) {
                Text(
                    text = "در پلن رایگان، ذخیره پیش‌نویس نامحدود است و روزانه ۱ سند قابل نهایی‌سازی است (باقیمانده امروز: ${
                        ShamsiDateUtils.toPersianDigits(state.subscriptionState.remainingDailyQuota.toString())
                    }).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showCustomerPicker) {
        CustomerPickerSheet(
            customers = state.customers,
            selectedCustomerId = draft.selectedCustomer?.id,
            onSelect = viewModel::selectCustomer,
            onDismiss = { showCustomerPicker = false }
        )
    }

    if (showCatalogPicker) {
        CatalogPickerSheet(
            items = state.catalogItems,
            onAddCatalogItem = viewModel::addCatalogItem,
            onAddCustomClick = { showCustomItemDialog = true },
            onDismiss = { showCatalogPicker = false }
        )
    }

    if (showCustomItemDialog) {
        CustomLineItemDialog(
            onDismiss = { showCustomItemDialog = false },
            onAdd = viewModel::addCustomLineItem
        )
    }

    editingLineItem?.let { target ->
        EditLineItemDialog(
            lineItem = target,
            onDismiss = { editingLineItem = null },
            onSave = { title, unit, price, disc ->
                viewModel.updateLineDetails(target.id, price, disc, title, unit)
            }
        )
    }

    if (showSignaturePad) {
        SignaturePadDialog(
            initialSignerName = draft.signerName.ifBlank { draft.resolvedCustomer()?.fullName ?: "" },
            initialStrokes = draft.signatureStrokes,
            onDismiss = { showSignaturePad = false },
            onSaveSignature = { strokes, signerName ->
                viewModel.setSignature(strokes, signerName)
                showSignaturePad = false
            }
        )
    }

    if (showPreviewDialog) {
        val previewDoc = viewModel.buildPreviewDocument()
        if (previewDoc != null) {
            val tpl = state.templates.firstOrNull { it.id == draft.selectedTemplateId } ?: state.templates.first()
            FullDocumentPreviewDialog(
                document = previewDoc,
                store = state.storeProfile,
                template = tpl,
                onDismiss = { showPreviewDialog = false }
            )
        }
    }

    if (showAiPromptDialog) {
        AiQuotePromptDialog(
            isLoading = state.isGeneratingAi,
            onDismiss = { showAiPromptDialog = false },
            onGenerate = { prompt ->
                showAiPromptDialog = false
                viewModel.generateQuoteWithAi(prompt)
            }
        )
    }
}

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            content()
        }
    }
}

@Composable
private fun LineItemRowCard(
    item: DocumentLineItem,
    onDecrease: () -> Unit,
    onIncrease: () -> Unit,
    onEdit: () -> Unit,
    onRemove: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onEdit, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Outlined.Edit, contentDescription = "ویرایش قیمت")
                }
                IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = "حذف ردیف",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDecrease, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Remove, contentDescription = "کاهش تعداد")
                    }
                    val qtyText = if (item.quantity % 1.0 == 0.0) item.quantity.toInt().toString() else item.quantity.toString()
                    Text(
                        text = "${ShamsiDateUtils.toPersianDigits(qtyText)} ${item.unit}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                    IconButton(onClick = onIncrease, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Outlined.Add, contentDescription = "افزایش تعداد")
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "فی: ${ShamsiDateUtils.formatToman(item.unitPrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = ShamsiDateUtils.formatToman(item.lineTotal),
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
