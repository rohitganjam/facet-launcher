package com.facetlauncher.app.data.dailyphotos

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class IntegrityRequestHashTest {

    @Test
    fun `the hash is the sha 256 of the id in base64url without padding, as the proxy computes it`() {
        // The standard SHA-256 test vector for "abc"; the proxy's own test uses the same one
        assertEquals("ungWv48Bz-pBQUDeXa4iI7ADYaOWF3qctBD_YfIAFa0", integrityRequestHash("abc"))
    }

    @Test
    fun `another photo gets another hash`() {
        assertNotEquals(integrityRequestHash("photo-1"), integrityRequestHash("photo-2"))
    }
}
