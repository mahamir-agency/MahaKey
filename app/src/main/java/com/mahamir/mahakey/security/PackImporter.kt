package com.mahamir.mahakey.security

import org.json.JSONObject
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream

/** Parsed and validated language-pack manifest. */
data class PackManifest(
    val id: String,
    val language: String,
    val displayName: String,
    val modelFile: String,
    val modelFormat: String,
    val modelVersion: String,
    val sha256: String,
    val sizeBytes: Long,
    val license: String,
    val runtime: String = "tinyasr"
)

sealed class PackValidation {
    data class Valid(val manifest: PackManifest) : PackValidation()
    data class Invalid(val reason: String) : PackValidation()
}

/**
 * Pure validation logic for language-pack manifests (JVM testable).
 * Security rules:
 *  - id: [a-z0-9-]{2,32}
 *  - language: BCP-47-like [a-z]{2,3}(-[A-Za-z0-9]{2,8})?
 *  - modelFile: plain file name, no path separators, no traversal
 *  - modelFormat: "tzf" (TinyASR model; no executable content, no ONNX/python/js)
 *  - sha256: 64 lowercase hex characters
 *  - sizeBytes: 1 .. 64 MiB
 */
object PackRules {
    const val MAX_MODEL_BYTES = 64L * 1024 * 1024
    const val MAX_ENTRIES = 8
    const val MAX_TOTAL_UNCOMPRESSED = 72L * 1024 * 1024
    const val PACK_EXTENSION = "mhkp"

    private val ID = Regex("^[a-z0-9-]{2,32}$")
    private val LANG = Regex("^[a-z]{2,3}(-[A-Za-z0-9]{2,8})?$")
    private val SHA256 = Regex("^[0-9a-f]{64}$")
    private val SAFE_FILE = Regex("^[A-Za-z0-9._-]{1,64}$")
    private val ALLOWED_FORMATS = setOf("tzf")

    fun validateManifest(json: String): PackValidation {
        val o = try { JSONObject(json) } catch (e: Exception) { return PackValidation.Invalid("manifest is not valid JSON") }
        if (o.optInt("manifestVersion", -1) != 1) return PackValidation.Invalid("unsupported manifestVersion")
        val id = o.optString("id")
        if (!ID.matches(id)) return PackValidation.Invalid("invalid id")
        val language = o.optString("language")
        if (!LANG.matches(language)) return PackValidation.Invalid("invalid language code")
        val displayName = o.optString("displayName")
        if (displayName.isEmpty() || displayName.length > 64) return PackValidation.Invalid("invalid displayName")
        val modelFile = o.optString("modelFile")
        if (!SAFE_FILE.matches(modelFile) || modelFile.contains("..") || modelFile.startsWith(".")) {
            return PackValidation.Invalid("unsafe model file name")
        }
        val modelFormat = o.optString("modelFormat").lowercase()
        if (modelFormat !in ALLOWED_FORMATS) return PackValidation.Invalid("unsupported model format")
        val modelVersion = o.optString("modelVersion")
        if (modelVersion.isEmpty() || modelVersion.length > 32) return PackValidation.Invalid("invalid modelVersion")
        val sha = o.optString("sha256")
        if (!SHA256.matches(sha)) return PackValidation.Invalid("invalid sha256")
        val size = o.optLong("sizeBytes", -1)
        if (size <= 0 || size > MAX_MODEL_BYTES) return PackValidation.Invalid("invalid or too large model size")
        val license = o.optString("license")
        if (license.isEmpty() || license.length > 128) return PackValidation.Invalid("license is required")
        val runtime = o.optString("runtime", "tinyasr")
        if (runtime != "tinyasr") return PackValidation.Invalid("unsupported runtime")
        return PackValidation.Valid(
            PackManifest(id, language, displayName, modelFile, modelFormat, modelVersion, sha, size, license, runtime)
        )
    }

