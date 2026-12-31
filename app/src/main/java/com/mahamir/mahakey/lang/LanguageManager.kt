package com.mahamir.mahakey.lang

import com.mahamir.mahakey.settings.Prefs
import com.mahamir.mahakey.ui.KeyboardLayout

/**
 * Single source of truth for the active keyboard language.
 *
 * The speech-recognition language is always derived from the active keyboard
 * language (see [Languages.speechLanguage]), so the keyboard, the layout and
 * TinyASR can never disagree about the language and no previous language can
 * stay in memory: every voice session receives [speechLanguage] explicitly.
 */
class LanguageManager(private val prefs: Prefs) {

    /** Validated ISO code of the active keyboard language. */
    fun activeCode(): String = Languages.speechLanguage(prefs.language)

    fun activeInfo(): LanguageInfo =
        Languages.find(activeCode()) ?: Languages.find(Languages.DEFAULT_PRIMARY)!!

    /** Language passed to TinyASR. It is always the active keyboard language. */
    fun speechLanguage(): String = activeCode()

    /** Activates a language that has a real layout. Returns false otherwise. */
    fun setActive(code: String): Boolean {
        if (!Languages.supportsTyping(code)) return false
        prefs.language = code
        return true
    }

    fun layoutFor(mode: String): KeyboardLayout = Languages.layoutFor(activeCode(), mode)

    fun nextFavorite(from: String = activeCode()): String =
        Languages.nextFavorite(from, prefs.favorites)

    /** Switches to the next quick-switch language and returns its code. */
    fun switchToNext(): String {
        val next = nextFavorite()
        prefs.language = next
        return next
    }

    /** True when a bundled or imported speech model exists for the active language. */
    fun voiceReady(hasImportedPack: Boolean): Boolean =
        Languages.supportsVoice(activeCode()) || hasImportedPack
}
