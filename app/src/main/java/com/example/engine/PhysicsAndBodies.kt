package com.example.engine

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Dragon3D Particle (`hexcodec/dragon3d.mjs`):
 * - 25 internal state values per particle
 * - 4 dualities (indices 10..13)
 * - Visible only after >= 3 dualities have snapped (>= 0.65 threshold)
 */
data class DragonParticle(
    val id: Int,
    val state25: FloatArray // 25 internal state values
) {
    val x: Float get() = state25[0]
    val y: Float get() = state25[1]
    val z: Float get() = state25[2]
    val vx: Float get() = state25[3]
    val vy: Float get() = state25[4]
    val vz: Float get() = state25[5]
    val temp: Float get() = state25[6]
    val life: Float get() = state25[7]
    val maxLife: Float get() = state25[8]
    val size: Float get() = state25[9]

    fun snappedDualities(): Int {
        var count = 0
        if (state25[10] >= 0.65f) count++
        if (state25[11] >= 0.65f) count++
        if (state25[12] >= 0.65f) count++
        if (state25[13] >= 0.65f) count++
        return count
    }

    val isVisible: Boolean get() = snappedDualities() >= 3

    val r4: Int get() = state25[16].toInt().coerceIn(0, 15)
    val g4: Int get() = state25[17].toInt().coerceIn(0, 15)
    val b4: Int get() = state25[18].toInt().coerceIn(0, 15)
    val hexLines: Int get() = state25[19].toInt() and 0x3F
}

enum class WorldSceneMode(val title: String, val subtitle: String) {
    UNIFIED_BODY_CHAIR("Body + Chair", "Embodied physics & sittable swarm"),
    DRAGON_3D("Dragon3D", "25-state fire & 4-duality raymarch"),
    DUAL_32_WORLD("32-Cell World", "Nested dodecahedron & icosahedron"),
    ACTIVE_BLUEPRINT("Evolved Form", "Live morphogenesis + painted swarm")
}

enum class RenderMaterialMode(val label: String) {
    CINEMATIC("Cinematic"),
    BOOLEAN_HEX("Boolean 6-Line"),
    PHYSICS_BONDS("Physics Bonds")
}

object SwarmFactories {

    fun createChairFormation(
        worldPos: Vec3 = Vec3(0.95f, 0f, 0f)
    ): SwarmFormation {
        val units = mutableListOf<SwarmUnit>()
        var uid = 100

        fun addUnit(
            pos: Vec3,
            radius: Float,
            role: SwarmRole,
            r4: Int,
            g4: Int,
            b4: Int,
            caps: Set<SwarmCapability>,
            bonds: List<Int> = emptyList()
        ): Int {
            val id = uid++
            units.add(
                SwarmUnit(
                    unitId = id,
                    qualities = UnitQualities(
                        frequencyHz = 220f + (id % 7) * 18f,
                        mass = 1.6f,
                        elasticity = 0.25f,
                        thermalAffinity = 0.1f,
                        bondingRuleMask = 0b110110
                    ),
                    expression = UnitExpression(
                        role = role,
                        localPos = pos,
                        radius = radius,
                        cell = BooleanCell.fromRgb444(r4, g4, b4, (id * 9) and 0x3F),
                        capabilities = caps
                    ),
                    bondedUnitIds = bonds
                )
            )
            return id
        }

        // 4 load-bearing legs (each 2 vertical units)
        val legOffsets = listOf(
            Vec3(-0.38f, 0f, -0.36f),
            Vec3(0.38f, 0f, -0.36f),
            Vec3(-0.38f, 0f, 0.36f),
            Vec3(0.38f, 0f, 0.36f)
        )
        val topLegIds = legOffsets.map { off ->
            val bot = addUnit(
                off + Vec3(0f, 0.16f, 0f), 0.13f, SwarmRole.STRUCTURE,
                14, 9, 4, setOf(SwarmCapability.LOAD_BEARING)
            )
            addUnit(
                off + Vec3(0f, 0.44f, 0f), 0.13f, SwarmRole.STRUCTURE,
                15, 10, 4, setOf(SwarmCapability.LOAD_BEARING), listOf(bot)
            )
        }

        // Seat plane (9 interconnected sittable & load-bearing units at y = 0.66)
        val seatIds = mutableListOf<Int>()
        for (gx in -1..1) {
            for (gz in -1..1) {
                val sid = addUnit(
                    Vec3(gx * 0.28f, 0.66f, gz * 0.28f), 0.16f, SwarmRole.STRUCTURE,
                    4, 12, 15,
                    setOf(SwarmCapability.LOAD_BEARING, SwarmCapability.SITTABLE),
                    topLegIds
                )
                seatIds.add(sid)
            }
        }

        // Backrest frame (6 units at z = -0.36, y = 0.94..1.38)
        for (bx in listOf(-0.32f, 0f, 0.32f)) {
            val mid = addUnit(
                Vec3(bx, 0.96f, -0.38f), 0.14f, SwarmRole.STRUCTURE,
                15, 11, 5, setOf(SwarmCapability.LOAD_BEARING), listOf(seatIds[0], seatIds[2])
            )
            addUnit(
                Vec3(bx, 1.28f, -0.38f), 0.15f, SwarmRole.LUMINANCE,
                5, 14, 15, setOf(SwarmCapability.LOAD_BEARING, SwarmCapability.RESONANT), listOf(mid)
            )
        }

        return SwarmFormation(
            id = "canonical_chair",
            name = "Load-Bearing Chair",
            kind = FormationKind.CHAIR,
            units = units,
            worldPos = worldPos,
            rewardScore = 0.94f
        )
    }

