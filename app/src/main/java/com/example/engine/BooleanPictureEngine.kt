package com.example.engine

import androidx.compose.ui.graphics.Color
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * HexCodec Boolean Visual Cell:
 * - 6 binary lines (bits 0..5)
 * - 4 bits per RGB color channel (0..15)
 * - Changing-line transformation mask (bits 0..5)
 * - Memory of successful hexagram state
 * - Resonance / Harmony / Dissonance algebra
 */
data class BooleanCell(
    val lines: Int = 0b101010,
    val changingMask: Int = 0b000001,
    val r4: Int = 4,
    val g4: Int = 11,
    val b4: Int = 15,
    val memoryLines: Int = 0b111000
) {
    val cleanLines: Int get() = lines and 0x3F
    val cleanChanging: Int get() = changingMask and 0x3F
    val cleanMemory: Int get() = memoryLines and 0x3F

    val lowerTrigram: Int get() = cleanLines and 0x07
    val upperTrigram: Int get() = (cleanLines shr 3) and 0x07

    val yangCount: Int get() = Integer.bitCount(cleanLines)

    fun nextTransformed(): BooleanCell {
        val nextLines = cleanLines xor cleanChanging
        // Channel modulation follows trigram transition energy
        val delta = Integer.bitCount(cleanChanging)
        val nr = ((r4 + ((nextLines and 0x03) - 1) * delta).coerceIn(1, 15))
        val ng = ((g4 + (((nextLines shr 2) and 0x03) - 1)).coerceIn(1, 15))
        val nb = ((b4 + (((nextLines shr 4) and 0x03) - 1)).coerceIn(1, 15))
        val nextMask = ((cleanChanging shl 1) or (cleanChanging ushr 5)) and 0x3F
        return copy(
            lines = nextLines,
            changingMask = if (nextMask == 0) 0b000001 else nextMask,
            r4 = nr,
            g4 = ng,
            b4 = nb
        )
    }

    fun toggleLine(bitIndex: Int): BooleanCell {
        val bit = 1 shl (bitIndex.coerceIn(0, 5))
        val updated = cleanLines xor bit
        // Update 4-bit color channels deterministically from the 6-bit state
        val r = ((updated and 0x03) * 4 + ((updated shr 3) and 0x01) * 3 + 2).coerceIn(0, 15)
        val g = (((updated shr 2) and 0x03) * 4 + ((updated shr 4) and 0x01) * 3 + 2).coerceIn(0, 15)
        val b = (((updated shr 4) and 0x03) * 4 + ((updated shr 0) and 0x01) * 3 + 2).coerceIn(0, 15)
        return copy(lines = updated, r4 = r, g4 = g, b4 = b)
    }

    fun toggleChangingLine(bitIndex: Int): BooleanCell {
        val bit = 1 shl (bitIndex.coerceIn(0, 5))
        return copy(changingMask = cleanChanging xor bit)
    }

    fun memorize(): BooleanCell = copy(memoryLines = cleanLines)

    fun recallMemory(): BooleanCell = copy(lines = cleanMemory)

    /**
     * Resonance: shared active line structure + complementary trigram coupling (0f..1f)
     */
    fun resonanceWith(other: BooleanCell): Float {
        val sameBits = 6 - Integer.bitCount(cleanLines xor other.cleanLines)
        val memoryMatch = 6 - Integer.bitCount(cleanLines xor cleanMemory)
        return ((sameBits * 0.7f + memoryMatch * 0.3f) / 6f).coerceIn(0f, 1f)
    }

    /**
     * Harmony: balanced 4-bit color coherence & complementary yin/yang parity
     */
    fun harmonyWith(other: BooleanCell): Float {
        val dr = abs(r4 - other.r4) / 15f
        val dg = abs(g4 - other.g4) / 15f
        val db = abs(b4 - other.b4) / 15f
        val colorCoherence = 1f - ((dr + dg + db) / 3f)
        val yangBalance = 1f - abs((yangCount + other.yangCount) - 6) / 6f
        return (colorCoherence * 0.65f + yangBalance * 0.35f).coerceIn(0f, 1f)
    }

    /**
     * Dissonance: active changing-line tension & Hamming divergence
     */
    fun dissonanceWith(other: BooleanCell): Float {
        val xorBits = Integer.bitCount(cleanLines xor other.cleanLines) / 6f
        val changeHeat = Integer.bitCount(cleanChanging or other.cleanChanging) / 6f
        return (xorBits * 0.6f + changeHeat * 0.4f).coerceIn(0f, 1f)
    }

    fun toColor(alpha: Float = 1f): Color {
        return Color(
            red = (r4.coerceIn(0, 15) * 17) / 255f,
            green = (g4.coerceIn(0, 15) * 17) / 255f,
            blue = (b4.coerceIn(0, 15) * 17) / 255f,
            alpha = alpha
        )
    }

    fun hexCode(): String {
        val l = cleanLines.toString(16).padStart(2, '0').uppercase()
        val rgb = ((r4 and 0xF) shl 8) or ((g4 and 0xF) shl 4) or (b4 and 0xF)
        return "$l:${rgb.toString(16).padStart(3, '0').uppercase()}"
    }

    fun lineBit(idx: Int): Boolean = ((cleanLines shr idx) and 1) == 1
    fun isChangingBit(idx: Int): Boolean = ((cleanChanging shr idx) and 1) == 1

    companion object {
        fun fromRgb444(r4: Int, g4: Int, b4: Int, lines: Int = 0b101101): BooleanCell {
            return BooleanCell(
                lines = lines and 0x3F,
                changingMask = (lines xor 0b010010) and 0x3F,
                r4 = r4.coerceIn(0, 15),
                g4 = g4.coerceIn(0, 15),
                b4 = b4.coerceIn(0, 15),
                memoryLines = lines and 0x3F
            )
        }

        fun decodeHex(token: String): BooleanCell? {
            val parts = token.split(":")
            if (parts.size != 2) return null
            val l = parts[0].toIntOrNull(16) ?: return null
            val rgb = parts[1].toIntOrNull(16) ?: return null
            return BooleanCell(
                lines = l and 0x3F,
                changingMask = 0b000101,
                r4 = (rgb shr 8) and 0xF,
                g4 = (rgb shr 4) and 0xF,
                b4 = rgb and 0xF,
                memoryLines = l and 0x3F
            )
        }
    }
}

