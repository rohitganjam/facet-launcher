package com.facetlauncher.app.ui.navigation

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RisingSettingsTransitionsTest {

    @Test
    fun `launcher and facet settings rise when opened from Home`() {
        assertTrue(risesFromHome(FacetDestinations.HOME, FacetDestinations.SETTINGS))
        assertTrue(risesFromHome(FacetDestinations.HOME, FacetDestinations.FACET_SETTINGS))
    }

    @Test
    fun `facet settings opened from Settings slide sideways`() {
        assertFalse(risesFromHome(FacetDestinations.SETTINGS, FacetDestinations.FACET_SETTINGS))
    }

    @Test
    fun `other screens opened from Home slide sideways`() {
        assertFalse(risesFromHome(FacetDestinations.HOME, FacetDestinations.FACET_MANAGE))
    }
}
