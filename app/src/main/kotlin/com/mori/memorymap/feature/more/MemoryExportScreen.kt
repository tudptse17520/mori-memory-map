package com.mori.memorymap.feature.more

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.mori.memorymap.R
import com.mori.memorymap.feature.friends.*

/** Figma 531:775–834. Export is local, then the owner chooses its destination with the system document picker. */
@Composable
internal fun MemoryExportScreen(vm: MemoryExportViewModel, onBack: () -> Unit) {
    val s by vm.state.collectAsState()
    val resolver = LocalContext.current.contentResolver
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { uri ->
        // Cancel keeps the prepared archive and is never presented as a completed export.
        if (uri?.scheme == "content") vm.save { resolver.openOutputStream(uri, "w") }
    }
    val busy = s.step == ExportStep.Preparing || s.step == ExportStep.Writing
    BackHandler(busy) { }
    FriendsFrame(stringResource(R.string.export_title), { if (!busy) onBack() }, footer = { backdrop ->
        when (s.step) {
            ExportStep.Review -> Button(stringResource(R.string.export_prepare), backdrop, onClick = vm::prepare)
            ExportStep.Preparing, ExportStep.Writing -> Button(stringResource(R.string.export_processing), backdrop, enabled = false) { }
            ExportStep.Ready -> Button(stringResource(R.string.export_choose_destination), backdrop) { picker.launch("Mori-memories.zip") }
            ExportStep.Saved -> Button(stringResource(R.string.export_back), backdrop, onClick = onBack)
            ExportStep.Failed -> Button(stringResource(R.string.safety_retry), backdrop, onClick = vm::prepare)
        }
        if (s.step != ExportStep.Saved) Button(stringResource(R.string.friends_cancel), backdrop,
            primary = false, enabled = !busy, onClick = onBack)
    }) { backdrop ->
        Heading(stringResource(if (s.step == ExportStep.Saved) R.string.export_saved else R.string.export_heading))
        InfoCard(stringResource(R.string.export_data), stringResource(R.string.export_data_body), backdrop)
        InfoCard(stringResource(R.string.export_protect), stringResource(R.string.export_protect_body), backdrop)
        if (s.step in setOf(ExportStep.Ready, ExportStep.Writing, ExportStep.Saved)) {
            Secondary(stringResource(R.string.export_counts, pluralStringResource(R.plurals.count_memories, s.memories, s.memories), pluralStringResource(R.plurals.count_photos, s.photos, s.photos)))
            if (s.missing > 0) Status(pluralStringResource(R.plurals.export_missing, s.missing, s.missing))
        }
        if (s.step == ExportStep.Failed) Status(stringResource(R.string.export_failed))
    }
}
