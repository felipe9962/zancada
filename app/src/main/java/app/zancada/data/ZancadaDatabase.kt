package app.zancada.data

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(entities = [Profile::class, Session::class, SampleRow::class], version = 1, exportSchema = true)
abstract class ZancadaDatabase : RoomDatabase() {
    abstract fun profiles(): ProfileDao

    abstract fun sessions(): SessionDao
}
