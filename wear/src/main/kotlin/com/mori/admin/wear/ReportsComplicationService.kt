package com.mori.admin.wear

import android.app.PendingIntent
import android.content.Intent
import android.graphics.drawable.Icon
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.MonochromaticImage
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import kotlinx.coroutines.withTimeoutOrNull

/**
 * A watch-face complication: open reports as short text, or the monthly goal as a ring. Uses a fresh summary when the
 * laptop answers within 4 s, otherwise the last one the watch saw. Tapping opens Mori Admin.
 */
class ReportsComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? = build(type, reports = 3, goal = 0.72f, ready = true)

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val api = AdminApi(this)
        val summary = try {
            withTimeoutOrNull(5_000) { runCatching { Sources.fresh(this@ReportsComplicationService, api) }.getOrNull() } ?: api.lastSummary()
        } finally {
            api.release()
        }
        return build(request.complicationType, summary?.openReports ?: 0, summary?.goalFraction ?: 0f, ready = summary != null)
    }

    private fun build(type: ComplicationType, reports: Int, goal: Float, ready: Boolean): ComplicationData? {
        val tap = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
        )
        val icon = MonochromaticImage.Builder(Icon.createWithResource(this, R.drawable.ic_report)).build()
        val label = PlainComplicationText.Builder(getString(R.string.complication_label)).build()
        val count = PlainComplicationText.Builder(if (ready) reports.toString() else "–").build()
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(count, label)
                .setTitle(PlainComplicationText.Builder(getString(R.string.complication_title)).build())
                .setMonochromaticImage(icon)
                .setTapAction(tap)
                .build()
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(goal * 100f, 0f, 100f, label)
                .setText(PlainComplicationText.Builder(if (ready) "${(goal * 100).toInt()}%" else "–").build())
                .setMonochromaticImage(icon)
                .setTapAction(tap)
                .build()
            else -> null
        }
    }
}
