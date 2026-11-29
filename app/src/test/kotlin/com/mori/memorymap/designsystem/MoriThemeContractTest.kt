package com.mori.memorymap.designsystem

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontListFontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.ResourceFont
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class MoriThemeContractTest {
    @Test
    fun globalAliasesAndScopedSaveDoNotCollapseIntoOneActionRole() {
        assertEquals(MoriColorPrimitives.warm, MoriColors.global.primary)
        assertEquals(MoriColorPrimitives.deepWarm, MoriColors.global.primaryStrong)
        assertEquals(MoriColorPrimitives.softWarm, MoriColors.global.primarySoft)
        assertNotEquals(MoriColors.global.textPrimary, MoriColors.camera.textPrimary)
        assertNotEquals(MoriColors.global.textSecondary, MoriColors.camera.textSecondary)
        // Sapphire (owner 2026-11-13): white ink on the brand gradient; Mori+ gold: dark ink. Never the action colour.
        assertEquals(MoriColorPrimitives.white, MoriColors.preview.saveContent)
        assertNotEquals(MoriColors.camera.action, MoriColors.preview.saveContent)
        MoriPalette.plus = true
        assertNotEquals(MoriColorPrimitives.white, MoriColors.preview.saveContent)
        MoriPalette.plus = false
        assertEquals(1f, MoriColors.preview.saveContent.alpha, 0f)
        assertSame(MoriColors.camera.primaryGradient, MoriColors.preview.saveGradient)
    }

    @Test
    fun independentGradientPaintsPreserveOpaqueBaseAndFadingWhiteHighlight() {
        val base = MoriColors.camera.primaryGradient
        val highlight = MoriColors.camera.highlightGradient
        for (gradient in listOf(base, highlight)) {
            assertTrue(gradient.first.position < gradient.middle.position)
            assertTrue(gradient.middle.position < gradient.last.position)
            assertEquals(0f, gradient.first.position, 0f)
            assertEquals(1f, gradient.last.position, 0f)
            val t = gradient.transform
            assertNotEquals(0f, t.m00 * t.m11 - t.m01 * t.m10)
        }
        for (stop in listOf(base.first, base.middle, base.last)) {
            assertEquals(1f, stop.opacity, 0f)
            assertEquals(1f, stop.color.alpha, 0f)
        }
        assertTrue(highlight.first.opacity > highlight.middle.opacity)
        assertTrue(highlight.middle.opacity > highlight.last.opacity)
        assertEquals(0f, highlight.last.opacity, 0f)
        for (stop in listOf(highlight.first, highlight.middle, highlight.last)) {
            assertEquals(1f, stop.color.red, 0f)
            assertEquals(1f, stop.color.green, 0f)
            assertEquals(1f, stop.color.blue, 0f)
        }
        assertNotEquals(base.transform, highlight.transform)
    }

    @Test
    fun eachTypographyRoleResolvesToItsApprovedPackagedWeightWithoutSynthesis() {
        val fonts = (MoriTypography.fontFamily as FontListFontFamily).fonts
        val expectedResources = mapOf(
            FontWeight.Normal to R.font.inter_regular,
            FontWeight.Medium to R.font.inter_medium,
            FontWeight.SemiBold to R.font.inter_semibold,
            FontWeight.Bold to R.font.inter_bold,
        )
        assertEquals(expectedResources.keys, fonts.map { it.weight }.toSet())
        assertEquals(expectedResources.size, fonts.size)
        for (font in fonts) {
            assertEquals(FontStyle.Normal, font.style)
            assertEquals(expectedResources.getValue(font.weight), (font as ResourceFont).resId)
        }
        val rolesByWeight = mapOf(
            FontWeight.Bold to listOf(MoriTypography.display, MoriTypography.h1),
            FontWeight.SemiBold to listOf(
                MoriTypography.h2, MoriTypography.title, MoriTypography.button,
            ),
            FontWeight.Normal to listOf(MoriTypography.body, MoriTypography.secondary),
            FontWeight.Medium to listOf(MoriTypography.caption),
        )
        for ((weight, styles) in rolesByWeight) {
            for (style in styles) {
                // Resolving unspecified properties must retain the packaged face.
                val resolved = TextStyle().merge(style)
                assertSame(MoriTypography.fontFamily, resolved.fontFamily)
                assertEquals(weight, resolved.fontWeight)
                assertTrue(resolved.fontSynthesis == FontSynthesis.None)
                assertEquals(TextUnit.Unspecified, resolved.letterSpacing)
                assertEquals(TextAlign.Unspecified, resolved.textAlign)
            }
        }
    }

    @Test
    fun typographyHierarchyRetainsScalableUnitsAndSpaceForDiacritics() {
        val hierarchy = listOf(
            MoriTypography.display, MoriTypography.h1, MoriTypography.h2,
            MoriTypography.title, MoriTypography.body, MoriTypography.secondary,
            MoriTypography.caption,
        )
        assertTrue(hierarchy.zipWithNext().all { (a, b) ->
            a.fontSize.value > b.fontSize.value && a.lineHeight.value > b.lineHeight.value
        })
        for (style in hierarchy + MoriTypography.button) {
            assertTrue(style.fontSize.isSp)
            assertTrue(style.lineHeight.isSp)
            assertTrue(style.lineHeight.value > style.fontSize.value)
        }
        assertEquals(MoriTypography.body.fontSize, MoriTypography.button.fontSize)
        assertEquals(MoriTypography.body.lineHeight, MoriTypography.button.lineHeight)
        assertNotEquals(MoriTypography.body.fontWeight, MoriTypography.button.fontWeight)
        assertEquals(36.sp, MoriTypography.display.fontSize)
        assertEquals(44.sp, MoriTypography.display.lineHeight)
        assertEquals(12.sp, MoriTypography.caption.fontSize)
        assertEquals(16.sp, MoriTypography.caption.lineHeight)
    }

    @Test
    fun spacingAndCornerPrimitivesStayOrderedAndDensityAware() {
        val spaces = with(MoriSpacing) {
            listOf(space4, space8, space12, space16, space20, space24, space32, space40, space48, space64)
        }
        val radii = with(MoriShapes) {
            listOf(radius12, radius16, radius20, radius24, radius32, radius999)
        }
        for (scale in listOf(spaces, radii)) {
            assertTrue(scale.first().value > 0f)
            assertTrue(scale.zipWithNext().all { (a, b) -> a < b })
            with(Density(density = 2f, fontScale = 1.5f)) {
                for (value in scale) {
                    assertEquals(value.value * 2f, value.toPx(), 0f)
                }
            }
        }
        assertTrue(spaces.all { it.value % 4f == 0f })
        assertEquals(MoriSpacing.space12, MoriShapes.radius12)
        assertEquals(MoriSpacing.space32, MoriShapes.radius32)
        // A radius token is independent of a component's width/height.
        val corner = androidx.compose.foundation.shape.CornerSize(MoriShapes.radius999)
        assertEquals(1998f, corner.toPx(Size(200f, 48f), Density(2f)), 0f)
    }
}
