package com.mahamir.mahakey.lang

import com.mahamir.mahakey.ui.KeyCode
import com.mahamir.mahakey.ui.Layouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class KeyboardPagesTest {

    private fun charsOf(layout: com.mahamir.mahakey.ui.KeyboardLayout): Set<String> {
        val out = HashSet<String>()
        for (k in layout.flatKeys) {
            if (k.code == KeyCode.CHAR) out.add(k.output)
            out.addAll(k.alt)
        }
        return out
    }

    @Test
    fun symbolsPageHasAllRequiredCharacters() {
        val chars = charsOf(Layouts.NUMBERS)
        val required = listOf(
            "0", "1", "2", "3", "4", "5", "6", "7", "8", "9",
            ".", ",", "?", "!", ":", ";", "(", ")", "[", "]", "{", "}",
            "\"", "'", "-", "_", "/", "\\", "@", "#", "$", "%", "&", "*", "+", "="
        )
        for (c in required) {
            assertTrue("symbols page missing '$c'", c in chars)
        }
    }

    @Test
    fun extraSymbolsPageHasMathCurrencyAndProgramming() {
        val chars = charsOf(Layouts.SYMBOLS)
        for (c in listOf("×", "÷", "√", "∞", "≈", "≠", "≤", "≥", "∑", "π")) {
            assertTrue("math character missing: $c", c in chars)
        }
        for (c in listOf("$", "€", "£", "¥", "₽", "₹", "₺", "₿", "¢")) {
            assertTrue("currency character missing: $c", c in chars)
        }
        for (c in listOf("~", "|", "\\", "^", "«", "»", "¡", "¿")) {
            assertTrue("extra symbol missing: $c", c in chars)
        }
    }

    @Test
    fun numberAndPhonePadsAreComplete() {
        for (pad in listOf(Layouts.NUMERIC, Layouts.PHONE)) {
            val chars = charsOf(pad)
            for (d in 0..9) assertTrue("${pad.id} pad missing $d", d.toString() in chars)
            val codes = pad.flatKeys.map { it.code }
            assertTrue("${pad.id} needs BACKSPACE", codes.contains(KeyCode.BACKSPACE))
            assertTrue("${pad.id} needs ENTER", codes.contains(KeyCode.ENTER))
            assertTrue("${pad.id} needs ABC", codes.contains(KeyCode.ABC))
            assertTrue("${pad.id} needs LANG", codes.contains(KeyCode.LANG))
            assertEquals("${pad.id} row count", 4, pad.rows.size)
        }
        val phone = charsOf(Layouts.PHONE)
        for (c in listOf("+", "*", "#")) assertTrue("phone pad missing $c", c in phone)
    }

    @Test
    fun pagesHaveWorkingNavigationKeys() {
        val symbols = Layouts.NUMBERS.flatKeys
        assertTrue("?123 page needs a SYMBOLS key", symbols.any { it.code == KeyCode.SYMBOLS })
        assertTrue("?123 page needs ABC", symbols.any { it.code == KeyCode.ABC })
        assertTrue("?123 page needs LANG", symbols.any { it.code == KeyCode.LANG })
        assertTrue("?123 page needs SPACE", symbols.any { it.code == KeyCode.SPACE })
        assertTrue("?123 page needs ENTER", symbols.any { it.code == KeyCode.ENTER })

        val extra = Layouts.SYMBOLS.flatKeys
        assertTrue("extra page needs a NUMBERS key", extra.any { it.code == KeyCode.NUMBERS })
        assertTrue("extra page needs a NUMERIC key", extra.any { it.code == KeyCode.NUMERIC })
        assertTrue("extra page needs ABC", extra.any { it.code == KeyCode.ABC })
        assertTrue("extra page needs LANG", extra.any { it.code == KeyCode.LANG })
    }

    @Test
    fun layoutForNumericAndPhoneModes() {
        assertEquals("numeric", Languages.layoutFor("en", "numeric").id)
        assertEquals("phone", Languages.layoutFor("fa", "phone").id)
        assertEquals("num", Languages.layoutFor("fa", "num").id)
        assertEquals("sym", Languages.layoutFor("en", "sym").id)
    }

    @Test
    fun speechLanguageAlwaysFollowsKeyboardLanguage() {
        assertEquals("en", Languages.speechLanguage("en"))
        assertEquals("fa", Languages.speechLanguage("fa"))
        assertEquals("es", Languages.speechLanguage("es"))
        assertEquals("fa", Languages.speechLanguage("fa"))
        // A stale or unknown code never falls back to a different real language.
        assertEquals("en", Languages.speechLanguage("xx"))
        assertEquals("en", Languages.speechLanguage("zh"))
    }

    @Test
    fun speechIsNotSupportedForLayoutOnlyLanguages() {
        assertTrue(Languages.supportsVoice(Languages.speechLanguage("fa")))
        assertTrue(Languages.supportsVoice(Languages.speechLanguage("en")))
        assertFalse(Languages.supportsVoice(Languages.speechLanguage("es")))
    }
}
