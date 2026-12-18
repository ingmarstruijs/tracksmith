package app.tracksmith.ui

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class TouchTypingTest {
    @Test
    fun shiftTypesOneCapitalThenDrops() {
        val shifted = applyTouchKey("ba", "SHIFT", shift = false)
        assertEquals("ba", shifted.value)
        val typed = applyTouchKey(shifted.value, "s", shifted.shift)
        assertEquals("baS", typed.value)
        assertFalse(typed.shift)
    }

    @Test
    fun deleteAndSpaceEditTheDraft() {
        val spaced = applyTouchKey("tight", "SPACE", shift = false)
        assertEquals("tight ", spaced.value)
        val deleted = applyTouchKey(spaced.value, "DEL", shift = true)
        assertEquals("tight", deleted.value)
        assertEquals(true, deleted.shift)
    }

    @Test
    fun digitsIgnoreLettersAndStopAtTheLimit() {
        val next = applyTouchKey("14", "8", shift = false, digits = true, maxLength = 3)
        assertEquals("148", next.value)
        val held = applyTouchKey(next.value, "0", shift = false, digits = true, maxLength = 3)
        assertEquals("148", held.value)
        val letter = applyTouchKey("14", "a", shift = true, digits = true, maxLength = 3)
        assertEquals("14", letter.value)
        val gap = applyTouchKey("14", "SPACE", shift = false, digits = true)
        assertEquals("14", gap.value)
    }

    @Test
    fun promptsMatchWhatWasTyped() {
        assertEquals(forgePrompts, promptMatches(forgePrompts, ""))
        assertEquals(listOf("open hat"), promptMatches(forgePrompts, "hat"))
        assertEquals(listOf("tight kick"), promptMatches(forgePrompts, "TIGHT"))
    }
}