/**
 * HexCodec Swarm Painting Particle (from hexcodec/swarm_art.mjs: 120 starting population,
 * experimental relative sizes, painting directly into the shared Boolean visual material).
 */
data class SwarmArtParticle(
    val id: Int,
    val x: Float, // normalized 0..1
    val y: Float, // normalized 0..1
    val vx: Float,
    val vy: Float,
    val sizeWeight: Float, // relative experimental size (0.4f..2.2f)
    val hexLines: Int,
    val r4: Int,
    val g4: Int,
    val b4: Int
)

data class BooleanMetrics(
    val resonance: Float,
    val harmony: Float,
    val dissonance: Float,
    val activeChangingLines: Int
)

/**
 * Unified 8x6 (48-cell) Boolean Picture Field + 120-Particle Swarm Art surface.
 * This same Boolean material maps directly onto 3D Swarm bodies & Dual-32 cells.
 */
data class BooleanPictureField(
    val cols: Int = 8,
    val rows: Int = 6,
    val cells: List<BooleanCell> = createDefaultCells(8, 6),
    val particles: List<SwarmArtParticle> = createSwarmArtParticles(120),
    val stepCount: Int = 0
) {
    fun cellAt(col: Int, row: Int): BooleanCell {
        val c = col.coerceIn(0, cols - 1)
        val r = row.coerceIn(0, rows - 1)
        return cells[r * cols + c]
    }

    fun sampleNormalized(u: Float, v: Float): BooleanCell {
        val col = (u.coerceIn(0f, 0.999f) * cols).toInt()
        val row = (v.coerceIn(0f, 0.999f) * rows).toInt()
        return cellAt(col, row)
    }

    fun computeMetrics(): BooleanMetrics {
        if (cells.isEmpty()) return BooleanMetrics(0f, 0f, 0f, 0)
        var resSum = 0f
        var harSum = 0f
        var disSum = 0f
        var pairs = 0
        var changingSum = 0
        for (r in 0 until rows) {
            for (c in 0 until cols) {
                val cell = cellAt(c, r)
                changingSum += Integer.bitCount(cell.cleanChanging)
                if (c + 1 < cols) {
                    val right = cellAt(c + 1, r)
                    resSum += cell.resonanceWith(right)
                    harSum += cell.harmonyWith(right)
                    disSum += cell.dissonanceWith(right)
                    pairs++
                }
                if (r + 1 < rows) {
                    val down = cellAt(c, r + 1)
                    resSum += cell.resonanceWith(down)
                    harSum += cell.harmonyWith(down)
                    disSum += cell.dissonanceWith(down)
                    pairs++
                }
            }
        }
        val denom = pairs.coerceAtLeast(1).toFloat()
        return BooleanMetrics(
            resonance = resSum / denom,
            harmony = harSum / denom,
            dissonance = disSum / denom,
            activeChangingLines = changingSum
        )
    }

    fun stepHexCodec(dt: Float): BooleanPictureField {
        val nextParticles = particles.map { p ->
            val cell = sampleNormalized(p.x, p.y)
            val angle = (cell.cleanLines / 63f) * (2f * Math.PI.toFloat()) + stepCount * 0.03f
            val steerX = cos(angle) * 0.14f
            val steerY = sin(angle) * 0.14f
            var nvx = (p.vx * 0.92f + steerX * dt)
            var nvy = (p.vy * 0.92f + steerY * dt)
            var nx = p.x + nvx * dt
            var ny = p.y + nvy * dt
            if (nx < 0.02f || nx > 0.98f) {
                nvx = -nvx * 0.8f
                nx = nx.coerceIn(0.02f, 0.98f)
            }
            if (ny < 0.02f || ny > 0.98f) {
                nvy = -nvy * 0.8f
                ny = ny.coerceIn(0.02f, 0.98f)
            }
            p.copy(
                x = nx,
                y = ny,
                vx = nvx,
                vy = nvy,
                r4 = ((p.r4 + cell.r4) / 2).coerceIn(1, 15),
                g4 = ((p.g4 + cell.g4) / 2).coerceIn(1, 15),
                b4 = ((p.b4 + cell.b4) / 2).coerceIn(1, 15)
            )
        }

        // Cells update from both their changing lines and particle deposition
        val nextCells = cells.mapIndexed { idx, cell ->
            if (stepCount % 12 == idx % 12) {
                cell.nextTransformed()
            } else {
                cell
            }
        }
        return copy(cells = nextCells, particles = nextParticles, stepCount = stepCount + 1)
    }

    fun paintAt(normX: Float, normY: Float, brushCell: BooleanCell): BooleanPictureField {
        val targetCol = (normX.coerceIn(0f, 0.999f) * cols).toInt()
        val targetRow = (normY.coerceIn(0f, 0.999f) * rows).toInt()
        val updatedCells = cells.mapIndexed { index, cell ->
            val r = index / cols
            val c = index % cols
            if (r == targetRow && c == targetCol) {
                brushCell.copy(memoryLines = cell.cleanMemory)
            } else if (abs(r - targetRow) <= 1 && abs(c - targetCol) <= 1) {
                // Spatial coherence bleed to neighbor cells
                cell.copy(
                    r4 = ((cell.r4 * 2 + brushCell.r4) / 3).coerceIn(0, 15),
                    g4 = ((cell.g4 * 2 + brushCell.g4) / 3).coerceIn(0, 15),
                    b4 = ((cell.b4 * 2 + brushCell.b4) / 3).coerceIn(0, 15)
                )
            } else {
                cell
            }
        }
        val updatedParticles = particles.map { p ->
            val dx = normX - p.x
            val dy = normY - p.y
            val d2 = dx * dx + dy * dy
            if (d2 < 0.06f) {
                val inv = 1f / (sqrt(d2) + 0.08f)
                p.copy(
                    vx = (p.vx + dx * inv * 0.25f).coerceIn(-0.9f, 0.9f),
                    vy = (p.vy + dy * inv * 0.25f).coerceIn(-0.9f, 0.9f),
                    r4 = brushCell.r4,
                    g4 = brushCell.g4,
                    b4 = brushCell.b4,
                    hexLines = brushCell.cleanLines
                )
            } else p
        }
        return copy(cells = updatedCells, particles = updatedParticles)
    }

    fun transformAllChangingLines(): BooleanPictureField {
        return copy(cells = cells.map { it.nextTransformed() })
    }

    fun memorizeAll(): BooleanPictureField {
        return copy(cells = cells.map { it.memorize() })
    }

    fun recallAllMemory(): BooleanPictureField {
        return copy(cells = cells.map { it.recallMemory() })
    }

    fun encodeReversible(): String {
        return cells.joinToString(",") { it.hexCode() }
    }

    companion object {
        fun createDefaultCells(cols: Int, rows: Int): List<BooleanCell> {
            return List(cols * rows) { idx ->
                val c = idx % cols
                val r = idx / cols
                val wave = ((c * 7 + r * 11) and 0x3F)
                val isWarm = (c + r) % 3 == 0
                if (isWarm) {
                    BooleanCell(
                        lines = wave,
                        changingMask = 1 shl (idx % 6),
                        r4 = 15,
                        g4 = (7 + (c % 5)).coerceIn(0, 15),
                        b4 = 4,
                        memoryLines = wave
                    )
                } else {
                    BooleanCell(
                        lines = wave xor 0b101010,
                        changingMask = 1 shl ((idx + 2) % 6),
                        r4 = (2 + (r % 4)).coerceIn(0, 15),
                        g4 = (11 + (c % 4)).coerceIn(0, 15),
                        b4 = 15,
                        memoryLines = wave xor 0b101010
                    )
                }
            }
        }

        fun createSwarmArtParticles(count: Int = 120): List<SwarmArtParticle> {
            return List(count) { i ->
                val angle = i * 2.39996f // golden angle spiral
                val rad = sqrt((i + 0.5f) / count) * 0.42f
                val x = (0.5f + cos(angle) * rad).coerceIn(0.05f, 0.95f)
                val y = (0.5f + sin(angle) * rad).coerceIn(0.05f, 0.95f)
                val sizeWeight = 0.45f + (i % 7) * 0.24f // experimental relative sizes
                val warm = i % 3 == 0
                SwarmArtParticle(
                    id = i,
                    x = x,
                    y = y,
                    vx = -sin(angle) * 0.12f,
                    vy = cos(angle) * 0.12f,
                    sizeWeight = sizeWeight,
                    hexLines = (i * 13) and 0x3F,
                    r4 = if (warm) 15 else 3,
                    g4 = if (warm) 10 else 12,
                    b4 = if (warm) 4 else 15
                )
            }
        }
    }
}
