package com.mahamir.mahakey

import android.app.Activity
import android.os.Bundle

/** Open-source license screen. Text comes from assets/licenses.txt. */
class LicensesActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val (root, col) = Ui.screen(this, getString(R.string.licenses))
        val text = try {
            assets.open("licenses.txt").bufferedReader(Charsets.UTF_8).readText()
        } catch (e: Exception) {
            "MAHAKEY is licensed under Apache-2.0.\n\nSpeech recognition: TinyASR (Apache-2.0), https://github.com/dkaraush/tinyasr\nVAD: Silero VAD (MIT)\nTraining data: YODAS v3 (CC BY 3.0)\n\nSee THIRD_PARTY_NOTICES.md in the source repository."
        }
        col.addView(Ui.label(this, text, 13f, Ui.MUTED))
        setContentView(root)
    }
}
