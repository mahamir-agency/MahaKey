package com.mahamir.mahakey.ui

import android.content.Context
import android.graphics.Color
import com.mahamir.mahakey.settings.Prefs

/**
 * MAHAMIR keyboard theme. Every theme is built only from the three brand
 * colours: Navy #071A2B, White #FFFFFF and Turquoise #22E5E8 / #18C9D4.
 * [error] is a functional warning colour used only for error states.
 */
data class KeyboardTheme(
    val id: String,
    val background: Int,
    val keyBackground: Int,
    val keyBackgroundPressed: Int,
    val specialKeyBackground: Int,
    val specialKeyPressed: Int,
    val keyText: Int,
    val specialKeyText: Int,
    val accent: Int,
    val accentSecondary: Int,
    val onAccent: Int,
    val accentText: Int,
    val mutedText: Int,
    val suggestionChip: Int,
    val suggestionText: Int,
    val toolbarIcon: Int,
    val micIdleBackground: Int,
    val micIdleIcon: Int,
    val micListeningBackground: Int,
    val micListeningIcon: Int,
    val micBusyBackground: Int,
    val micBusyIcon: Int,
    val micSuccessBackground: Int,
    val micSuccessIcon: Int,
    val micDisabledBackground: Int,
    val micDisabledIcon: Int,
    val pulseRing: Int,
    val error: Int,
    val isLight: Boolean
)

object Themes {
    val NAVY = Color.parseColor("#071A2B")
    val CYAN = Color.parseColor("#22E5E8")
    val CYAN_SECONDARY = Color.parseColor("#18C9D4")
    val WHITE = Color.parseColor("#FFFFFF")
    private val ERROR = Color.parseColor("#E5485A")

    /** Mixes two ARGB colours; t=0 returns [a], t=1 returns [b]. */
    fun blend(a: Int, b: Int, t: Float): Int {
        val f = t.coerceIn(0f, 1f)
        val ar = Color.red(a); val ag = Color.green(a); val ab = Color.blue(a)
        val br = Color.red(b); val bg = Color.green(b); val bb = Color.blue(b)
        return Color.rgb(
            (ar + (br - ar) * f).toInt().coerceIn(0, 255),
            (ag + (bg - ag) * f).toInt().coerceIn(0, 255),
            (ab + (bb - ab) * f).toInt().coerceIn(0, 255)
        )
    }

    /** MAHAMIR Navy: default theme. Deep navy surface, white letters, turquoise actions. */
    val MAHAMIR_NAVY = KeyboardTheme(
        id = "navy",
        background = NAVY,
        keyBackground = blend(NAVY, WHITE, 0.10f),
        keyBackgroundPressed = blend(NAVY, CYAN, 0.34f),
        specialKeyBackground = blend(NAVY, CYAN_SECONDARY, 0.20f),
        specialKeyPressed = blend(NAVY, CYAN, 0.40f),
        keyText = WHITE,
        specialKeyText = CYAN,
        accent = CYAN,
        accentSecondary = CYAN_SECONDARY,
        onAccent = NAVY,
        accentText = CYAN,
        mutedText = blend(NAVY, WHITE, 0.64f),
        suggestionChip = blend(NAVY, WHITE, 0.11f),
        suggestionText = WHITE,
        toolbarIcon = blend(NAVY, WHITE, 0.72f),
        micIdleBackground = CYAN,
        micIdleIcon = NAVY,
        micListeningBackground = WHITE,
        micListeningIcon = NAVY,
        micBusyBackground = CYAN_SECONDARY,
        micBusyIcon = NAVY,
        micSuccessBackground = WHITE,
        micSuccessIcon = NAVY,
        micDisabledBackground = blend(NAVY, WHITE, 0.12f),
        micDisabledIcon = blend(NAVY, WHITE, 0.50f),
        pulseRing = CYAN,
        error = ERROR,
        isLight = false
    )

    /** MAHAMIR Light: white keys, navy letters, turquoise actions. */
    val MAHAMIR_LIGHT = KeyboardTheme(
        id = "light",
        background = blend(WHITE, CYAN, 0.10f),
        keyBackground = WHITE,
        keyBackgroundPressed = blend(WHITE, CYAN, 0.38f),
        specialKeyBackground = blend(WHITE, CYAN, 0.30f),
        specialKeyPressed = blend(WHITE, CYAN, 0.60f),
        keyText = NAVY,
        specialKeyText = NAVY,
        accent = CYAN_SECONDARY,
        accentSecondary = CYAN_SECONDARY,
        onAccent = NAVY,
        accentText = blend(CYAN, NAVY, 0.62f),
        mutedText = blend(NAVY, WHITE, 0.32f),
        suggestionChip = blend(WHITE, CYAN, 0.22f),
        suggestionText = NAVY,
        toolbarIcon = blend(NAVY, WHITE, 0.28f),
        micIdleBackground = CYAN,
        micIdleIcon = NAVY,
        micListeningBackground = WHITE,
        micListeningIcon = NAVY,
        micBusyBackground = CYAN_SECONDARY,
        micBusyIcon = NAVY,
        micSuccessBackground = WHITE,
        micSuccessIcon = NAVY,
        micDisabledBackground = blend(WHITE, NAVY, 0.12f),
        micDisabledIcon = blend(WHITE, NAVY, 0.45f),
        pulseRing = accentTextOrBlend(),
        error = ERROR,
        isLight = true
    )

    private fun accentTextOrBlend(): Int = blend(CYAN, NAVY, 0.55f)

    /** MAHAMIR Turquoise: deep turquoise surface, white keys, navy letters. */
    val MAHAMIR_TURQUOISE = KeyboardTheme(
        id = "turquoise",
        background = blend(CYAN_SECONDARY, NAVY, 0.46f),
        keyBackground = WHITE,
        keyBackgroundPressed = blend(WHITE, CYAN, 0.45f),
        specialKeyBackground = CYAN,
        specialKeyPressed = WHITE,
        keyText = NAVY,
        specialKeyText = NAVY,
        accent = CYAN,
        accentSecondary = CYAN_SECONDARY,
        onAccent = NAVY,
        accentText = WHITE,
        mutedText = blend(WHITE, CYAN, 0.70f),
        suggestionChip = blend(CYAN_SECONDARY, NAVY, 0.55f),
        suggestionText = WHITE,
        toolbarIcon = WHITE,
        micIdleBackground = CYAN,
        micIdleIcon = NAVY,
        micListeningBackground = WHITE,
        micListeningIcon = NAVY,
        micBusyBackground = NAVY,
        micBusyIcon = CYAN,
        micSuccessBackground = WHITE,
        micSuccessIcon = NAVY,
        micDisabledBackground = blend(CYAN_SECONDARY, NAVY, 0.55f),
        micDisabledIcon = blend(WHITE, CYAN, 0.45f),
        pulseRing = WHITE,
        error = ERROR,
        isLight = false
    )

    /** Official theme list shown in Settings. */
    val ALL: List<KeyboardTheme> = listOf(MAHAMIR_NAVY, MAHAMIR_LIGHT, MAHAMIR_TURQUOISE)

    val DEFAULT_ID = "navy"

    /** Legacy ids from 1.0.x ("system", "dark", "amoled") map to the Navy theme. */
    fun resolve(prefs: Prefs, context: Context): KeyboardTheme = resolveId(prefs.theme)

    fun resolveId(id: String): KeyboardTheme = when (id) {
        "light" -> MAHAMIR_LIGHT
        "turquoise" -> MAHAMIR_TURQUOISE
        else -> MAHAMIR_NAVY
    }
}
