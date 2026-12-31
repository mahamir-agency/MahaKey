package com.mahamir.mahakey

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.Switch

/** MAHAKEY settings: appearance, keyboard, voice, languages, privacy. */
class SettingsActivity : Activity() {
    private lateinit var prefs: com.mahamir.mahakey.settings.Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = com.mahamir.mahakey.settings.Prefs(this)
        val (root, col) = Ui.screen(this, getString(R.string.settings_title))

        // ---- Appearance ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_appearance)))
        col.addView(Ui.label(this, getString(R.string.theme_label)))
        val themeGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        val themeOptions = listOf(
            "navy" to getString(R.string.theme_navy),
            "light" to getString(R.string.theme_light),
            "turquoise" to getString(R.string.theme_turquoise)
        )
        val currentTheme = if (prefs.theme in listOf("navy", "light", "turquoise")) prefs.theme else "navy"
        for ((value, title) in themeOptions) {
            val rb = RadioButton(this).apply {
                id = value.hashCode()
                text = title
                textSize = 15f
                setTextColor(Ui.WHITE)
                isChecked = currentTheme == value
            }
            themeGroup.addView(rb)
        }
        themeGroup.setOnCheckedChangeListener { _, checkedId ->
            themeOptions.firstOrNull { it.first.hashCode() == checkedId }?.let { prefs.theme = it.first }
        }
        col.addView(themeGroup)

        // ---- Keyboard sizing ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_keyboard)))
        col.addView(sizingBox(
            title = getString(R.string.key_height),
            range = 36..64,
            manual = prefs.keyHeightDp,
            manualDefault = 50,
            autoLabel = getString(R.string.auto_row_height),
            onAuto = { prefs.keyHeightDp = 0 },
            onManual = { prefs.keyHeightDp = it }
        ))
        col.addView(sizingBox(
            title = getString(R.string.font_size),
            range = 14..28,
            manual = prefs.fontSizeSp,
            manualDefault = 20,
            autoLabel = getString(R.string.auto_text_size),
            onAuto = { prefs.fontSizeSp = 0 },
            onManual = { prefs.fontSizeSp = it }
        ))
        col.addView(Ui.row(this, Ui.label(this, getString(R.string.haptics)), makeSwitch(prefs.haptics) { prefs.haptics = it }))
        col.addView(Ui.row(this, Ui.label(this, getString(R.string.key_sounds)), makeSwitch(prefs.keySounds) { prefs.keySounds = it }))
        col.addView(Ui.row(this, Ui.label(this, getString(R.string.one_handed)), makeSwitch(prefs.oneHanded) { prefs.oneHanded = it }))

