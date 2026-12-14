package com.example.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Chair
import androidx.compose.material.icons.filled.FlashOn
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material.icons.filled.ZoomOut
import androidx.compose.material3.AssistChip
import androidx.compose.material3.AssistChipDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.engine.CinematicRenderer.renderWorldScene
import com.example.engine.RenderMaterialMode
import com.example.engine.WorldSceneMode
import com.example.ui.theme.DodecaAmber
import com.example.ui.theme.DragonFireOrange
import com.example.ui.theme.HarmonyTeal
import com.example.ui.theme.MorphoViolet
import com.example.ui.theme.ObsidianBg
import com.example.ui.theme.ObsidianOutline
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.ResonanceCyan
import com.example.ui.theme.VerifiedEmerald

@Composable
fun WorldScreen(
    uiState: DualWorldUiState,
    onSelectScene: (WorldSceneMode) -> Unit,
    onSelectMaterial: (RenderMaterialMode) -> Unit,
    onSelectTool: (WorldInteractionTool) -> Unit,
    onOrbitDrag: (Float, Float) -> Unit,
    onPaintAt: (Float, Float) -> Unit,
    onZoom: (Float) -> Unit,
    onResetCamera: () -> Unit,
    onToggleSim: () -> Unit,
    onToggleAudio: () -> Unit,
    onToggleSit: () -> Unit,
    onToggleWalk: () -> Unit,
    onToggleFire: () -> Unit,
    onCycleDualities: () -> Unit,
    onImpulse: () -> Unit,
    onExpressFromBoolean: () -> Unit,
    onSaveFormation: () -> Unit,
    modifier: Modifier = Modifier
) {
    val activeUnitCount = if (uiState.sceneMode == WorldSceneMode.DUAL_32_WORLD) {
        32
    } else {
        uiState.formations.sumOf { it.totalUnitCount() }
    }
    val visibleFireCount = uiState.dragonParticles.count { it.isVisible }
    val isSitting = uiState.formations.any { it.functionalState.isSitting }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBg)
    ) {
        // 1. Live 3D Cinematic Canvas (handles Orbit OR Direct Swarm Paint!)
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("world_3d_canvas")
                .pointerInput(uiState.interactionTool) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        if (uiState.interactionTool == WorldInteractionTool.ORBIT) {
                            onOrbitDrag(
                                -dragAmount.x * 0.0085f,
                                dragAmount.y * 0.0065f
                            )
                        } else {
                            val nx = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val ny = (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onPaintAt(nx, ny)
                        }
                    }
                }
                .pointerInput(uiState.interactionTool) {
                    detectTapGestures { offset ->
                        if (uiState.interactionTool == WorldInteractionTool.PAINT) {
                            val nx = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val ny = (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onPaintAt(nx, ny)
                        } else {
                            onImpulse()
                        }
                    }
                }
        ) {
            renderWorldScene(
                camera = uiState.camera,
                formations = uiState.formations,
                dragonParticles = uiState.dragonParticles,
                dualWorldCells = uiState.dualWorld.cells,
                selectedDualCellIndex = uiState.selectedDualCellIndex,
                sceneMode = uiState.sceneMode,
                materialMode = uiState.materialMode,
                booleanField = uiState.booleanField,
                showSwarmPaintOverlay = uiState.interactionTool == WorldInteractionTool.PAINT,
                timeSec = uiState.timeSec
            )
        }

        // 2. Top HUD: Scene Mode Chips + Live Telemetry
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = ObsidianSurface.copy(alpha = 0.86f),
                shape = RoundedCornerShape(18.dp),
                tonalElevation = 4.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ObsidianOutline.copy(alpha = 0.7f), RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = uiState.sceneMode.title,
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = uiState.sceneMode.subtitle,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            IconButton(
                                onClick = onToggleAudio,
                                modifier = Modifier.testTag("world_audio_toggle")
                            ) {
                                Icon(
                                    imageVector = if (uiState.audioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                                    contentDescription = stringResource(
                                        if (uiState.audioEnabled) R.string.action_audio_on else R.string.action_audio_off
                                    ),
                                    tint = if (uiState.audioEnabled) HarmonyTeal else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(
                                onClick = onToggleSim,
                                modifier = Modifier.testTag("world_play_pause_button")
                            ) {
                                Icon(
                                    imageVector = if (uiState.isSimulating) Icons.Default.Pause else Icons.Default.PlayArrow,
                                    contentDescription = stringResource(
                                        if (uiState.isSimulating) R.string.action_pause else R.string.action_play
                                    ),
                                    tint = ResonanceCyan
                                )
                            }
                            IconButton(
                                onClick = onSaveFormation,
                                modifier = Modifier.testTag("world_save_formation_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.BookmarkAdd,
                                    contentDescription = "Save formation to library",
                                    tint = DodecaAmber
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Telemetry strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TelemetryPill(
                            label = "UNITS",
                            value = "$activeUnitCount",
                            accent = ResonanceCyan
                        )
                        TelemetryPill(
                            label = "DUALITIES",
                            value = "${uiState.dualitySnapCount}/4",
                            accent = if (uiState.dualitySnapCount >= 3) DodecaAmber else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        TelemetryPill(
                            label = "FIRE",
                            value = "$visibleFireCount",
                            accent = DragonFireOrange
                        )
                        TelemetryPill(
                            label = "RES",
                            value = "${(uiState.booleanMetrics.resonance * 100).toInt()}%",
                            accent = HarmonyTeal
                        )
                    }
                }
            }

            // Scene Mode selector row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WorldSceneMode.entries.forEach { mode ->
                    val selected = uiState.sceneMode == mode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectScene(mode) },
                        label = {
                            Text(
                                text = mode.title,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ResonanceCyan.copy(alpha = 0.22f),
                            selectedLabelColor = ResonanceCyan,
                            containerColor = ObsidianSurface.copy(alpha = 0.85f)
                        ),
                        modifier = Modifier.testTag("scene_chip_${mode.name.lowercase()}")
                    )
                }
            }
        }

        // 3. Right Floating Camera & Tool Controls
        Surface(
            color = ObsidianSurface.copy(alpha = 0.84f),
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp)
                .border(1.dp, ObsidianOutline.copy(alpha = 0.65f), RoundedCornerShape(24.dp))
        ) {
            Column(
                modifier = Modifier.padding(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                IconButton(
                    onClick = {
                        val next = if (uiState.interactionTool == WorldInteractionTool.ORBIT) {
                            WorldInteractionTool.PAINT
                        } else {
                            WorldInteractionTool.ORBIT
                        }
                        onSelectTool(next)
                    },
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(
                            if (uiState.interactionTool == WorldInteractionTool.PAINT) {
                                MorphoViolet.copy(alpha = 0.28f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .testTag("world_tool_toggle")
                ) {
                    Icon(
                        imageVector = if (uiState.interactionTool == WorldInteractionTool.PAINT) {
                            Icons.Default.Brush
                        } else {
                            Icons.Default.ViewInAr
                        },
                        contentDescription = uiState.interactionTool.label,
                        tint = if (uiState.interactionTool == WorldInteractionTool.PAINT) MorphoViolet else ResonanceCyan
                    )
                }
                IconButton(
                    onClick = { onZoom(-0.9f) },
                    modifier = Modifier.testTag("world_zoom_in")
                ) {
                    Icon(Icons.Default.ZoomIn, contentDescription = "Zoom in", tint = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(
                    onClick = { onZoom(0.9f) },
                    modifier = Modifier.testTag("world_zoom_out")
                ) {
                    Icon(Icons.Default.ZoomOut, contentDescription = "Zoom out", tint = MaterialTheme.colorScheme.onSurface)
                }
                IconButton(
                    onClick = onResetCamera,
                    modifier = Modifier.testTag("world_reset_camera")
                ) {
                    Icon(
                        Icons.Default.Refresh,
                        contentDescription = stringResource(R.string.action_reset_camera),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // 4. Bottom Unified Control Dock: Material Modes + Functional Embodied Actions
        Surface(
            color = ObsidianSurface.copy(alpha = 0.90f),
            shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .border(1.dp, ObsidianOutline.copy(alpha = 0.65f), RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp))
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // Material Renderer Mode (Cinematic / Boolean 6-Line / Physics Bonds)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "MATERIAL",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    RenderMaterialMode.entries.forEach { mat ->
                        val active = uiState.materialMode == mat
                        FilterChip(
                            selected = active,
                            onClick = { onSelectMaterial(mat) },
                            label = { Text(mat.label, style = MaterialTheme.typography.labelMedium) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MorphoViolet.copy(alpha = 0.25f),
                                selectedLabelColor = MorphoViolet
                            ),
                            modifier = Modifier.testTag("material_chip_${mat.name.lowercase()}")
                        )
                    }
                }

                // Functional Formation Capabilities & Physics Actions
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (uiState.sceneMode == WorldSceneMode.UNIFIED_BODY_CHAIR) {
                        AssistChip(
                            onClick = onToggleSit,
                            label = { Text(if (isSitting) "Stand Up" else "Sit on Chair") },
                            leadingIcon = {
                                Icon(
                                    Icons.Default.Chair,
                                    contentDescription = null,
                                    tint = if (isSitting) VerifiedEmerald else DodecaAmber
                                )
                            },
                            colors = AssistChipDefaults.assistChipColors(
                                containerColor = if (isSitting) VerifiedEmerald.copy(alpha = 0.18f) else ObsidianSurfaceElevated
                            ),
                            modifier = Modifier.testTag("action_sit_chair")
                        )
                        AssistChip(
                            onClick = onToggleWalk,
                            label = { Text(if (uiState.isWalking) "Pause Walk" else "Walk Cycle") },
                            leadingIcon = {
                                Icon(
                                    Icons.AutoMirrored.Filled.DirectionsWalk,
                                    contentDescription = null,
                                    tint = if (uiState.isWalking) ResonanceCyan else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            },
                            modifier = Modifier.testTag("action_walk_toggle")
                        )
                    }

                    AssistChip(
                        onClick = onToggleFire,
                        label = { Text(if (uiState.fireEnabled) "Fire Active" else "Ignite Fire") },
                        leadingIcon = {
                            Icon(
                                Icons.Default.LocalFireDepartment,
                                contentDescription = null,
                                tint = if (uiState.fireEnabled) DragonFireOrange else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        },
                        modifier = Modifier.testTag("action_fire_toggle")
                    )

                    AssistChip(
                        onClick = onCycleDualities,
                        label = { Text("Dualities ${uiState.dualitySnapCount}/4") },
                        leadingIcon = {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = DodecaAmber)
                        },
                        modifier = Modifier.testTag("action_cycle_dualities")
                    )

                    AssistChip(
                        onClick = onExpressFromBoolean,
                        label = { Text("Apply Paint") },
                        leadingIcon = {
                            Icon(Icons.Default.Brush, contentDescription = null, tint = MorphoViolet)
                        },
                        modifier = Modifier.testTag("action_apply_boolean")
                    )

                    AssistChip(
                        onClick = onImpulse,
                        label = { Text("Impulse") },
                        leadingIcon = {
                            Icon(Icons.Default.FlashOn, contentDescription = null, tint = HarmonyTeal)
                        },
                        modifier = Modifier.testTag("action_physics_impulse")
                    )
                }
            }
        }
    }
}

@Composable
private fun TelemetryPill(
    label: String,
    value: String,
    accent: Color
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(ObsidianSurfaceElevated)
            .padding(horizontal = 8.dp, vertical = 4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(accent)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
            color = accent
        )
    }
}
