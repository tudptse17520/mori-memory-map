package com.mori.memorymap.feature.capture

import androidx.compose.ui.unit.dp
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI20 5: the photo ratio (Figma 384:472) shapes the preview card, and so the saved photo. */
class PhotoRatioTest {
    @Test
    fun theCardKeepsTheRatioInsideTheRoomLeft() {
        for (ratio in PhotoRatio.entries) {
            val (w, h) = ratioCardSize(360f, 420f, ratio)
            assertTrue(w <= 360.001f && h <= 420.001f)
            assertEquals(ratio.value, w / h, 0.001f)
            // One side always uses the whole room: no needless shrinking.
            assertTrue(kotlin.math.abs(w - 360f) < 0.01f || kotlin.math.abs(h - 420f) < 0.01f)
        }
        assertEquals(0f to 0f, ratioCardSize(0f, 400f, PhotoRatio.R1x1))
    }

    @Test
    fun aTallRatioOnAShortScreenIsNarrowedAndCentred() {
        val card = previewCard(360.dp, 640.dp, 24.dp, 120.dp, PhotoRatio.R9x16)
        assertTrue(card.width < 336f)
        assertEquals(360f / 2, (card.left + card.right) / 2, 0.01f)
        assertEquals(9f / 16f, card.width / card.height, 0.001f)
        // The default stays the 3:4 card it always was.
        assertEquals(previewCard(412.dp, 1006.dp, 32.dp, 120.dp), previewCard(412.dp, 1006.dp, 32.dp, 120.dp, PhotoRatio.R3x4))
    }

    @Test
    fun theChoiceSurvivesAndAnUnknownOneIsTheDefault() {
        val file = File(Files.createTempDirectory("ratio").toFile(), PhotoRatioStore.FILE_NAME)
        assertEquals(PhotoRatio.R3x4, PhotoRatioStore(file).read())
        PhotoRatioStore(file).write(PhotoRatio.R16x9)
        assertEquals(PhotoRatio.R16x9, PhotoRatioStore(file).read())
        file.writeText("R7x3")
        assertEquals(PhotoRatio.R3x4, PhotoRatioStore(file).read())
        assertEquals(listOf("3:4", "9:16", "4:5", "1:1", "16:9", "4:3", "5:4"), PhotoRatio.entries.map { it.label })
    }
}
