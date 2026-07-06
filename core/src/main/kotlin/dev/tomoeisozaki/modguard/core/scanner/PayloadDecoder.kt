package dev.tomoeisozaki.modguard.core.scanner

import java.io.ByteArrayInputStream
import java.util.Base64
import java.util.zip.GZIPInputStream

/**
 * De-obfuscator STATIS: menemukan payload ter-encode (base64 / hex `\xNN`) di
 * dalam script modul lalu **men-decode-nya sebagai data saja** — tidak pernah
 * mengeksekusi apa pun. Ini aman by design (tak ada kode yang dijalankan), dan
 * hasil decode kemudian discan ulang oleh rule engine untuk memastikan apakah
 * payload tersembunyi itu benar-benar berbahaya.
 */
object PayloadDecoder {

    private const val MAX_PAYLOADS = 24
    private const val MAX_DEPTH = 4
    private const val MAX_DECODED_LEN = 100_000

    private val BASE64 = Regex("[A-Za-z0-9+/]{16,}={0,2}")
    private val HEX_ESCAPE = Regex("""(?:\\x[0-9a-fA-F]{2}){4,}""")
    private val DECODE_HINT = Regex("""base64|--decode|\bxxd\b|openssl|\beval\b|\\x""", RegexOption.IGNORE_CASE)
    private val ONLY_BASE64 = Regex("[A-Za-z0-9+/=]{16,}")

    data class DecodedPayload(
        val file: String,
        val line: Int,
        val encoding: String,
        val decoded: String,
        val layers: Int,
    )

    fun decode(scripts: Map<String, String>): List<DecodedPayload> {
        val out = ArrayList<DecodedPayload>()
        outer@ for ((file, content) in scripts) {
            val lines = content.split("\n")
            for (idx in lines.indices) {
                if (out.size >= MAX_PAYLOADS) break@outer
                val line = lines[idx]
                val hinted = DECODE_HINT.containsMatchIn(line)

                for (m in BASE64.findAll(line)) {
                    val cand = m.value
                    // Hindari false-positive: hanya coba kalau baris memberi sinyal decode
                    // atau kandidatnya panjang & berpadding.
                    if (!hinted && cand.length < 32 && !cand.endsWith("=")) continue
                    val res = decodeBase64Deep(cand) ?: continue
                    if (res.text != cand) {
                        out += DecodedPayload(file, idx + 1, res.encoding, res.text, res.layers)
                        if (out.size >= MAX_PAYLOADS) break@outer
                    }
                }
                for (m in HEX_ESCAPE.findAll(line)) {
                    val dec = decodeHexEscapes(m.value) ?: continue
                    out += DecodedPayload(file, idx + 1, "hex", dec, 1)
                    if (out.size >= MAX_PAYLOADS) break@outer
                }
            }
        }
        return out
    }

    private data class DeepResult(val text: String, val layers: Int, val encoding: String)

    private fun decodeBase64Deep(candidate: String): DeepResult? {
        var cur = candidate
        var result: DeepResult? = null
        var layers = 0
        repeat(MAX_DEPTH) {
            val bytes = base64Bytes(cur) ?: return result
            if (bytes.isEmpty() || bytes.size > MAX_DECODED_LEN) return result
            layers++

            // Payload sering dikompres: base64 → gzip → script. Coba gunzip.
            val gunzipped = maybeGunzip(bytes)
            if (gunzipped != null && isMostlyPrintable(gunzipped)) {
                return DeepResult(String(gunzipped, Charsets.UTF_8), layers, "base64+gzip")
            }

            if (!isMostlyPrintable(bytes)) {
                // Biner & bukan gzip: tak bisa ditampilkan sbg teks, tapi tetap
                // beri tahu user daripada senyap (biar tak "tampak masih terenkripsi").
                return result ?: DeepResult(
                    "[data biner ${bytes.size} byte — kemungkinan terkompres/terenkripsi]",
                    layers, "base64(biner)",
                )
            }
            val text = String(bytes, Charsets.UTF_8)
            result = DeepResult(text, layers, "base64")
            val next = text.trim()
            if (!next.matches(ONLY_BASE64)) return result // bukan base64 berlapis → berhenti
            cur = next
        }
        return result
    }

    private fun maybeGunzip(bytes: ByteArray): ByteArray? {
        if (bytes.size < 2 || (bytes[0].toInt() and 0xFF) != 0x1f || (bytes[1].toInt() and 0xFF) != 0x8b) return null
        return runCatching {
            GZIPInputStream(ByteArrayInputStream(bytes)).use { it.readBytes() }
        }.getOrNull()?.takeIf { it.isNotEmpty() && it.size <= MAX_DECODED_LEN }
    }

    private fun base64Bytes(s: String): ByteArray? {
        val clean = s.trim()
        val padded = clean + "=".repeat((4 - clean.length % 4) % 4)
        return runCatching { Base64.getMimeDecoder().decode(padded) }.getOrNull()
    }

    private fun decodeHexEscapes(s: String): String? {
        val bytes = Regex("""\\x([0-9a-fA-F]{2})""").findAll(s)
            .map { it.groupValues[1].toInt(16).toByte() }
            .toList().toByteArray()
        if (bytes.isEmpty() || !isMostlyPrintable(bytes)) return null
        return String(bytes, Charsets.UTF_8)
    }

    private fun isMostlyPrintable(bytes: ByteArray): Boolean {
        if (bytes.isEmpty()) return false
        var printable = 0
        val limit = minOf(bytes.size, 4096)
        for (i in 0 until limit) {
            val b = bytes[i].toInt() and 0xFF
            if (b == 9 || b == 10 || b == 13 || (b in 32..126)) printable++
        }
        return printable.toDouble() / limit >= 0.85
    }
}
