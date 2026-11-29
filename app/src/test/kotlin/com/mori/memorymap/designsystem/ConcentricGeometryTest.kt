package com.mori.memorymap.designsystem

import androidx.compose.ui.unit.dp
import com.mori.memorymap.feature.map.NavCapsuleHeight
import com.mori.memorymap.feature.map.NavEndInset
import com.mori.memorymap.feature.map.NavIndicatorHeight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI17 B4: inner radius = outer radius − inset, and the bottom navigation's indicator is concentric at both ends. */
class ConcentricGeometryTest {
    @Test
    fun anInnerRadiusIsTheOuterMinusTheInset() {
        assertEquals(14.dp, concentricRadius(16.dp, 2.dp))
        assertEquals(0.dp, concentricRadius(16.dp, 16.dp))
        assertEquals(0.dp, concentricRadius(8.dp, 12.dp)) // never negative
        assertEquals(28f, concentricRadius(34f, 6f), 0f)
    }

    @Test
    fun theNavigationIndicatorFollowsTheCapsuleAtBothEnds() {
        assertEquals(68.dp, NavCapsuleHeight)
        assertEquals(56.dp, NavIndicatorHeight)
        assertEquals(6.dp, NavEndInset)
        assertTrue(capsulesConcentric(NavCapsuleHeight, NavIndicatorHeight, NavEndInset))
        // The layout before UI17 (8 dp side padding + 3 dp gap) was not.
        assertFalse(capsulesConcentric(NavCapsuleHeight, NavIndicatorHeight, 11.dp))
    }
}
