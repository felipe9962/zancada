package app.zancada.ui.workout

import app.zancada.programs.Program
import app.zancada.programs.parsePrograms
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ElevationProfileTest {
    private val programs = parsePrograms(File("src/main/assets/programs.json").readText())
    private fun program(id: String): Program = programs.first { it.id == id }

    @Test
    fun `a flat walk stays low`() {
        val outline = elevationOutline(program("beach"))

        assertEquals(0.125f, outline.maxOf { it.y }, 0.001f)
        assertEquals(0f, outline.minOf { it.y }, 0.001f)
    }

    @Test
    fun `a mountain fills the height`() {
        val outline = elevationOutline(program("mountain"))

        assertEquals(0f, outline.minOf { it.y }, 0.001f)
        assertEquals(1f, outline.maxOf { it.y }, 0.001f)
    }

    @Test
    fun `the outline spans the whole route in order`() {
        for (program in programs) {
            val xs = elevationOutline(program).map { it.x }

            assertEquals(program.id, 0f, xs.first(), 0.001f)
            assertEquals(program.id, 1f, xs.last(), 0.001f)
            assertTrue(program.id, xs.zipWithNext().all { (a, b) -> a <= b })
        }
    }

    @Test
    fun `the height inside a segment is its incline`() {
        val outline = elevationOutline(program("beach"))

        assertEquals(0f, heightAt(outline, 90f / 1500f), 0.001f)
        assertEquals(0.125f, heightAt(outline, 720f / 1500f), 0.001f)
    }
}
