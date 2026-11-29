package com.mori.memorymap.feature.memory

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriShapes
import com.mori.memorymap.designsystem.MoriTypography
import com.mori.memorymap.designsystem.coreBackdropSource
import com.mori.memorymap.designsystem.rememberCoreBackdrop
import com.mori.memorymap.feature.auth.PrivacyBadge
import com.mori.memorymap.feature.onboarding.calmBackground

/**
 * B.6 Saving Memory 32:596, shown exactly while the photo and index are written, with the photo the previous screen
 * already decoded (the pending file is moved into the store while this shows). Figma's line "Đang đặt ký ức lên
 * bản đồ…" would claim a map placement that does not happen (no map provider): the honest "Đang lưu ký ức…" is shown.
 */
@Composable
internal fun SavingMemoryScreen(bitmap: Bitmap?, audience: Audience = Audience.Private) {
    val backdrop = rememberCoreBackdrop()
    Box(Modifier.fillMaxSize()) {
        // Backdrop source: the calm background only, as a sibling of the glass. A source that contains the glass
        // sampling it would draw itself recursively (UI04 runtime finding: native stack overflow).
        Box(Modifier.matchParentSize().coreBackdropSource(backdrop, 0).calmBackground())
        Column(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(24.dp)) {
            Spacer(Modifier.height(152.dp)) // Save transition at y 230: 230 − 54 − 24 (the gap below the spacer)
            Box(Modifier.size(220.dp, 260.dp).clip(RoundedCornerShape(MoriShapes.radius20))) {
                if (bitmap != null) {
                    Image(bitmap.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                }
            }
            Text(stringResource(R.string.memory_saving), Modifier.fillMaxWidth().semantics {
                liveRegion = LiveRegionMode.Polite
            }, color = MoriColorPrimitives.globalText, style = MoriTypography.title, textAlign = TextAlign.Center)
            PrivacyBadge(backdrop, audience)
        }
    }
}
