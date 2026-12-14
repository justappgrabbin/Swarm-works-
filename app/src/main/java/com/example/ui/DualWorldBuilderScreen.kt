package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.CinematicRenderer.renderWorldScene
import com.example.engine.MorphTarget
import com.example.engine.PolyShell
import com.example.engine.RenderMaterialMode
import com.example.engine.SwarmRole
import com.example.engine.Vec3
import com.example.engine.WorldSceneMode
import com.example.ui.theme.DodecaAmber
import com.example.ui.theme.HarmonyTeal
import com.example.ui.theme.MorphoViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ResonanceCyan
import com.example.ui.theme.VerifiedEmerald
import kotlin.math.hypot

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DualWorldBuilderScreen(
    uiState: DualWorldUiState,
    onOrbitDrag: (Float, Float) -> Unit,
    onSelectTarget: (MorphTarget) -> Unit,
    onSelectCell: (Int) -> Unit,
    onAssignCellRole: (Int, SwarmRole) -> Unit,
    onStepMorph: () -> Unit,
    onToggleAutoMorph: () -> Unit,
    onResetManifold: () -> Unit,
    onCrystallizeToWorld: () -> Unit,
    modifier: Modifier = Modifier
) {
    val dual = uiState.dualWorld
    val selectedCell = dual.cells.getOrNull(uiState.selectedDualCellIndex) ?: dual.cells.first()
    val reward = dual.rewardBreakdown

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "32-Cell Dual World",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = stringResource(R.string.manifold_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Surface(
                color = if (reward.verified) VerifiedEmerald.copy(alpha = 0.18f) else ObsidianSurfaceElevated,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.border(
                    1.dp,
                    if (reward.verified) VerifiedEmerald else ObsidianOutline,
                    RoundedCornerShape(12.dp)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (reward.verified) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = "Verified Solid",
                            tint = VerifiedEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = "GEN ${dual.generation} · ${(reward.totalReward * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (reward.verified) VerifiedEmerald else DodecaAmber
                    )
                }
            }
        }

        // Target Form Selector
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MorphTarget.entries.forEach { target ->
                val isSelected = dual.target == target
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectTarget(target) },
                    label = { Text(target.displayName) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = DodecaAmber.copy(alpha = 0.24f),
                        selectedLabelColor = DodecaAmber
                    ),
                    modifier = Modifier.testTag("morph_target_${target.name.lowercase()}")
                )
            }
        }

        // Interactive 3D Manifold Viewport (tap any cell in 3D!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(240.dp)
                .clip(RoundedCornerShape(20.dp))
                .border(1.dp, ObsidianOutline, RoundedCornerShape(20.dp))
        ) {
            val manifoldCam = uiState.camera.copy(target = Vec3(0f, 1.35f, 0f), distance = 5.2f)
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("dual32_manifold_canvas")
                    .pointerInput(Unit) {
                        detectDragGestures { change, dragAmount ->
                            change.consume()
                            onOrbitDrag(-dragAmount.x * 0.0085f, dragAmount.y * 0.0065f)
                        }
                    }
                    .pointerInput(dual.cells, uiState.timeSec) {
                        detectTapGestures { tap ->
                            val w = size.width.toFloat()
                            val h = size.height.toFloat()
                            val rotSpeed = uiState.timeSec * 0.22f
                            var bestIdx = uiState.selectedDualCellIndex
                            var bestDist = 48f
                            dual.cells.forEach { cell ->
                                val rad = if (cell.shell == PolyShell.DODECAHEDRON) 0.95f else 1.34f
                                val pos = cell.unitCoord.rotateY(rotSpeed) * rad + Vec3(0f, 1.35f, 0f)
                                val proj = manifoldCam.project(pos, w, h)
                                if (proj != null) {
                                    val d = hypot(proj.x - tap.x, proj.y - tap.y)
                                    if (d < bestDist) {
                                        bestDist = d
                                        bestIdx = cell.index
                                    }
                                }
                            }
                            onSelectCell(bestIdx)
                        }
                    }
            ) {
                renderWorldScene(
                    camera = manifoldCam,
                    formations = emptyList(),
                    dragonParticles = emptyList(),
                    dualWorldCells = dual.cells,
                    selectedDualCellIndex = uiState.selectedDualCellIndex,
                    sceneMode = WorldSceneMode.DUAL_32_WORLD,
                    materialMode = RenderMaterialMode.BOOLEAN_HEX,
                    booleanField = uiState.booleanField,
                    showSwarmPaintOverlay = false,
                    timeSec = uiState.timeSec
                )
            }

            // Legend overlay
            Row(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(10.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(ObsidianBg.copy(alpha = 0.72f))
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("⬟ 12 Dodeca", style = MaterialTheme.typography.labelSmall, color = DodecaAmber)
                Text("△ 20 Icosa", style = MaterialTheme.typography.labelSmall, color = ResonanceCyan)
            }

            IconButton(
                onClick = onResetManifold,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .testTag("dual32_reset_button")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = "Reset 32-cell manifold", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // RL Reward Solid Breakdown Card
        Surface(
            color = ObsidianSurface,
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Reward Solid · ${dual.target.displayName}",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Best ${(dual.bestReward * 100).toInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        color = DodecaAmber
                    )
                }

                RewardBarRow("Target Morphology", reward.targetFitness, DodecaAmber)
                RewardBarRow("Boolean Resonance", reward.resonanceScore, ResonanceCyan)
                RewardBarRow("Structural Balance", reward.balanceScore, HarmonyTeal)
                RewardBarRow("Load Grounding", reward.groundingScore, MorphoViolet)

                // Morphogenesis controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onStepMorph,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dual32_step_button")
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_evolve_step))
                    }
                    Button(
                        onClick = onToggleAutoMorph,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (uiState.autoMorphActive) MorphoViolet else ResonanceCyan
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dual32_automorphe_button")
                    ) {
                        Icon(
                            if (uiState.autoMorphActive) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(if (uiState.autoMorphActive) "Stop" else stringResource(R.string.action_evolve_auto))
                    }
                }

                Button(
                    onClick = onCrystallizeToWorld,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = DodecaAmber,
                        contentColor = ObsidianBg
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dual32_crystallize_button")
                ) {
                    Icon(Icons.Default.RocketLaunch, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.action_crystallize),
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Selected Cell Inspector & Dynamic Role Mutator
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
                            text = "Cell #${selectedCell.index} · ${selectedCell.shell.label}",
                            style = MaterialTheme.typography.titleMedium,
                            color = if (selectedCell.shell == PolyShell.DODECAHEDRON) DodecaAmber else ResonanceCyan
                        )
                        Text(
                            text = "Hex ${selectedCell.cell.hexCode()} · Bonds: ${selectedCell.sameShellNeighbors.size} shell + ${selectedCell.dualNeighbors.size} dual",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .background(selectedCell.cell.toColor())
                            .border(1.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                    )
                }

                // Quick 32-cell index ribbon
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    dual.cells.forEach { c ->
                        val isSel = c.index == selectedCell.index
                        val shellAccent = if (c.shell == PolyShell.DODECAHEDRON) DodecaAmber else ResonanceCyan
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) shellAccent.copy(alpha = 0.25f) else ObsidianSurfaceElevated)
                                .border(
                                    width = if (isSel) 1.5.dp else 1.dp,
                                    color = if (isSel) shellAccent else ObsidianOutline,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable { onSelectCell(c.index) }
                                .testTag("cell_index_${c.index}")
                        ) {
                            Text(
                                text = "${c.index}",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isSel) shellAccent else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                // Dynamic Role Assignment
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SwarmRole.entries.forEach { role ->
                        FilterChip(
                            selected = selectedCell.role == role,
                            onClick = { onAssignCellRole(selectedCell.index, role) },
                            label = { Text(role.label, style = MaterialTheme.typography.labelMedium) },
                            modifier = Modifier.testTag("cell_role_${role.name.lowercase()}")
                        )
                    }
                }

                // Retained Morphogenesis Capabilities
                if (dual.retainedCapabilities.isNotEmpty()) {
                    Text(
                        text = "Retained Capabilities: ${dual.retainedCapabilities.joinToString(" · ")}",
                        style = MaterialTheme.typography.labelSmall,
                        color = HarmonyTeal
                    )
                }
            }
        }
    }
}

@Composable
private fun RewardBarRow(
    label: String,
    value: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "${(value * 100).toInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = color
            )
        }
        LinearProgressIndicator(
            progress = { value.coerceIn(0f, 1f) },
            color = color,
            trackColor = ObsidianSurfaceElevated,
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
        )
    }
}
