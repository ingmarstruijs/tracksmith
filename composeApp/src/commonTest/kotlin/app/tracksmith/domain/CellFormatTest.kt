package app.tracksmith.domain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CellFormatTest {
    @Test
    fun formatsTheManifestoCell() {
        val cell = Cell(pitch = 48, instrument = 1, volume = 0x64, effect = 0)
        assertEquals("C-4 01 64 000", CellFormat.format(cell))
    }

    @Test
    fun formatsSharpsAndEffect() {
        val cell = Cell(pitch = 49, instrument = 2, volume = 0x7F, effect = 0x10)
        assertEquals("C#4 02 7F 010", CellFormat.format(cell))
    }

    @Test
    fun formatsEmptyCell() {
        assertEquals("--- 00 00 000", CellFormat.format(Cell()))
    }

    @Test
    fun parsesRoundTrip() {
        val cell = Cell(pitch = 51, instrument = 3, volume = 0x40, effect = 0)
        assertEquals(cell, CellFormat.parse(CellFormat.format(cell)))
        assertEquals(Cell(), CellFormat.parse("--- 00 00 000"))
    }

    @Test
    fun rejectsOutOfRangeVolume() {
        assertNull(CellFormat.parse("C-4 01 80 000"))
        assertNull(CellFormat.parse("nope"))
    }
}
