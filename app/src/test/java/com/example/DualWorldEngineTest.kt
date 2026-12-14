package com.example

import com.example.engine.BooleanCell
import com.example.engine.BooleanPictureField
import com.example.engine.DualWorldPolyhedra
import com.example.engine.DualWorldState
import com.example.engine.KinPhysicsWorld
import com.example.engine.MorphTarget
import com.example.engine.PolyShell
import com.example.engine.SwarmFactories
import com.example.engine.WorldSceneMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DualWorldEngineTest {

    @Test
    fun `32 cell manifold has 12 dodecahedral and 20 icosahedral cells`() {
        val cells = DualWorldPolyhedra.createInitialCells()
        assertEquals(32, cells.size)
        assertEquals(12, cells.count { it.shell == PolyShell.DODECAHEDRON })
        assertEquals(20, cells.count { it.shell == PolyShell.ICOSAHEDRON })
        assertTrue(cells.all { it.sameShellNeighbors.isNotEmpty() })
    }

    @Test
    fun `morphogenesis reward improves over steps for chair target`() {
        var state = DualWorldState(target = MorphTarget.CHAIR)
        val initialReward = state.rewardBreakdown.totalReward
        repeat(20) {
            state = DualWorldPolyhedra.stepMorphogenesis(state)
        }
        assertTrue(
            "Expected reward (${state.rewardBreakdown.totalReward}) >= initial ($initialReward)",
            state.rewardBreakdown.totalReward >= initialReward
        )
    }

    @Test
    fun `boolean cell changing lines transform and recall memory`() {
        val cell = BooleanCell(lines = 0b101010, changingMask = 0b000011, r4 = 12, g4 = 8, b4 = 4, memoryLines = 0b101010)
        val transformed = cell.nextTransformed()
        assertEquals(0b101001, transformed.cleanLines)
        val recalled = transformed.recallMemory()
        assertEquals(0b101010, recalled.cleanLines)
    }

    @Test
    fun `boolean field initializes 120 swarm art particles`() {
        val field = BooleanPictureField()
        assertEquals(48, field.cells.size)
        assertEquals(120, field.particles.size)
    }

    @Test
    fun `dragon particles require 3 snapped dualities for visibility and body sits on chair`() {
        val world = KinPhysicsWorld()
        val particles = world.createInitialDragonParticles(24)
        assertEquals(25, particles.first().state25.size)
        assertTrue(particles.all { it.isVisible })

        val hidden = world.stepWorld(
            formations = listOf(SwarmFactories.createDragonFormation()),
            dragonParticles = particles,
            sceneMode = WorldSceneMode.DRAGON_3D,
            timeSec = 1f,
            dt = 0.033f,
            sitOnChair = false,
            isWalking = false,
            fireEnabled = true,
            dualitySnapThreshold = 2
        ).second
        assertFalse(hidden.any { it.isVisible })

        val bodyAndChair = world.stepWorld(
            formations = listOf(SwarmFactories.createBodyFormation(), SwarmFactories.createChairFormation()),
            dragonParticles = particles,
            sceneMode = WorldSceneMode.UNIFIED_BODY_CHAIR,
            timeSec = 1f,
            dt = 0.033f,
            sitOnChair = true,
            isWalking = false,
            fireEnabled = false,
            dualitySnapThreshold = 4
        ).first
        assertTrue(bodyAndChair.first().functionalState.isSitting)
        assertTrue(bodyAndChair.first().functionalState.supportForce > 0f)
    }
}
