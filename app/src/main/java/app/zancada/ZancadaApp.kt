package app.zancada

import android.app.Application
import androidx.room.Room
import app.zancada.data.Repository
import app.zancada.data.ZancadaDatabase
import app.zancada.programs.Program
import app.zancada.programs.parsePrograms
import app.zancada.treadmill.SimulatedTreadmill
import app.zancada.treadmill.Treadmill
import kotlinx.coroutines.CoroutineScope
import java.time.Clock

class ZancadaApp : Application() {
    val repository: Repository by lazy {
        val db = Room.databaseBuilder(this, ZancadaDatabase::class.java, "zancada.db").build()
        Repository(db, Clock.systemDefaultZone())
    }

    val programs: List<Program> by lazy {
        assets.open("programs.json").bufferedReader().use { parsePrograms(it.readText()) }
    }

    /** Simulated until the motor board's USB link lands in phase 2. */
    val createTreadmill: (CoroutineScope) -> Treadmill = { SimulatedTreadmill(it) }
}
