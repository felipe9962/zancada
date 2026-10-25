package app.zancada.ui

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.zancada.R
import app.zancada.programs.parsePrograms
import app.zancada.workout.QUICK_START
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import java.io.File

@RunWith(RobolectricTestRunner::class)
class ProgramTextsTest {
    @Test
    fun `every program has a name and a tagline`() {
        val ids = parsePrograms(File("src/main/assets/programs.json").readText()).map { it.id } + QUICK_START
        for (qualifiers in listOf("+en", "+es")) {
            RuntimeEnvironment.setQualifiers(qualifiers)
            val context = ApplicationProvider.getApplicationContext<Context>()
            for (id in ids) {
                assertTrue("$qualifiers $id name", context.getString(programName(id)).isNotBlank())
                assertTrue("$qualifiers $id tagline", context.getString(programTagline(id)).isNotBlank())
            }
        }
    }

    @Test
    fun `a session from a program that no longer exists still has a name`() {
        assertEquals(R.string.program_unknown, sessionProgramName("moon"))
        assertEquals(R.string.program_beach_name, sessionProgramName("beach"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun `an unknown program fails`() {
        programName("moon")
    }
}
