package com.pixelpop25.n64speedchess.data

import android.content.Context
import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

/**
 * Persistent engine result for one position. [positionKey] = "<VARIANT>|<board turn castling ep>".
 * [fen] / [bestMove] / [scoreCp] / [mateIn] / [pvLine] / [depth] are the fields from the v2.0 spec;
 * [linesData] keeps every MultiPV line so suggestions also come back instantly.
 * Scores are White's point of view.
 */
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
    val playedAs: String,      // "WHITE", "BLACK" or "BOTH"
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

    @Query("UPDATE user_profiles SET puzzlesSolved = puzzlesSolved + 1 WHERE username = :username")
    suspend fun incrementPuzzlesSolved(username: String)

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

    /** Keeps the table from growing without bound: drop the oldest rows beyond [keep]. */
    @Query("DELETE FROM analyzed_positions WHERE positionKey IN (SELECT positionKey FROM analyzed_positions ORDER BY updatedAt DESC LIMIT -1 OFFSET :keep)")
    suspend fun trim(keep: Int)
}


@Entity(tableName = "cached_puzzles")
data class CachedPuzzleEntity(
    @PrimaryKey val id: String,
    val fen: String,
    val theme: String,
    val goal: String,
    val mateIn: Int,
    val acceptCsv: String,
    val source: String = "lichess",
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface PuzzleDao {
    @Query("SELECT COUNT(*) FROM cached_puzzles")
    suspend fun count(): Int

    @Query("SELECT * FROM cached_puzzles ORDER BY RANDOM() LIMIT 1")
    suspend fun random(): CachedPuzzleEntity?

    @Query("SELECT id FROM cached_puzzles ORDER BY updatedAt DESC")
    suspend fun allIds(): List<String>

    @Query("SELECT * FROM cached_puzzles WHERE id = :id LIMIT 1")
    suspend fun byId(id: String): CachedPuzzleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(p: CachedPuzzleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(list: List<CachedPuzzleEntity>)
}

@Database(
    entities = [UserProfile::class, OpeningProgress::class, AnalyzedPositionEntity::class, GameReviewEntity::class, CachedPuzzleEntity::class],
    version = 3,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun chessDao(): ChessDao
    abstract fun analysisDao(): AnalysisDao
    abstract fun puzzleDao(): PuzzleDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        /** v1 -> v2: adds the position cache and game review tables, keeping profiles and opening progress. */
        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `analyzed_positions` (" +
                        "`positionKey` TEXT NOT NULL, `fen` TEXT NOT NULL, `variant` TEXT NOT NULL, " +
                        "`bestMove` TEXT NOT NULL, `scoreCp` INTEGER NOT NULL, `mateIn` INTEGER, " +
                        "`pvLine` TEXT NOT NULL, `linesData` TEXT NOT NULL, `depth` INTEGER NOT NULL, " +
                        "`multiPv` INTEGER NOT NULL, `source` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`positionKey`))"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `game_reviews` (" +
                        "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `username` TEXT NOT NULL, " +
                        "`variant` TEXT NOT NULL, `whiteAccuracy` REAL NOT NULL, `blackAccuracy` REAL NOT NULL, " +
                        "`playedAs` TEXT NOT NULL, `result` TEXT NOT NULL, `moves` INTEGER NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL)"
                )
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "n64_speedchess_db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
