package app.zancada.progress

import org.junit.Assert.assertEquals
import org.junit.Test

class LevelsTest {
    @Test
    fun `level-up cost grows by 30 and caps at 300`() {
        assertEquals(60, xpToLevelUp(1))
        assertEquals(90, xpToLevelUp(2))
        assertEquals(300, xpToLevelUp(9))
        assertEquals(300, xpToLevelUp(10))
    }

    @Test
    fun `level 1 starts at zero xp`() {
        assertEquals(LevelInfo(level = 1, xpInLevel = 0, xpToNext = 60), levelFor(0))
    }

    @Test
    fun `one xp short of level 2 fills nine of ten segments`() {
        assertEquals(9, levelFor(59).filledSegments)
    }

    @Test
    fun `reaching a threshold starts the next level from zero`() {
        assertEquals(LevelInfo(2, 0, 90), levelFor(60))
        assertEquals(LevelInfo(3, 0, 120), levelFor(150))
        assertEquals(LevelInfo(7, 0, 240), levelFor(810)) // about 13.5 hours on the belt
    }

    @Test
    fun `a session earns one xp per full minute`() {
        assertEquals(5, sessionXp(seconds = 300, earlierSecondsToday = 600))
        assertEquals(0, sessionXp(seconds = 59, earlierSecondsToday = 0))
    }

    @Test
    fun `the session that reaches ten minutes in a day earns the daily bonus`() {
        assertEquals(40, sessionXp(seconds = 1500, earlierSecondsToday = 0))
        assertEquals(21, sessionXp(seconds = 360, earlierSecondsToday = 360))
    }
}
