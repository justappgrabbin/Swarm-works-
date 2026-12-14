package com.example.engine

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

enum class PolyShell(val label: String) {
    DODECAHEDRON("Dodeca (12)"),
    ICOSAHEDRON("Icosa (20)")
}

enum class MorphTarget(
    val displayName: String,
    val formationKind: FormationKind,
    val description: String
) {
    CHAIR("Chair", FormationKind.CHAIR, "4 load-bearing legs, seat plane, and backrest"),
    BODY("Body", FormationKind.BODY, "Articulated torso, head, and paired limbs"),
    ARCH("Arch", FormationKind.ARCH, "Grounded dual-pillar vault with keystone"),
    DRAGON_CORE("Dragon Core", FormationKind.DRAGON, "Thermal 4-duality propulsion spine")
}

data class DualCell32(
    val index: Int, // 0..11 Dodecahedron, 12..31 Icosahedron
    val shell: PolyShell,
    val unitCoord: Vec3, // fixed normalized coordinate on nested dual manifold
    val worldCoord: Vec3, // radial scaled coordinate
    val sameShellNeighbors: List<Int>,
    val dualNeighbors: List<Int>,
    val role: SwarmRole,
    val cell: BooleanCell,
    val activation: Float = 1f
)

data class RewardBreakdown(
    val totalReward: Float,
    val balanceScore: Float,
    val resonanceScore: Float,
    val targetFitness: Float,
    val groundingScore: Float,
    val verified: Boolean
)

data class DualWorldState(
    val cells: List<DualCell32> = DualWorldPolyhedra.createInitialCells(),
    val target: MorphTarget = MorphTarget.CHAIR,
    val generation: Int = 0,
    val bestReward: Float = 0.42f,
    val rewardBreakdown: RewardBreakdown = DualWorldPolyhedra.evaluateReward(
        DualWorldPolyhedra.createInitialCells(),
        MorphTarget.CHAIR
    ),
    val retainedCapabilities: List<String> = listOf("Base Symmetry", "Dual Bond Parity")
)

/**
 * 32-Cell Nested Dodecahedron (12) + Icosahedron (20) Manifold + Reward Solid Morphogenesis.
 */
object DualWorldPolyhedra {

    private val phi = Vec3.PHI
    private val invPhi = 1f / phi

    private val dodecaDirections: List<Vec3> by lazy {
        val raw = listOf(
            Vec3(0f, 1f, phi), Vec3(0f, -1f, phi), Vec3(0f, 1f, -phi), Vec3(0f, -1f, -phi),
            Vec3(1f, phi, 0f), Vec3(-1f, phi, 0f), Vec3(1f, -phi, 0f), Vec3(-1f, -phi, 0f),
            Vec3(phi, 0f, 1f), Vec3(-phi, 0f, 1f), Vec3(phi, 0f, -1f), Vec3(-phi, 0f, -1f)
        )
        raw.map { it.normalized() }
    }

    private val icosaDirections: List<Vec3> by lazy {
        val raw = mutableListOf<Vec3>()
        for (sx in listOf(-1f, 1f)) {
            for (sy in listOf(-1f, 1f)) {
                for (sz in listOf(-1f, 1f)) {
                    raw.add(Vec3(sx, sy, sz))
                }
            }
        }
        for (s1 in listOf(-1f, 1f)) {
            for (s2 in listOf(-1f, 1f)) {
                raw.add(Vec3(0f, s1 * invPhi, s2 * phi))
                raw.add(Vec3(s1 * invPhi, s2 * phi, 0f))
                raw.add(Vec3(s2 * phi, 0f, s1 * invPhi))
            }
        }
        raw.map { it.normalized() }
    }

