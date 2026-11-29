package com.mori.memorymap.feature.settings

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriAccentPalettes
import com.mori.memorymap.designsystem.MoriBackdrops
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriMotion
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.drawMoriBackdrop

/**
 * "Mori+ · Giao diện của bạn" (owner 2026-11-16: "make the app your own"): a live preview, then the palettes, the
 * backgrounds and the fonts. A choice shows on every screen at once. Like every Mori+ feature it is open while Mori+ is
 * not sold; when Mori Admin pauses it, the choices are shown locked and the approved look stays.
 */
@Composable
internal fun MoriLookSection(onPlus: () -> Unit) {
    val context = LocalContext.current
    val store = MoriLookStore.of(context)
    val choice by store.choice.collectAsState()
    // Available now like every Mori+ feature (Mori+ is not sold yet); Mori Admin can pause it ("look").
    val control by com.mori.memorymap.feature.control.AppControlStore.state.collectAsState()
    val plus = control.enabled(com.mori.memorymap.feature.plus.PlusDestination.Look) && com.mori.memorymap.feature.plus.rememberPlusOn()
    val view = LocalView.current
    fun pick(next: MoriLookChoice) {
        if (!plus) { onPlus(); return }
        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        store.set(next)
    }
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.look_title), Modifier.weight(1f).semantics { heading() }, color = MoriColorPrimitives.globalText,
                style = MoriTypography.h2)
            com.mori.memorymap.designsystem.MoriPlusBadge()
        }
        Text(stringResource(if (plus) R.string.look_body else R.string.look_locked), color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary)
        if (!plus) Box(Modifier.clip(CircleShape).background(Brush.horizontalGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.pink)))
            .clickable(role = Role.Button, onClick = onPlus).padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.look_open_plus), color = MoriColorPrimitives.onBrandGradient, style = MoriTypography.button)
        }
        LookPreview()
        // Palettes
        Caption(R.string.look_palettes)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MoriAccentPalettes.forEach { p ->
                val on = choice.palette == p.id
                val ring by animateFloatAsState(if (on) 1f else 0f, MoriMotion.stiff(), label = "palette")
                val name = stringResource(paletteName(p.id))
                Column(Modifier.width(64.dp).semantics { selected = on; contentDescription = name }
                    .clickable(role = Role.RadioButton) { pick(choice.copy(palette = p.id)) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(52.dp).graphicsLayer { scaleX = 1f + 0.08f * ring; scaleY = scaleX }
                        .border(3.dp, MoriColorPrimitives.globalText.copy(alpha = ring), CircleShape).padding(5.dp)
                        .background(Brush.sweepGradient(p.ramp + p.ramp.first()), CircleShape))
                    Text(name, color = MoriColorPrimitives.globalText, style = MoriTypography.caption.copy(fontSize = 11.sp),
                        maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
                }
            }
        }
        MoriAccentPalettes.firstOrNull { it.id == choice.palette }?.credit?.let {
            Text(stringResource(R.string.look_credit, it), color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.caption)
        }
        // Backgrounds
        Caption(R.string.look_backdrops)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            MoriBackdrops.forEach { b ->
                val on = choice.backdrop == b.id
                val name = stringResource(backdropName(b.id))
                Column(Modifier.width(96.dp).semantics { selected = on; contentDescription = name }
                    .clickable(role = Role.RadioButton) { pick(choice.copy(backdrop = b.id)) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.fillMaxWidth().height(128.dp).clip(RoundedCornerShape(16.dp))
                        .border(if (on) 3.dp else 1.dp, if (on) MoriColorPrimitives.warm else MoriColorPrimitives.hairline, RoundedCornerShape(16.dp))
                        .drawBehind {
                            if (b.kind == com.mori.memorymap.designsystem.MoriBackdropKind.Calm)
                                drawRect(Brush.verticalGradient(listOf(MoriColorPrimitives.cream, MoriColorPrimitives.softPeach)))
                            else drawMoriBackdrop(b)
                        })
                    Text(name, color = MoriColorPrimitives.globalText, style = MoriTypography.caption, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        // Fonts
        Caption(R.string.look_fonts)
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            MoriFonts.forEach { f ->
                val on = choice.font == f.id
                val family = f.family ?: MoriTypography.inter
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(if (on) MoriColorPrimitives.softWarm else MoriColorPrimitives.surface.copy(alpha = 0.8f))
                    .border(if (on) 2.dp else 0.dp, if (on) MoriColorPrimitives.warm else Color.Transparent, RoundedCornerShape(16.dp))
                    .semantics { selected = on; contentDescription = f.name }
                    .clickable(role = Role.RadioButton) { pick(choice.copy(font = f.id)) }
                    .padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Text("Aa", color = MoriColorPrimitives.warm, style = TextStyle(fontFamily = family, fontSize = 26.sp, fontWeight = FontWeight.Bold))
                    Column(Modifier.weight(1f)) {
                        Text(f.name, color = MoriColorPrimitives.globalText, style = TextStyle(fontFamily = family, fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold))
                        Text(stringResource(R.string.look_font_sample), color = MoriColorPrimitives.globalSecondaryText,
                            style = TextStyle(fontFamily = family, fontSize = 14.sp), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        if (plus && choice != MoriLookChoice()) Box(Modifier.clip(CircleShape).background(MoriColorPrimitives.softWarm)
            .clickable(role = Role.Button) { store.set(MoriLookChoice()) }.padding(horizontal = 18.dp, vertical = 12.dp)) {
            Text(stringResource(R.string.look_reset), color = MoriColorPrimitives.deepWarm, style = MoriTypography.button)
        }
    }
}

@Composable
private fun Caption(text: Int) {
    Text(stringResource(text).uppercase(), Modifier.padding(top = 6.dp), color = MoriColorPrimitives.globalSecondaryText,
        style = MoriTypography.caption)
}

/** A small picture of the app in the chosen look: the background, a card, a chip and the main button. */
@Composable
private fun LookPreview() {
    Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(24.dp)).drawBehind {
        val chosen = com.mori.memorymap.designsystem.MoriLookState.look.backdrop
        if (chosen != null) drawMoriBackdrop(chosen)
        else drawRect(Brush.verticalGradient(listOf(MoriColorPrimitives.cream, MoriColorPrimitives.softPeach)))
    }.padding(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.fillMaxWidth().background(MoriColorPrimitives.surface.copy(alpha = 0.9f), RoundedCornerShape(16.dp)).padding(12.dp)) {
                Text(stringResource(R.string.look_preview_title), color = MoriColorPrimitives.globalText, style = MoriTypography.title)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.background(MoriColorPrimitives.softWarm, CircleShape).padding(horizontal = 12.dp, vertical = 6.dp)) {
                    Text(stringResource(R.string.map_filter_all), color = MoriColorPrimitives.deepWarm, style = MoriTypography.caption)
                }
                Box(Modifier.background(Brush.horizontalGradient(listOf(MoriColorPrimitives.gold, MoriColorPrimitives.orange,
                    MoriColorPrimitives.pink)), CircleShape).padding(horizontal = 16.dp, vertical = 6.dp)) {
                    Text(stringResource(R.string.memory_create_cta), color = MoriColorPrimitives.onBrandGradient, style = MoriTypography.caption)
                }
            }
        }
    }
}

