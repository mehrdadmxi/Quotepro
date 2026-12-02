package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.print.AndroidDocumentPdfExporter
import com.example.core.util.NumericFormatUtils
import com.example.core.util.ShamsiDateUtils
import com.example.core.util.ThousandSeparatorVisualTransformation
import com.example.domain.model.CatalogItem
import com.example.domain.model.Customer
import com.example.domain.model.DocumentLineItem
import com.example.domain.model.DocumentTemplate
import com.example.domain.model.QuoteDocument
import com.example.domain.model.StoreProfile
import com.example.ui.components.DocumentRenderPreview

/**
 * پنجره انتخاب مشتری برای پیش‌فاکتور.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomerPickerSheet(
    customers: List<Customer>,
    selectedCustomerId: String?,
    onSelect: (Customer) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(customers, query) {
        val q = query.trim()
        if (q.isEmpty()) customers
        else customers.filter {
            it.fullName.contains(q, true) || it.companyName.contains(q, true) || it.phone.contains(q, true)
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "انتخاب مشتری",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("جستجوی نام یا شرکت...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { customer ->
                    val isSelected = customer.id == selectedCustomerId
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onSelect(customer)
                                onDismiss()
                            },
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = customer.displayTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = customer.phone,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(14.dp))
        }
    }
}

/**
 * پنجره انتخاب چند کالا یا خدمت از کاتالوگ فروشگاه.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogPickerSheet(
    items: List<CatalogItem>,
    onAddCatalogItem: (CatalogItem) -> Unit,
    onAddCustomClick: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var query by remember { mutableStateOf("") }
    val filtered = remember(items, query) {
        val q = query.trim()
        if (q.isEmpty()) items else items.filter { it.title.contains(q, true) || it.sku.contains(q, true) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "افزودن کالا یا خدمت",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                OutlinedButton(onClick = {
                    onDismiss()
                    onAddCustomClick()
                }) {
                    Text("آیتم دلخواه")
                }
            }
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("جستجوی کالا یا خدمت...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(filtered, key = { it.id }) { item ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onAddCatalogItem(item) },
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.title,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "${item.type.labelFa} • ${ShamsiDateUtils.formatToman(item.unitPrice)} / ${item.unit}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            Icon(
                                imageVector = Icons.Outlined.AddCircleOutline,
                                contentDescription = "افزودن",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
            Button(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("اتمام انتخاب")
            }
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

/**
 * پنجره افزودن آیتم دلخواه بدون نیاز به ثبت قبلی در کاتالوگ.
 */
@Composable
fun CustomLineItemDialog(
    onDismiss: () -> Unit,
    onAdd: (title: String, unit: String, qty: Double, unitPrice: Long, discount: Long) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("عدد") }
    var qtyText by remember { mutableStateOf("1") }
    var priceText by remember { mutableStateOf("") }
    var discountText by remember { mutableStateOf("") }
    val moneyTransform = remember { ThousandSeparatorVisualTransformation() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("افزودن ردیف دلخواه") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("شرح کالا یا خدمت") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = qtyText,
                        onValueChange = { qtyText = it },
                        label = { Text("تعداد") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("واحد") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = NumericFormatUtils.sanitizeDigits(it) },
                    label = { Text("قیمت واحد (تومان)") },
                    placeholder = { Text("1,000,000") },
                    singleLine = true,
                    visualTransformation = moneyTransform,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = discountText,
                    onValueChange = { discountText = NumericFormatUtils.sanitizeDigits(it) },
                    label = { Text("تخفیف ردیف (تومان)") },
                    placeholder = { Text("0") },
                    singleLine = true,
                    visualTransformation = moneyTransform,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val qty = ShamsiDateUtils.toEnglishDigits(qtyText).toDoubleOrNull() ?: 1.0
                    val price = NumericFormatUtils.parseLong(priceText)
                    val disc = NumericFormatUtils.parseLong(discountText)
                    if (title.isNotBlank()) {
                        onAdd(title, unit, qty, price, disc)
                        onDismiss()
                    }
                }
            ) { Text("افزودن") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

/**
 * پنجره ویرایش قیمت واحد و تخفیف یک ردیف در پیش‌فاکتور.
 */
@Composable
fun EditLineItemDialog(
    lineItem: DocumentLineItem,
    onDismiss: () -> Unit,
    onSave: (title: String, unit: String, unitPrice: Long, discount: Long) -> Unit
) {
    var titleText by remember { mutableStateOf(lineItem.title) }
    var unitText by remember { mutableStateOf(lineItem.unit) }
    var priceText by remember { mutableStateOf(lineItem.unitPrice.takeIf { it > 0L }?.toString().orEmpty()) }
    var discountText by remember { mutableStateOf(lineItem.lineDiscount.takeIf { it > 0L }?.toString().orEmpty()) }
    val moneyTransform = remember { ThousandSeparatorVisualTransformation() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("ویرایش ردیف کالا / خدمت") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = titleText,
                    onValueChange = { titleText = it },
                    label = { Text("شرح کالا یا خدمت") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = unitText,
                    onValueChange = { unitText = it },
                    label = { Text("واحد") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = priceText,
                    onValueChange = { priceText = NumericFormatUtils.sanitizeDigits(it) },
                    label = { Text("قیمت واحد (تومان)") },
                    placeholder = { Text("1,000,000") },
                    singleLine = true,
                    visualTransformation = moneyTransform,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = discountText,
                    onValueChange = { discountText = NumericFormatUtils.sanitizeDigits(it) },
                    label = { Text("تخفیف این ردیف (تومان)") },
                    placeholder = { Text("0") },
                    singleLine = true,
                    visualTransformation = moneyTransform,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = NumericFormatUtils.parseLong(priceText, lineItem.unitPrice)
                    val d = NumericFormatUtils.parseLong(discountText, 0L)
                    onSave(titleText, unitText, p, d)
                    onDismiss()
                }
            ) { Text("اعمال") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("انصراف") }
        }
    )
}

