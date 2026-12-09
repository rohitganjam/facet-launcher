package com.facetlauncher.app.ui.nativewidget

import androidx.compose.ui.unit.dp
import java.util.Locale
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Test

class ActivitySheetsTest {

    @Test
    fun `distance is km in most places and miles in the US`() {
        // 8000 steps at 0.75 m is 6 km, about 3.7 miles
        assertEquals("≈ 6.0 km", distanceText(8_000, Locale.GERMANY).replace(',', '.'))
        assertEquals("≈ 3.7 mi", distanceText(8_000, Locale.US))
    }

    @Test
    fun `niceCeil rounds up to a step and respects the minimum`() {
        assertEquals(1_000, niceCeil(0, 500, 1_000))
        assertEquals(1_500, niceCeil(1_001, 500, 1_000))
        assertEquals(6, niceCeil(5, 2, 6))
        assertEquals(8, niceCeil(7, 2, 6))
    }

    @Test
    fun `axis counts abbreviate whole thousands`() {
        assertEquals("4k", axisCount(4_000))
        assertEquals("500", axisCount(500))
        assertEquals("1500", axisCount(1_500))
    }

    @Test
    fun `droplets wrap onto more lines as the width shrinks`() {
        // 8 drops of 16dp with 2dp gaps: all in one line at 142dp, two lines at 100dp
        assertEquals(16.dp, dropletBlockHeight(8, 16.dp, 200.dp))
        assertEquals(34.dp, dropletBlockHeight(8, 16.dp, 100.dp))
    }

    @Test
    fun `droplets have no block when not even one fits across`() {
        assertNull(dropletBlockHeight(8, 16.dp, 10.dp))
    }
}
