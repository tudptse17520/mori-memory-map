package com.mori.memorymap

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** UI20 Phase 3: Mori's own adaptive launcher icon (no default Android icon, themed icon on Android 13+). */
class LauncherIconTest {
    private fun source(path: String) = File(System.getProperty("user.dir"), path).readText()

    @Test
    fun manifestUsesTheFigmaLogoArtForBothShapes() {
        val manifest = source("src/main/AndroidManifest.xml")
        assertTrue(manifest.contains("""android:icon="@mipmap/ic_launcher""""))
        assertTrue(manifest.contains("""android:roundIcon="@mipmap/ic_launcher_round""""))
        for (name in listOf("ic_launcher", "ic_launcher_round")) {
            val icon = source("src/main/res/mipmap-anydpi/$name.xml")
            assertTrue(icon.contains("""<background android:drawable="@drawable/ic_launcher_art" />"""))
            assertTrue(icon.contains("""<foreground android:drawable="@android:color/transparent" />"""))
            assertTrue(icon.contains("""<monochrome android:drawable="@drawable/ic_launcher_monochrome" />"""))
        }
    }

    @Test
    fun theArtIsAFullBleedOpaqueLayer() {
        // Owner request 2026-11-05: Brand/Logo 11:3 itself, 108 dp at xxxhdpi (432 px), RGB (no alpha: nothing of the
        // launcher shows through and no white margin is left around the tile).
        val png = File(System.getProperty("user.dir"), "src/main/res/drawable-nodpi/ic_launcher_art.png").readBytes()
        fun be(at: Int) = ((png[at].toInt() and 0xFF) shl 24) or ((png[at + 1].toInt() and 0xFF) shl 16) or
            ((png[at + 2].toInt() and 0xFF) shl 8) or (png[at + 3].toInt() and 0xFF)
        assertEquals(432, be(16))
        assertEquals(432, be(20))
        assertEquals(2, png[25].toInt()) // colour type 2 = RGB, no alpha channel
    }

    @Test
    fun theMonochromeStaysInsideTheSafeZone() {
        // Every end and control point is within the 66 dp safe circle around (54, 54), so the drawn curves are too
        // (a Bézier stays inside the hull of its points; every arc here is a circle or ellipse smaller than the zone
        // whose end points are checked). Arc radii ("A21,21") are lengths, not points, so they are skipped.
        for (file in listOf("ic_launcher_monochrome")) {
            val xml = source("src/main/res/drawable/$file.xml")
            val paths = Regex("""<path[^>]*android:pathData="([^"]+)"""").findAll(xml).map { it.groupValues[1] }
            for (data in paths.map { it.replace(Regex("""A[\d.]+,[\d.]+"""), "A") }) {
                for (pair in Regex("""(-?\d+(?:\.\d+)?),(-?\d+(?:\.\d+)?)""").findAll(data)) {
                    val (x, y) = pair.destructured
                    val dx = x.toDouble() - 54
                    val dy = y.toDouble() - 54
                    if (Math.hypot(dx, dy) > 33.0) error("$file: $x,$y outside the safe zone")
                }
            }
        }
    }

    @Test
    fun monochromeIsOneColour() {
        val xml = source("src/main/res/drawable/ic_launcher_monochrome.xml")
        val colours = Regex("""android:fillColor="(#[0-9A-F]{8})"""").findAll(xml).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("#FF000000"), colours)
        assertFalse(xml.contains("<gradient"))
    }
}
