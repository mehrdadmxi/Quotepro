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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Draw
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
import androidx.compose.material3.TextButton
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
import com.example.ui.components.SellerSignatureView
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.StoreLogoView
import com.example.ui.components.StoreStampView
import com.example.ui.viewmodel.StoreProfileViewModel
import kotlinx.coroutines.launch

/**
 * صفحه ۳: پنل فروشگاه برای ثبت نام صنف، لوگو، مهر PNG و امضای فروشنده.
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
    var guildName by remember(savedStore) { mutableStateOf(savedStore.guildName) }
    var ownerName by remember(savedStore) { mutableStateOf(savedStore.ownerName) }
    var phone by remember(savedStore) { mutableStateOf(savedStore.phone) }
    var mobile by remember(savedStore) { mutableStateOf(savedStore.mobile) }
    var economicCode by remember(savedStore) { mutableStateOf(savedStore.economicCode) }
    var nationalId by remember(savedStore) { mutableStateOf(savedStore.nationalId) }
    var postalCode by remember(savedStore) { mutableStateOf(savedStore.postalCode) }
    var address by remember(savedStore) { mutableStateOf(savedStore.address) }
    var logoUri by remember(savedStore) { mutableStateOf(savedStore.logoUri) }
    var stampUri by remember(savedStore) { mutableStateOf(savedStore.stampUri) }
    var useBuiltInStamp by remember(savedStore) { mutableStateOf(savedStore.useBuiltInStamp) }
    var sellerSignatureUri by remember(savedStore) { mutableStateOf(savedStore.sellerSignatureUri) }
    var sellerSignatureStrokes by remember(savedStore) { mutableStateOf(savedStore.sellerSignatureStrokes) }
    var showSellerSignaturePad by remember { mutableStateOf(false) }

    var taxPercentInput by remember(savedStore) {
        mutableStateOf(
            if (savedStore.defaultTaxPercent % 1.0 == 0.0) savedStore.defaultTaxPercent.toInt().toString()
            else savedStore.defaultTaxPercent.toString()
        )
    }
    var validityDaysInput by remember(savedStore) { mutableStateOf(savedStore.defaultValidityDays.toString()) }
    var defaultNotes by remember(savedStore) { mutableStateOf(savedStore.defaultNotes) }

    val logoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            logoUri = uri.toString()
            scope.launch { snackbarHostState.showSnackbar("لوگو انتخاب شد. دکمه ذخیره را بزنید.") }
        }
    }

    val stampPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val mimeType = context.contentResolver.getType(uri)
            stampUri = uri.toString()
            useBuiltInStamp = false
            val msg = if (mimeType == "image/png") {
                "تصویر مهر PNG انتخاب شد. دکمه ذخیره را بزنید."
            } else {
                "تصویر مهر انتخاب شد (فرمت PNG بدون پس‌زمینه پیشنهاد می‌شود)."
            }
            scope.launch { snackbarHostState.showSnackbar(msg) }
        }
    }

    val sellerSignaturePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            sellerSignatureUri = uri.toString()
            sellerSignatureStrokes = emptyList()
            scope.launch { snackbarHostState.showSnackbar("تصویر امضای فروشنده انتخاب شد. دکمه ذخیره را بزنید.") }
        }
    }

    val previewStore = savedStore.copy(
        storeName = storeName.ifBlank { "نام فروشگاه" },
        guildName = guildName,
        ownerName = ownerName,
        logoUri = logoUri,
        stampUri = stampUri,
        useBuiltInStamp = useBuiltInStamp,
        sellerSignatureUri = sellerSignatureUri,
        sellerSignatureStrokes = sellerSignatureStrokes
    )

    Scaffold(
        modifier = modifier,
        topBar = {
            QuoteProTopBar(
                title = "پنل فروشگاه و برند",
                subtitle = "نام صنف، لوگو، مهر و امضای فروشنده",
                onBackClick = onBackClick,
                useNavyStyle = false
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
            // بخش ۱: لوگوی فروشگاه
            Surface(
                shape = RoundedCornerShape(16.dp),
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
                            verticalArrangement = Arrangement.spacedBy(6.dp)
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
                            if (!logoUri.isNullOrBlank()) {
                                TextButton(onClick = { logoUri = null }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("حذف لوگو")
                                }
                            }
                        }
                    }
                }
            }

            // بخش ۲: مهر فروشگاه
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "مهر فروشگاه (PNG)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            StoreStampView(
                                store = previewStore,
                                size = 86.dp,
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
                                Text("آپلود تصویر مهر PNG")
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("ساخت مهر خودکار از نام صنف و فروشگاه", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = useBuiltInStamp && stampUri == null,
                                    onCheckedChange = { checked ->
                                        useBuiltInStamp = checked
                                        if (checked) stampUri = null
                                    }
                                )
                            }
                            if (!stampUri.isNullOrBlank()) {
                                TextButton(onClick = { stampUri = null }) {
                                    Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("حذف تصویر مهر")
                                }
                            }
                        }
                    }
                }
            }

            // بخش ۳: امضای فروشنده / مدیر
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "امضای فروشنده / مدیر",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        SellerSignatureView(
                            store = previewStore,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { showSellerSignaturePad = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("store_draw_signature_button")
                        ) {
                            Icon(Icons.Outlined.Draw, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("رسم امضا")
                        }
                        OutlinedButton(
                            onClick = {
                                sellerSignaturePicker.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("store_pick_signature_button")
                        ) {
                            Icon(Icons.Outlined.Image, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("آپلود امضا")
                        }
                    }
                    if (previewStore.hasSellerSignature) {
                        TextButton(
                            onClick = {
                                sellerSignatureUri = null
                                sellerSignatureStrokes = emptyList()
                            }
                        ) {
                            Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("حذف امضای فروشنده")
                        }
                    }
                }
            }

            // بخش ۴: مشخصات صنفی، ثبتی و تماس
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "مشخصات صنفی و کسب‌وکار",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    OutlinedTextField(
                        value = storeName,
                        onValueChange = { storeName = it },
                        label = { Text("نام فروشگاه یا شرکت *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("store_name_input")
                    )
                    OutlinedTextField(
                        value = guildName,
                        onValueChange = { guildName = it },
                        label = { Text("نام صنف / رسته شغلی") },
                        placeholder = { Text("مثلاً لوازم خانگی، تجهیزات شبکه، پوشاک...") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("store_guild_input")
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
                        label = { Text("نشانی کامل") },
                        minLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // بخش ۵: تنظیمات پیش‌فرض اسناد
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "تنظیمات پیش‌فرض اسناد",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = taxPercentInput,
                            onValueChange = { taxPercentInput = it },
                            label = { Text("درصد مالیات (٪)") },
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
                        label = { Text("توضیحات پیش‌فرض پایین سند (اختیاری)") },
                        placeholder = { Text("در صورت خالی بودن، بخش توضیحات در فاکتور جدید خالی می‌ماند") },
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
                            guildName = guildName.trim(),
                            ownerName = ownerName.trim(),
                            phone = phone.trim(),
                            mobile = mobile.trim(),
                            economicCode = economicCode.trim(),
                            nationalId = nationalId.trim(),
                            postalCode = postalCode.trim(),
                            address = address.trim(),
                            logoUri = logoUri,
                            stampUri = stampUri,
                            useBuiltInStamp = useBuiltInStamp,
                            sellerSignatureUri = sellerSignatureUri,
                            sellerSignatureStrokes = sellerSignatureStrokes,
                            defaultTaxPercent = tax.coerceIn(0.0, 100.0),
                            defaultValidityDays = days.coerceIn(1, 365),
                            defaultNotes = defaultNotes.trim()
                        )
                    )
                    scope.launch {
                        snackbarHostState.showSnackbar("اطلاعات پنل فروشگاه با موفقیت ذخیره شد.")
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("store_save_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Outlined.Save, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("ذخیره اطلاعات پنل فروشگاه", style = MaterialTheme.typography.titleMedium)
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showSellerSignaturePad) {
        SignaturePadDialog(
            initialSignerName = ownerName,
            initialStrokes = sellerSignatureStrokes,
            dialogTitle = "رسم امضای فروشنده",
            dialogSubtitle = "امضای خود را داخل کادر بکشید تا در فاکتورهای شما درج شود.",
            showSignerNameField = false,
            onDismiss = { showSellerSignaturePad = false },
            onSaveSignature = { strokes, _ ->
                sellerSignatureStrokes = strokes
                sellerSignatureUri = null
                showSellerSignaturePad = false
                scope.launch { snackbarHostState.showSnackbar("امضای فروشنده رسم شد. دکمه ذخیره را بزنید.") }
            }
        )
    }
}