internal fun paletteName(id: String): Int = when (id) {
    "catppuccin_latte" -> R.string.palette_catppuccin_latte
    "catppuccin_mocha" -> R.string.palette_catppuccin_mocha
    "nord" -> R.string.palette_nord
    "dracula" -> R.string.palette_dracula
    "rose_pine" -> R.string.palette_rose_pine
    "rose_pine_dawn" -> R.string.palette_rose_pine_dawn
    "tokyo_night" -> R.string.palette_tokyo_night
    "gruvbox" -> R.string.palette_gruvbox
    "solarized" -> R.string.palette_solarized
    "everforest" -> R.string.palette_everforest
    "kanagawa" -> R.string.palette_kanagawa
    "one_dark" -> R.string.palette_one_dark
    "sakura" -> R.string.palette_sakura
    "ocean" -> R.string.palette_ocean
    "forest" -> R.string.palette_forest
    "sunset" -> R.string.palette_sunset
    "lavender" -> R.string.palette_lavender
    "midnight" -> R.string.palette_midnight
    "coffee" -> R.string.palette_coffee
    "mint" -> R.string.palette_mint
    "cherry" -> R.string.palette_cherry
    "lemon" -> R.string.palette_lemon
    "monochrome" -> R.string.palette_monochrome
    "ruby" -> R.string.palette_ruby
    "emerald" -> R.string.palette_emerald
    "amethyst" -> R.string.palette_amethyst
    "coral_reef" -> R.string.palette_coral_reef
    "aurora" -> R.string.palette_aurora
    "peach" -> R.string.palette_peach
    else -> R.string.palette_sapphire
}

internal fun backdropName(id: String): Int = when (id) {
    "plain" -> R.string.backdrop_plain
    "sunrise" -> R.string.backdrop_sunrise
    "peach" -> R.string.backdrop_peach
    "lagoon" -> R.string.backdrop_lagoon
    "lilac" -> R.string.backdrop_lilac
    "mojito" -> R.string.backdrop_mojito
    "dusk" -> R.string.backdrop_dusk
    "aurora" -> R.string.backdrop_aurora
    "mesh" -> R.string.backdrop_mesh
    "dots" -> R.string.backdrop_dots
    "waves" -> R.string.backdrop_waves
    "stars" -> R.string.backdrop_stars
    "paper" -> R.string.backdrop_paper
    else -> R.string.backdrop_calm
}
