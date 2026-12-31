package com.mahamir.mahakey

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView

/** Splash / onboarding and keyboard enablement guide. */
class OnboardingActivity : Activity() {
    private var enableStatus: TextView? = null
    private var selectStatus: TextView? = null
    private var micStatus: TextView? = null
    private lateinit var prefs: com.mahamir.mahakey.settings.Prefs

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = com.mahamir.mahakey.settings.Prefs(this)
        prefs.onboardingDone = true
        val (root, col) = Ui.screen(this, getString(R.string.onboarding_title))

        // Brand app icon at the top of the onboarding screen.
        col.addView(Ui.logo(this, 100), 0)
        col.addView(Ui.label(this, getString(R.string.tagline), 18f, Ui.CYAN, true))
        col.addView(Ui.space(this, 8))
        col.addView(Ui.label(this, getString(R.string.onboarding_subtitle), 15f, Ui.MUTED))
        col.addView(Ui.space(this, 16))

        // Step 1: enable keyboard
        col.addView(Ui.label(this, getString(R.string.onboarding_step_enable), 17f, Ui.WHITE, true))
        enableStatus = Ui.label(this, "", 14f, Ui.MUTED)
        col.addView(enableStatus!!)
        col.addView(Ui.label(this, getString(R.string.onboarding_step_enable_desc), 14f, Ui.MUTED))
        col.addView(Ui.button(this, getString(R.string.open_keyboard_settings), true) {
            try { startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS)) } catch (_: Throwable) {}
        })
        col.addView(Ui.divider(this))

        // Step 2: select keyboard
        col.addView(Ui.label(this, getString(R.string.onboarding_step_select), 17f, Ui.WHITE, true))
        selectStatus = Ui.label(this, "", 14f, Ui.MUTED)
        col.addView(selectStatus!!)
        col.addView(Ui.label(this, getString(R.string.onboarding_step_select_desc), 14f, Ui.MUTED))
        col.addView(Ui.button(this, getString(R.string.choose_keyboard)) {
            try {
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                imm.showInputMethodPicker()
            } catch (_: Throwable) {}
        })
        col.addView(Ui.divider(this))

        // Step 3: microphone permission
        col.addView(Ui.label(this, getString(R.string.onboarding_step_mic), 17f, Ui.WHITE, true))
        micStatus = Ui.label(this, "", 14f, Ui.MUTED)
        col.addView(micStatus!!)
        col.addView(Ui.label(this, getString(R.string.onboarding_step_mic_desc), 14f, Ui.MUTED))
        col.addView(Ui.button(this, getString(R.string.allow_microphone)) { requestMic() })
        col.addView(Ui.divider(this))

        col.addView(Ui.label(this, getString(R.string.privacy_note), 13f, Ui.MUTED))
        col.addView(Ui.space(this, 8))
        col.addView(Ui.button(this, getString(R.string.open_settings)) {
            startActivity(Intent(this, SettingsActivity::class.java))
        })
        col.addView(Ui.button(this, getString(R.string.try_it), false) { finish() })

        setContentView(root)
        if (intent.getBooleanExtra(EXTRA_REQUEST_MIC, false)) requestMic()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    private fun refreshStatus() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        val pkg = packageName
        val enabled = try {
            imm.enabledInputMethodList.any { it.packageName == pkg }
        } catch (_: Throwable) { false }
        val selected = try {
            Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)?.startsWith(pkg) == true
        } catch (_: Throwable) { false }
        val mic = checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED

        enableStatus?.text = if (enabled) "✓ " + getString(R.string.done) else "…"
        enableStatus?.setTextColor(if (enabled) Ui.CYAN else Ui.MUTED)
        selectStatus?.text = if (selected) "✓ " + getString(R.string.done) else "…"
        selectStatus?.setTextColor(if (selected) Ui.CYAN else Ui.MUTED)
        micStatus?.text = if (mic) getString(R.string.mic_allowed) else getString(R.string.mic_denied)
        micStatus?.setTextColor(if (mic) Ui.CYAN else Ui.MUTED)
    }

    private fun requestMic() {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO), REQ_MIC)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refreshStatus()
    }

    companion object {
        const val EXTRA_REQUEST_MIC = "request_mic"
        const val REQ_MIC = 4101
    }
}
