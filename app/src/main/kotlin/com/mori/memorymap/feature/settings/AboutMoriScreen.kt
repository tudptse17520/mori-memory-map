package com.mori.memorymap.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.BuildConfig
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriBrandLogo
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.feature.common.MoriInfoPage

@Composable
internal fun AboutMoriScreen(onBack: () -> Unit, onHelp: () -> Unit, onLicenses: () -> Unit) {
    var policy by rememberSaveable { mutableStateOf(false) }
    MoriInfoPage(stringResource(R.string.settings_about), onBack) { backdrop ->
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            MoriBrandLogo(Modifier.size(72.dp))
            Text("Mori", style = MoriTypography.h1, color = MoriColorPrimitives.globalText)
            Text(stringResource(R.string.about_version, BuildConfig.VERSION_NAME, BuildConfig.VERSION_CODE),
                style = MoriTypography.caption, color = MoriColorPrimitives.globalSecondaryText)
        }
        Text(stringResource(R.string.about_description), Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            color = MoriColorPrimitives.globalText, style = MoriTypography.body)
        SettingsRowView(stringResource(R.string.settings_help), null, null, backdrop, onClick = onHelp)
        SettingsRowView(stringResource(R.string.privacy_policy), null, null, backdrop, onClick = { policy = true })
        SettingsRowView(stringResource(R.string.about_licenses), null, null, backdrop, onClick = onLicenses)
    }
    if (policy) PolicySheet { policy = false }
}
