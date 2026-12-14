package com.example.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private sealed interface RenderItem {
    val depth: Float
}

private data class UnitRenderItem(
    override val depth: Float,
    val formationId: String,
    val formationKind: FormationKind,
    val unit: SwarmUnit,
    val worldPos: Vec3,
    val proj: ProjectedPoint,
    val lightDot: Float
) : RenderItem

private data class ParticleRenderItem(
    override val depth: Float,
    val particle: DragonParticle,
    val proj: ProjectedPoint
) : RenderItem

private data class DualCellRenderItem(
    override val depth: Float,
    val cell32: DualCell32,
    val proj: ProjectedPoint,
    val isSelected: Boolean
) : RenderItem

/**
 * Reusable live 3D rendering pipeline for arbitrary SwarmFormations, 32-Cell Dual World,
 * Boolean 6-line materials, occlusion shadows, and Dragon3D 25-state particles.
 */
object CinematicRenderer {

    private val keyLightDir = Vec3(0.48f, 0.82f, 0.31f).normalized()

    fun DrawScope.renderWorldScene(
        camera: CameraState,
        formations: List<SwarmFormation>,
        dragonParticles: List<DragonParticle>,
        dualWorldCells: List<DualCell32>,
        selectedDualCellIndex: Int?,
        sceneMode: WorldSceneMode,
        materialMode: RenderMaterialMode,
        booleanField: BooleanPictureField,
        showSwarmPaintOverlay: Boolean,
        timeSec: Float
    ) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) return

        // 1. Atmospheric background & subtle floor horizon
        drawRect(
            brush = Brush.radialGradient(
                colors = listOf(Color(0xFF131D36), Color(0xFF070A12)),
                center = Offset(w * 0.5f, h * 0.42f),
                radius = maxOf(w, h) * 0.78f
            )
        )

        // 2. Ground stage grid & radial resonance ring
        drawFloorStage(camera, w, h, timeSec)

        // 3. Collect all depth-sorted renderables & occlusion shadows
        val items = mutableListOf<RenderItem>()

        if (sceneMode == WorldSceneMode.DUAL_32_WORLD) {
            drawDual32Manifold(
                camera = camera,
                cells = dualWorldCells,
                selectedIndex = selectedDualCellIndex,
                materialMode = materialMode,
                timeSec = timeSec,
                w = w,
                h = h,
                outItems = items
            )
        } else {
            // Render all unified SwarmFormations
            formations.forEach { formation ->
                val flattened = formation.allUnitsFlattened()
                val posById = flattened.associate { (u, p) -> u.unitId to p }

                // Occlusion shadow projection onto y = 0 plane along keyLightDir
                flattened.forEach { (unit, wp) ->
                    val shadowOffset = Vec3(
                        wp.x - (wp.y / keyLightDir.y.coerceAtLeast(0.2f)) * keyLightDir.x * 0.45f,
                        0.01f,
                        wp.z - (wp.y / keyLightDir.y.coerceAtLeast(0.2f)) * keyLightDir.z * 0.45f
                    )
                    val sp = camera.project(shadowOffset, w, h)
                    if (sp != null) {
                        val rx = (unit.expression.radius * sp.scale * 1.15f).coerceIn(4f, 64f)
                        val ry = (rx * 0.48f).coerceAtLeast(2f)
                        drawOval(
                            color = Color.Black.copy(alpha = (0.36f / (1f + wp.y * 0.4f)).coerceIn(0.08f, 0.38f)),
                            topLeft = Offset(sp.x - rx, sp.y - ry),
                            size = Size(rx * 2f, ry * 2f)
                        )
                    }
                }

                // Bonded topology lines (drawn before/under nodes, or highlighted in Physics mode)
                flattened.forEach { (unit, wp) ->
                    val p1 = camera.project(wp, w, h) ?: return@forEach
                    unit.bondedUnitIds.forEach { targetId ->
                        val targetPos = posById[targetId] ?: return@forEach
                        val p2 = camera.project(targetPos, w, h) ?: return@forEach
                        val bondColor = when (materialMode) {
                            RenderMaterialMode.PHYSICS_BONDS -> Color(0xFF00E5C3).copy(alpha = 0.78f)
                            RenderMaterialMode.BOOLEAN_HEX -> Color(0xFFA78BFA).copy(alpha = 0.65f)
                            RenderMaterialMode.CINEMATIC -> unit.expression.cell.toColor(0.55f)
                        }
                        drawLine(
                            color = bondColor,
                            start = Offset(p1.x, p1.y),
                            end = Offset(p2.x, p2.y),
                            strokeWidth = (if (materialMode == RenderMaterialMode.PHYSICS_BONDS) 3.4f else 2.2f),
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Functional support indicator (Body sitting on Chair)
                if (formation.kind == FormationKind.BODY && formation.functionalState.isSitting) {
                    val sitProj = camera.project(formation.worldPos + Vec3(0f, 0.68f, 0f), w, h)
                    if (sitProj != null) {
                        drawCircle(
                            color = Color(0xFF34D399).copy(alpha = 0.35f),
                            radius = 28f,
                            center = Offset(sitProj.x, sitProj.y),
                            style = Stroke(width = 2.5f)
                        )
                    }
                }

                // Add units to depth buffer
                flattened.forEach { (unit, wp) ->
                    val proj = camera.project(wp, w, h) ?: return@forEach
                    val normalApprox = (wp - (formation.worldPos + Vec3(0f, 0.8f, 0f))).normalized()
                    val light = (normalApprox.dot(keyLightDir) * 0.5f + 0.5f).coerceIn(0.18f, 1f)
                    items.add(
                        UnitRenderItem(
                            depth = proj.depth,
                            formationId = formation.id,
                            formationKind = formation.kind,
                            unit = unit,
                            worldPos = wp,
                            proj = proj,
                            lightDot = light
                        )
                    )
                }
            }
        }

        // 4. Add Dragon3D 25-state particles (visible ONLY after >= 3 dualities snap)
        dragonParticles.forEach { dp ->
            if (dp.isVisible) {
                val proj = camera.project(Vec3(dp.x, dp.y, dp.z), w, h)
                if (proj != null) {
                    items.add(ParticleRenderItem(proj.depth, dp, proj))
                }
            }
        }

        // 5. Depth sort back-to-front (painter's algorithm)
        items.sortByDescending { it.depth }

        items.forEach { item ->
            when (item) {
                is UnitRenderItem -> drawSwarmUnitNode(item, materialMode)
                is ParticleRenderItem -> drawDragonParticleNode(item, materialMode)
                is DualCellRenderItem -> drawDual32CellNode(item, materialMode)
            }
        }

        // 6. Optional live 120-particle HexCodec Swarm Paint projection
        if (showSwarmPaintOverlay) {
            booleanField.particles.forEach { p ->
                val px = p.x * w
                val py = p.y * h
                val col = Color(
                    red = (p.r4 * 17) / 255f,
                    green = (p.g4 * 17) / 255f,
                    blue = (p.b4 * 17) / 255f,
                    alpha = 0.72f
                )
                drawCircle(
                    color = col,
                    radius = (3.2f * p.sizeWeight).coerceIn(2f, 8f),
                    center = Offset(px, py)
                )
            }
        }
    }

    private fun DrawScope.drawFloorStage(
        camera: CameraState,
        w: Float,
        h: Float,
        timeSec: Float
    ) {
        val gridHalf = 3
        val step = 0.85f
        for (i in -gridHalf..gridHalf) {
            val a = camera.project(Vec3(i * step, 0f, -gridHalf * step), w, h)
            val b = camera.project(Vec3(i * step, 0f, gridHalf * step), w, h)
            if (a != null && b != null) {
                drawLine(
                    color = Color(0xFF1F2D4D).copy(alpha = 0.55f),
                    start = Offset(a.x, a.y),
                    end = Offset(b.x, b.y),
                    strokeWidth = 1.2f
                )
            }
            val c = camera.project(Vec3(-gridHalf * step, 0f, i * step), w, h)
            val d = camera.project(Vec3(gridHalf * step, 0f, i * step), w, h)
            if (c != null && d != null) {
                drawLine(
                    color = Color(0xFF1F2D4D).copy(alpha = 0.55f),
                    start = Offset(c.x, c.y),
                    end = Offset(d.x, d.y),
                    strokeWidth = 1.2f
                )
            }
        }

        // Pulsing resonance circle on floor
        val ringSegments = 36
        val radius = 2.15f + sin(timeSec * 1.4f) * 0.04f
        var prev: ProjectedPoint? = null
        for (s in 0..ringSegments) {
            val ang = (s / ringSegments.toFloat()) * (2f * Math.PI.toFloat())
            val pt = camera.project(Vec3(cos(ang) * radius, 0.01f, sin(ang) * radius), w, h)
            if (prev != null && pt != null) {
                drawLine(
                    color = Color(0xFF38BDF8).copy(alpha = 0.25f),
                    start = Offset(prev.x, prev.y),
                    end = Offset(pt.x, pt.y),
                    strokeWidth = 1.6f
                )
            }
            prev = pt
        }
    }

    private fun DrawScope.drawSwarmUnitNode(
        item: UnitRenderItem,
        materialMode: RenderMaterialMode
    ) {
        val p = item.proj
        val r = (item.unit.expression.radius * p.scale).coerceIn(6f, 78f)
        val baseColor = item.unit.expression.cell.toColor(1f)
        val center = Offset(p.x, p.y)

        when (materialMode) {
            RenderMaterialMode.CINEMATIC -> {
                // Rim + shaded sphere look
                val lit = Color(
                    red = (baseColor.red * (0.45f + 0.55f * item.lightDot)).coerceIn(0f, 1f),
                    green = (baseColor.green * (0.45f + 0.55f * item.lightDot)).coerceIn(0f, 1f),
                    blue = (baseColor.blue * (0.45f + 0.55f * item.lightDot)).coerceIn(0f, 1f),
                    alpha = 0.96f
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.55f), lit, Color(0xFF0A0F1E)),
                        center = Offset(p.x - r * 0.28f, p.y - r * 0.28f),
                        radius = r * 1.35f
                    ),
                    radius = r,
                    center = center
                )
                drawCircle(
                    color = baseColor.copy(alpha = 0.55f),
                    radius = r,
                    center = center,
                    style = Stroke(width = 1.4f)
                )
            }
            RenderMaterialMode.BOOLEAN_HEX -> {
                // Render the 6 binary lines of the BooleanCell directly on the 3D cell!
                drawRect(
                    color = baseColor.copy(alpha = 0.22f),
                    topLeft = Offset(p.x - r, p.y - r),
                    size = Size(r * 2f, r * 2f)
                )
                drawRect(
                    color = baseColor,
                    topLeft = Offset(p.x - r, p.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = Stroke(width = 1.8f)
                )
                drawHexagramLines(
                    cell = item.unit.expression.cell,
                    center = center,
                    halfWidth = r * 0.72f,
                    halfHeight = r * 0.72f,
                    color = baseColor
                )
            }
            RenderMaterialMode.PHYSICS_BONDS -> {
                val roleColor = when (item.unit.expression.role) {
                    SwarmRole.STRUCTURE -> Color(0xFFFFB347)
                    SwarmRole.JOINT -> Color(0xFFA78BFA)
                    SwarmRole.LUMINANCE -> Color(0xFF38BDF8)
                    SwarmRole.PROPULSION -> Color(0xFFFF6B35)
                    SwarmRole.SENSORY -> Color(0xFF00E5C3)
                    SwarmRole.DORMANT -> Color(0xFF64748B)
                }
                drawCircle(
                    color = roleColor.copy(alpha = 0.28f),
                    radius = r * 1.15f,
                    center = center
                )
                drawCircle(
                    color = roleColor,
                    radius = r * 0.75f,
                    center = center,
                    style = Stroke(width = 2.4f)
                )
                // Normal / gravity vector line
                drawLine(
                    color = Color(0xFFF1F5F9).copy(alpha = 0.7f),
                    start = center,
                    end = Offset(p.x, p.y + r * 1.4f),
                    strokeWidth = 1.5f
                )
            }
        }
    }

    private fun DrawScope.drawDragonParticleNode(
        item: ParticleRenderItem,
        materialMode: RenderMaterialMode
    ) {
        val dp = item.particle
        val p = item.proj
        val r = (dp.size * p.scale * (0.65f + dp.temp * 0.7f)).coerceIn(3f, 44f)
        val col = Color(
            red = (dp.r4 * 17) / 255f,
            green = (dp.g4 * 17) / 255f,
            blue = (dp.b4 * 17) / 255f,
            alpha = (dp.temp * 0.85f).coerceIn(0.15f, 0.92f)
        )
        if (materialMode == RenderMaterialMode.BOOLEAN_HEX) {
            drawRect(
                color = col,
                topLeft = Offset(p.x - r * 0.8f, p.y - r * 0.8f),
                size = Size(r * 1.6f, r * 1.6f),
                style = Stroke(width = 1.5f)
            )
        } else {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFFF3C4).copy(alpha = dp.temp * 0.9f), col, Color.Transparent),
                    center = Offset(p.x, p.y),
                    radius = r * 1.5f
                ),
                radius = r * 1.5f,
                center = Offset(p.x, p.y)
            )
        }
    }

    private fun DrawScope.drawDual32Manifold(
        camera: CameraState,
        cells: List<DualCell32>,
        selectedIndex: Int?,
        materialMode: RenderMaterialMode,
        timeSec: Float,
        w: Float,
        h: Float,
        outItems: MutableList<RenderItem>
    ) {
        val rotSpeed = timeSec * 0.22f
        val animatedCoords = cells.map { cell ->
            val rotated = cell.unitCoord.rotateY(rotSpeed)
            val rad = if (cell.shell == PolyShell.DODECAHEDRON) 0.95f else 1.34f
            rotated * rad + Vec3(0f, 1.35f, 0f)
        }

        // Draw polyhedral edges & dual-shell cross-bonds
        cells.forEachIndexed { idx, cell ->
            val p1 = camera.project(animatedCoords[idx], w, h) ?: return@forEachIndexed
            cell.sameShellNeighbors.forEach { nIdx ->
                if (nIdx > idx && nIdx < cells.size) {
                    val p2 = camera.project(animatedCoords[nIdx], w, h) ?: return@forEach
                    val edgeColor = if (cell.shell == PolyShell.DODECAHEDRON) {
                        Color(0xFFFFB347).copy(alpha = 0.55f)
                    } else {
                        Color(0xFF38BDF8).copy(alpha = 0.45f)
                    }
                    drawLine(
                        color = edgeColor,
                        start = Offset(p1.x, p1.y),
                        end = Offset(p2.x, p2.y),
                        strokeWidth = if (cell.shell == PolyShell.DODECAHEDRON) 2.2f else 1.5f
                    )
                }
            }
            cell.dualNeighbors.forEach { dIdx ->
                if (dIdx < cells.size && (idx == selectedIndex || dIdx == selectedIndex || materialMode == RenderMaterialMode.PHYSICS_BONDS)) {
                    val p2 = camera.project(animatedCoords[dIdx], w, h) ?: return@forEach
                    drawLine(
                        color = Color(0xFFA78BFA).copy(alpha = 0.62f),
                        start = Offset(p1.x, p1.y),
                        end = Offset(p2.x, p2.y),
                        strokeWidth = 1.6f
                    )
                }
            }
            outItems.add(
                DualCellRenderItem(
                    depth = p1.depth,
                    cell32 = cell,
                    proj = p1,
                    isSelected = idx == selectedIndex
                )
            )
        }
    }

    private fun DrawScope.drawDual32CellNode(
        item: DualCellRenderItem,
        materialMode: RenderMaterialMode
    ) {
        val c = item.cell32
        val p = item.proj
        val baseR = if (c.shell == PolyShell.DODECAHEDRON) 0.14f else 0.11f
        val r = (baseR * p.scale * (if (c.role == SwarmRole.DORMANT) 0.65f else 1.05f)).coerceIn(7f, 44f)
        val center = Offset(p.x, p.y)
        val fillColor = c.cell.toColor(if (c.role == SwarmRole.DORMANT) 0.35f else 0.92f)

        if (item.isSelected) {
            drawCircle(
                color = Color(0xFFFFFFFF),
                radius = r * 1.45f,
                center = center,
                style = Stroke(width = 2.6f)
            )
        }

        if (c.shell == PolyShell.DODECAHEDRON) {
            // Pentagon glyph for the 12 Dodecahedral cells
            drawPolygon(center = center, radius = r, sides = 5, fill = fillColor, stroke = Color(0xFFFFB347))
        } else {
            // Triangle glyph for the 20 Icosahedral cells
            drawPolygon(center = center, radius = r, sides = 3, fill = fillColor, stroke = Color(0xFF38BDF8))
        }

        if (materialMode == RenderMaterialMode.BOOLEAN_HEX) {
            drawHexagramLines(
                cell = c.cell,
                center = center,
                halfWidth = r * 0.55f,
                halfHeight = r * 0.55f,
                color = Color.White.copy(alpha = 0.9f)
            )
        }
    }

    private fun DrawScope.drawPolygon(
        center: Offset,
        radius: Float,
        sides: Int,
        fill: Color,
        stroke: Color
    ) {
        val path = Path()
        for (i in 0 until sides) {
            val angle = -Math.PI / 2.0 + (2.0 * Math.PI * i) / sides
            val x = center.x + (cos(angle) * radius).toFloat()
            val y = center.y + (sin(angle) * radius).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, color = fill)
        drawPath(path, color = stroke, style = Stroke(width = 2.0f))
    }

    fun DrawScope.drawHexagramLines(
        cell: BooleanCell,
        center: Offset,
        halfWidth: Float,
        halfHeight: Float,
        color: Color
    ) {
        val totalH = halfHeight * 2f
        val lineSpacing = totalH / 5f
        val strokeW = (totalH / 12f).coerceIn(1.5f, 4f)
        for (lineIdx in 0 until 6) {
            // Bottom line = 0, top line = 5
            val y = center.y + halfHeight - lineIdx * lineSpacing
            val isYang = cell.lineBit(lineIdx)
            val isChanging = cell.isChangingBit(lineIdx)
            val lineColor = if (isChanging) Color(0xFFFFB347) else color

            if (isYang) {
                drawLine(
                    color = lineColor,
                    start = Offset(center.x - halfWidth, y),
                    end = Offset(center.x + halfWidth, y),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            } else {
                val gap = halfWidth * 0.24f
                drawLine(
                    color = lineColor,
                    start = Offset(center.x - halfWidth, y),
                    end = Offset(center.x - gap, y),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = lineColor,
                    start = Offset(center.x + gap, y),
                    end = Offset(center.x + halfWidth, y),
                    strokeWidth = strokeW,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}
