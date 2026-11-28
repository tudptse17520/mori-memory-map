package com.mori.memorymap.designsystem

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 F: the loading placeholder moves only when animations are on, and only while something really loads. */
class SkeletonTest {
    @Test
    fun animationsOffMeansAStillPlaceholder() {
        assertFalse(skeletonAnimates(0f))
        assertTrue(skeletonAnimates(0.5f))
        assertTrue(skeletonAnimates(1f))
    }

    @Test
    fun theHighlightEntersAndLeavesOutsideTheEdges() {
        assertEquals(-35f, skeletonBandCentre(0f, 100f, 35f), 0f)
        assertEquals(50f, skeletonBandCentre(0.5f, 100f, 35f), 0f)
        assertEquals(135f, skeletonBandCentre(1f, 100f, 35f), 0f)
        assertEquals(135f, skeletonBandCentre(2f, 100f, 35f), 0f) // clamped
    }

    @Test
    fun aMissingPhotoNeverPretendsToLoad() {
        val src = File(System.getProperty("user.dir")!!, "src/main/kotlin/com/mori/memorymap/feature")
        val card = File(src, "timeline/MemoryCardPhoto.kt").readText()
        assertTrue(card.contains("if (thumbnail.loading || bitmap != null) Modifier.moriSkeleton() else Modifier.background(MoriColorPrimitives.softWarm)"))
        val detail = File(src, "detail/MemoryDetailScreen.kt").readText()
        assertTrue(detail.contains("if (file != null) hero.moriSkeleton() else hero.background(MoriColorPrimitives.softWarm)"))
        assertEquals(1_200, SKELETON_SWEEP_MILLIS)
    }
}
