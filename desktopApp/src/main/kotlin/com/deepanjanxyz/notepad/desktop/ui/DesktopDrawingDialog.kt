package com.deepanjanxyz.notepad.desktop.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.deepanjanxyz.notepad.domain.model.CanvasGridType
import com.deepanjanxyz.notepad.domain.model.DrawingPoint
import com.deepanjanxyz.notepad.domain.model.DrawingSerializer
import com.deepanjanxyz.notepad.domain.model.DrawingStroke
import com.deepanjanxyz.notepad.domain.model.DrawingTool
import kotlin.math.hypot

private val PenColors = listOf(
    0xFF1A1C1EL,
    0xFF2563EBL,
    0xFFDC2626L,
    0xFF16A34AL,
    0xFFD97706L,
    0xFF9333EAL,
    0xFFFFFFFFL
)

private val CanvasBgColors = listOf(
    0xFFFFFFFFL,
    0xFFFFF8E1L,
    0xFFE8F5E9L,
    0xFFE3F2FDL,
    0xFF1E2025L
)

@Composable
fun DesktopDrawingDialog(
    initialContent: String,
    onSave: (combinedContent: String) -> Unit,
    onDismiss: () -> Unit
) {
    val existingDrawingPart = remember(initialContent) {
        if (DrawingSerializer.isDrawing(initialContent)) {
            DrawingSerializer.extractDrawingPart(initialContent)
        } else {
            ""
        }
    }
    val existingTextPart = remember(initialContent) {
        DrawingSerializer.extractTextPart(initialContent)
    }
    val initialData = remember(existingDrawingPart) {
        if (existingDrawingPart.isNotBlank()) {
            DrawingSerializer.deserialize(existingDrawingPart)
        } else {
            null
        }
    }

    val strokes = remember {
        mutableStateListOf<DrawingStroke>().apply {
            initialData?.strokes?.let(::addAll)
        }
    }
    var activePoints by remember { mutableStateOf<List<DrawingPoint>>(emptyList()) }
    var bgColor by remember { mutableStateOf(initialData?.backgroundColor ?: 0xFFFFFFFFL) }
    var penColor by remember { mutableStateOf(0xFF1A1C1EL) }
    var strokeWidth by remember { mutableFloatStateOf(5f) }
    var selectedTool by remember { mutableStateOf(DrawingTool.PEN) }
    var gridType by remember { mutableStateOf(CanvasGridType.NONE) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier.fillMaxWidth(0.92f).height(640.dp)
        ) {
            Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Brush, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            "Drawing Canvas",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { if (strokes.isNotEmpty()) strokes.removeAt(strokes.lastIndex) },
                            enabled = strokes.isNotEmpty()
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.Undo, contentDescription = "Undo")
                        }
                        IconButton(
                            onClick = {
                                strokes.clear()
                                activePoints = emptyList()
                            },
                            enabled = strokes.isNotEmpty()
                        ) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Clear canvas")
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, contentDescription = "Close")
                        }
                    }
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        DrawingTool.PEN to "Pen",
                        DrawingTool.MARKER to "Marker",
                        DrawingTool.HIGHLIGHTER to "Highlighter",
                        DrawingTool.ERASER to "Eraser"
                    ).forEach { (tool, label) ->
                        FilterChip(
                            selected = selectedTool == tool,
                            onClick = { selectedTool = tool },
                            label = { Text(label) }
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    IconButton(onClick = {
                        val next = (gridType.ordinal + 1) % CanvasGridType.entries.size
                        gridType = CanvasGridType.entries[next]
                    }) {
                        Icon(Icons.Rounded.GridOn, contentDescription = "Toggle grid")
                    }
                    Text(gridType.name.lowercase().replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelSmall)
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Ink:", style = MaterialTheme.typography.labelMedium)
                    PenColors.forEach { hex ->
                        val selected = penColor == hex
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(Color(hex.toInt()))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.5f),
                                    shape = CircleShape
                                )
                                .clickable { penColor = hex }
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Text("Size ${strokeWidth.toInt()}", style = MaterialTheme.typography.labelMedium)
                    Slider(
                        value = strokeWidth,
                        onValueChange = { strokeWidth = it },
                        valueRange = 2f..24f,
                        modifier = Modifier.width(120.dp)
                    )
                    Spacer(Modifier.weight(1f))
                    Text("Paper:", style = MaterialTheme.typography.labelMedium)
                    CanvasBgColors.forEach { hex ->
                        val selected = bgColor == hex
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(Color(hex.toInt()))
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) MaterialTheme.colorScheme.primary else Color.Gray.copy(alpha = 0.5f),
                                    shape = CircleShape
                                )
                                .clickable { bgColor = hex }
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f), RoundedCornerShape(14.dp))
                        .background(Color(bgColor.toInt()))
                        .pointerInput(selectedTool, penColor, strokeWidth) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    if (selectedTool == DrawingTool.ERASER) {
                                        strokes.removeAll { stroke ->
                                            stroke.points.any { p -> hypot(p.x - offset.x, p.y - offset.y) < strokeWidth * 3f }
                                        }
                                    } else {
                                        activePoints = listOf(DrawingPoint(offset.x, offset.y))
                                    }
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    val pos = change.position
                                    if (selectedTool == DrawingTool.ERASER) {
                                        strokes.removeAll { stroke ->
                                            stroke.points.any { p -> hypot(p.x - pos.x, p.y - pos.y) < strokeWidth * 3f }
                                        }
                                    } else {
                                        activePoints = activePoints + DrawingPoint(pos.x, pos.y)
                                    }
                                },
                                onDragEnd = {
                                    if (selectedTool != DrawingTool.ERASER && activePoints.isNotEmpty()) {
                                        val isHighlighter = selectedTool == DrawingTool.HIGHLIGHTER
                                        val effectiveWidth = when (selectedTool) {
                                            DrawingTool.MARKER -> strokeWidth * 1.8f
                                            DrawingTool.HIGHLIGHTER -> strokeWidth * 3.0f
                                            else -> strokeWidth
                                        }
                                        val alpha = if (isHighlighter) 0.38f else 1f
                                        strokes.add(
                                            DrawingStroke(
                                                points = activePoints,
                                                color = penColor,
                                                strokeWidth = effectiveWidth,
                                                alpha = alpha,
                                                isHighlighter = isHighlighter
                                            )
                                        )
                                    }
                                    activePoints = emptyList()
                                },
                                onDragCancel = { activePoints = emptyList() }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val gridColor = if (bgColor == 0xFF1E2025L) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)
                        val step = 32f
                        when (gridType) {
                            CanvasGridType.RULED -> {
                                var y = step
                                while (y < size.height) {
                                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                                    y += step
                                }
                            }
                            CanvasGridType.GRID -> {
                                var y = step
                                while (y < size.height) {
                                    drawLine(gridColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                                    y += step
                                }
                                var x = step
                                while (x < size.width) {
                                    drawLine(gridColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
                                    x += step
                                }
                            }
                            CanvasGridType.DOTS -> {
                                var y = step
                                while (y < size.height) {
                                    var x = step
                                    while (x < size.width) {
                                        drawCircle(gridColor, radius = 1.6f, center = Offset(x, y))
                                        x += step
                                    }
                                    y += step
                                }
                            }
                            CanvasGridType.NONE -> Unit
                        }

                        fun drawStroke(stroke: DrawingStroke) {
                            if (stroke.points.isEmpty()) return
                            if (stroke.points.size == 1) {
                                val p = stroke.points.first()
                                drawCircle(
                                    color = Color(stroke.color.toInt()).copy(alpha = stroke.alpha),
                                    radius = stroke.strokeWidth / 2f,
                                    center = Offset(p.x, p.y)
                                )
                                return
                            }
                            val path = Path().apply {
                                moveTo(stroke.points.first().x, stroke.points.first().y)
                                for (i in 1 until stroke.points.size) {
                                    lineTo(stroke.points[i].x, stroke.points[i].y)
                                }
                            }
                            drawPath(
                                path = path,
                                color = Color(stroke.color.toInt()).copy(alpha = stroke.alpha),
                                style = Stroke(
                                    width = stroke.strokeWidth,
                                    cap = StrokeCap.Round,
                                    join = StrokeJoin.Round
                                )
                            )
                        }

                        strokes.forEach(::drawStroke)
                        if (activePoints.isNotEmpty() && selectedTool != DrawingTool.ERASER) {
                            val isHighlighter = selectedTool == DrawingTool.HIGHLIGHTER
                            val effectiveWidth = when (selectedTool) {
                                DrawingTool.MARKER -> strokeWidth * 1.8f
                                DrawingTool.HIGHLIGHTER -> strokeWidth * 3.0f
                                else -> strokeWidth
                            }
                            drawStroke(
                                DrawingStroke(
                                    points = activePoints,
                                    color = penColor,
                                    strokeWidth = effectiveWidth,
                                    alpha = if (isHighlighter) 0.38f else 1f,
                                    isHighlighter = isHighlighter
                                )
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel")
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            val serialized = DrawingSerializer.serialize(strokes.toList(), bgColor)
                            val combined = DrawingSerializer.combine(serialized, existingTextPart)
                            onSave(combined)
                        }
                    ) {
                        Text("Save drawing")
                    }
                }
            }
        }
    }
}