    fun createBodyFormation(
        worldPos: Vec3 = Vec3(-0.85f, 0f, 0f)
    ): SwarmFormation {
        val units = mutableListOf<SwarmUnit>()
        var uid = 200

        fun add(
            pos: Vec3,
            radius: Float,
            role: SwarmRole,
            r4: Int,
            g4: Int,
            b4: Int,
            caps: Set<SwarmCapability>,
            bonds: List<Int> = emptyList()
        ): Int {
            val id = uid++
            units.add(
                SwarmUnit(
                    unitId = id,
                    qualities = UnitQualities(
                        frequencyHz = 330f + (id % 5) * 24f,
                        mass = 1.2f,
                        elasticity = 0.45f,
                        thermalAffinity = 0.35f,
                        bondingRuleMask = 0b111101
                    ),
                    expression = UnitExpression(
                        role = role,
                        localPos = pos,
                        radius = radius,
                        cell = BooleanCell.fromRgb444(r4, g4, b4, (id * 11) and 0x3F),
                        capabilities = caps
                    ),
                    bondedUnitIds = bonds
                )
            )
            return id
        }

        // Pelvis (0), Spine (1, 2), Chest (3), Head (4)
        val pelvis = add(Vec3(0f, 0.82f, 0f), 0.18f, SwarmRole.JOINT, 4, 12, 15, setOf(SwarmCapability.ARTICULATED))
        val spine = add(Vec3(0f, 1.06f, 0f), 0.17f, SwarmRole.STRUCTURE, 5, 13, 15, setOf(SwarmCapability.LOAD_BEARING), listOf(pelvis))
        val chest = add(Vec3(0f, 1.32f, 0f), 0.21f, SwarmRole.STRUCTURE, 4, 14, 15, setOf(SwarmCapability.ARTICULATED, SwarmCapability.RESONANT), listOf(spine))
        add(Vec3(0f, 1.66f, 0.03f), 0.19f, SwarmRole.SENSORY, 15, 12, 5, setOf(SwarmCapability.RESONANT), listOf(chest))

        // Left & Right Legs (hip, knee, foot) — indices 4..9
        val lHip = add(Vec3(-0.18f, 0.76f, 0f), 0.13f, SwarmRole.JOINT, 11, 8, 15, setOf(SwarmCapability.ARTICULATED, SwarmCapability.WALKABLE), listOf(pelvis))
        val lKnee = add(Vec3(-0.18f, 0.44f, 0.02f), 0.12f, SwarmRole.JOINT, 4, 11, 15, setOf(SwarmCapability.ARTICULATED, SwarmCapability.WALKABLE), listOf(lHip))
        add(Vec3(-0.18f, 0.14f, 0.06f), 0.13f, SwarmRole.STRUCTURE, 15, 10, 4, setOf(SwarmCapability.LOAD_BEARING, SwarmCapability.WALKABLE), listOf(lKnee))

        val rHip = add(Vec3(0.18f, 0.76f, 0f), 0.13f, SwarmRole.JOINT, 11, 8, 15, setOf(SwarmCapability.ARTICULATED, SwarmCapability.WALKABLE), listOf(pelvis))
        val rKnee = add(Vec3(0.18f, 0.44f, -0.02f), 0.12f, SwarmRole.JOINT, 4, 11, 15, setOf(SwarmCapability.ARTICULATED, SwarmCapability.WALKABLE), listOf(rHip))
        add(Vec3(0.18f, 0.14f, 0.02f), 0.13f, SwarmRole.STRUCTURE, 15, 10, 4, setOf(SwarmCapability.LOAD_BEARING, SwarmCapability.WALKABLE), listOf(rKnee))

        // Left & Right Arms (shoulder, hand) — indices 10..13
        val lShoulder = add(Vec3(-0.34f, 1.32f, 0f), 0.12f, SwarmRole.JOINT, 11, 8, 15, setOf(SwarmCapability.ARTICULATED), listOf(chest))
        add(Vec3(-0.42f, 0.96f, 0.08f), 0.12f, SwarmRole.LUMINANCE, 4, 15, 13, setOf(SwarmCapability.RESONANT), listOf(lShoulder))

        val rShoulder = add(Vec3(0.34f, 1.32f, 0f), 0.12f, SwarmRole.JOINT, 11, 8, 15, setOf(SwarmCapability.ARTICULATED), listOf(chest))
        add(Vec3(0.42f, 0.96f, 0.08f), 0.12f, SwarmRole.LUMINANCE, 4, 15, 13, setOf(SwarmCapability.RESONANT), listOf(rShoulder))

        return SwarmFormation(
            id = "canonical_body",
            name = "Articulated Body",
            kind = FormationKind.BODY,
            units = units,
            worldPos = worldPos,
            rewardScore = 0.93f,
            functionalState = FunctionalState(walkPhase = 0f, isSitting = false)
        )
    }

