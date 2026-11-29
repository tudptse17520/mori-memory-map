package com.mori.memorymap.feature.gallery

import org.junit.Assert.*
import org.junit.Test

class MemoryPhotoSelectionTest {
    @Test fun restorationCannotSelectAFileOutsideTheCurrentMemory() {
        val photos = listOf("a.jpg", "b.jpg")
        assertEquals("a.jpg", selectedPhotoName("../private.jpg", photos))
        assertEquals("a.jpg", selectedPhotoName("other-memory.jpg", photos))
        assertEquals("b.jpg", selectedPhotoName("b.jpg", photos))
    }
    @Test fun missingOrRemovedSelectionFallsBackAndAnEmptyMemoryNeverInventsAPhoto() {
        assertEquals("a.jpg", selectedPhotoName(null, listOf("a.jpg")))
        assertEquals("a.jpg", selectedPhotoName("removed.jpg", listOf("a.jpg")))
        assertNull(selectedPhotoName("removed.jpg", emptyList()))
    }
}
