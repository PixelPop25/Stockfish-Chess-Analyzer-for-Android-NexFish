package com.pixelpop25.n64speedchess.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "user_profiles")
data class UserProfile(
    @PrimaryKey val username: String,
    val estimatedElo: Int = 1200,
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
    val xpEarned: Int = 0,
    val mistakes: Int = 0,
    val wins: Int = 0,
    val games: Int = 0
)

/** Persistent engine result for one position. Scores are White-centric centipawns. */
@Entity(tableName = "analyzed_positions")
data class AnalyzedPositionEntity(
    @PrimaryKey val positionKey: String,
    val fen: String,
    val variant: String,
    val bestMove: String,
    val scoreCp: Int,
    val mateIn: Int?,
    val pvLine: String,
    val linesData: String,
    val depth: Int,
    val multiPv: Int,
    val source: String,
    val updatedAt: Long
)

@Entity(tableName = "game_reviews")
data class GameReviewEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val username: String,
    val variant: String,
    val whiteAccuracy: Double,
    val blackAccuracy: Double,
    val playedAs: String,
    val result: String,
    val moves: Int,
    val createdAt: Long
)

@Dao
interface ChessDao {
    @Query("SELECT * FROM user_profiles ORDER BY createdAt DESC")
    fun getAllProfiles(): Flow<List<UserProfile>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProfile(profile: UserProfile)

    @Query("UPDATE user_profiles SET estimatedElo = :elo WHERE username = :username")
    suspend fun updateEstimatedElo(username: String, elo: Int)

    @Query("UPDATE user_profiles SET gamesAnalyzed = gamesAnalyzed + 1 WHERE username = :username")
    suspend fun incrementGamesAnalyzed(username: String)

    @Query("SELECT * FROM opening_progress WHERE username = :username")
    fun getOpeningsForUser(username: String): Flow<List<OpeningProgress>>

    @Query("SELECT * FROM opening_progress WHERE username = :username AND ecoCode = :eco LIMIT 1")
    suspend fun getOpening(username: String, eco: String): OpeningProgress?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOpening(opening: OpeningProgress)

    @Insert
    suspend fun insertReview(review: GameReviewEntity)

    @Query("SELECT * FROM game_reviews WHERE username = :username ORDER BY createdAt DESC LIMIT 20")
    fun recentReviews(username: String): Flow<List<GameReviewEntity>>
}

@Dao
interface AnalysisDao {
    @Query("SELECT * FROM analyzed_positions WHERE positionKey = :key LIMIT 1")
    suspend fun find(key: String): AnalyzedPositionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun put(e: AnalyzedPositionEntity)

    @Query("SELECT COUNT(*) FROM analyzed_positions")
    suspend fun count(): Int

    @Query("DELETE FROM analyzed_positions")
    suspend fun clear()

    @Query("DELETE FROM analyzed_positions WHERE positionKey IN (SELECT positionKey FROM analyzed_positions ORDER BY updatedAt DESC LIMIT -1 OFFSET :keep)")
    suspend fun trim(keep: Int)
}

@Database(
    entities = [UserProfile::class, OpeningProgress::class, AnalyzedPositionEntity::class, GameReviewEntity::class],
    version = 6,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chessDao(): ChessDao
    abstract fun analysisDao(): AnalysisDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase = INSTANCE ?: synchronized(this) {
            val instance = Room.databaseBuilder(
                context.applicationContext,
                AppDatabase::class.java,
                "n64_speedchess_db"
            )
                .fallbackToDestructiveMigration()
                .build()
            INSTANCE = instance
            instance
        }
    }
}
