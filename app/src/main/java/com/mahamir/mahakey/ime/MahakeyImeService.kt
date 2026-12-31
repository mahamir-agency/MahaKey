package com.mahamir.mahakey.ime

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.KeyEvent
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.inputmethodservice.InputMethodService
import android.widget.Toast
import com.mahamir.mahakey.OnboardingActivity
import com.mahamir.mahakey.R
import com.mahamir.mahakey.SettingsActivity
import com.mahamir.mahakey.clipboard.ClipboardStore
import com.mahamir.mahakey.lang.LanguageManager
import com.mahamir.mahakey.lang.Languages
import com.mahamir.mahakey.settings.Prefs
import com.mahamir.mahakey.speech.ModelManager
import com.mahamir.mahakey.speech.VoiceEngine
import com.mahamir.mahakey.text.LocalDictionary
import com.mahamir.mahakey.text.TextCore
import com.mahamir.mahakey.ui.KeyboardActionListener
import com.mahamir.mahakey.ui.KeyboardLayout
import com.mahamir.mahakey.ui.KeyboardView
import com.mahamir.mahakey.ui.Themes

/**
 * MAHAKEY system keyboard (Android InputMethodService).
 * Typing, suggestions, clipboard history and voice recognition run fully on
 * the device. The only optional network use is a user-requested language-pack
 * download started from the Language Manager, never from the keyboard itself.
 *
 * Language contract: [LanguageManager] is the single source of truth. The
 * active keyboard language decides the layout, the suggestion language and the
 * language passed to TinyASR. There is no automatic language switching or
 * translation.
 */
class MahakeyImeService : InputMethodService(), KeyboardActionListener, VoiceEngine.Listener {

    private lateinit var prefs: Prefs
    private lateinit var langManager: LanguageManager
    private lateinit var models: ModelManager
    private lateinit var dictionary: LocalDictionary
    private lateinit var voice: VoiceEngine
    private lateinit var clipboard: ClipboardStore
    private var keyboardView: KeyboardView? = null
    private val main = Handler(Looper.getMainLooper())

