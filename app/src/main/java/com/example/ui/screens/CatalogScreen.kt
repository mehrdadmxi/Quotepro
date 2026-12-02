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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.NumericFormatUtils
import com.example.core.util.ShamsiDateUtils
import com.example.core.util.ThousandSeparatorVisualTransformation
import com.example.domain.model.CatalogItem
import com.example.domain.model.CatalogItemType
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.QuoteProEmptyState
import com.example.ui.components.QuoteProTopBar
import com.example.ui.theme.InfoBlueSoft
import com.example.ui.theme.InfoBlueText
import com.example.ui.viewmodel.CatalogViewModel

/**
 * صفحه ۵: مدیریت کالاها و خدمات قابل درج در پیش‌فاکتور.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CatalogScreen(
    viewModel: CatalogViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    var editingItem by remember { mutableStateOf<CatalogItem?>(null) }
    var showEditorSheet by remember { mutableStateOf(false) }
    var itemToDelete by remember { mutableStateOf<CatalogItem?>(null) }

    Scaffold(
        modifier = modifier,
        topBar = {
            QuoteProTopBar(
                title = "کالاها و خدمات",
                subtitle = "${ShamsiDateUtils.toPersianDigits(state.totalCount.toString())} مورد در کاتالوگ"
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingItem = null
                    showEditorSheet = true
                },
                modifier = Modifier.testTag("catalog_add_fab")
            ) {
                Icon(Icons.Filled.Add, contentDescription = "افزودن کالا یا خدمت")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = viewModel::onSearchQueryChange,
                placeholder = { Text("جستجوی نام کالا، خدمت یا کد SKU...") },
                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("catalog_search_input")
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.selectedTypeFilter == null,
                    onClick = { viewModel.onTypeFilterChange(null) },
                    label = { Text("همه") }
                )
                FilterChip(
                    selected = state.selectedTypeFilter == CatalogItemType.PRODUCT,
                    onClick = { viewModel.onTypeFilterChange(CatalogItemType.PRODUCT) },
                    label = { Text("کالاها") }
                )
                FilterChip(
                    selected = state.selectedTypeFilter == CatalogItemType.SERVICE,
                    onClick = { viewModel.onTypeFilterChange(CatalogItemType.SERVICE) },
                    label = { Text("خدمات") }
                )
            }

            if (state.items.isEmpty()) {
                QuoteProEmptyState(
                    icon = Icons.Outlined.Inventory2,
                    title = "موردی یافت نشد",
                    description = "با دکمه + کالا یا خدمت جدیدی به فهرست فروشگاه اضافه کنید."
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp, top = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(state.items, key = { it.id }) { item ->
                        CatalogItemCard(
                            item = item,
                            onEdit = {
                                editingItem = item
                                showEditorSheet = true
                            },
                            onDelete = { itemToDelete = item }
                        )
                    }
                }
            }
        }
    }

    if (showEditorSheet) {
        CatalogEditorSheet(
            initialItem = editingItem,
            onDismiss = { showEditorSheet = false },
            onSave = { title, sku, unit, rawPrice, type, desc ->
                viewModel.saveCatalogItem(
                    id = editingItem?.id,
                    title = title,
                    sku = sku,
                    unit = unit,
                    unitPrice = viewModel.parsePrice(rawPrice),
                    type = type,
                    description = desc
                )
                showEditorSheet = false
            }
        )
    }

    itemToDelete?.let { target ->
        ConfirmActionDialog(
            title = "حذف کالا/خدمت",
            message = "آیا از حذف «${target.title}» از کاتالوگ مطمئن هستید؟",
            confirmLabel = "حذف",
            isDestructive = true,
            onConfirm = {
                viewModel.deleteCatalogItem(target.id)
                itemToDelete = null
            },
            onDismiss = { itemToDelete = null }
        )
    }
}

@Composable
private fun CatalogItemCard(
    item: CatalogItem,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val isService = item.type == CatalogItemType.SERVICE
    Surface(
        shape = RoundedCornerShape(18.dp),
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
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isService) MaterialTheme.colorScheme.tertiaryContainer else InfoBlueSoft
                ) {
                    Icon(
                        imageVector = if (isService) Icons.Outlined.Build else Icons.Outlined.Inventory2,
                        contentDescription = item.type.labelFa,
                        tint = if (isService) MaterialTheme.colorScheme.onTertiaryContainer else InfoBlueText,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = item.type.labelFa,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (item.sku.isNotBlank()) {
                            Text(
                                text = "• کد ${item.sku}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "• واحد: ${item.unit}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Edit, contentDescription = "ویرایش")
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        Icons.Outlined.Delete,
                        contentDescription = "حذف",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }

            if (item.description.isNotBlank()) {
                Text(
                    text = item.description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                ) {
                    Text(
                        text = "قیمت واحد: ${ShamsiDateUtils.formatToman(item.unitPrice)}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogEditorSheet(
    initialItem: CatalogItem?,
    onDismiss: () -> Unit,
    onSave: (title: String, sku: String, unit: String, rawPrice: String, type: CatalogItemType, desc: String) -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember { mutableStateOf(initialItem?.title ?: "") }
    var sku by remember { mutableStateOf(initialItem?.sku ?: "") }
    var unit by remember { mutableStateOf(initialItem?.unit ?: "عدد") }
    var price by remember { mutableStateOf(initialItem?.unitPrice?.takeIf { it > 0L }?.toString() ?: "") }
    var type by remember { mutableStateOf(initialItem?.type ?: CatalogItemType.PRODUCT) }
    var description by remember { mutableStateOf(initialItem?.description ?: "") }
    var showError by remember { mutableStateOf(false) }
    val moneyTransform = remember { ThousandSeparatorVisualTransformation() }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = if (initialItem == null) "افزودن کالا یا خدمت" else "ویرایش کالا / خدمت",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = type == CatalogItemType.PRODUCT,
                    onClick = { type = CatalogItemType.PRODUCT },
                    shape = SegmentedButtonDefaults.itemShape(0, 2)
                ) { Text("کالا") }
                SegmentedButton(
                    selected = type == CatalogItemType.SERVICE,
                    onClick = { type = CatalogItemType.SERVICE },
                    shape = SegmentedButtonDefaults.itemShape(1, 2)
                ) { Text("خدمت") }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it; showError = false },
                label = { Text("عنوان کالا یا خدمت *") },
                singleLine = true,
                isError = showError && title.isBlank(),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("catalog_editor_title")
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = price,
                    onValueChange = { price = NumericFormatUtils.sanitizeDigits(it); showError = false },
                    label = { Text("قیمت واحد (تومان) *") },
                    placeholder = { Text("1,000,000") },
                    singleLine = true,
                    visualTransformation = moneyTransform,
                    isError = showError && price.isBlank(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("catalog_editor_price")
                )
                OutlinedTextField(
                    value = unit,
                    onValueChange = { unit = it },
                    label = { Text("واحد") },
                    placeholder = { Text("عدد / ساعت / متر") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = sku,
                onValueChange = { sku = it },
                label = { Text("کد کالا / SKU (اختیاری)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("توضیحات فنی") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth()
            )

            if (showError) {
                Text(
                    text = "عنوان و قیمت واحد الزامی است.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onDismiss) { Text("انصراف") }
                Spacer(modifier = Modifier.width(8.dp))
                Button(
                    onClick = {
                        if (title.isBlank() || price.isBlank()) {
                            showError = true
                        } else {
                            onSave(title, sku, unit, price, type, description)
                        }
                    },
                    modifier = Modifier.testTag("catalog_editor_save")
                ) {
                    Text("ذخیره")
                }
            }
            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
