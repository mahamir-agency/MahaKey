package com.mahamir.mahakey.speech

import android.content.Context
import com.mahamir.mahakey.settings.Prefs
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/** Metadata of a bundled model file (from assets/models/MANIFEST.json). */
data class BundledFile(
    val id: String,
    val type: String,
    val languages: List<String>,
    val asset: String,
    val sha256: String,
    val size: Long
)

/** An imported, verified language pack. */
data class ImportedPack(
    val id: String,
    val language: String,
    val displayName: String,
    val modelFile: String,
    val modelFormat: String,
    val modelVersion: String,
    val sha256: String,
    val sizeBytes: Long,
    val license: String
)

/**
 * Manages the on-device models: extracts bundled TinyASR files from assets
 * (with SHA-256 verification), keeps the registry of imported packs and
 * resolves which model to use for a language.
 */
class ModelManager(private val context: Context, private val prefs: Prefs) {
    val modelsDir: File = File(context.filesDir, "models").apply { mkdirs() }
    val packsDir: File = File(context.filesDir, "packs").apply { mkdirs() }

    private var manifestCache: List<BundledFile>? = null

    fun manifest(): List<BundledFile> {
        manifestCache?.let { return it }
        val out = ArrayList<BundledFile>()
        try {
            val txt = context.assets.open("models/MANIFEST.json").bufferedReader(Charsets.UTF_8).readText()
            val arr = JSONObject(txt).getJSONArray("files")
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val langs = ArrayList<String>()
                val la = o.getJSONArray("languages")
                for (j in 0 until la.length()) langs.add(la.getString(j))
                out.add(
                    BundledFile(
                        id = o.getString("id"),
                        type = o.getString("type"),
                        languages = langs,
                        asset = o.getString("asset"),
                        sha256 = o.getString("sha256"),
                        size = o.getLong("size")
                    )
                )
            }
        } catch (e: Exception) {
            // Manifest missing or unreadable: no bundled models available.
        }
        manifestCache = out
        return out
    }

    fun bundledByType(type: String): BundledFile? = manifest().firstOrNull { it.type == type }

    /** Extracts a bundled file to filesDir if missing/corrupt. Verifies SHA-256. */
    @Synchronized
    fun ensureBundled(file: BundledFile): File? {
        val dst = File(modelsDir, file.asset)
        if (dst.exists() && dst.length() == file.size && sha256Of(dst) == file.sha256) return dst
        if (dst.exists()) dst.delete()
        val tmp = File(modelsDir, file.asset + ".part")
        try {
            context.assets.open("models/${file.asset}").use { input ->
                FileOutputStream(tmp).use { output -> input.copyTo(output, 64 * 1024) }
            }
            if (tmp.length() != file.size || sha256Of(tmp) != file.sha256) {
                tmp.delete()
                return null
            }
            if (!tmp.renameTo(dst)) {
                tmp.delete()
                return null
            }
            return dst
        } catch (e: Exception) {
            tmp.delete()
            return null
        }
    }

    fun vadPath(): File? = bundledByType("vad")?.let { ensureBundled(it) }

    fun paraPath(): File? = bundledByType("para")?.let { ensureBundled(it) }

    /** Bundled ASR model for the selected voice model option ("mixed" or "fa"). */
    fun bundledAsr(kind: String): File? {
        val id = if (kind == "fa") "model-fa" else "model-en-fa"
        val f = manifest().firstOrNull { it.id == id } ?: return null
        return ensureBundled(f)
    }

    /** Lists imported packs found on disk. */
    fun importedPacks(): List<ImportedPack> {
        val out = ArrayList<ImportedPack>()
        val dirs = packsDir.listFiles()?.filter { it.isDirectory } ?: emptyList()
        for (d in dirs.sortedBy { it.name }) {
            val pack = readPack(d) ?: continue
            out.add(pack)
        }
        return out
    }

    fun readPack(dir: File): ImportedPack? = try {
        val o = JSONObject(File(dir, "manifest.json").readText(Charsets.UTF_8))
        ImportedPack(
            id = o.getString("id"),
            language = o.getString("language"),
            displayName = o.getString("displayName"),
            modelFile = o.getString("modelFile"),
            modelFormat = o.getString("modelFormat"),
            modelVersion = o.getString("modelVersion"),
            sha256 = o.getString("sha256"),
            sizeBytes = o.getLong("sizeBytes"),
            license = o.getString("license")
        )
    } catch (e: Exception) {
        null
    }

    /**
     * Resolves the ASR model file for exactly [lang]. A model is returned only
     * when it declares that language; otherwise null is returned and voice
     * typing stops with an error instead of using a model for another language.
     */
    fun resolveAsr(lang: String, voiceModel: String): File? {
        val wanted = lang.trim().lowercase()
        if (wanted.isEmpty()) return null
        val enabled = prefs.enabledPacks()
        val imported = importedPacks().firstOrNull {
            it.id in enabled && (it.language.equals(wanted, true) || it.language.startsWith("$wanted-", true))
        }
        if (imported != null) {
            val f = File(File(packsDir, imported.id), imported.modelFile)
            if (f.exists() && f.length() == imported.sizeBytes && sha256Of(f) == imported.sha256) return f
        }
        // Persian-only model only when explicitly selected; English always uses the en-fa model.
        val kind = if (wanted == "fa" && voiceModel == "fa") "fa" else "mixed"
        val id = if (kind == "fa") "model-fa" else "model-en-fa"
        val file = manifest().firstOrNull { it.id == id } ?: return null
        val declares = file.languages.any { it.equals(wanted, true) || it.startsWith("$wanted-", true) }
        if (!declares) return null
        return ensureBundled(file)
    }

    /**
     * Installs an already validated and hash-checked pack. Returns null on
     * success, or an English reason. Nothing executable is ever written.
     */
    fun installPack(ex: com.mahamir.mahakey.security.ExtractedPack): String? {
        val m = ex.manifest ?: return ex.error ?: "invalid pack"
        val manifestJson = ex.manifestJson ?: return "manifest missing"
        val modelBytes = ex.modelBytes ?: return "model missing"
        val dst = File(packsDir, m.id)
        if (!dst.canonicalPath.startsWith(packsDir.canonicalPath)) return "unsafe pack id"
        if (dst.exists()) return "a pack with this id already exists"
        val tmp = File(packsDir, m.id + ".tmp")
        if (tmp.exists()) tmp.deleteRecursively()
        if (!tmp.mkdirs()) return "cannot create pack folder"
        try {
            FileOutputStream(File(tmp, "manifest.json")).use { it.write(manifestJson.toByteArray(Charsets.UTF_8)) }
            val modelOut = File(tmp, m.modelFile)
            if (!modelOut.canonicalPath.startsWith(tmp.canonicalPath)) {
                tmp.deleteRecursively()
                return "unsafe model path"
            }
            FileOutputStream(modelOut).use { it.write(modelBytes) }
            if (!tmp.renameTo(dst)) {
                tmp.deleteRecursively()
                return "cannot store pack"
            }
            return null
        } catch (e: Exception) {
            tmp.deleteRecursively()
            return "cannot write pack"
        }
    }

    /** Total bytes used by installed packs and extracted bundled models. */
    fun storageUsedBytes(): Long {
        fun sizeOf(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
        return sizeOf(packsDir) + sizeOf(modelsDir)
    }

    fun deletePack(id: String): Boolean {
        val dir = File(packsDir, id)
        return if (dir.exists() && dir.canonicalPath.startsWith(packsDir.canonicalPath)) dir.deleteRecursively() else false
    }

    fun deleteExtractedModels() {
        modelsDir.listFiles()?.forEach { it.delete() }
    }

    companion object {
        private val HEX = "0123456789abcdef".toCharArray()

        fun sha256Of(file: File): String = file.inputStream().use { input ->
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = input.read(buf)
                if (n <= 0) break
                md.update(buf, 0, n)
            }
            toHex(md.digest())
        }

        fun sha256Hex(bytes: ByteArray): String = toHex(MessageDigest.getInstance("SHA-256").digest(bytes))

        private fun toHex(bytes: ByteArray): String {
            val out = CharArray(bytes.size * 2)
            for (i in bytes.indices) {
                val v = bytes[i].toInt() and 0xFF
                out[i * 2] = HEX[v ushr 4]
                out[i * 2 + 1] = HEX[v and 0x0F]
            }
            return String(out)
        }
    }
}
