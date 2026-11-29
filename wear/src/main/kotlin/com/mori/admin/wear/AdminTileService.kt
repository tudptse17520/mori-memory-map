package com.mori.admin.wear

import androidx.concurrent.futures.SuspendToFutureAdapter
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DimensionBuilders.degrees
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.withTimeoutOrNull

/**
 * The Mori Admin tile: today's active people inside the gold goal ring, and the open reports. It asks the laptop for
 * a fresh summary (4 s at most) and otherwise shows the last one the watch saw. Tapping opens the app.
 */
class AdminTileService : TileService() {

    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        SuspendToFutureAdapter.launchFuture {
            val api = AdminApi(this@AdminTileService)
            val summary = try {
                withTimeoutOrNull(5_000) { runCatching { Sources.fresh(this@AdminTileService, api) }.getOrNull() } ?: api.lastSummary()
            } finally {
                api.release()
            }
            TileBuilders.Tile.Builder()
                .setResourcesVersion(RESOURCES)
                .setFreshnessIntervalMillis(15 * 60_000L)
                .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(layout(summary)))
                .build()
        }

    @Deprecated("Kept for Wear OS hosts that still ask for resources this way.")
    override fun onTileResourcesRequest(requestParams: RequestBuilders.ResourcesRequest): ListenableFuture<ResourceBuilders.Resources> =
        SuspendToFutureAdapter.launchFuture {
            ResourceBuilders.Resources.Builder()
                .setVersion(RESOURCES)
                .addIdToImageMapping(
                    LOGO,
                    ResourceBuilders.ImageResource.Builder()
                        .setAndroidResourceByResId(
                            ResourceBuilders.AndroidImageResourceByResId.Builder().setResourceId(R.drawable.mori_plus_logo).build(),
                        )
                        .build(),
                )
                .build()
        }

    private fun layout(s: Summary?): LayoutElementBuilders.LayoutElement {
        val open = ModifiersBuilders.Modifiers.Builder()
            .setClickable(
                ModifiersBuilders.Clickable.Builder()
                    .setId("open")
                    .setOnClick(
                        ActionBuilders.LaunchAction.Builder()
                            .setAndroidActivity(
                                ActionBuilders.AndroidActivity.Builder()
                                    .setPackageName(packageName)
                                    .setClassName(MainActivity::class.java.name)
                                    .build(),
                            )
                            .build(),
                    )
                    .build(),
            )
            .build()

        val vi = resources.configuration.locales[0].language == "vi"
        val center = LayoutElementBuilders.Column.Builder()
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .addContent(
                LayoutElementBuilders.Image.Builder()
                    .setResourceId(LOGO)
                    .setWidth(dp(30f))
                    .setHeight(dp(30f))
                    .setModifiers(
                        ModifiersBuilders.Modifiers.Builder()
                            .setBackground(
                                ModifiersBuilders.Background.Builder()
                                    .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(15f)).build())
                                    .build(),
                            )
                            .build(),
                    )
                    .build(),
            )
            .addContent(spacer(4f))

        if (s == null) {
            center.addContent(text(getString(R.string.tile_offline), 13f, MUTED, maxLines = 3))
        } else {
            center
                .addContent(text(groupedNumber(s.dau, vi), 34f, LIGHT, bold = true))
                .addContent(text(getString(R.string.home_active_today), 12f, MUTED))
                .addContent(spacer(6f))
                .addContent(
                    text(
                        "${getString(R.string.home_reports)} · ${s.openReports}",
                        13f,
                        if (s.openReports > 0) BAD else GOOD,
                        bold = true,
                    ),
                )
        }

        val ring = LayoutElementBuilders.Arc.Builder()
            .setAnchorAngle(degrees(0f))
            .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
            .addContent(
                LayoutElementBuilders.ArcLine.Builder()
                    .setLength(degrees(359.9f * (s?.goalFraction ?: 0f)))
                    .setThickness(dp(7f))
                    .setColor(argb(GOLD))
                    .build(),
            )
            .build()
        val track = LayoutElementBuilders.Arc.Builder()
            .setAnchorAngle(degrees(0f))
            .setAnchorType(LayoutElementBuilders.ARC_ANCHOR_START)
            .addContent(
                LayoutElementBuilders.ArcLine.Builder()
                    .setLength(degrees(359.9f))
                    .setThickness(dp(7f))
                    .setColor(argb(TRACK))
                    .build(),
            )
            .build()

        return LayoutElementBuilders.Box.Builder()
            .setWidth(expand())
            .setHeight(expand())
            .setHorizontalAlignment(LayoutElementBuilders.HORIZONTAL_ALIGN_CENTER)
            .setVerticalAlignment(LayoutElementBuilders.VERTICAL_ALIGN_CENTER)
            .setModifiers(open)
            .addContent(track)
            .addContent(ring)
            .addContent(center.build())
            .build()
    }

    private fun spacer(height: Float) = LayoutElementBuilders.Spacer.Builder().setHeight(dp(height)).build()

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false, maxLines: Int = 1) =
        LayoutElementBuilders.Text.Builder()
            .setText(value)
            .setMaxLines(maxLines)
            .setMultilineAlignment(LayoutElementBuilders.TEXT_ALIGN_CENTER)
            .setFontStyle(
                LayoutElementBuilders.FontStyle.Builder()
                    .setSize(sp(size))
                    .setColor(argb(color))
                    .setWeight(if (bold) LayoutElementBuilders.FONT_WEIGHT_BOLD else LayoutElementBuilders.FONT_WEIGHT_NORMAL)
                    .build(),
            )
            .build()

    private companion object {
        const val RESOURCES = "1"
        const val LOGO = "mori_plus_logo"
        const val GOLD = 0xFF7D97FF.toInt() // Ocean sapphire, as the page and the app's watch screens
        const val TRACK = 0xFF1C2E40.toInt()
        const val LIGHT = 0xFFEDF4FB.toInt()
        const val MUTED = 0xFF8598AE.toInt()
        const val BAD = 0xFFFF7A85.toInt()
        const val GOOD = 0xFF3FD59A.toInt()
    }
}
