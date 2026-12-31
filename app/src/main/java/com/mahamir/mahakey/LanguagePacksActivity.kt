package com.mahamir.mahakey

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import com.mahamir.mahakey.lang.Languages
import com.mahamir.mahakey.security.PackDownloader
import com.mahamir.mahakey.security.PackExtractor
import com.mahamir.mahakey.security.PackUrl
import java.io.File
import java.io.FileInputStream
import java.util.Locale

/**
 * Language Manager: shows every known language with its real capabilities
 * (keyboard / voice / translation), lets the user pick favourites and the
 * active language, manage bundled and imported packs, and download a pack
 * from a user-supplied HTTPS link (checked with manifest + SHA-256).
 */
class LanguagePacksActivity : Activity() {
    private lateinit var prefs: com.mahamir.mahakey.settings.Prefs
    private lateinit var models: com.mahamir.mahakey.speech.ModelManager
    private var langContainer: LinearLayout? = null
    private var listContainer: LinearLayout? = null
    private var storageLabel: TextView? = null
    private var downloadStatus: TextView? = null
    private var progressBar: ProgressBar? = null
    private var downloadButton: Button? = null
    private var cancelButton: Button? = null
    private var urlInput: EditText? = null
    private var activeDownloader: PackDownloader? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = com.mahamir.mahakey.settings.Prefs(this)
        models = MahakeyApp.models
        val (root, col) = Ui.screen(this, getString(R.string.languages_title))

        // ---- Keyboard languages ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_keyboard_languages)))
        langContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(langContainer)

        // ---- Offline translation (honest status) ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_translation)))
        col.addView(Ui.label(this, getString(R.string.translation_none), 13f, Ui.MUTED))

        // ---- Bundled voice models ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_voice_models)))
        for (f in models.manifest()) {
            if (f.type != "asr") continue
            val title = if (f.id == "model-fa") getString(R.string.voice_model_fa)
            else getString(R.string.voice_model_mixed)
            val desc = "${f.languages.joinToString(", ")} • ${f.size / (1024 * 1024)} MB • SHA-256 ${f.sha256.take(12)}…"
            col.addView(Ui.label(this, title, 15f, Ui.WHITE, true))
            col.addView(Ui.label(this, desc, 12f, Ui.MUTED))
            col.addView(Ui.space(this, 6))
        }
        storageLabel = Ui.label(this, "", 13f, Ui.MUTED)
        col.addView(storageLabel!!)