    fun isSafeEntryName(name: String): Boolean {
        if (name.isEmpty() || name.length > 80) return false
        if (name.contains('\\') || name.contains("..") || name.startsWith("/")) return false
        return name == "manifest.json" || SAFE_FILE.matches(name)
    }

    fun hex(bytes: ByteArray): String {
        val hex = "0123456789abcdef"
        val sb = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            sb.append(hex[v ushr 4]).append(hex[v and 0x0F])
        }
        return sb.toString()
    }
}

/** Result of extracting an untrusted pack stream. */
data class ExtractedPack(
    val manifestJson: String?,
    val manifest: PackManifest?,
    val modelBytes: ByteArray?,
    val error: String?
)

/**
 * Streams an untrusted pack ZIP with hard limits: entry count, per-entry size,
 * total size, no traversal, model entry must be stored (uncompressed) so its
 * size is known before reading. The model hash is verified against the manifest.
 */
object PackExtractor {
    fun extract(input: java.io.InputStream): ExtractedPack {
        var entries = 0
        var total = 0L
        var manifestJson: String? = null
        var modelName: String? = null
        var modelBytes: ByteArray? = null
        try {
            ZipInputStream(input).use { zip ->
                while (true) {
                    val e: ZipEntry = zip.nextEntry ?: break
                    entries++
                    if (entries > PackRules.MAX_ENTRIES) return ExtractedPack(null, null, null, "too many entries")
                    if (!PackRules.isSafeEntryName(e.name)) return ExtractedPack(null, null, null, "unsafe entry name")
                    if (e.isDirectory) return ExtractedPack(null, null, null, "directories are not allowed")
                    if (e.name == "manifest.json") {
                        if (manifestJson != null) return ExtractedPack(null, null, null, "duplicate manifest")
                        val buf = readLimited(zip, 16 * 1024) ?: return ExtractedPack(null, null, null, "manifest too large")
                        total += buf.size
                        manifestJson = String(buf, Charsets.UTF_8)
                    } else {
                        if (modelName != null) return ExtractedPack(null, null, null, "only one model file is allowed")
                        // Only stored (uncompressed) model entries are accepted: no decompression bombs.
                        if (e.method != ZipEntry.STORED) return ExtractedPack(null, null, null, "model entry must be stored (uncompressed)")
                        if (e.size <= 0 || e.size > PackRules.MAX_MODEL_BYTES) return ExtractedPack(null, null, null, "model size out of range")
                        total += e.size
                        if (total > PackRules.MAX_TOTAL_UNCOMPRESSED) return ExtractedPack(null, null, null, "pack too large")
                        val buf = readLimited(zip, PackRules.MAX_MODEL_BYTES.toInt())
                            ?: return ExtractedPack(null, null, null, "model read failed or too large")
                        if (buf.size.toLong() != e.size) return ExtractedPack(null, null, null, "model size mismatch")
                        modelName = e.name
                        modelBytes = buf
                    }
                }
            }
        } catch (e: Exception) {
            return ExtractedPack(null, null, null, "malformed archive")
        }
        val mj = manifestJson ?: return ExtractedPack(null, null, null, "manifest.json missing")
        return when (val v = PackRules.validateManifest(mj)) {
            is PackValidation.Invalid -> ExtractedPack(mj, null, null, v.reason)
            is PackValidation.Valid -> {
                if (modelName != v.manifest.modelFile) return ExtractedPack(mj, null, null, "model file does not match manifest")
                val bytes = modelBytes ?: return ExtractedPack(mj, null, null, "model file missing")
                if (bytes.size.toLong() != v.manifest.sizeBytes) return ExtractedPack(mj, null, null, "model size does not match manifest")
                val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
                if (PackRules.hex(digest) != v.manifest.sha256) return ExtractedPack(mj, null, null, "sha256 mismatch")
                ExtractedPack(mj, v.manifest, bytes, null)
            }
        }
    }

    private fun readLimited(input: java.io.InputStream, max: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(32 * 1024)
        var total = 0
        while (true) {
            val n = input.read(buf)
            if (n <= 0) break
            total += n
            if (total > max) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }
}