    fun createInitialCells(seed: Int = 7): List<DualCell32> {
        val allCoords = mutableListOf<Pair<PolyShell, Vec3>>()
        dodecaDirections.forEach { allCoords.add(PolyShell.DODECAHEDRON to it) }
        icosaDirections.forEach { allCoords.add(PolyShell.ICOSAHEDRON to it) }

        return allCoords.mapIndexed { idx, (shell, dir) ->
            val radius = if (shell == PolyShell.DODECAHEDRON) 0.92f else 1.28f
            val sameNeighbors = mutableListOf<Int>()
            val dualNeighbors = mutableListOf<Int>()

            allCoords.forEachIndexed { j, (otherShell, otherDir) ->
                if (idx != j) {
                    val dot = dir.dot(otherDir)
                    if (shell == otherShell) {
                        val threshold = if (shell == PolyShell.DODECAHEDRON) 0.40f else 0.72f
                        if (dot > threshold) sameNeighbors.add(j)
                    } else {
                        if (dot > 0.75f) dualNeighbors.add(j)
                    }
                }
            }

            val role = when {
                dir.y < -0.45f -> SwarmRole.STRUCTURE
                abs(dir.y) < 0.25f && shell == PolyShell.DODECAHEDRON -> SwarmRole.JOINT
                dir.y > 0.6f -> SwarmRole.LUMINANCE
                (idx + seed) % 4 == 0 -> SwarmRole.PROPULSION
                else -> SwarmRole.SENSORY
            }

            val cell = if (shell == PolyShell.DODECAHEDRON) {
                BooleanCell.fromRgb444(
                    r4 = 15,
                    g4 = (9 + (idx % 5)).coerceIn(0, 15),
                    b4 = 4,
                    lines = ((idx * 11 + seed) and 0x3F)
                )
            } else {
                BooleanCell.fromRgb444(
                    r4 = 3,
                    g4 = (11 + (idx % 4)).coerceIn(0, 15),
                    b4 = 15,
                    lines = ((idx * 7 + seed * 3) and 0x3F)
                )
            }

            DualCell32(
                index = idx,
                shell = shell,
                unitCoord = dir,
                worldCoord = dir * radius + Vec3(0f, 1.35f, 0f),
                sameShellNeighbors = sameNeighbors,
                dualNeighbors = dualNeighbors,
                role = role,
                cell = cell,
                activation = if (role == SwarmRole.DORMANT) 0.2f else 1f
            )
        }
    }

    fun evaluateReward(cells: List<DualCell32>, target: MorphTarget): RewardBreakdown {
        if (cells.isEmpty()) return RewardBreakdown(0f, 0f, 0f, 0f, 0f, false)

        // 1. Structural Balance (center of mass X/Z near 0)
        var comX = 0f
        var comZ = 0f
        var activeCount = 0
        cells.forEach { c ->
            if (c.role != SwarmRole.DORMANT) {
                comX += c.unitCoord.x
                comZ += c.unitCoord.z
                activeCount++
            }
        }
        val denom = activeCount.coerceAtLeast(1).toFloat()
        val offCenter = sqrt((comX / denom) * (comX / denom) + (comZ / denom) * (comZ / denom))
        val balanceScore = (1f - offCenter * 1.4f).coerceIn(0f, 1f)

        // 2. Boolean Resonance across bonded topological neighbors
        var resSum = 0f
        var bondPairs = 0
        cells.forEach { c ->
            (c.sameShellNeighbors + c.dualNeighbors).forEach { nIdx ->
                if (nIdx > c.index && nIdx < cells.size) {
                    resSum += c.cell.resonanceWith(cells[nIdx].cell)
                    bondPairs++
                }
            }
        }
        val resonanceScore = (resSum / bondPairs.coerceAtLeast(1)).coerceIn(0f, 1f)

        // 3. Grounding Score (load-bearing structure cells near bottom hemisphere)
        val lowerStructure = cells.count { it.unitCoord.y < -0.25f && it.role == SwarmRole.STRUCTURE }
        val groundingScore = (lowerStructure / 6f).coerceIn(0f, 1f)

        // 4. Target Morphological Fitness
        val targetFitness = when (target) {
            MorphTarget.CHAIR -> {
                val legs = cells.count { it.unitCoord.y < -0.35f && it.role == SwarmRole.STRUCTURE }
                val seat = cells.count { abs(it.unitCoord.y) <= 0.3f && it.role in setOf(SwarmRole.STRUCTURE, SwarmRole.JOINT) }
                val back = cells.count { it.unitCoord.y > 0.35f && it.unitCoord.z < 0f && it.role != SwarmRole.DORMANT }
                ((legs.coerceAtMost(4) / 4f) * 0.4f + (seat.coerceAtMost(6) / 6f) * 0.35f + (back.coerceAtMost(4) / 4f) * 0.25f)
            }
            MorphTarget.BODY -> {
                val legs = cells.count { it.unitCoord.y < -0.3f && it.role in setOf(SwarmRole.STRUCTURE, SwarmRole.JOINT) }
                val core = cells.count { abs(it.unitCoord.y) <= 0.35f && it.shell == PolyShell.DODECAHEDRON && it.role != SwarmRole.DORMANT }
                val head = cells.count { it.unitCoord.y > 0.6f && it.role in setOf(SwarmRole.LUMINANCE, SwarmRole.SENSORY) }
                ((legs.coerceAtMost(4) / 4f) * 0.35f + (core.coerceAtMost(5) / 5f) * 0.4f + (head.coerceAtMost(3) / 3f) * 0.25f)
            }
            MorphTarget.ARCH -> {
                val pillars = cells.count { abs(it.unitCoord.x) > 0.45f && it.unitCoord.y < 0.2f && it.role == SwarmRole.STRUCTURE }
                val crown = cells.count { it.unitCoord.y > 0.55f && it.role in setOf(SwarmRole.STRUCTURE, SwarmRole.LUMINANCE) }
                ((pillars.coerceAtMost(6) / 6f) * 0.55f + (crown.coerceAtMost(4) / 4f) * 0.45f)
            }
            MorphTarget.DRAGON_CORE -> {
                val thrusters = cells.count { it.role == SwarmRole.PROPULSION }
                val luminant = cells.count { it.role == SwarmRole.LUMINANCE }
                val joints = cells.count { it.role == SwarmRole.JOINT }
                ((thrusters.coerceAtMost(6) / 6f) * 0.45f + (luminant.coerceAtMost(6) / 6f) * 0.35f + (joints.coerceAtMost(4) / 4f) * 0.2f)
            }
        }.coerceIn(0f, 1f)

        val total = (balanceScore * 0.22f + resonanceScore * 0.25f + groundingScore * 0.18f + targetFitness * 0.35f)
            .coerceIn(0f, 1f)

        return RewardBreakdown(
            totalReward = total,
            balanceScore = balanceScore,
            resonanceScore = resonanceScore,
            targetFitness = targetFitness,
            groundingScore = groundingScore,
            verified = total >= 0.78f && groundingScore >= 0.5f && balanceScore >= 0.55f
        )
    }

