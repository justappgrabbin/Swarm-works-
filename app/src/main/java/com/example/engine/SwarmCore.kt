package com.example.engine

/**
 * Addressed computational swarm unit (`living.js` + `formation.mjs`).
 * Persistent identity (`unitId` + `qualities`) stays intact while `expression`
 * mutates dynamically across roles, forms, and scales.
 */
enum class SwarmRole(val label: String, val shortCode: String) {
    STRUCTURE("Structure", "STR"),
    JOINT("Articulated Joint", "JNT"),
    LUMINANCE("Luminance", "LUM"),
    PROPULSION("Thermal / Thrust", "THM"),
    SENSORY("Sensory Node", "SNS"),
    DORMANT("Dormant", "DRM")
}

enum class SwarmCapability(val label: String) {
    LOAD_BEARING("Load-Bearing"),
    ARTICULATED("Articulated"),
    SITTABLE("Sittable"),
    WALKABLE("Locomotion"),
    THERMAL_FIRE("Thermal Fire"),
    RESONANT("Resonant")
}

data class UnitQualities(
    val frequencyHz: Float,
    val mass: Float,
    val elasticity: Float,
    val thermalAffinity: Float,
    val bondingRuleMask: Int
)

data class UnitExpression(
    val role: SwarmRole,
    val localPos: Vec3,
    val radius: Float,
    val cell: BooleanCell,
    val capabilities: Set<SwarmCapability> = emptySet(),
    val visualTileWeight: Int = 8 // default 8-pixel tile heritage from becomeMadeOfSwarm()
)

data class SwarmUnit(
    val unitId: Int,
    val qualities: UnitQualities,
    val expression: UnitExpression,
    val bondedUnitIds: List<Int> = emptyList()
) {
    /**
     * Mutates the unit's expression without reconstructing its underlying identity or qualities.
     */
    fun expressAs(
        role: SwarmRole = expression.role,
        localPos: Vec3 = expression.localPos,
        radius: Float = expression.radius,
        cell: BooleanCell = expression.cell,
        capabilities: Set<SwarmCapability> = expression.capabilities
    ): SwarmUnit {
        return copy(
            expression = expression.copy(
                role = role,
                localPos = localPos,
                radius = radius,
                cell = cell,
                capabilities = capabilities
            )
        )
    }
}

enum class FormationKind(val displayName: String) {
    BODY("Articulated Body"),
    CHAIR("Load-Bearing Chair"),
    DRAGON("Dragon3D Thermal Swarm"),
    DUAL_CORE("32-Cell Dual Core"),
    ARCH("Morphogenesis Arch")
}

data class FunctionalState(
    val isSitting: Boolean = false,
    val walkPhase: Float = 0f,
    val fireActive: Boolean = false,
    val supportForce: Float = 0f,
    val activeDualitiesSnapped: Int = 3
)

/**
 * Recursive Swarm Formation (`formation.mjs` + `formation_motion.js`):
 * Formations become constituents of larger formations, carrying unified geometry,
 * 4-bit Boolean material, physical mass/friction, and functional capabilities.
 */
data class SwarmFormation(
    val id: String,
    val name: String,
    val kind: FormationKind,
    val units: List<SwarmUnit>,
    val childFormations: List<SwarmFormation> = emptyList(),
    val worldPos: Vec3 = Vec3.ZERO,
    val velocity: Vec3 = Vec3.ZERO,
    val orientation: Vec3 = Vec3.ZERO,
    val friction: Float = 0.84f,
    val rewardScore: Float = 0.9f,
    val functionalState: FunctionalState = FunctionalState()
) {
    fun allUnitsFlattened(parentOffset: Vec3 = Vec3.ZERO): List<Pair<SwarmUnit, Vec3>> {
        val origin = parentOffset + worldPos
        val own = units.map { unit ->
            val rotated = unit.expression.localPos.rotateEuler(orientation.x, orientation.y, orientation.z)
            unit to (origin + rotated)
        }
        val children = childFormations.flatMap { child ->
            child.allUnitsFlattened(origin)
        }
        return own + children
    }

    fun allCapabilities(): Set<SwarmCapability> {
        val mine = units.flatMap { it.expression.capabilities }.toSet()
        val kids = childFormations.flatMap { it.allCapabilities() }
        return mine + kids
    }

    fun totalMass(): Float {
        val own = units.sumOf { it.qualities.mass.toDouble() }.toFloat()
        val kids = childFormations.sumOf { it.totalMass().toDouble() }.toFloat()
        return (own + kids).coerceAtLeast(1f)
    }

    fun totalUnitCount(): Int = units.size + childFormations.sumOf { it.totalUnitCount() }

    fun hexSignature(): String {
        return units.take(8).joinToString("-") { it.expression.cell.hexCode() }
    }

    fun averageResonance(): Float {
        if (units.size < 2) return 1f
        var sum = 0f
        var count = 0
        for (i in 0 until units.size - 1) {
            sum += units[i].expression.cell.resonanceWith(units[i + 1].expression.cell)
            count++
        }
        return (sum / count.coerceAtLeast(1)).coerceIn(0f, 1f)
    }

    fun applyBooleanMaterial(field: BooleanPictureField): SwarmFormation {
        val updatedUnits = units.mapIndexed { idx, unit ->
            val u = ((unit.expression.localPos.x + 1.5f) / 3f).coerceIn(0f, 1f)
            val v = (1f - ((unit.expression.localPos.y + 0.5f) / 2.5f)).coerceIn(0f, 1f)
            val sampled = field.sampleNormalized(u, v)
            val blended = unit.expression.cell.copy(
                lines = sampled.cleanLines,
                r4 = ((unit.expression.cell.r4 + sampled.r4 * 2) / 3).coerceIn(1, 15),
                g4 = ((unit.expression.cell.g4 + sampled.g4 * 2) / 3).coerceIn(1, 15),
                b4 = ((unit.expression.cell.b4 + sampled.b4 * 2) / 3).coerceIn(1, 15)
            )
            unit.expressAs(cell = blended)
        }
        return copy(
            units = updatedUnits,
            childFormations = childFormations.map { it.applyBooleanMaterial(field) }
        )
    }
}