        // ---- Download a pack from URL ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_download)))
        col.addView(Ui.label(this, getString(R.string.download_hint), 13f, Ui.MUTED))
        urlInput = EditText(this).apply {
            hint = getString(R.string.download_url_hint)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
            imeOptions = EditorInfo.IME_ACTION_GO
            setTextColor(Ui.WHITE)
            setHintTextColor(Ui.MUTED)
            setSingleLine(true)
        }
        col.addView(urlInput)
        downloadButton = Ui.button(this, getString(R.string.download_button), true) { startDownload() }
        col.addView(downloadButton)
        cancelButton = Ui.button(this, getString(R.string.download_cancel), false) {
            activeDownloader?.cancel()
        }.apply { visibility = Button.GONE }
        col.addView(cancelButton)
        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = ProgressBar.GONE
        }
        val barPad = Ui.dp(this, 8)
        col.addView(progressBar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, barPad).apply {
            topMargin = barPad
        })
        downloadStatus = Ui.label(this, "", 13f, Ui.CYAN)
        col.addView(downloadStatus!!)

        // ---- Imported packs ----
        col.addView(Ui.sectionHeader(this, getString(R.string.imported_packs)))
        listContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(listContainer)
        col.addView(Ui.space(this, 8))
        col.addView(Ui.label(this, getString(R.string.import_hint), 13f, Ui.MUTED))
        col.addView(Ui.button(this, getString(R.string.import_pack), true) { pickPack() })

        setContentView(root)
        refreshAll()
    }

    override fun onResume() {
        super.onResume()
        refreshAll()
    }

    override fun onDestroy() {
        activeDownloader?.cancel()
        super.onDestroy()
    }

    private fun refreshAll() {
        refreshLanguages()
        refreshPacks()
        refreshStorage()
    }

    private fun refreshLanguages() {
        val box = langContainer ?: return
        box.removeAllViews()
        val active = prefs.language
        val favs = prefs.favorites
        for (lang in Languages.ALL) {
            val title = if (lang.code == active) {
                "${lang.nativeName} — ${lang.englishName} • ${getString(R.string.lang_active)}"
            } else {
                "${lang.nativeName} — ${lang.englishName}"
            }
            val caps = ArrayList<String>()
            caps.add(getString(if (lang.layout) R.string.lang_keyboard_ready else R.string.lang_keyboard_missing))
            caps.add(getString(if (lang.voice) R.string.lang_voice_ready else R.string.lang_voice_missing))
            caps.add(getString(if (lang.translation) R.string.lang_translation_ready else R.string.lang_translation_missing))
            var desc = caps.joinToString(" · ")
            val note = when (lang.code) {
                "zh" -> getString(R.string.note_zh)
                "ja" -> getString(R.string.note_ja)
                else -> lang.note
            }
            if (note.isNotEmpty()) desc += " (${note})"
            box.addView(Ui.label(this, title, 15f, Ui.WHITE, true))
            box.addView(Ui.label(this, desc, 12f, Ui.MUTED))
            if (lang.layout) {
                val controls = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val fav = Switch(this).apply {
                    text = getString(R.string.lang_favorite)
                    textSize = 13f
                    isChecked = favs.contains(lang.code)
                    setTextColor(Ui.MUTED)
                    setOnCheckedChangeListener { _, checked ->
                        prefs.setFavorite(lang.code, checked)
                        refreshLanguages()
                    }
                }
                controls.addView(fav, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                if (lang.code != active) {
                    val use = Ui.textButton(this, getString(R.string.lang_use), Ui.CYAN) {
                        prefs.language = lang.code
                        Toast.makeText(this, lang.nativeName, Toast.LENGTH_SHORT).show()
                        refreshLanguages()
                    }
                    controls.addView(use)
                }
                box.addView(controls)
            }
            box.addView(Ui.divider(this))
        }
    }

    private fun refreshStorage() {
        val bytes = models.storageUsedBytes()
        val text = if (bytes < 1024 * 1024) {
            String.format(Locale.US, "%.0f KB", bytes / 1024.0)
        } else {
            String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
        }
        storageLabel?.text = getString(R.string.storage_used, text)
    }

    private fun refreshPacks() {
        val box = listContainer ?: return
        box.removeAllViews()
        val packs = models.importedPacks()
        if (packs.isEmpty()) {
            box.addView(Ui.label(this, getString(R.string.no_imported_packs), 14f, Ui.MUTED))
            return
        }
        for (p in packs) {
            val title = "${p.displayName} (${p.language})"
            val desc = "${p.modelFormat} v${p.modelVersion} • ${p.sizeBytes / (1024 * 1024)} MB • ${p.license}"
            box.addView(Ui.label(this, title, 15f, Ui.WHITE, true))
            box.addView(Ui.label(this, desc, 12f, Ui.MUTED))
            val enabled = prefs.enabledPacks().contains(p.id)
            val sw = Switch(this).apply {
                text = if (enabled) getString(R.string.disable) else getString(R.string.enable)
                isChecked = enabled
                setOnCheckedChangeListener { _, checked ->
                    prefs.setPackEnabled(p.id, checked)
                    text = if (checked) getString(R.string.disable) else getString(R.string.enable)
                }
            }
            box.addView(sw)
            box.addView(Ui.textButton(this, getString(R.string.remove), Ui.DANGER) {
                models.deletePack(p.id)
                prefs.setPackEnabled(p.id, false)
                Toast.makeText(this, R.string.pack_removed, Toast.LENGTH_SHORT).show()
                refreshAll()
            })
            box.addView(Ui.divider(this))
        }
    }

    // ---------- Download from HTTPS URL ----------

    private fun setDownloading(active: Boolean) {
        downloadButton?.isEnabled = !active
        cancelButton?.visibility = if (active) Button.VISIBLE else Button.GONE
        progressBar?.visibility = if (active) ProgressBar.VISIBLE else ProgressBar.GONE
        if (!active) progressBar?.progress = 0
    }

    private fun startDownload() {
        if (activeDownloader != null) return
        val url = urlInput?.text?.toString()?.trim().orEmpty()
        val invalid = PackUrl.validate(url)
        if (invalid != null) {
            downloadStatus?.text = getString(R.string.download_failed, invalid)
            return
        }
        val tmp = File(cacheDir, "pack-download.tmp")
        if (tmp.exists()) tmp.delete()
        val dl = PackDownloader(tmp)
        activeDownloader = dl
        setDownloading(true)
        downloadStatus?.text = getString(R.string.download_starting)
        Thread({
            val result = dl.download(url, object : PackDownloader.ProgressListener {
                override fun onProgress(bytes: Long, total: Long) {
                    val pct = if (total > 0) ((bytes * 100) / total).toInt().coerceIn(0, 100) else 0
                    main.post {
                        progressBar?.progress = pct
                        if (total > 0) downloadStatus?.text = getString(R.string.download_progress, pct)
                    }
                }
            })
            var message: String? = null
            var installed = false
            if (result == null) {
                val ex = try {
                    FileInputStream(tmp).use { PackExtractor.extract(it) }
                } catch (e: Exception) {
                    null
                }
                if (ex == null) {
                    message = getString(R.string.download_failed, "cannot read downloaded file")
                } else {
                    val err = models.installPack(ex)
                    if (err == null) {
                        ex.manifest?.id?.let { prefs.setPackEnabled(it, true) }
                        installed = true
                    } else {
                        message = getString(R.string.download_failed, err)
                    }
                }
            } else if (result == "cancelled") {
                message = getString(R.string.download_cancelled)
            } else {
                message = getString(R.string.download_failed, result)
            }
            if (tmp.exists()) tmp.delete()
            main.post {
                activeDownloader = null
                setDownloading(false)
                downloadStatus?.text = if (installed) getString(R.string.download_installed) else message
                if (installed) urlInput?.setText("")
                refreshAll()
            }
        }, "mahakey-pack-download").start()
    }

    // ---------- Import from a local file (SAF) ----------

    private fun pickPack() {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/zip", "application/octet-stream", "*/*"))
        }
        try { startActivityForResult(i, REQ_PICK) } catch (_: Throwable) {
            Toast.makeText(this, getString(R.string.pack_rejected, "no file picker"), Toast.LENGTH_LONG).show()
        }
    }

    @Deprecated("Uses platform onActivityResult (no AndroidX dependency)")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQ_PICK || resultCode != RESULT_OK) return
        val uri: Uri = data?.data ?: return
        Thread({
            val result = importFromUri(uri)
            runOnUiThread {
                if (result == null) {
                    Toast.makeText(this, R.string.pack_imported, Toast.LENGTH_SHORT).show()
                    refreshAll()
                } else {
                    Toast.makeText(this, getString(R.string.pack_rejected, result), Toast.LENGTH_LONG).show()
                }
            }
        }, "mahakey-pack-import").start()
    }

    /** Returns null on success, or the rejection reason. */
    private fun importFromUri(uri: Uri): String? {
        return try {
            val input = contentResolver.openInputStream(uri) ?: return "cannot open file"
            val ex = input.use { PackExtractor.extract(it) }
            models.installPack(ex)
        } catch (e: Exception) {
            "read error"
        }
    }

    companion object {
        const val REQ_PICK = 4202
    }
}
