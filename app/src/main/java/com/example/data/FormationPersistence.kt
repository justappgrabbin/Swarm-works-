package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import com.example.engine.BooleanCell
import com.example.engine.BooleanPictureField
import com.example.engine.DualWorldPolyhedra
import com.example.engine.DualWorldState
import com.example.engine.FormationKind
import com.example.engine.MorphTarget
import com.example.engine.SwarmFactories
import com.example.engine.SwarmFormation
import com.example.engine.SwarmRole
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "constructions")
data class ConstructionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val kindName: String,
    val unitCount: Int,
    val rewardScore: Float,
    val resonanceScore: Float,
    val capabilitiesCsv: String,
    val hexSignature: String,
    val cellRolesCsv: String,
    val createdAtMs: Long
)

@Dao
interface ConstructionDao {
    @Query("SELECT * FROM constructions ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<ConstructionEntity>>

    @Query("SELECT COUNT(*) FROM constructions")
    suspend fun countAll(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: ConstructionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<ConstructionEntity>)

    @Query("DELETE FROM constructions WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(entities = [ConstructionEntity::class], version = 1, exportSchema = false)
abstract class DualWorldDatabase : RoomDatabase() {
    abstract fun constructionDao(): ConstructionDao

    companion object {
        @Volatile
        private var INSTANCE: DualWorldDatabase? = null

        fun getInstance(context: Context): DualWorldDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    DualWorldDatabase::class.java,
                    "dual_world_library.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class ConstructionRepository(private val dao: ConstructionDao) {

    val allConstructions: Flow<List<ConstructionEntity>> = dao.observeAll()

    suspend fun ensureSeeded() {
        if (dao.countAll() > 0) return
        val now = System.currentTimeMillis()
        val seeds = listOf(
            fromFormation(SwarmFactories.createBodyFormation(), emptyList(), now - 4000),
            fromFormation(SwarmFactories.createChairFormation(), emptyList(), now - 3000),
            fromFormation(SwarmFactories.createDragonFormation(), emptyList(), now - 2000),
            fromFormation(SwarmFactories.createArchFormation(), emptyList(), now - 1000)
        )
        dao.upsertAll(seeds)
    }

    suspend fun saveFormation(
        formation: SwarmFormation,
        dualRoles: List<SwarmRole> = emptyList()
    ) {
        dao.upsert(fromFormation(formation, dualRoles, System.currentTimeMillis()))
    }

    suspend fun deleteById(id: String) {
        dao.deleteById(id)
    }

    fun toFormation(
        entity: ConstructionEntity,
        field: BooleanPictureField
    ): SwarmFormation {
        val kind = runCatching { FormationKind.valueOf(entity.kindName) }
            .getOrDefault(FormationKind.CHAIR)

        val base = when (kind) {
            FormationKind.BODY -> SwarmFactories.createBodyFormation()
            FormationKind.CHAIR -> SwarmFactories.createChairFormation()
            FormationKind.DRAGON -> SwarmFactories.createDragonFormation()
            FormationKind.ARCH -> SwarmFactories.createArchFormation()
            FormationKind.DUAL_CORE -> SwarmFactories.createArchFormation()
        }

        val tokens = entity.hexSignature.split("-").mapNotNull { BooleanCell.decodeHex(it) }
        val updatedUnits = base.units.mapIndexed { idx, u ->
            if (tokens.isNotEmpty()) {
                val decoded = tokens[idx % tokens.size]
                u.expressAs(cell = decoded)
            } else {
                u
            }
        }

        return base.copy(
            id = entity.id,
            name = entity.name,
            units = updatedUnits,
            rewardScore = entity.rewardScore
        ).applyBooleanMaterial(field)
    }

    fun toDualStateIfPresent(entity: ConstructionEntity): DualWorldState? {
        val roles = entity.cellRolesCsv.split(",").mapNotNull { name ->
            runCatching { SwarmRole.valueOf(name) }.getOrNull()
        }
        if (roles.size != 32) return null
        val target = when (runCatching { FormationKind.valueOf(entity.kindName) }.getOrNull()) {
            FormationKind.BODY -> MorphTarget.BODY
            FormationKind.DRAGON -> MorphTarget.DRAGON_CORE
            FormationKind.ARCH -> MorphTarget.ARCH
            else -> MorphTarget.CHAIR
        }
        val cells = DualWorldPolyhedra.createInitialCells().mapIndexed { idx, c ->
            c.copy(role = roles[idx])
        }
        val eval = DualWorldPolyhedra.evaluateReward(cells, target)
        return DualWorldState(
            cells = cells,
            target = target,
            generation = 12,
            bestReward = eval.totalReward,
            rewardBreakdown = eval
        )
    }

    private fun fromFormation(
        formation: SwarmFormation,
        dualRoles: List<SwarmRole>,
        timestamp: Long
    ): ConstructionEntity {
        val caps = formation.allCapabilities().joinToString(",") { it.label }
        return ConstructionEntity(
            id = formation.id,
            name = formation.name,
            kindName = formation.kind.name,
            unitCount = formation.totalUnitCount(),
            rewardScore = formation.rewardScore,
            resonanceScore = formation.averageResonance(),
            capabilitiesCsv = caps,
            hexSignature = formation.hexSignature(),
            cellRolesCsv = dualRoles.joinToString(",") { it.name },
            createdAtMs = timestamp
        )
    }
}
