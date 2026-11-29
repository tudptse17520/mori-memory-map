package com.mori.memorymap.feature.map

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.mori.memorymap.R
import com.mori.memorymap.designsystem.CoreBackdropHandle
import com.mori.memorymap.designsystem.CoreUnavailableAction
import com.mori.memorymap.designsystem.MoriColorPrimitives
import com.mori.memorymap.designsystem.MoriCoreButton
import com.mori.memorymap.designsystem.MoriGhostButton
import com.mori.memorymap.designsystem.MoriTypography

/**
 * The import sheet of C.2 Memory Map 32:917 in the [MapSheet] frame (UI14 B): "Tìm lại những ngày đã qua", "Chọn những
 * ảnh bạn muốn biến thành ký ức.", Privacy/Private, CTA "Chọn ảnh từ thư viện" (→ C.3 Import Photos 32:1023) and
 * "Để sau" (→ B.1, the sheet closes). The H2 title and the gaps follow the map's other sheets (inferred).
 */
@Composable
internal fun MemoryImportSheet(backdrop: CoreBackdropHandle, bottomClearance: Dp, onChoose: () -> Unit, onClose: () -> Unit) {
    MapSheet(stringResource(R.string.map_import_title), stringResource(R.string.map_import_close), backdrop,
        bottomClearance, gap = 12.dp, onClose = onClose) { inner ->
        Text(stringResource(R.string.map_import_body), Modifier.fillMaxWidth(), color = MoriColorPrimitives.globalSecondaryText,
            style = MoriTypography.secondary, textAlign = TextAlign.Center)
        val cta = stringResource(R.string.map_import_cta)
        MoriCoreButton(cta, onChoose, inner, unavailable = { CoreUnavailableAction(cta, MoriColorPrimitives.warm, onChoose) },
            Modifier.fillMaxWidth())
        MoriGhostButton(stringResource(R.string.map_import_later), onClose, Modifier.fillMaxWidth())
    }
}