    fun createDragonFormation(worldPos: Vec3 = Vec3.ZERO): SwarmFormation {
        val units = mutableListOf<SwarmUnit>()
        var uid = 300

        fun add(
            pos: Vec3,
            radius: Float,
            role: SwarmRole,
            r4: Int,
            g4: Int,
            b4: Int,
            caps: Set<SwarmCapability>,
            bonds: List<Int> = emptyList()
        ): Int {
            val id = uid++
            units.add(
                SwarmUnit(
                    unitId = id,
                    qualities = UnitQualities(
                        frequencyHz = 180f + (id % 9) * 28f,
                        mass = 1.4f,
                        elasticity = 0.65f,
                        thermalAffinity = 0.92f,
                        bondingRuleMask = 0b111111
                    ),
                    expression = UnitExpression(
                        role = role,
                        localPos = pos,
                        radius = radius,
                        cell = BooleanCell.fromRgb444(r4, g4, b4, (id * 17) and 0x3F),
                        capabilities = caps
                    ),
                    bondedUnitIds = bonds
                )
            )
            return id
        }

        // Articulated Dragon Spine (tail -> neck -> head/jaw)
        var prevId: Int? = null
        val spineCount = 9
        for (i in 0 until spineCount) {
            val t = i / (spineCount - 1).toFloat()
            val z = -1.35f + t * 2.4f
            val y = 0.95f + sin(t * 4.2f) * 0.25f + (if (i >= spineCount - 2) 0.25f else 0f)
            val rad = when {
                i == spineCount - 1 -> 0.24f // Dragon Head
                i == 0 -> 0.11f // Tail tip
                else -> 0.22f - abs(t - 0.55f) * 0.12f
            }
            val role = when {
                i == spineCount - 1 -> SwarmRole.PROPULSION
                i % 2 == 0 -> SwarmRole.STRUCTURE
                else -> SwarmRole.JOINT
            }
            val caps = if (i == spineCount - 1) {
                setOf(SwarmCapability.THERMAL_FIRE, SwarmCapability.ARTICULATED)
            } else {
                setOf(SwarmCapability.ARTICULATED, SwarmCapability.RESONANT)
            }
            val id = add(
                Vec3(0f, y, z),
                rad,
                role,
                r4 = if (i >= spineCount - 2) 15 else 13,
                g4 = if (i >= spineCount - 2) 8 else 6,
                b4 = if (i % 3 == 0) 14 else 3,
                caps = caps,
                bonds = prevId?.let { listOf(it) } ?: emptyList()
            )
            prevId = id
        }

        // Left & Right Wings (attached near mid-spine)
        val chestAnchor = units[5].unitId
        for (side in listOf(-1f, 1f)) {
            val inner = add(Vec3(side * 0.45f, 1.32f, 0.15f), 0.15f, SwarmRole.JOINT, 15, 11, 4, setOf(SwarmCapability.ARTICULATED), listOf(chestAnchor))
            val mid = add(Vec3(side * 0.92f, 1.58f, -0.05f), 0.14f, SwarmRole.LUMINANCE, 5, 13, 15, setOf(SwarmCapability.RESONANT), listOf(inner))
            add(Vec3(side * 1.32f, 1.44f, -0.35f), 0.11f, SwarmRole.LUMINANCE, 15, 7, 3, setOf(SwarmCapability.THERMAL_FIRE), listOf(mid))
        }

        return SwarmFormation(
            id = "canonical_dragon3d",
            name = "Dragon3D Thermal Swarm",
            kind = FormationKind.DRAGON,
            units = units,
            worldPos = worldPos,
            rewardScore = 0.96f,
            functionalState = FunctionalState(fireActive = true, activeDualitiesSnapped = 4)
        )
    }

