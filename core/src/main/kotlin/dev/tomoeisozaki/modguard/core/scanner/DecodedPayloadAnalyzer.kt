package dev.tomoeisozaki.modguard.core.scanner

import dev.tomoeisozaki.modguard.core.model.Finding
import dev.tomoeisozaki.modguard.core.model.ModuleInfo
import dev.tomoeisozaki.modguard.core.model.ModuleInventory
import dev.tomoeisozaki.modguard.core.model.Severity
import dev.tomoeisozaki.modguard.core.rules.RuleRegistry
import dev.tomoeisozaki.modguard.core.rules.ScanContext

/**
 * Menjalankan rule engine terhadap payload yang sudah di-decode [PayloadDecoder],
 * lalu menandai temuannya. Kalau hasil decode mengandung perintah berbahaya →
 * temuan berbobot (skor naik). Kalau jinak → hanya info berisi pratinjau isi,
 * agar user bisa memastikan.
 */
object DecodedPayloadAnalyzer {

    // Context bersih agar hanya rule berbasis-script yang berkontribusi
    // (bukan PROP_INCOMPLETE / NEW_SYSTEM_BINARY / hash / VT).
    private val DUMMY_INFO = ModuleInfo("_decoded", "_decoded", "1", 1, "a", "d")

    fun analyze(payloads: List<PayloadDecoder.DecodedPayload>, registry: RuleRegistry): List<Finding> {
        if (payloads.isEmpty()) return emptyList()
        val out = ArrayList<Finding>()

        for (p in payloads) {
            // Taruh hasil decode sebagai script boot sintetis agar semua rule
            // script (termasuk deteksi jaringan saat boot) ikut mengevaluasinya.
            val ctx = ScanContext(
                moduleInfo = DUMMY_INFO,
                inventory = ModuleInventory(scripts = mapOf("service.sh" to p.decoded)),
                zipSha256 = "",
                hasModuleProp = true,
            )
            val nested = registry.evaluate(ctx)

            val loc = "${p.file}:${p.line}"
            val layerNote = if (p.layers > 1) " (${p.layers} lapis)" else ""
            val preview = preview(p.decoded)
            val encrypted = p.encoding.contains("biner")
            val dangerous = nested.isNotEmpty()

            if (encrypted) {
                // Tak bisa di-decode jadi teks → justru mencurigakan (menyembunyikan
                // sesuatu yang tak bisa diverifikasi). Diberi bobot.
                out += Finding(
                    ruleId = "ENCRYPTED_PAYLOAD",
                    title = "Payload tersembunyi terenkripsi/biner",
                    severity = Severity.MEDIUM,
                    weight = 40,
                    explanation = "Payload ${p.encoding}$layerNote di $loc tidak bisa di-decode menjadi " +
                        "teks (terenkripsi atau format tak dikenal). Modul menyembunyikan sesuatu yang " +
                        "tak bisa diverifikasi — periksa dengan database antivirus / VirusTotal.",
                    file = p.file,
                    line = p.line,
                    snippet = preview,
                )
                continue
            }

            // SELALU tampilkan isi hasil decode, supaya user bisa melihat langsung
            // (tidak lagi "tampak masih terenkripsi").
            out += Finding(
                ruleId = "DECODED_PAYLOAD",
                title = if (dangerous) "Isi payload tersembunyi (hasil decode) — berbahaya"
                else "Isi payload tersembunyi (hasil decode) — tampak jinak",
                severity = if (dangerous) Severity.HIGH else Severity.INFO,
                weight = 0,
                explanation = "Payload ${p.encoding}$layerNote di $loc berhasil di-decode menjadi:\n\n$preview",
                file = p.file,
                line = p.line,
                snippet = preview,
            )

            // Temuan berbobot dari isi yang sudah di-decode.
            for (f in nested) {
                out += f.copy(
                    ruleId = f.ruleId + "_DECODED",
                    title = "Payload ter-decode → ${f.title}",
                    explanation = "Setelah men-decode payload tersembunyi (${p.encoding}$layerNote) di " +
                        "$loc, ditemukan: ${f.explanation}",
                    file = p.file,
                    line = p.line,
                    snippet = f.snippet ?: preview,
                )
            }
        }
        return out
    }

    private const val MAX_PREVIEW = 800

    /** Pratinjau isi decode: pertahankan baris, buang trailing, potong bila panjang. */
    private fun preview(text: String): String {
        val trimmed = text.trim()
        return if (trimmed.length <= MAX_PREVIEW) trimmed
        else trimmed.take(MAX_PREVIEW) + "\n… (${trimmed.length - MAX_PREVIEW} karakter lagi)"
    }
}