    /**
     * Runs one RL Morphogenesis step: samples candidate role/Boolean mutations across
     * the 32-cell manifold and retains configurations that improve the learned reward.
     */
    fun stepMorphogenesis(state: DualWorldState, rng: Random = Random.Default): DualWorldState {
        var bestCells = state.cells
        var bestEval = evaluateReward(bestCells, state.target)

        // Try 8 guided candidate mutations and keep the highest-reward verified state
        repeat(8) { attempt ->
            val candidate = bestCells.mapIndexed { idx, cell ->
                val shouldMutate = (idx + state.generation + attempt) % 5 == 0 || rng.nextFloat() < 0.22f
                if (!shouldMutate) {
                    cell
                } else {
                    val idealRole = preferredRoleForCell(cell, state.target)
                    val nextRole = if (rng.nextFloat() < 0.72f) idealRole else {
                        SwarmRole.entries[(cell.role.ordinal + 1) % SwarmRole.entries.size]
                    }
                    val nextBool = if (rng.nextFloat() < 0.65f) {
                        val neighbor = bestCells[cell.dualNeighbors.firstOrNull() ?: idx]
                        // Steer lines closer to dual neighbor for higher resonance
                        val shared = (cell.cell.cleanLines and neighbor.cell.cleanLines) or
                            (1 shl (attempt % 6))
                        val tint = tintForRole(nextRole, cell.shell)
                        cell.cell.copy(
                            lines = shared and 0x3F,
                            r4 = tint.first,
                            g4 = tint.second,
                            b4 = tint.third,
                            memoryLines = shared and 0x3F
                        )
                    } else {
                        cell.cell.nextTransformed()
                    }
                    cell.copy(
                        role = nextRole,
                        cell = nextBool,
                        activation = if (nextRole == SwarmRole.DORMANT) 0.25f else 1f
                    )
                }
            }
            val eval = evaluateReward(candidate, state.target)
            if (eval.totalReward >= bestEval.totalReward) {
                bestCells = candidate
                bestEval = eval
            }
        }

        val capabilities = buildList {
            add("Base Symmetry")
            add("Dual Bond Parity")
            if (bestEval.groundingScore >= 0.6f) add("Load-Bearing Base")
            if (bestEval.resonanceScore >= 0.65f) add("HexCodec Resonance")
            if (bestEval.targetFitness >= 0.7f) add("${state.target.displayName} Morphology")
            if (bestEval.verified) add("Verified Solid R5")
        }

        return state.copy(
            cells = bestCells,
            generation = state.generation + 1,
            bestReward = maxOf(state.bestReward, bestEval.totalReward),
            rewardBreakdown = bestEval,
            retainedCapabilities = capabilities
        )
    }

