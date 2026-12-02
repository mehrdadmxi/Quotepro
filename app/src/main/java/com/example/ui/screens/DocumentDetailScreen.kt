package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.QrCode2
import androidx.compose.material.icons.outlined.Receipt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.core.print.AndroidDocumentPdfExporter
import com.example.core.util.QrCodeGenerator
import com.example.core.util.ShamsiDateUtils
import com.example.domain.model.DocumentStatus
import com.example.domain.model.DocumentType
import com.example.ui.components.ConfirmActionDialog
import com.example.ui.components.DocumentRenderPreview
import com.example.ui.components.DocumentStatusBadge
import com.example.ui.components.QuoteProEmptyState
import com.example.ui.components.QuoteProTopBar
import com.example.ui.components.SignaturePadDialog
import com.example.ui.theme.EmeraldSuccess
import com.example.ui.viewmodel.DocumentsViewModel
import kotlinx.coroutines.launch
import java.io.File

/**
 * صفحه ۸: مشاهده جزئیات کامل سند، ثبت امضای مشتری، تغییر وضعیت و انتخاب قالب.
 */
@Composable
fun DocumentDetailScreen(
    documentId: String,
    viewModel: DocumentsViewModel,
    onBackClick: () -> Unit,
    onChooseTemplateClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val aiMessageResult by viewModel.aiMessageResult.collectAsStateWithLifecycle()
    val isDraftingAiMessage by viewModel.isDraftingAiMessage.collectAsStateWithLifecycle()
    val document = state.allDocuments.firstOrNull { it.id == documentId }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showSignaturePad by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showQrDialog by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        modifier = modifier,
        topBar = {
            QuoteProTopBar(
                title = document?.documentNumber ?: "جزئیات سند",
                subtitle = document?.type?.labelFa,
                onBackClick = onBackClick,
                useNavyStyle = true,
                actions = {
                    if (document != null) {
                        IconButton(onClick = { showDeleteConfirm = true }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "حذف سند")
                        }
                    }
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        if (document == null) {
            QuoteProEmptyState(
                icon = Icons.Outlined.Receipt,
                title = "سند یافت نشد",
                description = "ممکن است این سند حذف شده باشد.",
                modifier = Modifier.padding(innerPadding)
            )
            return@Scaffold
        }

        val template = viewModel.getTemplateById(document.templateId)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // نوار وضعیت و قالب فعلی
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "قالب فعال: ${template.nameFa}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "تاریخ صدور: ${document.issueDateShamsi.toReadableString()}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    DocumentStatusBadge(status = document.status)
                }
            }

            // پیش‌نمایش سند کامل با لوگو، مهر و امضای مشتری
            DocumentRenderPreview(
                document = document,
                store = state.storeProfile,
                template = template,
                onSignatureAreaClick = { showSignaturePad = true }
            )

            // دکمه‌های عملیات روی سند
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
                        text = "عملیات سند",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(
                            onClick = { showSignaturePad = true },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_signature_button")
                        ) {
                            Icon(Icons.Outlined.Draw, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (document.hasSignature) "ویرایش امضا" else "امضای مشتری")
                        }
                        OutlinedButton(
                            onClick = { onChooseTemplateClick(document.id) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("detail_template_button")
                        ) {
                            Icon(Icons.Outlined.Palette, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("تغییر قالب")
                        }
                    }

                    if (document.status == DocumentStatus.DRAFT) {
                        Button(
                            onClick = { viewModel.finalizeDraftDocument(document.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("detail_finalize_button")
                        ) {
                            Icon(Icons.Outlined.TaskAlt, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("نهایی‌سازی سند (کسر از سهمیه روزانه)")
                        }
                    }

                    if (document.status != DocumentStatus.APPROVED && document.status != DocumentStatus.CONVERTED) {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(
                                onClick = { viewModel.markAsSent(document.id) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.Send, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("ثبت ارسال")
                            }
                            Button(
                                onClick = { viewModel.markAsApproved(document.id) },
                                colors = ButtonDefaults.buttonColors(containerColor = EmeraldSuccess),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("detail_approve_button")
                            ) {
                                Icon(Icons.Outlined.CheckCircle, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("تأیید مشتری")
                            }
                        }
                    }

                    if (document.type == DocumentType.PROFORMA) {
                        Button(
                            onClick = { viewModel.convertToOfficialInvoice(document.id) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("detail_convert_invoice_button")
                        ) {
                            Icon(Icons.Outlined.Receipt, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("تبدیل پیش‌فاکتور به فاکتور فروش")
                        }
                    }

                    OutlinedButton(
                        onClick = { viewModel.generateCustomerMessageWithAi(document) },
                        enabled = !isDraftingAiMessage,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                            .testTag("detail_ai_message_button")
                    ) {
                        if (isDraftingAiMessage) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("در حال نگارش پیام مشتری با هوش مصنوعی...")
                        } else {
                            Icon(Icons.Outlined.AutoAwesome, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("نگارش پیام ارسال به مشتری با هوش مصنوعی")
                        }
                    }
                }
            }

            // بخش خروجی PDF و اشتراک‌گذاری آنلاین
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "خروجی PDF و QR کد اشتراک‌گذاری",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "سند را به صورت PDF چاپ کنید یا QR کد اختصاصی فاکتور را ساخته و برای مشتری بفرستید.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = {
                                AndroidDocumentPdfExporter.exportDocumentToPdf(
                                    context = context,
                                    document = document,
                                    store = state.storeProfile,
                                    template = template,
                                    onError = { err ->
                                        coroutineScope.launch { snackbarHostState.showSnackbar(err) }
                                    }
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_export_pdf_button")
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("خروجی PDF")
                        }
                        OutlinedButton(
                            onClick = { showQrDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("detail_qr_share_button")
                        ) {
                            Icon(Icons.Outlined.QrCode2, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("QR کد و ارسال")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }

        if (showSignaturePad) {
            SignaturePadDialog(
                initialSignerName = document.signerName.ifBlank { document.customer.fullName },
                initialStrokes = document.signatureStrokes,
                onDismiss = { showSignaturePad = false },
                onSaveSignature = { strokes, signerName ->
                    viewModel.saveCustomerSignature(document.id, strokes, signerName)
                    showSignaturePad = false
                }
            )
        }

        if (showDeleteConfirm) {
            ConfirmActionDialog(
                title = "حذف سند",
                message = "آیا از حذف سند «${document.documentNumber}» مطمئن هستید؟",
                confirmLabel = "حذف",
                isDestructive = true,
                onConfirm = {
                    viewModel.deleteDocument(document.id)
                    showDeleteConfirm = false
                    onBackClick()
                },
                onDismiss = { showDeleteConfirm = false }
            )
        }

        aiMessageResult?.let { generatedMessage ->
            AlertDialog(
                onDismissRequest = { viewModel.clearAiMessageResult() },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.AutoAwesome,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("پیام آماده ارسال به مشتری") },
                text = {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    ) {
                        Text(
                            text = generatedMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                            clipboard?.setPrimaryClip(
                                ClipData.newPlainText("QuotePro Message", generatedMessage)
                            )
                            viewModel.clearAiMessageResult()
                            coroutineScope.launch {
                                snackbarHostState.showSnackbar("متن پیام در حافظه کپی شد.")
                            }
                        },
                        modifier = Modifier.testTag("detail_ai_message_copy_button")
                    ) {
                        Icon(Icons.Outlined.ContentCopy, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("کپی متن")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { viewModel.clearAiMessageResult() }) {
                        Text("بستن")
                    }
                }
            )
        }

        if (showQrDialog) {
            val qrPayload = remember(document, state.storeProfile) {
                QrCodeGenerator.buildInvoiceQrPayload(document, state.storeProfile)
            }
            val qrBitmap = remember(qrPayload) {
                QrCodeGenerator.generateBitmap(qrPayload, targetSizePx = 620)
            }

            AlertDialog(
                onDismissRequest = { showQrDialog = false },
                icon = {
                    Icon(
                        imageVector = Icons.Outlined.QrCode2,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                },
                title = { Text("QR کد و ارسال سند") },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color.White,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                        ) {
                            Image(
                                bitmap = qrBitmap.asImageBitmap(),
                                contentDescription = "کیوآر کد فاکتور ${document.documentNumber}",
                                modifier = Modifier
                                    .size(210.dp)
                                    .background(Color.White)
                                    .padding(8.dp)
                            )
                        }
                        Text(
                            text = "${document.type.labelFa} ${document.documentNumber} • ${ShamsiDateUtils.formatToman(document.totals.grandTotal)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "با اسکن یا ارسال این QR کد، مشخصات کامل سند و مبلغ نهایی در اختیار خریدار قرار می‌گیرد.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            runCatching {
                                val qrDir = File(context.cacheDir, "qr_codes").apply { mkdirs() }
                                val safeName = ShamsiDateUtils.toEnglishDigits(document.documentNumber)
                                    .replace(Regex("[^\\w\\-]+"), "-")
                                    .ifBlank { "invoice" }
                                val qrFile = File(qrDir, "qr_$safeName.png")
                                qrFile.outputStream().use { out ->
                                    qrBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                                }
                                val uri = FileProvider.getUriForFile(
                                    context,
                                    "${context.packageName}.fileprovider",
                                    qrFile
                                )
                                val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                    type = "image/png"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    putExtra(Intent.EXTRA_TEXT, qrPayload)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(sendIntent, "ارسال QR کد فاکتور"))
                            }.onFailure {
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("امکان باز کردن پنجره اشتراک‌گذاری وجود نداشت.")
                                }
                            }
                        },
                        modifier = Modifier.testTag("detail_qr_send_intent_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("ارسال / اشتراک‌گذاری")
                    }
                },
                dismissButton = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                clipboard?.setPrimaryClip(ClipData.newPlainText("QuotePro Invoice", qrPayload))
                                showQrDialog = false
                                coroutineScope.launch {
                                    snackbarHostState.showSnackbar("مشخصات فاکتور کپی شد.")
                                }
                            }
                        ) { Text("کپی متن") }
                        TextButton(onClick = { showQrDialog = false }) {
                            Text("بستن")
                        }
                    }
                }
            )
        }
    }
}
