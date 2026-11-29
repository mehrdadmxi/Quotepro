package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.util.ShamsiDateUtils
import com.example.ui.components.QuoteProTopBar
import com.example.ui.components.StoreLogoView
import com.example.ui.components.StoreStampView
import com.example.ui.viewmodel.StoreProfileViewModel
import kotlinx.coroutines.launch

/**
 * صفحه ۳: مدیریت اطلاعات فروشگاه، افزودن لوگو و بارگذاری مهر PNG.
 */
@Composable
fun StoreProfileScreen(
    viewModel: StoreProfileViewModel,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val savedStore by viewModel.storeProfile.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var storeName by remember(savedStore) { mutableStateOf(savedStore.storeName) }
    var ownerName by remember(savedStore) { mutableStateOf(savedStore.ownerName) }
    var phone by remember(savedStore) { mutableStateOf(savedStore.phone) }
    var mobile by remember(savedStore) { mutableStateOf(savedStore.mobile) }
    var economicCode by remember(savedStore) { mutableStateOf(savedStore.economicCode) }
    var nationalId by remember(savedStore) { mutableStateOf(savedStore.nationalId) }
    var postalCode by remember(savedStore) { mutableStateOf(savedStore.postalCode) }
    var address by remember(savedStore) { mutableStateOf(savedStore.address) }
    var logoUri by remember(savedStore) { mutableStateOf(savedStore.logoUri) }
    var useSampleLogo by remember(savedStore) { mutableStateOf(savedStore.useSampleLogo) }
    var stampUri by remember(savedStore) { mutableStateOf(savedStore.stampUri) }
    var useBuiltInStamp by remember(savedStore) { mutableStateOf(savedStore.useBuiltInStamp) }
    var taxPercentInput by remember(savedStore) {
        mutableStateOf(
            if (savedStore.defaultTaxPercent % 1.0 == 0.0) savedStore.defaultTaxPercent.toInt().toString()
            else savedStore.defaultTaxPercent.toString()
        )
    }
    var validityDaysInput by remember(savedStore) { mutableStateOf(savedStore.defaultValidityDays.toString()) }
    var defaultNotes by remember(savedStore) { mutableStateOf(savedStore.defaultNotes) }

    // انتخاب لوگوی فروشگاه با Android Photo Picker بدون نیاز به مجوز فضای ذخیره‌سازی
    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            logoUri = uri.toString()
            useSampleLogo = false
            scope.launch { snackbarHostState.showSnackbar("لوگوی فروشگاه انتخاب شد. برای ثبت نهایی دکمه ذخیره را بزنید.") }
        }
    }

    // انتخاب تصویر مهر فروشگاه با فرمت ترجیحی PNG
    val stampPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mimeType = context.contentResolver.getType(uri)
            stampUri = uri.toString()
            useBuiltInStamp = false
            val msg = if (mimeType == "image/png") {
                "تصویر مهر PNG با پس‌زمینه شفاف با موفقیت انتخاب شد."
            } else {
                "تصویر مهر انتخاب شد. برای نمایش بهتر روی فاکتور، فایل PNG بدون پس‌زمینه پیشنهاد می‌شود."
            }
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }
    }

    val previewStore = savedStore.copy(
        storeName = storeName.ifBlank { "نام فروشگاه" },
        ownerName = ownerName,
        logoUri = logoUri,
        useSampleLogo = useSampleLogo,
        stampUri = stampUri,
        useBuiltInStamp = useBuiltInStamp
    )

    Scaffold(
        modifier = modifier,
        topBar = {
            QuoteProTopBar(
                title = "اطلاعات فروشگاه",
                subtitle = "هویت بصری، لوگو و مهر رسمی اسناد",
                onBackClick = onBackClick,
                useNavyStyle = true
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
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // بخش ۱: لوگوی فروشگاه
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "لوگوی فروشگاه",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        StoreLogoView(store = previewStore, size = 72.dp)
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    logoPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("store_pick_logo_button")
                            ) {
                                Icon(Icons.Outlined.Image, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("انتخاب لوگو از گالری")
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("استفاده از لوگوی نمونه", style = MaterialTheme.typography.bodySmall)
                                Switch(
                                    checked = useSampleLogo && logoUri == null,
                                    onCheckedChange = { checked ->
                                        useSampleLogo = checked
                                        if (checked) logoUri = null
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // بخش ۲: مهر فروشگاه با فرمت PNG
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "مهر رسمی فروشگاه (فرمت PNG)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            StoreStampView(
                                store = previewStore,
                                size = 90.dp,
                                modifier = Modifier.padding(6.dp)
                            )
                        }
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    stampPicker.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.testTag("store_pick_stamp_button")
                            ) {
                                Icon(Icons.Outlined.Verified, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("بارگذاری تصویر مهر PNG")
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("مهر آماده داخلی", style = MaterialTheme.typography.bodySmall)
                                Switch(
                                    checked = useBuiltInStamp && stampUri == null,
                                    onCheckedChange = { checked ->
                                        useBuiltInStamp = checked
                                        if (checked) stampUri = null
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // بخش ۳: مشخصات ثبتی و تماس
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "مشخصات کسب‌وکار",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text("نام فروشگاه یا شرکت") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("store_name_input")
                    )
                    OutlinedTextField(
                        value = ownerName,
                        onValueChange = { ownerName = it },
                        label = { Text("نام مدیر یا فروشنده") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text("تلفن ثابت") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = mobile,
                            onValueChange = { mobile = it },
                            label = { Text("شماره همراه") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = economicCode,
                            onValueChange = { economicCode = it },
                            label = { Text("کد اقتصادی") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = nationalId,
                            onValueChange = { nationalId = it },
                            label = { Text("شناسه / کد ملی") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = postalCode,
                        onValueChange = { postalCode = it },
                        label = { Text("کد پستی") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it },
                        label = { Text("نشانی کامل فروشگاه") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // بخش ۴: تنظیمات پیش‌فرض اسناد
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "مقادیر پیش‌فرض پیش‌فاکتور",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = taxPercentInput,
                            onValueChange = { taxPercentInput = it },
                            label = { Text("درصد مالیات پیش‌فرض") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = validityDaysInput,
                            onValueChange = { validityDaysInput = it },
                            label = { Text("اعتبار پیش‌فرض (روز)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = defaultNotes,
                        onValueChange = { defaultNotes = it },
                        label = { Text("توضیحات پیش‌فرض پایین سند") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Button(
                onClick = {
                    val tax = ShamsiDateUtils.toEnglishDigits(taxPercentInput).toDoubleOrNull() ?: 9.0
                    val days = ShamsiDateUtils.toEnglishDigits(validityDaysInput).toIntOrNull() ?: 7
                    viewModel.saveStoreProfile(
                        savedStore.copy(
                            storeName = storeName.trim().ifBlank { savedStore.storeName },
                            ownerName = ownerName.trim(),
                            phone = phone.trim(),
                            mobile = mobile.trim(),
                            economicCode = economicCode.trim(),
                            nationalId = nationalId.trim(),
                            postalCode = postalCode.trim(),
                            address = address.trim(),
                            logoUri = logoUri,
                            useSampleLogo = useSampleLogo,
                            stampUri = stampUri,
                            useBuiltInStamp = useBuiltInStamp,
                            defaultTaxPercent = tax.coerceIn(0.0, 100.0),
                            defaultValidityDays = days.coerceIn(1, 365),
                            defaultNotes = defaultNotes.trim()
                        )
                    )
                    scope.launch {
                        snackbarHostState.showSnackbar("اطلاعات فروشگاه با موفقیت ذخیره شد.")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("store_save_button"),
                shape = RoundedCornerShape(16.dp)
            ) {
                Icon(Icons.Outlined.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("ذخیره اطلاعات فروشگاه", style = MaterialTheme.typography.titleMedium)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}
