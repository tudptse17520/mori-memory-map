package com.mori.memorymap.feature.share

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.mori.memorymap.R
import com.mori.memorymap.feature.memory.Memory
import java.io.File
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * D.3 Action/share (UI12 G): the system share sheet with exactly one photo and its [shareTextOf] text. The photo is a
 * temporary copy ([SharedPhotos]) behind a content URI with a one-off read grant; nothing is uploaded by Mori and no
 * location leaves the device. Returns false when the photo could not be copied (nothing is shown then).
 */
internal suspend fun shareMemory(context: Context, memory: Memory, photo: File, includePlace: Boolean = false): Boolean {
    val copy = withContext(Dispatchers.IO) {
        try {
            SharedPhotos.prepare(context.cacheDir, photo, System.currentTimeMillis())
        } catch (_: IOException) {
            null
        }
    } ?: return false
    val uri = FileProvider.getUriForFile(context, context.packageName + AUTHORITY_SUFFIX, copy)
    val send = Intent(Intent.ACTION_SEND).apply {
        type = SharedPhotos.mimeOf(copy)
        putExtra(Intent.EXTRA_STREAM, uri)
        shareTextOf(memory, includePlace)?.let { putExtra(Intent.EXTRA_TEXT, it) } // what the preview showed (UI17 E3)
        clipData = ClipData.newRawUri(null, uri) // the grant (and the sheet's preview) needs the URI here too
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(send, context.getString(R.string.share_chooser_title))
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
    return true
}

/** FileProvider authority: `<applicationId>.share` (AndroidManifest.xml). */
private const val AUTHORITY_SUFFIX = ".share"
