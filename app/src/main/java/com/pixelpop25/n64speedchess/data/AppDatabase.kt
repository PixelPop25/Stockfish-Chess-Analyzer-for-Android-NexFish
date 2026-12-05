package com.pixelpop25.n64speedchess.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "user_profiles")
data class UserProfile(
    @PrimaryKey val username: String,
    val estimatedElo: Int = 1200,
    val puzzlesSolved: Int = 0,
    val openingsMastered: Int = 0,
    val gamesAnalyzed: Int = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "opening_progress")
data class OpeningProgress(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val username: String,
    val ecoCode: String,
    val openingName: String,
    val masteryPercent: Int = 0,
    val xpEarned: Int = 0
)

@Entity(tableName = "analyzed_positions")
data class AnalyzedPositionEntity(
    @PrimaryKey val fen: String,
    val bestMove: String = "",
    val scoreCp: Int = 0,
    val mateIn: Int? = null,
    val pvLine: String = "",
    val depth: Int = 0,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface ChessDao {
    @Query("SELECT * FROM user_profiles ORDER BY createdAt DESC")
    fun getAllProfiles(): Flow<List<UserProfile>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfile)

    @Query("UPDATE user_profiles SET puzzlesSolved = puzzlesSolved + 1 WHERE username = :username")
    suspend fun incrementPuzzlesSolved(username: String)

    @Query("UPDATE user_profiles SET estimatedElo = :elo WHERE username = :username")
    suspend fun updateEstimatedElo(username: String, elo: Int)

    @Query("SELECT * FROM opening_progress WHERE username = :username")
    fun getOpeningsForUser(username: String): Flow<List<OpeningProgress>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOpening(opening: OpeningProgress)

    @Query("SELECT * FROM analyzed_positions WHERE fen = :fen LIMIT 1")
    suspend fun getAnalyzed(fen: String): AnalyzedPositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAnalyzed(pos: AnalyzedPositionEntity)
}

@Database(
    entities = [UserProfile::class, OpeningProgress::class, AnalyzedPositionEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chessDao(): ChessDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "n64_speedchess_db"
                ).fallbackToDestructiveMigration().build()
                INSTANCE = instance
                instance
            }
        }
    }
}
