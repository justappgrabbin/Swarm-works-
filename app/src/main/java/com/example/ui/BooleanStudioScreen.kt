package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.CinematicRenderer.drawHexagramLines
import com.example.ui.theme.DissonanceRed
import com.example.ui.theme.DodecaAmber
import com.example.ui.theme.HarmonyTeal
import com.example.ui.theme.MorphoViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ResonanceCyan

@Composable
fun BooleanStudioScreen(
    uiState: DualWorldUiState,
    onPaintAt: (Float, Float) -> Unit,
    onSelectCell: (Int) -> Unit,
    onToggleLineBit: (Int) -> Unit,
    onToggleChangingBit: (Int) -> Unit,
    onSelectBrushPreset: (Int, Int, Int, Int) -> Unit,
    onTransformChangingLines: () -> Unit,
    onMemorize: () -> Unit,
    onRecallMemory: () -> Unit,
    onExpressToWorld: () -> Unit,
    modifier: Modifier = Modifier
) {
    val field = uiState.booleanField
    val metrics = uiState.booleanMetrics
    val selectedCell = field.cells.getOrNull(uiState.selectedCellIndex) ?: field.cells.first()

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Column {
            Text(
                text = "HexCodec Boolean Engine",
                style = MaterialTheme.typography.headlineSmall,
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = stringResource(R.string.hexcodec_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Resonance / Harmony / Dissonance telemetry strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MetricTile(
                label = "Resonance",
                value = "${(metrics.resonance * 100).toInt()}%",
                color = ResonanceCyan,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Harmony",
                value = "${(metrics.harmony * 100).toInt()}%",
                color = HarmonyTeal,
                modifier = Modifier.weight(1f)
            )
            MetricTile(
                label = "Dissonance",
                value = "${(metrics.dissonance * 100).toInt()}%",
                color = DissonanceRed,
                modifier = Modifier.weight(1f)
            )
        }

        // Brush Color Presets (4-bit RGB channels)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "4-BIT BRUSH",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val presets = listOf(
                Triple(15, 11, 3) to 0b111001, // Fire Amber
                Triple(3, 12, 15) to 0b010111, // Icosa Cyan
                Triple(10, 8, 15) to 0b101010, // Morpho Violet
                Triple(2, 14, 12) to 0b110110, // Harmony Teal
                Triple(15, 5, 4) to 0b111111   // Thermal Core
            )
            presets.forEachIndexed { idx, (rgb, lines) ->
                val (r4, g4, b4) = rgb
                val col = Color((r4 * 17) / 255f, (g4 * 17) / 255f, (b4 * 17) / 255f)
                val isSelected = uiState.brushCell.r4 == r4 && uiState.brushCell.g4 == g4 && uiState.brushCell.b4 == b4
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(CircleShape)
                        .background(col)
                        .border(
                            width = if (isSelected) 2.5.dp else 1.dp,
                            color = if (isSelected) Color.White else ObsidianOutline,
                            shape = CircleShape
                        )
                        .clickable { onSelectBrushPreset(r4, g4, b4, lines) }
                        .testTag("brush_preset_$idx")
                )
            }
        }

        // Interactive 8x6 Boolean Cell Grid + 120-Particle Swarm Painter
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(250.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, ObsidianOutline, RoundedCornerShape(20.dp))
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("hexcodec_paint_canvas")
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onPaintAt(nx, ny)
                        }
                    }
                    .pointerInput(field.cols, field.rows) {
                        detectTapGestures { tap ->
                            val nx = (tap.x / size.width.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                            val ny = (tap.y / size.height.coerceAtLeast(1)).coerceIn(0f, 0.999f)
                            val col = (nx * field.cols).toInt()
                            val row = (ny * field.rows).toInt()
                            onSelectCell(row * field.cols + col)
                            onPaintAt(nx, ny)
                        }
                    }
            ) {
                val cellW = size.width / field.cols
                val cellH = size.height / field.rows

                field.cells.forEachIndexed { idx, cell ->
                    val r = idx / field.cols
                    val c = idx % field.cols
                    val topLeft = Offset(c * cellW, r * cellH)
                    val cellColor = cell.toColor(0.32f)
                    val brightColor = cell.toColor(0.95f)

                    drawRect(
                        color = cellColor,
                        topLeft = topLeft,
                        size = Size(cellW, cellH)
                    )
                    drawRect(
                        color = if (idx == uiState.selectedCellIndex) Color.White else ObsidianOutline.copy(alpha = 0.55f),
                        topLeft = topLeft,
                        size = Size(cellW, cellH),
                        style = Stroke(width = if (idx == uiState.selectedCellIndex) 3f else 1f)
                    )
                    drawHexagramLines(
                        cell = cell,
                        center = Offset(topLeft.x + cellW * 0.5f, topLeft.y + cellH * 0.5f),
                        halfWidth = cellW * 0.3f,
                        halfHeight = cellH * 0.32f,
                        color = brightColor
                    )
                }

                // 120 Swarm Painting Particles
                field.particles.forEach { p ->
                    val col = Color(
                        red = (p.r4 * 17) / 255f,
                        green = (p.g4 * 17) / 255f,
                        blue = (p.b4 * 17) / 255f,
                        alpha = 0.88f
                    )
                    drawCircle(
                        color = col,
                        radius = (2.6f * p.sizeWeight).coerceIn(2f, 7f),
                        center = Offset(p.x * size.width, p.y * size.height)
                    )
                }
            }
        }

        // Cell 6-Line Hexagram & Changing-Line Inspector
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Cell #${uiState.selectedCellIndex} · ${selectedCell.hexCode()}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "RGB4: (${selectedCell.r4}, ${selectedCell.g4}, ${selectedCell.b4}) · Memory: ${selectedCell.cleanMemory.toString(2).padStart(6, '0')}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(32.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(selectedCell.toColor())
                            .border(1.dp, Color.White.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                    )
                }

                // 6 interactive binary lines (top line 5 down to bottom line 0)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (bitIdx in 5 downTo 0) {
                        val isYang = selectedCell.lineBit(bitIdx)
                        val isChanging = selectedCell.isChangingBit(bitIdx)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "L${bitIdx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(24.dp)
                            )
                            // Tap bar to flip Yin/Yang line
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(ObsidianSurfaceElevated)
                                    .clickable { onToggleLineBit(bitIdx) }
                                    .testTag("hex_line_toggle_$bitIdx")
                            ) {
                                if (isYang) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(0.78f)
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(if (isChanging) DodecaAmber else ResonanceCyan)
                                    )
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(0.78f),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(if (isChanging) DodecaAmber else MorphoViolet)
                                        )
                                        Spacer(Modifier.width(18.dp))
                                        Box(
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(6.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(if (isChanging) DodecaAmber else MorphoViolet)
                                        )
                                    }
                                }
                            }
                            Surface(
                                color = if (isChanging) DodecaAmber.copy(alpha = 0.22f) else ObsidianSurfaceElevated,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .clickable { onToggleChangingBit(bitIdx) }
                                    .testTag("hex_changing_toggle_$bitIdx")
                            ) {
                                Text(
                                    text = if (isChanging) "MUT" else "FIX",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isChanging) DodecaAmber else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                                )
                            }
                        }
                    }
                }

                // Field-level actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onTransformChangingLines,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hex_transform_button")
                    ) {
                        Icon(Icons.Default.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Transform")
                    }
                    OutlinedButton(
                        onClick = onMemorize,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hex_memorize_button")
                    ) {
                        Icon(Icons.Default.Memory, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Memorize")
                    }
                    OutlinedButton(
                        onClick = onRecallMemory,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("hex_recall_button")
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Recall")
                    }
                }

                Button(
                    onClick = onExpressToWorld,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MorphoViolet,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hex_sync_world_button")
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Express Material onto Active World Formations", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = ObsidianSurface,
        shape = RoundedCornerShape(14.dp),
        modifier = modifier.border(1.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(14.dp))
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                value,
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}