    fun createArchFormation(worldPos: Vec3 = Vec3.ZERO): SwarmFormation {
        val units = mutableListOf<SwarmUnit>()
        var uid = 400
        val archPoints = 11
        var prev: Int? = null
        for (i in 0 until archPoints) {
            val theta = (i / (archPoints - 1).toFloat()) * Math.PI.toFloat()
            val x = -cos(theta) * 0.95f
            val y = sin(theta) * 1.35f + 0.15f
            val isKeystone = i == archPoints / 2
            val id = uid++
            units.add(
                SwarmUnit(
                    unitId = id,
                    qualities = UnitQualities(260f, 1.8f, 0.2f, 0.2f, 0b111011),
                    expression = UnitExpression(
                        role = if (isKeystone) SwarmRole.LUMINANCE else SwarmRole.STRUCTURE,
                        localPos = Vec3(x, y, 0f),
                        radius = if (isKeystone) 0.22f else 0.17f,
                        cell = if (isKeystone) BooleanCell.fromRgb444(5, 15, 14, 0b111111) else BooleanCell.fromRgb444(15, 10, 4, (i * 5) and 0x3F),
                        capabilities = setOf(SwarmCapability.LOAD_BEARING, SwarmCapability.RESONANT)
                    ),
                    bondedUnitIds = prev?.let { listOf(it) } ?: emptyList()
                )
            )
            prev = id
        }
        return SwarmFormation(
            id = "canonical_arch",
            name = "Morphogenesis Arch",
            kind = FormationKind.ARCH,
            units = units,
            worldPos = worldPos,
            rewardScore = 0.91f
        )
    }
}

class KinPhysicsWorld {

