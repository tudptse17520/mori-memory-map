package com.mori.memorymap.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriStaticGlass
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropOverscan
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.onboarding.calmBackground

/** One component Mori ships directly. Full table, URLs and hashes: docs/THIRD_PARTY.md. */
@Immutable
data class OpenSourceNotice(val name: String, val version: String, val license: String)

private const val APACHE = "Apache License 2.0"

/** What the app ships directly; `LicenseNoticeTest` keeps the versions equal to gradle/libs.versions.toml. */
val OpenSourceNotices: List<OpenSourceNotice> = listOf(
    OpenSourceNotice("Jetpack Compose", "BOM 2026.02.01", APACHE),
    OpenSourceNotice("AndroidX Activity Compose", "1.13.0", APACHE),
    OpenSourceNotice("AndroidX CameraX", "1.6.2", APACHE),
    OpenSourceNotice("AndroidX Media3 ExoPlayer, UI Compose", "1.10.1", APACHE),
    OpenSourceNotice("Lucide icons", "0.460.0", "ISC License"),
    OpenSourceNotice("Unicode Emoji", "17.0", "Unicode License V3"),
    OpenSourceNotice("AndroidX Credentials", "1.6.0", APACHE),
    OpenSourceNotice("AndroidX ProfileInstaller", "1.4.1", APACHE),
    OpenSourceNotice("Firebase Authentication", "BOM 34.19.0", "Android Software Development Kit License"),
    OpenSourceNotice("Cloud Firestore", "BOM 34.19.0", APACHE),
    OpenSourceNotice("Google Identity (googleid)", "1.2.0", "Android Software Development Kit License"),
    OpenSourceNotice("Kotlin", "2.2.10", APACHE),
    OpenSourceNotice("Kotlinx Coroutines Play Services", "1.10.2", APACHE),
    OpenSourceNotice("MapLibre Native Android", "13.7.1", "BSD"),
    OpenSourceNotice("ZXing Core", "3.5.4", APACHE),
    OpenSourceNotice("Reorderable (Calvin Liang)", "3.1.0", APACHE),
    OpenSourceNotice("Guava", "33.7.2-android", APACHE),
    OpenSourceNotice("Inter (font)", "4.1", "SIL Open Font License 1.1"),
    OpenSourceNotice("Google Filament, gltfio", "1.75.1", APACHE),
    OpenSourceNotice("Man / Woman Base Mesh (Grab3D)", "rigged", "CC0 1.0"),
    // "Giao diện của bạn" (2026-11-16): colour values taken from these palettes, each MIT licensed.
    OpenSourceNotice("Colour palettes: Catppuccin, Nord, Dracula, Rosé Pine, Tokyo Night, Gruvbox, Solarized, Everforest, Kanagawa, One Dark", "—", "MIT License"),
)

/** Settings Row/Giới thiệu → the app's open-source notices (UI20 8; no Figma frame: inferred, owner to approve). */
@Composable
internal fun OpenSourceLicensesScreen(onBack: () -> Unit) {
    val backdrop = rememberCoreBackdrop()
    val shape = RoundedCornerShape(MoriShapes.radius16)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.matchParentSize().coreBackdropOverscan().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            SettingsTopNavigation(stringResource(R.string.licenses_title), onBack)
            Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(20.dp)
                .windowInsetsPadding(WindowInsets.navigationBars), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.licenses_heading), Modifier.semantics { heading() },
                    color = MoriColorPrimitives.globalText, style = MoriTypography.h2)
                Text(stringResource(R.string.licenses_body), Modifier.padding(bottom = 8.dp),
                    color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                for (notice in OpenSourceNotices) {
                    val content: @Composable BoxScope.() -> Unit = {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("${notice.name} ${notice.version}", color = MoriColorPrimitives.globalText, style = MoriTypography.body)
                            Text(notice.license, color = MoriColorPrimitives.globalSecondaryText, style = MoriTypography.secondary)
                        }
                    }
                    MoriStaticGlass(MoriShapes.radius16, Modifier.fillMaxWidth().semantics(mergeDescendants = true) { }, content)
                }
            }
        }
    }
}
