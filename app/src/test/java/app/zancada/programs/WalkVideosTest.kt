package app.zancada.programs

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class WalkVideosTest {
    @Test
    fun everyBundledProgramHasAWalk() {
        val programs = parsePrograms(File("src/main/assets/programs.json").readText())
        programs.forEach { assertNotNull(it.id, WalkVideos.idFor(it.id)) }
    }

    @Test
    fun anUnknownProgramHasNone() = assertNull(WalkVideos.idFor("moon"))

    @Test
    fun theWalkKeepsItsOwnPaceAtTheFilmedSpeed() = assertEquals(1f, WalkVideos.rate(5f))

    @Test
    fun aSlowerBeltSlowsTheWalkInYouTubeSteps() {
        assertEquals(0.5f, WalkVideos.rate(2.5f))
        assertEquals(1f, WalkVideos.rate(4.5f))
        assertEquals(1.25f, WalkVideos.rate(6f))
    }

    @Test
    fun theRateStaysWithinWhatYouTubeOffers() {
        assertEquals(0.25f, WalkVideos.rate(0.5f))
        assertEquals(2f, WalkVideos.rate(16f))
    }

    @Test
    fun theWalkStandsStillWhileTheBeltDoes() {
        assertFalse(WalkVideos.moving(0f))
        assertTrue(WalkVideos.moving(1.5f))
    }
}