    fun stepWorld(
        formations: List<SwarmFormation>,
        dragonParticles: List<DragonParticle>,
        sceneMode: WorldSceneMode,
        timeSec: Float,
        dt: Float,
        sitOnChair: Boolean,
        isWalking: Boolean,
        fireEnabled: Boolean,
        dualitySnapThreshold: Int,
        rng: Random = Random.Default
    ): Pair<List<SwarmFormation>, List<DragonParticle>> {
        val chair = formations.firstOrNull { it.kind == FormationKind.CHAIR }

        val nextFormations = formations.map { f ->
            var pos = f.worldPos + f.velocity * dt
            var vel = f.velocity

            // Gravity & ground contact
            if (pos.y > 0.001f || vel.y > 0f) {
                vel = vel + Vec3(0f, -9.8f * dt, 0f)
                pos = pos + vel * dt
            }
            if (pos.y <= 0f) {
                pos = pos.copy(y = 0f)
                if (vel.y < -0.5f) {
                    vel = vel.copy(y = -vel.y * 0.25f)
                } else {
                    vel = vel.copy(y = 0f)
                }
                // Ground friction damping
                val damping = (1f - f.friction * dt * 4.5f).coerceIn(0f, 1f)
                vel = vel.copy(x = vel.x * damping, z = vel.z * damping)
            }

            // Keep formations inside stage radius 2.6m
            val horizDist = sqrt(pos.x * pos.x + pos.z * pos.z)
            if (horizDist > 2.4f) {
                val scale = 2.4f / horizDist
                pos = pos.copy(x = pos.x * scale, z = pos.z * scale)
                vel = vel.copy(x = -vel.x * 0.5f, z = -vel.z * 0.5f)
            }

            // Functional Articulation + Body-Chair Physical Coupling
            var updatedUnits = f.units
            var nextFunc = f.functionalState

            if (f.kind == FormationKind.BODY) {
                if (sitOnChair && chair != null) {
                    // Move smoothly toward the Chair's sittable seat plane (chair.worldPos + Vec3(0, 0.08, 0.16))
                    val seatTarget = chair.worldPos + Vec3(0f, 0f, 0.12f)
                    pos = lerpVec3(pos, seatTarget, (dt * 4.5f).coerceIn(0f, 1f))
                    vel = Vec3.ZERO
                    updatedUnits = articulateBodySeated(f.units)
                    nextFunc = nextFunc.copy(isSitting = true, supportForce = f.totalMass() * 9.8f)
                } else {
                    if (f.functionalState.isSitting) {
                        pos = lerpVec3(pos, Vec3(-0.85f, 0f, 0f), 0.25f)
                    }
                    val phase = if (isWalking) f.functionalState.walkPhase + dt * 4.8f else f.functionalState.walkPhase
                    if (isWalking) {
                        val walkStep = sin(phase) * 0.15f
                        pos = pos.copy(
                            x = (pos.x + cos(timeSec * 0.7f) * dt * 0.38f).coerceIn(-1.7f, 0.25f),
                            z = (pos.z + sin(timeSec * 0.9f) * dt * 0.35f).coerceIn(-1.2f, 1.2f)
                        )
                    }
                    updatedUnits = articulateBodyStanding(f.units, phase, isWalking)
                    nextFunc = nextFunc.copy(isSitting = false, walkPhase = phase, supportForce = 0f)
                }
            } else if (f.kind == FormationKind.DRAGON) {
                updatedUnits = animateDragonSwarm(f.units, timeSec)
                nextFunc = nextFunc.copy(fireActive = fireEnabled)
            }

            f.copy(
                units = updatedUnits,
                worldPos = pos,
                velocity = vel,
                functionalState = nextFunc
            )
        }

        val nextParticles = stepDragonParticles(
            particles = dragonParticles,
            formations = nextFormations,
            sceneMode = sceneMode,
            fireEnabled = fireEnabled,
            dualitySnapThreshold = dualitySnapThreshold,
            timeSec = timeSec,
            dt = dt,
            rng = rng
        )

        return nextFormations to nextParticles
    }

    private fun articulateBodySeated(units: List<SwarmUnit>): List<SwarmUnit> {
        // Indices: 0 pelvis, 1 spine, 2 chest, 3 head, 4..6 L-leg, 7..9 R-leg, 10..11 L-arm, 12..13 R-arm
        return units.mapIndexed { idx, u ->
            val targetPos = when (idx) {
                0 -> Vec3(0f, 0.80f, 0.02f)
                1 -> Vec3(0f, 1.04f, -0.02f)
                2 -> Vec3(0f, 1.29f, -0.03f)
                3 -> Vec3(0f, 1.62f, 0.02f)
                4 -> Vec3(-0.18f, 0.78f, 0.08f) // L hip
                5 -> Vec3(-0.18f, 0.75f, 0.40f) // L knee forward
                6 -> Vec3(-0.18f, 0.36f, 0.44f) // L foot down
                7 -> Vec3(0.18f, 0.78f, 0.08f)  // R hip
                8 -> Vec3(0.18f, 0.75f, 0.40f)  // R knee forward
                9 -> Vec3(0.18f, 0.36f, 0.44f)  // R foot down
                10 -> Vec3(-0.34f, 1.28f, 0.04f)
                11 -> Vec3(-0.36f, 0.94f, 0.28f)
                12 -> Vec3(0.34f, 1.28f, 0.04f)
                13 -> Vec3(0.36f, 0.94f, 0.28f)
                else -> u.expression.localPos
            }
            u.expressAs(localPos = lerpVec3(u.expression.localPos, targetPos, 0.25f))
        }
    }