    private fun preferredRoleForCell(cell: DualCell32, target: MorphTarget): SwarmRole {
        val c = cell.unitCoord
        return when (target) {
            MorphTarget.CHAIR -> when {
                c.y < -0.35f -> SwarmRole.STRUCTURE
                abs(c.y) <= 0.3f -> if (cell.shell == PolyShell.DODECAHEDRON) SwarmRole.STRUCTURE else SwarmRole.JOINT
                c.y > 0.35f && c.z < 0f -> SwarmRole.STRUCTURE
                c.y > 0.55f -> SwarmRole.LUMINANCE
                else -> SwarmRole.DORMANT
            }
            MorphTarget.BODY -> when {
                c.y < -0.35f -> SwarmRole.STRUCTURE
                abs(c.y) <= 0.35f && cell.shell == PolyShell.DODECAHEDRON -> SwarmRole.JOINT
                c.y > 0.6f -> SwarmRole.SENSORY
                abs(c.x) > 0.65f -> SwarmRole.JOINT
                else -> SwarmRole.LUMINANCE
            }
            MorphTarget.ARCH -> when {
                abs(c.x) > 0.4f && c.y < 0.25f -> SwarmRole.STRUCTURE
                c.y > 0.55f -> SwarmRole.LUMINANCE
                else -> SwarmRole.JOINT
            }
            MorphTarget.DRAGON_CORE -> when {
                c.z > 0.35f -> SwarmRole.PROPULSION
                c.y > 0.35f -> SwarmRole.LUMINANCE
                cell.shell == PolyShell.DODECAHEDRON -> SwarmRole.JOINT
                else -> SwarmRole.STRUCTURE
            }
        }
    }

    private fun tintForRole(role: SwarmRole, shell: PolyShell): Triple<Int, Int, Int> {
        return when (role) {
            SwarmRole.STRUCTURE -> if (shell == PolyShell.DODECAHEDRON) Triple(14, 10, 4) else Triple(4, 12, 15)
            SwarmRole.JOINT -> Triple(11, 8, 15)
            SwarmRole.LUMINANCE -> Triple(4, 15, 13)
            SwarmRole.PROPULSION -> Triple(15, 6, 2)
            SwarmRole.SENSORY -> Triple(6, 13, 15)
            SwarmRole.DORMANT -> Triple(3, 4, 6)
        }
    }

    /**
     * Compiles the 32-cell Dual World directly into a live 3D SwarmFormation
     * or blends its learned Boolean cell states into an embodied formation.
     */
    fun crystallizeToFormation(
        state: DualWorldState,
        field: BooleanPictureField,
        customName: String? = null
    ): SwarmFormation {
        val baseFormation = when (state.target) {
            MorphTarget.CHAIR -> SwarmFactories.createChairFormation(worldPos = Vec3(0f, 0f, 0f))
            MorphTarget.BODY -> SwarmFactories.createBodyFormation(worldPos = Vec3(0f, 0f, 0f))
            MorphTarget.ARCH -> SwarmFactories.createArchFormation(worldPos = Vec3(0f, 0f, 0f))
            MorphTarget.DRAGON_CORE -> SwarmFactories.createDragonFormation(worldPos = Vec3(0f, 0.2f, 0f))
        }

        // Infuse the 32-cell evolved Boolean states & reward score into the formation units
        val infusedUnits = baseFormation.units.mapIndexed { idx, unit ->
            val manifoldCell = state.cells[idx % state.cells.size]
            val blendedCell = unit.expression.cell.copy(
                lines = manifoldCell.cell.cleanLines,
                changingMask = manifoldCell.cell.cleanChanging,
                r4 = ((unit.expression.cell.r4 + manifoldCell.cell.r4) / 2).coerceIn(1, 15),
                g4 = ((unit.expression.cell.g4 + manifoldCell.cell.g4) / 2).coerceIn(1, 15),
                b4 = ((unit.expression.cell.b4 + manifoldCell.cell.b4) / 2).coerceIn(1, 15),
                memoryLines = manifoldCell.cell.cleanMemory
            )
            unit.expressAs(cell = blendedCell)
        }

        return baseFormation.copy(
            id = "morph_${state.target.name.lowercase()}_${state.generation}",
            name = customName ?: "Evolved ${state.target.displayName} G${state.generation}",
            units = infusedUnits,
            rewardScore = state.rewardBreakdown.totalReward
        ).applyBooleanMaterial(field)
    }
}
