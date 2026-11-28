package com.mori.memorymap.feature.plus

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriTypography

internal val PlusGold = Color(0xFFFFD27A)
private val PlusBackground = Brush.verticalGradient(listOf(Color(0xFF1B2A4A), Color(0xFF13183A), Color(0xFF0B0C22)))

/** Shared frame for the social Mori+ screens. */
@Composable
internal fun PlusScaffold(title: String, onBack: () -> Unit, trailing: @Composable () -> Unit = {}, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().background(PlusBackground)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                val back = stringResource(R.string.detail_back)
                Box(Modifier.size(44.dp).clickable(role = Role.Button, onClick = onBack).semantics { contentDescription = back },
                    contentAlignment = Alignment.Center) {
                    Image(painterResource(R.drawable.detail_icon_back), null, Modifier.size(24.dp), colorFilter = ColorFilter.tint(Color.White))
                }
                Text(title, Modifier.weight(1f).semantics { heading() }, color = Color.White, style = MoriTypography.title)
                trailing()
            }
            content()
        }
    }
}

@Composable
internal fun PlusPill(text: String, modifier: Modifier = Modifier, colour: Color = Color(0x26FFFFFF), textColour: Color = Color.White) {
    Text(text, modifier.clip(CircleShape).background(colour).padding(horizontal = 12.dp, vertical = 5.dp), color = textColour,
        style = MoriTypography.caption, fontWeight = FontWeight.SemiBold)
}