    private fun articulateBodyStanding(units: List<SwarmUnit>, phase: Float, walking: Boolean): List<SwarmUnit> {
        val swing = if (walking) sin(phase) * 0.22f else 0f
        val liftL = if (walking) maxOf(0f, sin(phase)) * 0.1f else 0f
        val liftR = if (walking) maxOf(0f, -sin(phase)) * 0.1f else 0f
        val bob = if (walking) abs(sin(phase)) * 0.04f else 0f

        return units.mapIndexed { idx, u ->
            val targetPos = when (idx) {
                0 -> Vec3(0f, 0.82f + bob, 0f)
                1 -> Vec3(0f, 1.06f + bob, 0f)
                2 -> Vec3(0f, 1.32f + bob, 0f)
                3 -> Vec3(0f, 1.66f + bob, 0.03f)
                4 -> Vec3(-0.18f, 0.76f + bob, 0f)
                5 -> Vec3(-0.18f, 0.44f + liftL, swing * 0.55f)
                6 -> Vec3(-0.18f, 0.14f + liftL, swing + 0.05f)
                7 -> Vec3(0.18f, 0.76f + bob, 0f)
                8 -> Vec3(0.18f, 0.44f + liftR, -swing * 0.55f)
                9 -> Vec3(0.18f, 0.14f + liftR, -swing + 0.05f)
                10 -> Vec3(-0.34f, 1.32f + bob, 0f)
                11 -> Vec3(-0.40f, 0.96f + bob, -swing * 0.8f + 0.06f)
                12 -> Vec3(0.34f, 1.32f + bob, 0f)
                13 -> Vec3(0.40f, 0.96f + bob, swing * 0.8f + 0.06f)
                else -> u.expression.localPos
            }
            u.expressAs(localPos = lerpVec3(u.expression.localPos, targetPos, 0.35f))
        }
    }

    private fun animateDragonSwarm(units: List<SwarmUnit>, timeSec: Float): List<SwarmUnit> {
        return units.mapIndexed { idx, u ->
            val base = u.expression.localPos
            if (idx < 9) {
                val waveX = sin(timeSec * 2.6f - idx * 0.55f) * 0.18f
                val waveY = base.y + cos(timeSec * 3.1f - idx * 0.45f) * 0.03f
                u.expressAs(localPos = Vec3(waveX, waveY, base.z))
            } else {
                // Wing flap
                val sign = if (base.x < 0f) -1f else 1f
                val dist = abs(base.x)
                val flap = sin(timeSec * 4.4f) * dist * 0.24f
                u.expressAs(localPos = Vec3(base.x, 1.32f + flap + (dist * 0.14f), base.z))
            }
        }
    }

    fun createInitialDragonParticles(count: Int = 96): List<DragonParticle> {
        return List(count) { i ->
            spawnDragonParticle(i, Vec3(0f, 1.3f, 1.15f), 4, Random(i + 17))
        }
    }

