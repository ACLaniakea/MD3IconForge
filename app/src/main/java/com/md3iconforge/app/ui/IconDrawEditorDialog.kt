package com.md3iconforge.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import com.md3iconforge.app.data.AppEntry
import com.md3iconforge.app.icon.DrawPoint
import com.md3iconforge.app.icon.DrawStroke
import com.md3iconforge.app.icon.StrokeSvgBuilder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconDrawEditorDialog(
    app: AppEntry,
    initialSvg: String?,
    onDismiss: () -> Unit,
    onSaveStrokes: (strokes: List<DrawStroke>, keepBaseLayer: Boolean) -> Unit,
    onSaveSvg: (svgCode: String) -> Unit
) {
    var editorTab by remember { mutableIntStateOf(0) }
    val strokes = remember { mutableStateListOf<DrawStroke>() }
    val redoStack = remember { mutableStateListOf<DrawStroke>() }
    var currentPoints by remember { mutableStateOf<List<DrawPoint>>(emptyList()) }
    var isEraser by remember { mutableStateOf(false) }
    var strokeWidth by remember { mutableFloatStateOf(6f) }
    var showTracingOverlay by remember { mutableStateOf(true) }
    var keepBaseLayer by remember { mutableStateOf(app.customPreviewBitmap != null) }

    var svgText by remember(initialSvg) {
        mutableStateOf(
            initialSvg ?: """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108">
  <circle cx="54" cy="54" r="24" fill="none" stroke="#FFFFFF" stroke-width="6"/>
</svg>"""
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("绘制 / 重绘图标", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Text(app.label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "关闭")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = {
                                if (editorTab == 0) {
                                    onSaveStrokes(strokes.toList(), keepBaseLayer)
                                    onDismiss()
                                } else {
                                    onSaveSvg(svgText)
                                    onDismiss()
                                }
                            }
                        ) {
                            Icon(Icons.Default.Check, contentDescription = "保存")
                        }
                    }
                )
            }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                TabRow(selectedTabIndex = editorTab) {
                    Tab(
                        selected = editorTab == 0,
                        onClick = { editorTab = 0 },
                        text = { Text("画板绘制") }
                    )
                    Tab(
                        selected = editorTab == 1,
                        onClick = { editorTab = 1 },
                        text = { Text("SVG 代码") }
                    )
                }

                if (editorTab == 0) {
                    DrawCanvasTab(
                        app = app,
                        strokes = strokes,
                        currentPoints = currentPoints,
                        isEraser = isEraser,
                        strokeWidth = strokeWidth,
                        showTracingOverlay = showTracingOverlay,
                        keepBaseLayer = keepBaseLayer,
                        canUndo = strokes.isNotEmpty(),
                        canRedo = redoStack.isNotEmpty(),
                        onStartStroke = { pt ->
                            redoStack.clear()
                            currentPoints = listOf(pt)
                        },
                        onMoveStroke = { pt ->
                            currentPoints = currentPoints + pt
                        },
                        onEndStroke = {
                            if (currentPoints.isNotEmpty()) {
                                strokes.add(DrawStroke(currentPoints, strokeWidth, isEraser))
                                currentPoints = emptyList()
                            }
                        },
                        onTapDot = { pt ->
                            redoStack.clear()
                            strokes.add(DrawStroke(listOf(pt), strokeWidth, isEraser))
                        },
                        onToggleEraser = { isEraser = it },
                        onStrokeWidthChange = { strokeWidth = it },
                        onToggleTracing = { showTracingOverlay = it },
                        onToggleKeepBase = { keepBaseLayer = it },
                        onUndo = {
                            if (strokes.isNotEmpty()) {
                                redoStack.add(strokes.removeAt(strokes.lastIndex))
                            }
                        },
                        onRedo = {
                            if (redoStack.isNotEmpty()) {
                                strokes.add(redoStack.removeAt(redoStack.lastIndex))
                            }
                        },
                        onClear = {
                            strokes.clear()
                            redoStack.clear()
                            keepBaseLayer = false
                        },
                        onSave = {
                            onSaveStrokes(strokes.toList(), keepBaseLayer)
                            onDismiss()
                        }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            "可直接编辑或粘贴矢量 SVG 代码（保存时会自动将非透明颜色规范化为纯白单色层）。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedTextField(
                            value = svgText,
                            onValueChange = { svgText = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            textStyle = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 13.sp)
                        )
                        Button(
                            onClick = {
                                onSaveSvg(svgText)
                                onDismiss()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("应用并保存 SVG")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawCanvasTab(
    app: AppEntry,
    strokes: List<DrawStroke>,
    currentPoints: List<DrawPoint>,
    isEraser: Boolean,
    strokeWidth: Float,
    showTracingOverlay: Boolean,
    keepBaseLayer: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    onStartStroke: (DrawPoint) -> Unit,
    onMoveStroke: (DrawPoint) -> Unit,
    onEndStroke: () -> Unit,
    onTapDot: (DrawPoint) -> Unit,
    onToggleEraser: (Boolean) -> Unit,
    onStrokeWidthChange: (Float) -> Unit,
    onToggleTracing: (Boolean) -> Unit,
    onToggleKeepBase: (Boolean) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onClear: () -> Unit,
    onSave: () -> Unit
) {
    val bgColor = MaterialTheme.colorScheme.primaryContainer
    val fgColor = MaterialTheme.colorScheme.onPrimaryContainer
    val guideColor = fgColor.copy(alpha = 0.22f)

    val originalBmp = remember(app.originalDrawable) {
        app.originalDrawable?.let { runCatching { it.toBitmap(192, 192) }.getOrNull() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(RoundedCornerShape(24.dp))
                .background(bgColor)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(24.dp)),
            contentAlignment = Alignment.Center
        ) {
            if (showTracingOverlay && originalBmp != null) {
                Image(
                    bitmap = originalBmp.asImageBitmap(),
                    contentDescription = null,
                    modifier = Modifier
                        .fillMaxSize(0.66f)
                        .alpha(0.22f)
                )
            }

            // Offscreen layer so eraser strokes clear pixels cleanly without erasing background
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
            ) {
                if (keepBaseLayer && app.customPreviewBitmap != null) {
                    Image(
                        bitmap = app.customPreviewBitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        colorFilter = ColorFilter.tint(fgColor)
                    )
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(isEraser, strokeWidth) {
                            detectTapGestures { offset ->
                                val x = (offset.x / size.width * StrokeSvgBuilder.VIEWBOX_SIZE)
                                    .coerceIn(0f, StrokeSvgBuilder.VIEWBOX_SIZE)
                                val y = (offset.y / size.height * StrokeSvgBuilder.VIEWBOX_SIZE)
                                    .coerceIn(0f, StrokeSvgBuilder.VIEWBOX_SIZE)
                                onTapDot(DrawPoint(x, y))
                            }
                        }
                        .pointerInput(isEraser, strokeWidth) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    val x = (offset.x / size.width * StrokeSvgBuilder.VIEWBOX_SIZE)
                                        .coerceIn(0f, StrokeSvgBuilder.VIEWBOX_SIZE)
                                    val y = (offset.y / size.height * StrokeSvgBuilder.VIEWBOX_SIZE)
                                        .coerceIn(0f, StrokeSvgBuilder.VIEWBOX_SIZE)
                                    onStartStroke(DrawPoint(x, y))
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val x = (change.position.x / size.width * StrokeSvgBuilder.VIEWBOX_SIZE)
                                        .coerceIn(0f, StrokeSvgBuilder.VIEWBOX_SIZE)
                                    val y = (change.position.y / size.height * StrokeSvgBuilder.VIEWBOX_SIZE)
                                        .coerceIn(0f, StrokeSvgBuilder.VIEWBOX_SIZE)
                                    onMoveStroke(DrawPoint(x, y))
                                },
                                onDragEnd = onEndStroke,
                                onDragCancel = onEndStroke
                            )
                        }
                ) {
                    val scale = size.width / StrokeSvgBuilder.VIEWBOX_SIZE
                    val allStrokes = if (currentPoints.isNotEmpty()) {
                        strokes + DrawStroke(currentPoints, strokeWidth, isEraser)
                    } else {
                        strokes
                    }

                    for (s in allStrokes) {
                        if (s.points.isEmpty()) continue
                        val path = Path().apply {
                            val first = s.points.first()
                            moveTo(first.x * scale, first.y * scale)
                            if (s.points.size == 1) {
                                lineTo(first.x * scale + 0.2f, first.y * scale)
                            } else {
                                for (i in 1 until s.points.size) {
                                    lineTo(s.points[i].x * scale, s.points[i].y * scale)
                                }
                            }
                        }
                        drawPath(
                            path = path,
                            color = fgColor,
                            style = Stroke(
                                width = s.strokeWidth * scale,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            ),
                            blendMode = if (s.isEraser) BlendMode.Clear else BlendMode.SrcOver
                        )
                    }
                }
            }

            // Safe-zone guide circle
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = guideColor,
                    radius = size.minDimension * 0.31f,
                    center = Offset(size.width / 2f, size.height / 2f),
                    style = Stroke(width = 2f)
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = !isEraser,
                onClick = { onToggleEraser(false) },
                leadingIcon = { Icon(Icons.Default.Brush, contentDescription = null, modifier = Modifier.size(18.dp)) },
                label = { Text("画笔") }
            )
            FilterChip(
                selected = isEraser,
                onClick = { onToggleEraser(true) },
                leadingIcon = { Icon(Icons.Default.CleaningServices, contentDescription = null, modifier = Modifier.size(18.dp)) },
                label = { Text("橡皮") }
            )
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onUndo, enabled = canUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = "撤销")
            }
            IconButton(onClick = onRedo, enabled = canRedo) {
                Icon(Icons.AutoMirrored.Filled.Redo, contentDescription = "重做")
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Default.DeleteSweep, contentDescription = "清空重绘")
            }
        }

        Column {
            Text("画笔粗细：${strokeWidth.toInt()}", style = MaterialTheme.typography.bodySmall)
            Slider(
                value = strokeWidth,
                onValueChange = onStrokeWidthChange,
                valueRange = 2f..14f
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text("显示原图标描摹底图", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = showTracingOverlay, onCheckedChange = onToggleTracing)
        }

        if (app.customPreviewBitmap != null) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("在现有 MD3 图标上继续修改", style = MaterialTheme.typography.bodyMedium)
                Switch(checked = keepBaseLayer, onCheckedChange = onToggleKeepBase)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(onClick = onClear, modifier = Modifier.weight(1f)) {
                Text("清空重绘")
            }
            Button(
                onClick = onSave,
                enabled = strokes.isNotEmpty() || keepBaseLayer,
                modifier = Modifier.weight(1f)
            ) {
                Spacer(Modifier.width(4.dp))
                Text("保存图标")
            }
        }
    }
}
