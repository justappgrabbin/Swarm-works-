package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ConstructionEntity
import com.example.data.ConstructionRepository
import com.example.data.DualWorldDatabase
import com.example.engine.BooleanCell
import com.example.engine.BooleanMetrics
import com.example.engine.BooleanPictureField
import com.example.engine.CameraState
import com.example.engine.DragonParticle
import com.example.engine.DualWorldPolyhedra
import com.example.engine.DualWorldState
import com.example.engine.FormationKind
import com.example.engine.KinPhysicsWorld
import com.example.engine.MorphTarget
import com.example.engine.RenderMaterialMode
import com.example.engine.SwarmAudioEngine
import com.example.engine.SwarmFactories
import com.example.engine.SwarmFormation
import com.example.engine.SwarmRole
import com.example.engine.Vec3
import com.example.engine.WorldSceneMode
import com.example.engine.clampAngle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class WorldInteractionTool(val label: String) {
    ORBIT("Orbit 3D"),
    PAINT("Swarm Paint")
}

data class DualWorldUiState(
    val sceneMode: WorldSceneMode = WorldSceneMode.UNIFIED_BODY_CHAIR,
    val materialMode: RenderMaterialMode = RenderMaterialMode.CINEMATIC,
    val interactionTool: WorldInteractionTool = WorldInteractionTool.ORBIT,
    val camera: CameraState = CameraState(),
    val isSimulating: Boolean = true,
    val audioEnabled: Boolean = false,
    val timeSec: Float = 0f,
    val sitOnChair: Boolean = false,
    val isWalking: Boolean = true,
    val fireEnabled: Boolean = true,
    val dualitySnapCount: Int = 4,
    val formations: List<SwarmFormation> = listOf(
        SwarmFactories.createBodyFormation(),
        SwarmFactories.createChairFormation()
    ),
    val customEvolvedFormation: SwarmFormation = SwarmFactories.createArchFormation(),
    val dragonParticles: List<DragonParticle> = emptyList(),
    val booleanField: BooleanPictureField = BooleanPictureField(),
    val booleanMetrics: BooleanMetrics = BooleanPictureField().computeMetrics(),
    val selectedCellIndex: Int = 0,
    val brushCell: BooleanCell = BooleanCell.fromRgb444(15, 11, 3, 0b110101),
    val dualWorld: DualWorldState = DualWorldState(),
    val selectedDualCellIndex: Int = 0,
    val autoMorphActive: Boolean = false,
    val statusBanner: String? = null
)

class DualWorldViewModel(application: Application) : AndroidViewModel(application) {

    private val database = DualWorldDatabase.getInstance(application)
    private val repository = ConstructionRepository(database.constructionDao())
    private val physicsWorld = KinPhysicsWorld()
    private val audioEngine = SwarmAudioEngine()

    private val _uiState = MutableStateFlow(
        DualWorldUiState(
            dragonParticles = physicsWorld.createInitialDragonParticles(96)
        )
    )
    val uiState: StateFlow<DualWorldUiState> = _uiState.asStateFlow()

