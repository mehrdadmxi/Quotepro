package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CleaningServices
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.model.SignaturePoint
import com.example.domain.model.SignatureStroke
import com.example.ui.theme.NavyPrimary

/**
 * نمایش برداری خطوط امضای ثبت‌شده درون سند یا پیش‌نمایش.
 */
@Composable
fun SignatureRenderer(
    strokes: List<SignatureStroke>,
    modifier: Modifier = Modifier,
    inkColor: Color = NavyPrimary
) {
    Canvas(modifier = modifier) {
        if (strokes.isEmpty()) return@Canvas
        strokes.forEach { stroke ->
            if (stroke.points.size == 1) {
                val p = stroke.points.first()
                drawCircle(
                    color = inkColor,
                    radius = 2.5f,
                    center = Offset(p.x * size.width, p.y * size.height)
                )
            } else if (stroke.points.size > 1) {
                val path = Path().apply {
                    val first = stroke.points.first()
                    moveTo(first.x * size.width, first.y * size.height)
                    for (i in 1 until stroke.points.size) {
                        val pt = stroke.points[i]
                        lineTo(pt.x * size.width, pt.y * size.height)
                    }
                }
                drawPath(
                    path = path,
                    color = inkColor,
                    style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
    }
}

/**
 * پنجره ثبت امضای دیجیتال مشتری با لمس انگشت روی صفحه.
 */
@Composable
fun SignaturePadDialog(
    initialSignerName: String,
    initialStrokes: List<SignatureStroke>,
    onDismiss: () -> Unit,
    onSaveSignature: (strokes: List<SignatureStroke>, signerName: String) -> Unit,
    dialogTitle: String = "ثبت امضای مشتری",
    dialogSubtitle: String = "مشتری یا نماینده خریدار می‌تواند با انگشت داخل کادر زیر امضا کند.",
    showSignerNameField: Boolean = true
) {
    val committedStrokes = remember {
        mutableStateListOf<SignatureStroke>().apply { addAll(initialStrokes) }
    }
    val activePoints = remember { mutableStateListOf<SignaturePoint>() }
    var canvasSize by remember { mutableStateOf(IntSize(1, 1)) }
    var signerName by remember { mutableStateOf(initialSignerName) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Draw,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = dialogTitle,
                        style = MaterialTheme.typography.titleLarge
                    )
                }

                Text(
                    text = dialogSubtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (showSignerNameField) {
                    OutlinedTextField(
                        value = signerName,
                        onValueChange = { signerName = it },
                        label = { Text("نام امضاکننده") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("signature_signer_name_input")
                    )
                }

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp),
                    shape = RoundedCornerShape(16.dp),
                    color = Color.White,
                    border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0xFFFCFDFF))
                            .onSizeChanged { canvasSize = it }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = { offset ->
                                        activePoints.clear()
                                        val nx = (offset.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val ny = (offset.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        activePoints.add(SignaturePoint(nx, ny))
                                    },
                                    onDrag = { change, _ ->
                                        change.consume()
                                        val nx = (change.position.x / canvasSize.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        val ny = (change.position.y / canvasSize.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                        activePoints.add(SignaturePoint(nx, ny))
                                    },
                                    onDragEnd = {
                                        if (activePoints.isNotEmpty()) {
                                            committedStrokes.add(SignatureStroke(activePoints.toList()))
                                            activePoints.clear()
                                        }
                                    },
                                    onDragCancel = {
                                        activePoints.clear()
                                    }
                                )
                            }
                            .testTag("signature_canvas")
                    ) {
                        // خط راهنمای امضا
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val guideY = size.height * 0.78f
                            drawLine(
                                color = Color(0xFFE2E8F0),
                                start = Offset(24f, guideY),
                                end = Offset(size.width - 24f, guideY),
                                strokeWidth = 2f
                            )
                        }

                        val allStrokes = if (activePoints.isNotEmpty()) {
                            committedStrokes + SignatureStroke(activePoints.toList())
                        } else {
                            committedStrokes.toList()
                        }

                        SignatureRenderer(
                            strokes = allStrokes,
                            modifier = Modifier.fillMaxSize(),
                            inkColor = NavyPrimary
                        )

                        if (committedStrokes.isEmpty() && activePoints.isEmpty()) {
                            Text(
                                text = "محل کشیدن امضا با انگشت",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF94A3B8),
                                modifier = Modifier.align(Alignment.Center)
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = {
                            committedStrokes.clear()
                            activePoints.clear()
                        },
                        modifier = Modifier.testTag("signature_clear_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CleaningServices,
                            contentDescription = null,
                            modifier = Modifier.height(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("پاک کردن")
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = onDismiss) {
                            Text("انصراف")
                        }
                        Button(
                            onClick = {
                                onSaveSignature(
                                    committedStrokes.toList(),
                                    signerName.ifBlank { "امضای مشتری" }
                                )
                            },
                            modifier = Modifier.testTag("signature_save_button")
                        ) {
                            Text("ثبت امضا")
                        }
                    }
                }
            }
        }
    }
}
