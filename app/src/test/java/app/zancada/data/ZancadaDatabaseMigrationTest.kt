package app.zancada.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ZancadaDatabaseMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val name = "migration-test.db"

    @Test
    fun `version 1 workouts survive the move to version 2, with nothing in the new columns`() = runTest {
        createVersion1 { db ->
            db.execSQL("INSERT INTO profiles VALUES (1, 'Ana', 'fox', 'SEA', NULL, 1000)")
            db.execSQL("INSERT INTO sessions VALUES (1, 1, 2000, 3000, 'quick', 600, 820.5, 0, 3.0, 4.9, 5.5, 25)")
            db.execSQL("INSERT INTO samples VALUES (1, 5, 5.0, 1.0)")
        }

        // Room checks the migrated tables against the current schema as it opens them.
        val room = Room.databaseBuilder(context, ZancadaDatabase::class.java, name).build()
        try {
            assertEquals("Ana", room.profiles().get(1)?.name)
            assertEquals(820.5f, room.sessions().all().single().meters)
            val db = room.openHelper.readableDatabase
            assertAllNull(db.query("SELECT weightKg, heartRateMonitorName, heartRateMonitorAddress FROM profiles"))
            assertAllNull(db.query("SELECT kcal, averageBpm, maxBpm FROM sessions"))
            assertAllNull(db.query("SELECT bpm FROM samples"))
        } finally {
            room.close()
        }
    }

    /** Builds the database exactly as version 1 left it, from its exported schema. */
    private fun createVersion1(fill: (SQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(File("schemas/app.zancada.data.ZancadaDatabase/1.json").readText())
            .jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            for (entity in schema.getValue("entities").jsonArray.map { it.jsonObject }) {
                val table = entity.text("tableName")
                db.execSQL(entity.text("createSql").replace("\${TABLE_NAME}", table))
                entity["indices"]?.jsonArray?.forEach {
                    db.execSQL(it.jsonObject.text("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            schema.getValue("setupQueries").jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
            db.version = 1
            fill(db)
        }
    }

    private fun JsonObject.text(key: String) = getValue(key).jsonPrimitive.content

    private fun assertAllNull(cursor: android.database.Cursor) = cursor.use {
        assertTrue(it.moveToFirst())
        assertTrue((0 until it.columnCount).all(it::isNull))
    }
}
