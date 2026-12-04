package com.example.ui.scanner

import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.i18n.LocalAppStrings
import com.example.service.OfflineImageBarcodeScanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageCropScanSheet(
    imageUri: Uri,
    onCropAndScan: (RectF) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val strings = LocalAppStrings.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var previewBitmap by remember(imageUri) { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember(imageUri) { mutableStateOf(true) }

    var left by remember { mutableFloatStateOf(0.15f) }
    var top by remember { mutableFloatStateOf(0.2f) }
    var right by remember { mutableFloatStateOf(0.85f) }
    var bottom by remember { mutableFloatStateOf(0.8f) }

    LaunchedEffect(imageUri) {
        isLoading = true
        previewBitmap = OfflineImageBarcodeScanner.loadPreviewBitmap(context, imageUri)
        isLoading = false
    }

    DisposableEffect(previewBitmap) {
        val bmp = previewBitmap
        onDispose {
            if (bmp != null && !bmp.isRecycled) {
                bmp.recycle()
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = strings.cropTitle,
                    style = MaterialTheme.typography.titleLarge
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Rounded.Close, contentDescription = strings.close)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
                    .background(Color.Black, MaterialTheme.shapes.medium),
                contentAlignment = Alignment.Center
            ) {
                val bmp = previewBitmap
                if (isLoading || bmp == null) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                } else {
                    val primary = MaterialTheme.colorScheme.primary
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .pointerInput(Unit) {
                                detectDragGestures { change, dragAmount ->
                                    change.consume()
                                    val dx = dragAmount.x / size.width.toFloat()
                                    val dy = dragAmount.y / size.height.toFloat()
                                    val touchX = change.position.x / size.width.toFloat()
                                    val touchY = change.position.y / size.height.toFloat()

                                    val nearLeft = kotlin.math.abs(touchX - left) < 0.14f
                                    val nearRight = kotlin.math.abs(touchX - right) < 0.14f
                                    val nearTop = kotlin.math.abs(touchY - top) < 0.14f
                                    val nearBottom = kotlin.math.abs(touchY - bottom) < 0.14f

                                    if (nearLeft || nearRight || nearTop || nearBottom) {
                                        if (nearLeft) left = (left + dx).coerceIn(0f, right - 0.15f)
                                        if (nearRight) right = (right + dx).coerceIn(left + 0.15f, 1f)
                                        if (nearTop) top = (top + dy).coerceIn(0f, bottom - 0.15f)
                                        if (nearBottom) bottom = (bottom + dy).coerceIn(top + 0.15f, 1f)
                                    } else {
                                        val w = right - left
                                        val h = bottom - top
                                        val newLeft = (left + dx).coerceIn(0f, 1f - w)
                                        val newTop = (top + dy).coerceIn(0f, 1f - h)
                                        left = newLeft
                                        right = newLeft + w
                                        top = newTop
                                        bottom = newTop + h
                                    }
                                }
                            }
                    ) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = strings.cropTitle,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val cropRect = Rect(
                                left = left * size.width,
                                top = top * size.height,
                                right = right * size.width,
                                bottom = bottom * size.height
                            )
                            val outer = Path().apply { addRect(Rect(Offset.Zero, size)) }
                            val inner = Path().apply { addRect(cropRect) }
                            drawPath(
                                Path.combine(PathOperation.Difference, outer, inner),
                                color = Color.Black.copy(alpha = 0.55f)
                            )
                            drawRect(
                                color = primary,
                                topLeft = cropRect.topLeft,
                                size = Size(cropRect.width, cropRect.height),
                                style = Stroke(width = 2.5.dp.toPx())
                            )
                            val handleR = 6.dp.toPx()
                            listOf(
                                cropRect.topLeft,
                                cropRect.topRight,
                                cropRect.bottomLeft,
                                cropRect.bottomRight
                            ).forEach { corner ->
                                drawCircle(color = primary, radius = handleR, center = corner)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        left = 0.05f
                        top = 0.05f
                        right = 0.95f
                        bottom = 0.95f
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.cropReset)
                }
                Button(
                    onClick = { onCropAndScan(RectF(left, top, right, bottom)) },
                    modifier = Modifier
                        .weight(1.4f)
                        .testTag("crop_scan_button")
                ) {
                    Icon(Icons.Rounded.CropFree, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.cropApplyScan)
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}