    /** letters | num | sym | numeric | phone | emoji */
    private var currentMode = "letters"
    private var sensitiveField = false
    private var voiceInserted = 0
    private var pendingWord = StringBuilder()

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        langManager = LanguageManager(prefs)
        models = ModelManager(this, prefs)
        dictionary = LocalDictionary(this, prefs)
        voice = VoiceEngine(this, prefs, models, this)
        clipboard = ClipboardStore(this)
    }

    override fun onCreateInputView(): android.view.View {
        val v = KeyboardView(this)
        v.listener = this
        keyboardView = v
        applyKeyboardStyle()
        return v
    }

    /** Ensures the keyboard window receives system insets (navigation bar). */
    override fun onComputeInsets(outInsets: Insets) {
        super.onComputeInsets(outInsets)
        outInsets.touchableInsets = Insets.TOUCHABLE_INSETS_FRAME
    }

    private fun currentLanguage(): String = langManager.activeCode()

    private fun applyKeyboardStyle() {
        val v = keyboardView ?: return
        val lang = currentLanguage()
        val supportedVoice = Languages.supportsVoice(lang) || hasImportedVoicePack(lang)
        v.currentLangLabel = Languages.find(lang)?.nativeName ?: "English"
        val next = langManager.nextFavorite(lang)
        v.switchLabel = Languages.find(next)?.shortLabel ?: "EN"
        v.clipboardItems = clipboard.items()
        v.applyStyle(
            theme = Themes.resolve(prefs, this),
            keyHeightDp = prefs.keyHeightDp,
            fontSizeSp = prefs.fontSizeSp,
            oneHandedMode = prefs.oneHanded,
            sensitiveField = sensitiveField,
            hapticsOn = prefs.haptics,
            soundsOn = prefs.keySounds,
            micReady = voice.hasPermission() && supportedVoice
        )
        v.setLayout(resolveLayout())
    }

    private fun hasImportedVoicePack(lang: String): Boolean =
        models.importedPacks().any { it.id in prefs.enabledPacks() && it.language == lang }

    private fun resolveLayout(): KeyboardLayout = langManager.layoutFor(currentMode)

    /** Numeric and phone fields open the matching pad automatically. */
    private fun initialModeFor(info: EditorInfo?): String {
        val type = info?.inputType ?: return "letters"
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_NUMBER -> "numeric"
            InputType.TYPE_CLASS_PHONE -> "phone"
            InputType.TYPE_CLASS_DATETIME -> "numeric"
            else -> "letters"
        }
    }

    override fun onStartInput(editorInfo: EditorInfo?, restarting: Boolean) {
        super.onStartInput(editorInfo, restarting)
        abortActiveVoice()
        sensitiveField = isSensitive(editorInfo)
        currentMode = initialModeFor(editorInfo)
        pendingWord = StringBuilder()
        keyboardView?.let {
            it.suggestions = emptyList()
            it.voicePartial = null
            it.voiceStatus = null
            it.voiceUndoAvailable = false
        }
        applyKeyboardStyle()
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        applyKeyboardStyle()
        captureClipboard()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        abortActiveVoice()
        super.onFinishInputView(finishingInput)
    }

    override fun onWindowHidden() {
        abortActiveVoice()
        super.onWindowHidden()
    }

    override fun onDestroy() {
        voice.cancel()
        main.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    private fun isSensitive(info: EditorInfo?): Boolean {
        if (info == null) return false
        val type = info.inputType
        return when (type and InputType.TYPE_MASK_CLASS) {
            InputType.TYPE_CLASS_TEXT -> {
                val variation = type and InputType.TYPE_MASK_VARIATION
                variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                    variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            }
            InputType.TYPE_CLASS_NUMBER -> (type and InputType.TYPE_MASK_VARIATION) == InputType.TYPE_NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    private fun connection(): InputConnection? = currentInputConnection

    private fun abortActiveVoice() {
        if (voice.isActive) voice.cancel()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    // ---------- Keyboard actions ----------

    override fun onKeyText(text: String) {
        val conn = connection() ?: return
        conn.commitText(text, 1)
        if (text.length == 1 && (text[0].isLetter() || text[0] == '\u200C')) {
            pendingWord.append(text)
        } else {
            if (pendingWord.isNotEmpty() && !sensitiveField) dictionary.learn(pendingWord.toString(), enFaBucket())
            pendingWord = StringBuilder()
        }
        refreshSuggestions()
    }

    /** Dictionary assets exist for en and fa; other languages use only learned words. */
    private fun enFaBucket(): String = if (currentLanguage() == "fa") "fa" else "en"

    override fun onSpace() {
        val conn = connection() ?: return
        conn.commitText(" ", 1)
        if (pendingWord.isNotEmpty() && !sensitiveField) dictionary.learn(pendingWord.toString(), enFaBucket())
        pendingWord = StringBuilder()
        keyboardView?.suggestions = emptyList()
    }

    /**
     * Backspace:
     *  - with a selection: delete the whole selection (DEL key events, the
     *    standard editor path; empty commit as a fallback when not handled);
     *  - without a selection: delete one code point before the cursor.
     */
    override fun onBackspace() {
        val conn = connection() ?: return
        deleteBackward(conn)
        refreshSuggestions()
    }

    override fun onBackspaceHold() {
        val conn = connection() ?: return
        deleteBackward(conn)
        refreshSuggestions()
    }

    /**
     * Reads the selected text. API 36 replaced getSelectedText() with
     * getSelectedText(int); older devices keep the no-argument method, so it
     * is called through reflection there.
     */
    private fun selectedTextOf(conn: InputConnection): CharSequence? = try {
        if (Build.VERSION.SDK_INT >= 36) {
            conn.getSelectedText(0)
        } else {
            // Call through the platform interface, not the (possibly non-public)
            // implementation class returned by the host application.
            val m = InputConnection::class.java.getMethod("getSelectedText")
            m.invoke(conn) as? CharSequence
        }
    } catch (_: Throwable) {
        null
    }

    private fun deleteBackward(conn: InputConnection) {
        val selection = selectedTextOf(conn)
        if (!selection.isNullOrEmpty()) {
            pendingWord = StringBuilder()
            val down = KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DEL)
            val up = KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DEL)
            val handled = try { conn.sendKeyEvent(down) } catch (_: Throwable) { false }
            try { conn.sendKeyEvent(up) } catch (_: Throwable) {}
            if (!handled) {
                // Editors that do not handle raw key events still replace the
                // selection with the committed empty string.
                try { conn.commitText("", 1) } catch (_: Throwable) {}
            }
            return
        }
        val deletedInCodePoints = try {
            conn.deleteSurroundingTextInCodePoints(1, 0)
        } catch (_: Throwable) {
            false
        }
        if (!deletedInCodePoints) {
            try { conn.deleteSurroundingText(1, 0) } catch (_: Throwable) {}
        }
        if (pendingWord.isNotEmpty()) pendingWord.deleteCharAt(pendingWord.length - 1)
    }

    override fun onEnter() {
        val conn = connection() ?: return
        val info = currentInputEditorInfo
        val action = info?.imeOptions?.and(EditorInfo.IME_MASK_ACTION) ?: EditorInfo.IME_ACTION_NONE
        val noEnterAction = info != null && (info.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        val multiline = info != null && (info.inputType and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
        if (multiline || noEnterAction || action == EditorInfo.IME_ACTION_NONE || action == EditorInfo.IME_ACTION_UNSPECIFIED) {
            conn.commitText("\n", 1)
        } else {
            if (pendingWord.isNotEmpty() && !sensitiveField) dictionary.learn(pendingWord.toString(), enFaBucket())
            conn.performEditorAction(action)
        }
    }

    override fun onCursorMove(direction: Int) {
        val code = if (direction > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        val conn = connection() ?: return
        conn.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, code))
        conn.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, code))
    }

    override fun onShiftChanged(shifted: Boolean) { /* visual state lives in the view */ }

    /**
     * Switches keyboard language through the LanguageManager. The active page is
     * kept; on the letters page the letter layout changes with the language.
     * Active voice input is cancelled so the new language starts clean.
     */
    override fun onLanguageSwitch() {
        abortActiveVoice()
        langManager.switchToNext()
        pendingWord = StringBuilder()
        keyboardView?.suggestions = emptyList()
        applyKeyboardStyle()
        keyboardView?.setLayout(resolveLayout())
    }

    override fun onModeChange(modeId: String) {
        abortActiveVoice()
        currentMode = when (modeId) {
            "num", "sym", "emoji", "numeric", "phone" -> modeId
            else -> "letters"
        }
        pendingWord = StringBuilder()
        keyboardView?.suggestions = emptyList()
        keyboardView?.setLayout(resolveLayout())
    }

    override fun onSettingsTap() {
        val i = Intent(this, SettingsActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        startActivity(i)
    }

    override fun onSuggestionTap(text: String) {
        val conn = connection() ?: return
        val before = conn.getTextBeforeCursor(32, 0)?.toString() ?: ""
        val word = TextCore.currentWordPrefix(before)
        if (word.isNotEmpty()) conn.deleteSurroundingText(word.length, 0)
        conn.commitText(text, 1)
        pendingWord = StringBuilder()
        keyboardView?.suggestions = emptyList()
    }

    override fun onVoiceUndo() {
        val conn = connection() ?: return
        if (voiceInserted > 0) {
            conn.deleteSurroundingText(voiceInserted, 0)
            voiceInserted = 0
            keyboardView?.voiceUndoAvailable = false
        }
    }

    override fun onMicTap() {
        if (sensitiveField) {
            toast(getString(R.string.voice_not_available))
            return
        }
        // Speech language is always the active keyboard language.
        val lang = langManager.speechLanguage()
        val supported = Languages.supportsVoice(lang) || hasImportedVoicePack(lang)
        if (voice.isActive) {
            // Tap again: stop recording and run the final pass.
            voice.stop()
            return
        }
        if (!supported) {
            toast(getString(R.string.voice_lang_unsupported, Languages.find(lang)?.nativeName ?: lang))
            return
        }
        if (!voice.hasPermission()) {
            toast(getString(R.string.voice_mic_permission))
            val i = Intent(this, OnboardingActivity::class.java)
                .putExtra(OnboardingActivity.EXTRA_REQUEST_MIC, true)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(i)
            return
        }
        val v = keyboardView
        // New session: reset undo scope for this utterance.
        voiceInserted = 0
        v?.voicePartial = null
        v?.voiceUndoAvailable = false
        v?.voiceStatus = null
        voice.start(lang)
    }

    // ---------- Clipboard ----------

    /**
     * Reads the system clipboard through the normal IME path when the keyboard
     * appears or the clipboard panel opens. Never reads in private fields and
     * never stores clips marked sensitive or pure verification codes.
     */
    private fun captureClipboard() {
        if (sensitiveField) return
        try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            val clip = cm.primaryClip ?: return
            val desc = clip.description ?: return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val extra = desc.extras
                if (extra != null && extra.getBoolean(ClipDescription.EXTRA_IS_SENSITIVE, false)) return
            }
            val label = desc.label?.toString()?.lowercase().orEmpty()
            if (label.contains("password") || label.contains("رمز") || label.contains("otp")) return
            val plain = desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) ||
                desc.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML)
            if (!plain || clip.itemCount <= 0) return
            val text = clip.getItemAt(0)?.coerceToText(this)?.toString() ?: return
            if (text.isBlank()) return
            clipboard.add(text)
        } catch (_: Throwable) {
            // Clipboard not readable right now: ignore.
        }
    }

    private fun refreshClipboard() {
        keyboardView?.clipboardItems = clipboard.items()
    }

    override fun onClipboardRequested() {
        captureClipboard()
        refreshClipboard()
    }

    override fun onClipboardPaste(text: String) {
        val conn = connection() ?: return
        conn.commitText(text, 1)
        pendingWord = StringBuilder()
        refreshSuggestions()
    }

    override fun onClipboardPin(id: Long) {
        clipboard.togglePin(id)
        refreshClipboard()
    }

    override fun onClipboardDelete(id: Long) {
        clipboard.delete(id)
        refreshClipboard()
    }

    override fun onClipboardClear() {
        clipboard.clearAll()
        refreshClipboard()
    }

    private fun refreshSuggestions() {
        val v = keyboardView ?: return
        if (sensitiveField || currentMode != "letters") {
            v.suggestions = emptyList()
            return
        }
        val lang = currentLanguage()
        if (lang != "en" && lang != "fa") {
            // Other languages have no bundled word list yet.
            v.suggestions = emptyList()
            return
        }
        val before = connection()?.getTextBeforeCursor(24, 0)?.toString() ?: ""
        val word = TextCore.currentWordPrefix(before)
        v.suggestions = if (word.isEmpty()) emptyList() else dictionary.suggestions(word, lang)
    }

    // ---------- Voice callbacks (main thread) ----------

    private fun insertVoiceText(text: String) {
        val conn = connection() ?: return
        var out = text.trim()
        if (out.isEmpty()) return
        val before = conn.getTextBeforeCursor(1, 0)?.toString() ?: ""
        if (before.isNotEmpty() && !before[0].isWhitespace() && voiceInserted > 0) out = " $out"
        conn.commitText(out, 1)
        voiceInserted += out.length
    }

    override fun onVoiceState(state: VoiceEngine.VoiceState) {
        val v = keyboardView ?: return
        v.voiceState = state
        v.voiceStatus = when (state) {
            VoiceEngine.VoiceState.LISTENING -> getString(R.string.voice_listening)
            VoiceEngine.VoiceState.PROCESSING -> getString(R.string.voice_processing)
            else -> null
        }
        if (state != VoiceEngine.VoiceState.LISTENING) v.voicePartial = null
        if (state == VoiceEngine.VoiceState.IDLE || state == VoiceEngine.VoiceState.SUCCESS) {
            applyKeyboardStyle()
        }
    }

    override fun onVoicePartial(text: String) {
        keyboardView?.voicePartial = text
    }

    override fun onVoiceCommit(text: String) {
        insertVoiceText(text)
    }

    override fun onVoiceReplace(text: String) {
        val conn = connection() ?: return
        if (voiceInserted > 0) {
            conn.deleteSurroundingText(voiceInserted, 0)
            voiceInserted = 0
        }
        insertVoiceText(text)
    }

    override fun onVoiceError(message: String) {
        val v = keyboardView
        v?.voiceStatus = message
        v?.voicePartial = null
        toast(getString(R.string.voice_error_generic) + ": " + message)
    }

    override fun onVoiceEnd(cancelled: Boolean) {
        val conn = connection()
        if (cancelled) {
            if (conn != null && voiceInserted > 0) conn.deleteSurroundingText(voiceInserted, 0)
            voiceInserted = 0
            keyboardView?.voicePartial = null
            keyboardView?.voiceStatus = null
            keyboardView?.voiceUndoAvailable = false
        } else {
            val v = keyboardView
            v?.voicePartial = null
            v?.voiceStatus = null
            v?.voiceUndoAvailable = voiceInserted > 0
        }
        refreshSuggestions()
    }
}
