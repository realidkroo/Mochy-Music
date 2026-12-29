package com.mochyy.mochymusic.importer

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFolderPathsTest {
    private val scanned = listOf("primary:Music", "primary:")

    private fun isScanned(folder: String?, hidden: Set<String> = emptySet()) = LocalFolderPaths.isScanned(folder, scanned, hidden)

    @Test
    fun `a listed folder and the folders inside it are scanned`() {
        assertTrue(isScanned("primary:Music"))
        assertTrue(isScanned("primary:Music/Album"))
    }

    @Test
    fun `other folders are left alone, even beside songs at the top of the drive`() {
        assertTrue(isScanned("primary:"))
        assertFalse(isScanned("primary:Recordings"))
        assertFalse(isScanned("primary:Music2"))
        assertFalse(isScanned("1234-ABCD:Music"))
        assertFalse(isScanned(null))
    }

    @Test
    fun `a switched off folder is not scanned`() {
        assertFalse(isScanned("primary:Music/Album", hidden = setOf("primary:Music")))
    }
}