    val libraryConstructions: StateFlow<List<ConstructionEntity>> = repository.allConstructions
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = emptyList()
        )

    init {
        viewModelScope.launch {
            repository.ensureSeeded()
        }

        // Main unified simulation loop (~30 FPS steady)
        viewModelScope.launch {
            val dt = 0.033f
            while (isActive) {
                delay(33L)
                val cur = _uiState.value
                if (!cur.isSimulating) continue

                val nextTime = cur.timeSec + dt
                val nextCam = if (cur.camera.autoOrbit && cur.interactionTool == WorldInteractionTool.ORBIT) {
                    cur.camera.copy(yaw = clampAngle(cur.camera.yaw + dt * 0.24f))
                } else {
                    cur.camera
                }

                val (nextFormations, nextParticles) = physicsWorld.stepWorld(
                    formations = cur.formations,
                    dragonParticles = cur.dragonParticles,
                    sceneMode = cur.sceneMode,
                    timeSec = nextTime,
                    dt = dt,
                    sitOnChair = cur.sitOnChair,
                    isWalking = cur.isWalking,
                    fireEnabled = cur.fireEnabled,
                    dualitySnapThreshold = cur.dualitySnapCount
                )

                val nextField = cur.booleanField.stepHexCodec(dt)
                val nextMetrics = nextField.computeMetrics()

                val nextDual = if (cur.autoMorphActive && (nextTime * 30f).toInt() % 5 == 0) {
                    val evolved = DualWorldPolyhedra.stepMorphogenesis(cur.dualWorld)
                    if (evolved.rewardBreakdown.verified) {
                        evolved
                    } else evolved
                } else {
                    cur.dualWorld
                }

                // Update synchronized harmonic audio
                val avgRes = nextFormations.firstOrNull()?.averageResonance() ?: 0.7f
                val visibleParticles = nextParticles.count { it.isVisible } / nextParticles.size.coerceAtLeast(1).toFloat()
                audioEngine.updateTelemetry(
                    frequencyHz = if (cur.sceneMode == WorldSceneMode.DRAGON_3D) 196f else 240f + avgRes * 80f,
                    resonance = (avgRes + nextMetrics.resonance) * 0.5f,
                    thermal = if (cur.fireEnabled) visibleParticles else 0.1f
                )

                _uiState.update {
                    it.copy(
                        timeSec = nextTime,
                        camera = nextCam,
                        formations = nextFormations,
                        dragonParticles = nextParticles,
                        booleanField = nextField,
                        booleanMetrics = nextMetrics,
                        dualWorld = nextDual
                    )
                }
            }
        }
    }

    override fun onCleared() {
        audioEngine.stopSynth()
        super.onCleared()
    }

    fun toggleSimulation() {
        _uiState.update { it.copy(isSimulating = !it.isSimulating) }
    }

    fun toggleAudio() {
        val next = !_uiState.value.audioEnabled
        audioEngine.setAudioEnabled(next, viewModelScope)
        _uiState.update { it.copy(audioEnabled = next) }
    }

    fun setSceneMode(mode: WorldSceneMode) {
        val cur = _uiState.value
        val newFormations = when (mode) {
            WorldSceneMode.UNIFIED_BODY_CHAIR -> listOf(
                SwarmFactories.createBodyFormation().applyBooleanMaterial(cur.booleanField),
                SwarmFactories.createChairFormation().applyBooleanMaterial(cur.booleanField)
            )
            WorldSceneMode.DRAGON_3D -> listOf(
                SwarmFactories.createDragonFormation().applyBooleanMaterial(cur.booleanField)
            )
            WorldSceneMode.DUAL_32_WORLD -> cur.formations
            WorldSceneMode.ACTIVE_BLUEPRINT -> listOf(
                cur.customEvolvedFormation.applyBooleanMaterial(cur.booleanField)
            )
        }
        val camTarget = when (mode) {
            WorldSceneMode.DRAGON_3D -> Vec3(0f, 1.15f, 0.2f)
            WorldSceneMode.DUAL_32_WORLD -> Vec3(0f, 1.35f, 0f)
            else -> Vec3(0f, 0.85f, 0f)
        }
        _uiState.update {
            it.copy(
                sceneMode = mode,
                formations = newFormations,
                camera = it.camera.copy(target = camTarget)
            )
        }
    }

    fun setMaterialMode(mode: RenderMaterialMode) {
        _uiState.update { it.copy(materialMode = mode) }
    }

    fun setInteractionTool(tool: WorldInteractionTool) {
        _uiState.update { it.copy(interactionTool = tool) }
    }

    fun orbitCamera(deltaYaw: Float, deltaPitch: Float) {
        _uiState.update { state ->
            val cam = state.camera
            state.copy(
                camera = cam.copy(
                    yaw = clampAngle(cam.yaw + deltaYaw),
                    pitch = (cam.pitch + deltaPitch).coerceIn(-0.15f, 1.25f),
                    autoOrbit = false
                )
            )
        }
    }

    fun zoomCamera(deltaDistance: Float) {
        _uiState.update { state ->
            state.copy(
                camera = state.camera.copy(
                    distance = (state.camera.distance + deltaDistance).coerceIn(3.4f, 13.5f)
                )
            )
        }
    }

    fun resetCamera() {
        _uiState.update { state ->
            state.copy(
                camera = CameraState(
                    target = state.camera.target,
                    autoOrbit = true
                )
            )
        }
    }

    fun toggleSitOnChair() {
        _uiState.update { state ->
            val nextSit = !state.sitOnChair
            state.copy(
                sitOnChair = nextSit,
                isWalking = if (nextSit) false else state.isWalking
            )
        }
    }

    fun toggleWalking() {
        _uiState.update { state ->
            val nextWalk = !state.isWalking
            state.copy(
                isWalking = nextWalk,
                sitOnChair = if (nextWalk) false else state.sitOnChair
            )
        }
    }

    fun toggleFire() {
        _uiState.update { it.copy(fireEnabled = !it.fireEnabled) }
    }

    fun cycleDualitySnap() {
        _uiState.update { state ->
            val next = if (state.dualitySnapCount >= 4) 2 else state.dualitySnapCount + 1
            if (next >= 3) audioEngine.playSnapChime(viewModelScope)
            state.copy(dualitySnapCount = next)
        }
    }

    fun applyPhysicsImpulse() {
        _uiState.update { state ->
            val bounced = state.formations.mapIndexed { idx, f ->
                val impulse = Vec3(
                    x = if (idx % 2 == 0) 0.45f else -0.45f,
                    y = 3.2f,
                    z = (idx - 0.5f) * 0.35f
                )
                f.copy(velocity = f.velocity + impulse)
            }
            state.copy(formations = bounced, sitOnChair = false)
        }
    }

    /**
     * Re-expresses all persistent SwarmUnits across active formations using the current
     * HexCodec BooleanPictureField without losing their unitIds or qualities.
     */
    fun expressSwarmFromBooleanField() {
        _uiState.update { state ->
            val reexpressed = state.formations.map { it.applyBooleanMaterial(state.booleanField) }
            state.copy(
                formations = reexpressed,
                statusBanner = "Swarm re-expressed from 6-line Boolean material"
            )
        }
    }

    // --- HexCodec & Boolean Picture Paint Actions ---

    fun paintBooleanField(normX: Float, normY: Float) {
        _uiState.update { state ->
            val updatedField = state.booleanField.paintAt(normX, normY, state.brushCell)
            val updatedFormations = state.formations.map { it.applyBooleanMaterial(updatedField) }
            state.copy(
                booleanField = updatedField,
                booleanMetrics = updatedField.computeMetrics(),
                formations = updatedFormations
            )
        }
    }

    fun selectBooleanCell(index: Int) {
        _uiState.update { state ->
            val safe = index.coerceIn(0, state.booleanField.cells.size - 1)
            state.copy(
                selectedCellIndex = safe,
                brushCell = state.booleanField.cells[safe]
            )
        }
    }

    fun toggleSelectedCellLine(bitIdx: Int) {
        _uiState.update { state ->
            val idx = state.selectedCellIndex.coerceIn(0, state.booleanField.cells.size - 1)
            val updatedList = state.booleanField.cells.toMutableList()
            val toggled = updatedList[idx].toggleLine(bitIdx)
            updatedList[idx] = toggled
            val updatedField = state.booleanField.copy(cells = updatedList)
            state.copy(
                booleanField = updatedField,
                booleanMetrics = updatedField.computeMetrics(),
                brushCell = toggled,
                formations = state.formations.map { it.applyBooleanMaterial(updatedField) }
            )
        }
    }

    fun toggleSelectedCellChangingBit(bitIdx: Int) {
        _uiState.update { state ->
            val idx = state.selectedCellIndex.coerceIn(0, state.booleanField.cells.size - 1)
            val updatedList = state.booleanField.cells.toMutableList()
            val toggled = updatedList[idx].toggleChangingLine(bitIdx)
            updatedList[idx] = toggled
            val updatedField = state.booleanField.copy(cells = updatedList)
            state.copy(
                booleanField = updatedField,
                booleanMetrics = updatedField.computeMetrics(),
                brushCell = toggled
            )
        }
    }

    fun setBrushPreset(r4: Int, g4: Int, b4: Int, lines: Int) {
        _uiState.update { state ->
            state.copy(brushCell = BooleanCell.fromRgb444(r4, g4, b4, lines))
        }
    }

    fun transformAllChangingLines() {
        _uiState.update { state ->
            val nextField = state.booleanField.transformAllChangingLines()
            state.copy(
                booleanField = nextField,
                booleanMetrics = nextField.computeMetrics(),
                formations = state.formations.map { it.applyBooleanMaterial(nextField) }
            )
        }
    }

    fun memorizeBooleanField() {
        _uiState.update { state ->
            val mem = state.booleanField.memorizeAll()
            state.copy(
                booleanField = mem,
                booleanMetrics = mem.computeMetrics(),
                statusBanner = "Boolean configuration committed to memory"
            )
        }
    }

    fun recallBooleanMemory() {
        _uiState.update { state ->
            val rec = state.booleanField.recallAllMemory()
            state.copy(
                booleanField = rec,
                booleanMetrics = rec.computeMetrics(),
                formations = state.formations.map { it.applyBooleanMaterial(rec) }
            )
        }
    }

    // --- 32-Cell Dual World Morphogenesis Actions ---

    fun setMorphTarget(target: MorphTarget) {
        _uiState.update { state ->
            val eval = DualWorldPolyhedra.evaluateReward(state.dualWorld.cells, target)
            state.copy(
                dualWorld = state.dualWorld.copy(
                    target = target,
                    rewardBreakdown = eval
                )
            )
        }
    }

    fun selectDualCell(index: Int) {
        _uiState.update { it.copy(selectedDualCellIndex = index.coerceIn(0, 31)) }
    }

    fun cycleDualCellRole(index: Int, role: SwarmRole) {
        _uiState.update { state ->
            val updatedCells = state.dualWorld.cells.map { c ->
                if (c.index == index) c.copy(role = role) else c
            }
            val eval = DualWorldPolyhedra.evaluateReward(updatedCells, state.dualWorld.target)
            state.copy(
                dualWorld = state.dualWorld.copy(
                    cells = updatedCells,
                    rewardBreakdown = eval
                )
            )
        }
    }

    fun runMorphogenesisStep() {
        _uiState.update { state ->
            val evolved = DualWorldPolyhedra.stepMorphogenesis(state.dualWorld)
            if (evolved.rewardBreakdown.verified) {
                audioEngine.playSnapChime(viewModelScope)
            }
            state.copy(dualWorld = evolved)
        }
    }

    fun toggleAutoMorph() {
        _uiState.update { it.copy(autoMorphActive = !it.autoMorphActive) }
    }

    fun resetDualWorld() {
        _uiState.update { state ->
            val fresh = DualWorldPolyhedra.createInitialCells(seed = (state.timeSec * 10).toInt() + 3)
            val eval = DualWorldPolyhedra.evaluateReward(fresh, state.dualWorld.target)
            state.copy(
                autoMorphActive = false,
                dualWorld = state.dualWorld.copy(
                    cells = fresh,
                    generation = 0,
                    rewardBreakdown = eval
                )
            )
        }
    }

    fun crystallizeDualWorldToLibraryAndSpawn(): SwarmFormation {
        val state = _uiState.value
        val formation = DualWorldPolyhedra.crystallizeToFormation(
            state = state.dualWorld,
            field = state.booleanField
        )
        viewModelScope.launch {
            repository.saveFormation(
                formation = formation,
                dualRoles = state.dualWorld.cells.map { it.role }
            )
        }
        _uiState.update { cur ->
            cur.copy(
                customEvolvedFormation = formation,
                sceneMode = WorldSceneMode.ACTIVE_BLUEPRINT,
                formations = listOf(formation),
                autoMorphActive = false,
                statusBanner = "Crystallized ${formation.name} into World & Library"
            )
        }
        return formation
    }

    // --- Library Actions ---

    fun spawnFromLibrary(entity: ConstructionEntity) {
        val state = _uiState.value
        val spawned = repository.toFormation(entity, state.booleanField)
        val dualRestored = repository.toDualStateIfPresent(entity)
        _uiState.update { cur ->
            cur.copy(
                customEvolvedFormation = spawned,
                sceneMode = WorldSceneMode.ACTIVE_BLUEPRINT,
                formations = listOf(spawned),
                dualWorld = dualRestored ?: cur.dualWorld,
                statusBanner = "Loaded ${spawned.name} into Cinematic World"
            )
        }
    }

    fun saveCurrentWorldFormation() {
        val cur = _uiState.value
        val lead = cur.formations.firstOrNull() ?: return
        val snapshot = lead.copy(
            id = "saved_${System.currentTimeMillis()}",
            name = "${lead.name} (${cur.booleanField.stepCount % 100})"
        )
        viewModelScope.launch {
            repository.saveFormation(snapshot)
        }
        _uiState.update { it.copy(statusBanner = "Saved ${snapshot.name} to Library") }
    }

    fun deleteLibraryEntry(id: String) {
        viewModelScope.launch {
            repository.deleteById(id)
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }
}