    private fun spawnDragonParticle(
        id: Int,
        emitterPos: Vec3,
        dualitySnapBias: Int,
        rng: Random
    ): DragonParticle {
        val arr = FloatArray(25)
        arr[0] = emitterPos.x + (rng.nextFloat() - 0.5f) * 0.14f
        arr[1] = emitterPos.y + (rng.nextFloat() - 0.5f) * 0.12f
        arr[2] = emitterPos.z + rng.nextFloat() * 0.16f
        arr[3] = (rng.nextFloat() - 0.5f) * 0.45f
        arr[4] = 0.25f + rng.nextFloat() * 0.65f
        arr[5] = 1.25f + rng.nextFloat() * 1.15f
        arr[6] = 0.85f + rng.nextFloat() * 0.15f // temp
        arr[7] = rng.nextFloat() * 0.9f // life
        arr[8] = 1.0f + rng.nextFloat() * 0.6f // maxLife
        arr[9] = 0.08f + rng.nextFloat() * 0.09f // size
        // 4 dualities (indices 10..13)
        for (d in 0 until 4) {
            arr[10 + d] = if (d < dualitySnapBias) 0.72f + rng.nextFloat() * 0.28f else rng.nextFloat() * 0.6f
        }
        arr[14] = rng.nextFloat() * 6.28f // spin
        arr[15] = rng.nextFloat() // turbulence
        arr[16] = 15f // r4
        arr[17] = (7 + rng.nextInt(7)).toFloat() // g4
        arr[18] = (1 + rng.nextInt(4)).toFloat() // b4
        arr[19] = (rng.nextInt(64)).toFloat() // hexLines
        arr[20] = 0.96f // drag
        arr[21] = 0.45f // buoyancy
        arr[22] = rng.nextFloat() * 6.28f // phase
        arr[23] = rng.nextFloat() // hueShift
        arr[24] = 1f // occlusion factor
        return DragonParticle(id, arr)
    }

    private fun stepDragonParticles(
        particles: List<DragonParticle>,
        formations: List<SwarmFormation>,
        sceneMode: WorldSceneMode,
        fireEnabled: Boolean,
        dualitySnapThreshold: Int,
        timeSec: Float,
        dt: Float,
        rng: Random
    ): List<DragonParticle> {
        val dragonHead = formations.firstOrNull { it.kind == FormationKind.DRAGON }
            ?.let { d ->
                val headUnit = d.units.getOrNull(8)
                if (headUnit != null) d.worldPos + headUnit.expression.localPos else Vec3(0f, 1.3f, 1.15f)
            } ?: Vec3(0f, 1.3f, 1.15f)

        val emitter = when (sceneMode) {
            WorldSceneMode.DRAGON_3D -> dragonHead
            WorldSceneMode.DUAL_32_WORLD -> Vec3(0f, 1.45f, 0f)
            else -> {
                val lead = formations.firstOrNull()
                if (lead != null) lead.worldPos + Vec3(0f, 1.4f, 0.2f) else Vec3(0f, 1.3f, 0f)
            }
        }

        return particles.map { p ->
            val a = p.state25.copyOf()
            a[7] += dt
            if (!fireEnabled && sceneMode != WorldSceneMode.DRAGON_3D) {
                a[6] = (a[6] - dt * 1.5f).coerceAtLeast(0f)
                a[10] = 0f
                return@map DragonParticle(p.id, a)
            }
            if (a[7] >= a[8]) {
                return@map spawnDragonParticle(p.id, emitter, dualitySnapThreshold, rng)
            }
            // Integrate velocity & buoyancy
            a[3] += sin(timeSec * 5f + a[22]) * 0.45f * dt
            a[4] += a[21] * dt
            a[0] += a[3] * dt
            a[1] += a[4] * dt
            a[2] += a[5] * dt
            a[3] *= a[20]
            a[5] *= a[20]
            // Cool down and evolve 4 dualities
            val ageRatio = (a[7] / a[8]).coerceIn(0f, 1f)
            a[6] = (1f - ageRatio).coerceIn(0f, 1f)
            a[17] = (13f - ageRatio * 10f).coerceIn(2f, 15f) // yellow -> orange -> red
            a[18] = (6f - ageRatio * 5f).coerceIn(1f, 15f)
            // Snap dualities dynamically during thermal peak
            val snapBoost = if (ageRatio in 0.1f..0.75f && dualitySnapThreshold >= 3) 0.85f else 0.4f
            for (d in 0 until dualitySnapThreshold.coerceIn(0, 4)) {
                a[10 + d] = maxOf(a[10 + d], snapBoost)
            }
            if (dualitySnapThreshold < 3) {
                a[12] = 0.2f
                a[13] = 0.2f
            }
            DragonParticle(p.id, a)
        }
    }
}
