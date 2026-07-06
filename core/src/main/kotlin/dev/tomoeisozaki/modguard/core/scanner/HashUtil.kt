package dev.tomoeisozaki.modguard.core.scanner

import java.security.MessageDigest

/** Utilitas hashing SHA-256 (hex lowercase). Dipakai untuk zip & per-file hash. */
object HashUtil {

    fun sha256(bytes: ByteArray): String = digestHex(bytes)

    private fun digestHex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        val sb = StringBuilder(digest.size * 2)
        for (b in digest) {
            val v = b.toInt() and 0xFF
            sb.append(HEX[v ushr 4])
            sb.append(HEX[v and 0x0F])
        }
        return sb.toString()
    }

    private val HEX = "0123456789abcdef".toCharArray()
}
