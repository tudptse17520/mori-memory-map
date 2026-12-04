package com.mori.memorymap.feature.friends.tap

import java.security.SecureRandom

/** ISO 7816 short APDUs. The only payload is a one-use, 192-bit Firestore capability. */
internal object MoriTapProtocol {
    private const val TOKEN_BYTES = 24
    private const val VERSION: Byte = 1
    private val random = SecureRandom()
    private val hex = "0123456789abcdef"
    private val aid = byteArrayOf(0xF0.toByte(), 0x4D, 0x4F, 0x52, 0x49, 0x54, 0x41, 0x50, 0x01)
    val selectAid: ByteArray get() = byteArrayOf(0, 0xA4.toByte(), 4, 0, aid.size.toByte()) + aid + byteArrayOf(0)
    val readToken: ByteArray get() = byteArrayOf(0x80.toByte(), 0x10, VERSION, 0, (TOKEN_BYTES + 1).toByte())

    fun newToken(): String = encode(ByteArray(TOKEN_BYTES).also(random::nextBytes))
    const val TOKEN_SIZE = TOKEN_BYTES
    /** The code as the 24 bytes sent over Bluetooth, and back. */
    fun bytesOf(token: String): ByteArray = ByteArray(TOKEN_BYTES) { index ->
        ((hex.indexOf(token[index * 2]) shl 4) or hex.indexOf(token[index * 2 + 1])).toByte()
    }
    fun tokenOf(bytes: ByteArray): String = encode(bytes)
    fun validToken(token: String): Boolean = token.length == TOKEN_BYTES * 2 && token.all { it in hex }

    fun accepted(response: ByteArray): Boolean = response.contentEquals(status(0x9000))

    fun tokenFrom(response: ByteArray): String? {
        if (response.size != TOKEN_BYTES + 3 || response[0] != VERSION ||
            response[response.lastIndex - 1] != 0x90.toByte() || response.last() != 0.toByte()) return null
        return encode(response.copyOfRange(1, TOKEN_BYTES + 1))
    }

    private fun encode(bytes: ByteArray): String = buildString(bytes.size * 2) {
        for (byte in bytes) {
            val value = byte.toInt() and 0xff
            append(hex[value shr 4])
            append(hex[value and 15])
        }
    }

    private fun status(word: Int) = byteArrayOf((word shr 8).toByte(), word.toByte())

    class Card {
        private var selected = false

        fun reset() { selected = false }

        fun answer(command: ByteArray, token: String?): ByteArray {
            if (command.size >= 2 && command[1] == 0xA4.toByte()) {
                val expected = selectAid
                selected = command.contentEquals(expected) || command.contentEquals(expected.copyOf(expected.size - 1))
                return when {
                    !selected -> status(0x6A82)
                    token == null -> status(0x6985)
                    else -> status(0x9000)
                }
            }
            if (command.size != readToken.size) return status(0x6700)
            if (command[0] != 0x80.toByte()) return status(0x6E00)
            if (command[1] != 0x10.toByte()) return status(0x6D00)
            if (command[2] != VERSION || command[3] != 0.toByte()) return status(0x6A86)
            if (command[4] != (TOKEN_BYTES + 1).toByte()) return status(0x6C00 or (TOKEN_BYTES + 1))
            if (!selected || token == null || !validToken(token)) return status(0x6985)
            selected = false
            val bytes = ByteArray(TOKEN_BYTES) { index ->
                ((hex.indexOf(token[index * 2]) shl 4) or hex.indexOf(token[index * 2 + 1])).toByte()
            }
            return byteArrayOf(VERSION) + bytes + status(0x9000)
        }
    }
}
