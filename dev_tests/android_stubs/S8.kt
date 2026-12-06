package androidx.room.migration
abstract class Migration(val a: Int, val b: Int) { abstract fun migrate(db: androidx.sqlite.db.SupportSQLiteDatabase) }
