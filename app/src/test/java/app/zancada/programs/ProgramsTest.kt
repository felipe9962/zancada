package app.zancada.programs

import app.zancada.programs.Intensity.GREEN
import app.zancada.programs.Intensity.RED
import app.zancada.programs.Intensity.YELLOW
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

class ProgramsTest {
    private val programs = parsePrograms(File("src/main/assets/programs.json").readText())

    @Test
    fun `bundled programs keep their order`() {
        assertEquals(listOf("beach", "mountain", "lighthouse", "seafront"), programs.map { it.id })
    }

    @Test
    fun `durations add up their segments`() {
        assertEquals(listOf(1500, 1800, 1200, 1500), programs.map { it.durationS })
    }

    @Test
    fun `intensity follows the time weighted averages`() {
        assertEquals(listOf(GREEN, YELLOW, RED, RED), programs.map { it.intensity })
    }
}
