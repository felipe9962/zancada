package app.zancada

import android.app.Application
import androidx.room.Room
import app.zancada.data.Repository
import app.zancada.data.ZancadaDatabase
import app.zancada.programs.Program
import app.zancada.programs.parsePrograms
import app.zancada.treadmill.SimulatedTreadmill
import app.zancada.treadmill.Treadmill
import app.zancada.treadmill.fitpro.BoardTreadmill
import app.zancada.treadmill.usb.ConsoleBoard
import app.zancada.treadmill.usb.PauseOnCrash
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock

class ZancadaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before anything can open the board, which keeps the belt going if the app dies.
        PauseOnCrash.install { if (boardLazy.isInitialized()) board.pauseNow() }
    }

    val repository: Repository by lazy {
        val db = Room.databaseBuilder(this, ZancadaDatabase::class.java, "zancada.db").build()
        Repository(db, Clock.systemDefaultZone())
    }

    val programs: List<Program> by lazy {
        assets.open("programs.json").bufferedReader().use { parsePrograms(it.readText()) }
    }

    /** Outlives every screen: the board's session and its safety rules run here. */
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val boardLazy = lazy { ConsoleBoard(this, appScope) }
    val board: ConsoleBoard by boardLazy

    /** The real belt whenever the board is plugged in, even if it cannot be used; the simulator only away from the console. */
    val createTreadmill: suspend (CoroutineScope) -> Treadmill = { scope ->
        if (board.present) {
            board.ensureOpen()
            BoardTreadmill(board.session, scope)
        } else {
            SimulatedTreadmill(scope)
        }
    }
}