/**
 * پنجره تمام‌عرض پیش‌نمایش سند پیش از ثبت نهایی.
 */
@Composable
fun FullDocumentPreviewDialog(
    document: QuoteDocument,
    store: StoreProfile,
    template: DocumentTemplate,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var pdfError by remember { mutableStateOf<String?>(null) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "پیش‌نمایش سند (${template.nameFa})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "بستن پیش‌نمایش")
                    }
                }
                DocumentRenderPreview(
                    document = document,
                    store = store,
                    template = template
                )
                pdfError?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("بازگشت به ویرایش")
                    }
                    Button(
                        onClick = {
                            pdfError = null
                            AndroidDocumentPdfExporter.exportDocumentToPdf(
                                context = context,
                                document = document,
                                store = store,
                                template = template,
                                onError = { pdfError = it }
                            )
                        },
                        modifier = Modifier
                            .weight(1.2f)
                            .testTag("preview_export_pdf_button")
                    ) {
                        Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("خروجی PDF / چاپ")
                    }
                }
            }
        }
    }
}

/**
 * پنجره دریافت شرح سفارش برای تکمیل هوشمند اقلام و توضیحات پیش‌فاکتور توسط هوش مصنوعی.
 */
@Composable
fun AiQuotePromptDialog(
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onGenerate: (String) -> Unit
) {
    var prompt by remember { mutableStateOf("") }
    val quickSamples = listOf(
        "تجهیز دفتر کار با ۲ لپ‌تاپ مهندسی، ۱ چاپگر لیزری و نصب شبکه",
        "پکیج پشتیبانی فنی ۳ ماهه سرور و ۵۰ متر کابل‌کشی شبکه",
        "فروش ۳ عدد مانیتور طراحی ۲۷ اینچ همراه با ارسال و نصب"
    )

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        icon = {
            Icon(
                imageVector = Icons.Outlined.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("تکمیل هوشمند پیش‌فاکتور") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "سفارش مشتری را کوتاه توضیح دهید تا ردیف‌های کالا/خدمت، قیمت برآوردی و شرایط پرداخت پیشنهاد شود:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = prompt,
                    onValueChange = { prompt = it },
                    label = { Text("شرح سفارش مشتری") },
                    placeholder = { Text("مثلاً: ۲ دستگاه لپ‌تاپ مهندسی و راه‌اندازی شبکه...") },
                    minLines = 3,
                    enabled = !isLoading,
                    modifier = Modifier.fillMaxWidth()
                )
                Text(
                    text = "نمونه‌های سریع:",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    quickSamples.forEach { sample ->
                        FilterChip(
                            selected = prompt == sample,
                            onClick = { if (!isLoading) prompt = sample },
                            label = {
                                Text(
                                    text = sample,
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        )
                    }
                }
                if (isLoading) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.width(20.dp).height(20.dp), strokeWidth = 2.dp)
                        Text("در حال دریافت پیشنهاد هوشمند...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isLoading && prompt.trim().length >= 3,
                onClick = { onGenerate(prompt.trim()) }
            ) {
                Text("تولید اقلام")
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isLoading,
                onClick = onDismiss
            ) {
                Text("انصراف")
            }
        }
    )
}

