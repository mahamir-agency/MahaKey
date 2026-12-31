package com.mahamir.mahakey.settings

import android.content.Context
import android.content.SharedPreferences

/** Local-only settings store. Nothing here leaves the device. */
class Prefs(context: Context) {
    private val app = context.applicationContext
    private val sp: SharedPreferences = app.getSharedPreferences("mahakey_prefs", Context.MODE_PRIVATE)

    /** Keyboard theme: "navy" (default), "light", "turquoise". */
    var theme: String
        get() = sp.getString("theme", "navy") ?: "navy"
        set(v) = sp.edit().putString("theme", v).commit().let { }

    /** Row height in dp. 0 = automatic (screen-adaptive). */
    var keyHeightDp: Int
        get() = sp.getInt("key_height_dp", 0).coerceIn(0, 64)
        set(v) = sp.edit().putInt("key_height_dp", v.coerceIn(0, 64)).commit().let { }

    /** Key text size in sp. 0 = automatic (follows row height). */
    var fontSizeSp: Int
        get() = sp.getInt("font_size_sp", 0).coerceIn(0, 28)
        set(v) = sp.edit().putInt("font_size_sp", v.coerceIn(0, 28)).commit().let { }

    var haptics: Boolean
        get() = sp.getBoolean("haptics", true)
        set(v) = sp.edit().putBoolean("haptics", v).commit().let { }

    var keySounds: Boolean
        get() = sp.getBoolean("key_sounds", false)
        set(v) = sp.edit().putBoolean("key_sounds", v).commit().let { }

    var oneHanded: Boolean
        get() = sp.getBoolean("one_handed", false)
        set(v) = sp.edit().putBoolean("one_handed", v).commit().let { }

    var learningEnabled: Boolean
        get() = sp.getBoolean("learning", false)
        set(v) = sp.edit().putBoolean("learning", v).commit().let { }

    var spellingEnabled: Boolean
        get() = sp.getBoolean("spelling", true)
        set(v) = sp.edit().putBoolean("spelling", v).commit().let { }

    /** "mixed" (en-fa model) or "fa" (Persian-only model). */
    var voiceModel: String
        get() = sp.getString("voice_model", "mixed") ?: "mixed"
        set(v) = sp.edit().putString("voice_model", v).commit().let { }

    /** Active keyboard language (ISO code). First run: English. */
    var language: String
        get() = sp.getString("language", "en") ?: "en"
        set(v) = sp.edit().putString("language", v).commit().let { }

    /** Languages available for quick switching with the language key. */
    var favorites: List<String>
        get() {
            val saved = sp.getStringSet("favorite_languages", null)
            val src = saved ?: setOf("en", "fa")
            return src.toList().sortedBy { favOrder(it) }
        }
        set(v) = sp.edit().putStringSet("favorite_languages", v.toSet()).commit().let { }

    private fun favOrder(code: String): Int = when (code) {
        "en" -> 0
        "fa" -> 1
        else -> 2 + code.hashCode() % 100
    }

    fun setFavorite(code: String, on: Boolean) {
        val s = favorites.toMutableSet()
        if (on) s.add(code) else s.remove(code)
        if (s.isEmpty()) return // keep at least one language
        favorites = s.toList()
    }

    var onboardingDone: Boolean
        get() = sp.getBoolean("onboarding_done", false)
        set(v) = sp.edit().putBoolean("onboarding_done", v).commit().let { }

    fun enabledPacks(): Set<String> = sp.getStringSet("enabled_packs", emptySet()) ?: emptySet()

    fun setPackEnabled(id: String, enabled: Boolean) {
        val s = enabledPacks().toMutableSet()
        if (enabled) s.add(id) else s.remove(id)
        sp.edit().putStringSet("enabled_packs", s).commit()
    }

    /** Removes settings and learned words. Imported packs are kept. */
    fun clearAllData() {
        val packs = enabledPacks()
        sp.edit().clear().putStringSet("enabled_packs", packs).commit()
        app.getSharedPreferences("mahakey_userdict", Context.MODE_PRIVATE).edit().clear().commit()
    }
}
