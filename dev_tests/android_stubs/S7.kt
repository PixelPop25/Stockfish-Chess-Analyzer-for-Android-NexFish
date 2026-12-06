package androidx.room
import kotlin.reflect.KClass
annotation class Entity(val tableName: String = "")
annotation class PrimaryKey(val autoGenerate: Boolean = false)
annotation class Dao
annotation class Query(val value: String)
annotation class Insert(val onConflict: Int = 0)
object OnConflictStrategy { const val REPLACE = 1 }
annotation class Database(val entities: Array<KClass<*>>, val version: Int, val exportSchema: Boolean = true)
abstract class RoomDatabase
class Room { companion object { fun <T : RoomDatabase> databaseBuilder(c: android.content.Context, k: Class<T>, n: String): Builder<T> = Builder() } }
class Builder<T> { fun addMigrations(vararg m: androidx.room.migration.Migration): Builder<T> = this; fun fallbackToDestructiveMigration(): Builder<T> = this; fun build(): T = throw IllegalStateException() }
