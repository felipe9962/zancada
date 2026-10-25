package app.zancada.data

import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [Profile::class, Session::class, SampleRow::class],
    version = 2,
    exportSchema = true,
    // 2: weight and heart rate monitor on profiles, kcal and pulse on sessions and samples.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
abstract class ZancadaDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileDao

    abstract fun sessions(): SessionDao
}