        // ---- Voice ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_voice)))
        col.addView(Ui.label(this, getString(R.string.voice_model)))
        val voiceGroup = RadioGroup(this).apply { orientation = RadioGroup.VERTICAL }
        val voiceOptions = listOf(
            "mixed" to getString(R.string.voice_model_mixed),
            "fa" to getString(R.string.voice_model_fa)
        )
        for ((value, title) in voiceOptions) {
            val rb = RadioButton(this).apply {
                id = (value + "_voice").hashCode()
                text = title
                textSize = 15f
                setTextColor(Ui.WHITE)
                isChecked = prefs.voiceModel == value
            }
            voiceGroup.addView(rb)
        }
        voiceGroup.setOnCheckedChangeListener { _, checkedId ->
            voiceOptions.firstOrNull { (it.first + "_voice").hashCode() == checkedId }?.let { prefs.voiceModel = it.first }
        }
        col.addView(voiceGroup)
        col.addView(Ui.label(this, getString(R.string.voice_models_desc), 13f, Ui.MUTED))
        col.addView(Ui.button(this, getString(R.string.allow_microphone), false) {
            if (checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), OnboardingActivity.REQ_MIC)
            }
        })

        // ---- Languages ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_languages)))
        col.addView(Ui.label(this, getString(R.string.language_manager_desc), 13f, Ui.MUTED))
        col.addView(Ui.button(this, getString(R.string.language_packs)) {
            startActivity(Intent(this, LanguagePacksActivity::class.java))
        })

        // ---- Privacy ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_privacy)))
        col.addView(Ui.row(this, Ui.label(this, getString(R.string.learning)), makeSwitch(prefs.learningEnabled) { prefs.learningEnabled = it }))
        col.addView(Ui.label(this, getString(R.string.learning_desc), 13f, Ui.MUTED))
        col.addView(Ui.row(this, Ui.label(this, getString(R.string.spelling)), makeSwitch(prefs.spellingEnabled) { prefs.spellingEnabled = it }))
        col.addView(Ui.space(this, 8))
        col.addView(Ui.label(this, getString(R.string.clear_data_desc), 13f, Ui.MUTED))
        col.addView(Ui.button(this, getString(R.string.clear_data), false) { confirmClear() })

        // ---- About ----
        col.addView(Ui.sectionHeader(this, getString(R.string.section_about)))
        col.addView(Ui.label(this, getString(R.string.version_label), 14f, Ui.MUTED))
        col.addView(Ui.label(this, getString(R.string.privacy_note), 13f, Ui.MUTED))
        col.addView(Ui.button(this, getString(R.string.about)) {
            AlertDialog.Builder(this)
                .setTitle(R.string.app_name)
                .setMessage(getString(R.string.about_text))
                .setPositiveButton(R.string.close, null)
                .show()
        })
        col.addView(Ui.button(this, getString(R.string.licenses)) {
            startActivity(Intent(this, LicensesActivity::class.java))
        })

        setContentView(root)
    }

    private fun makeSwitch(initial: Boolean, onChange: (Boolean) -> Unit): Switch =
        Switch(this).apply {
            isChecked = initial
            setOnCheckedChangeListener { _, checked -> onChange(checked) }
        }

    /** Automatic switch + manual slider for row height / key text size. */
    private fun sizingBox(
        title: String,
        range: IntRange,
        manual: Int,
        manualDefault: Int,
        autoLabel: String,
        onAuto: () -> Unit,
        onManual: (Int) -> Unit
    ): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, Ui.dp(this@SettingsActivity, 8), 0, 0)
        }
        var isAuto = manual == 0
        var lastManual = if (manual > 0) manual else manualDefault
        val valueLabel = Ui.label(this, "", 15f, Ui.WHITE)
        val bar = SeekBar(this).apply {
            max = range.last - range.first
            progress = (lastManual - range.first).coerceIn(0, max)
        }
        fun refreshLabel() {
            valueLabel.text = if (isAuto) "$title: ${getString(R.string.auto_value)}"
            else "$title: ${range.first + bar.progress}"
        }
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                val value = range.first + progress
                lastManual = value
                if (isAuto) {
                    isAuto = false
                    onManual(value)
                } else {
                    onManual(value)
                }
                refreshLabel()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        val autoSwitch = Switch(this).apply {
            text = autoLabel
            textSize = 14f
            isChecked = isAuto
            setOnCheckedChangeListener { _, checked ->
                isAuto = checked
                if (checked) onAuto() else {
                    bar.progress = (lastManual - range.first).coerceIn(0, bar.max)
                    onManual(lastManual)
                }
                refreshLabel()
            }
        }
        refreshLabel()
        box.addView(autoSwitch)
        box.addView(valueLabel)
        box.addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        return box
    }

    private fun confirmClear() {
        AlertDialog.Builder(this)
            .setTitle(R.string.clear_data)
            .setMessage(R.string.clear_data_desc)
            .setPositiveButton(R.string.ok) { _, _ ->
                com.mahamir.mahakey.clipboard.ClipboardStore(this).clearAll()
                prefs.clearAllData()
                MahakeyApp.models.deleteExtractedModels()
                android.widget.Toast.makeText(this, R.string.cleared, android.widget.Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }
}
