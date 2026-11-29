package com.mori.memorymap.feature.friends

import com.google.zxing.BinaryBitmap
import com.google.zxing.RGBLuminanceSource
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.math.hypot

class InviteQrTest {
    private val project = "mori-memorymap"
    private val code = "ABCDEFGH2345"

    @Test
    fun bothStylesDecodeToTheSameConfirmedInvite() {
        for (plus in listOf(false, true)) {
            val link = InviteCodes.webLink(project, code, plus)
            val qr = inviteQrMatrix(link, 220)
            val pixels = IntArray(qr.width * qr.height) { index ->
                if (qr[index % qr.width, index / qr.width]) 0xFF141E42.toInt() else -1
            }
            val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(
                RGBLuminanceSource(qr.width, qr.height, pixels)))).text
            assertEquals(link, decoded)
            assertEquals(code, inviteFromQr(decoded, project))
        }
    }

    @Test
    fun codesStayReadableWithTheCenterAvatar() {
        for (candidate in listOf(code, "MNNNQRRRA752", "SJEHF29WCGME", "8888TTQTSLZA")) {
            for (plus in listOf(false, true)) {
                val link = InviteCodes.webLink(project, candidate, plus)
                val qr = styledInviteQrMatrix(link, 400)
                val radius = inviteQrBadgeRadius(qr.width)
                val pixels = IntArray(qr.width * qr.height) { index ->
                    val x = index % qr.width
                    val y = index / qr.width
                    val offset = hypot((x - qr.width / 2f), (y - qr.height / 2f))
                    when {
                        offset < radius * .85f -> 0xFF20283D.toInt()
                        offset < radius -> -1
                        qr[x, y] -> 0xFF141E42.toInt()
                        else -> -1
                    }
                }
                val decoded = QRCodeReader().decode(BinaryBitmap(HybridBinarizer(
                    RGBLuminanceSource(qr.width, qr.height, pixels)))).text
                assertEquals(link, decoded)
            }
        }
    }

    @Test
    fun imageReadingIgnoresNonMoriSitesAndUnexpectedPaths() {
        assertNull(inviteFromQr("https://example.org/invite.html#$code", project))
        assertNull(inviteFromQr("http://$project.web.app/invite.html#$code", project))
        assertNull(inviteFromQr("https://$project.web.app/admin#$code", project))
        assertNull(inviteFromQr("https://$project.web.app/invite.html#BAD", project))
    }
}
