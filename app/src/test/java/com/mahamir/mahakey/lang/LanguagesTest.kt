package com.mahamir.mahakey.lang

import com.mahamir.mahakey.ui.KeyCode
import com.mahamir.mahakey.ui.Layouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguagesTest {

    @Test
    fun tenTargetLanguagesAreListed() {
        val codes = Languages.ALL.map { it.code }
        assertEquals(
            listOf("en", "fa", "es", "zh", "hi", "ar", "fr", "pt", "ru", "ja"),
            codes
        )
        assertEquals(10, Languages.ALL.size)
    }

    @Test
    fun everyLanguageDeclaringAKeyboardHasARealLayout() {
        for (lang in Languages.ALL) {
            val layout = Layouts.languageLayout(lang.code)
            if (lang.layout) {
                assertNotNull("missing layout for ${lang.code}", layout)
                assertEquals(lang.code, layout!!.id)
                assertEquals("rtl flag mismatch for ${lang.code}", lang.rtl, layout.rtl)
            } else {
                assertNull("layout must not exist for ${lang.code}", layout)
            }
        }
    }

    @Test
    fun eightLanguagesHaveLayouts() {
        val withLayout = Languages.ALL.filter { it.layout }.map { it.code }
        assertEquals(listOf("en", "fa", "es", "hi", "ar", "fr", "pt", "ru"), withLayout)
    }

    @Test
    fun rtlIsSetForPersianAndArabicOnly() {
        val rtl = Languages.ALL.filter { it.rtl }.map { it.code }
        assertEquals(listOf("fa", "ar"), rtl)
    }

    @Test
    fun everyLetterLayoutHasLanguageKeyAndNoMicKey() {
        for (lang in Languages.ALL.filter { it.layout }) {
            val flat = Layouts.languageLayout(lang.code)!!.flatKeys
            assertTrue("${lang.code} needs a LANG key", flat.any { it.code == KeyCode.LANG })
            assertFalse("${lang.code} must not have a MIC key in the key rows", flat.any { it.code == KeyCode.MIC })
            assertTrue("${lang.code} needs a SPACE key", flat.any { it.code == KeyCode.SPACE })
            assertTrue("${lang.code} needs a BACKSPACE key", flat.any { it.code == KeyCode.BACKSPACE })
            assertTrue("${lang.code} needs an ENTER key", flat.any { it.code == KeyCode.ENTER })
        }
    }

    @Test
    fun everyLayoutHasFourRowsWithAtMostTwelveKeysPerRow() {
        val layouts = Languages.ALL.filter { it.layout }.map { Layouts.languageLayout(it.code)!! } +
            listOf(Layouts.NUMBERS, Layouts.SYMBOLS)
        for (layout in layouts) {
            assertEquals("${layout.id} row count", 4, layout.rows.size)
            for (row in layout.rows) {
                assertTrue("${layout.id} row too wide: ${row.size}", row.size <= 12)
            }
        }
    }

    @Test
    fun voiceIsClaimedOnlyForEnglishAndPersian() {
        assertTrue(Languages.supportsVoice("en"))
        assertTrue(Languages.supportsVoice("fa"))
        for (code in listOf("es", "zh", "hi", "ar", "fr", "pt", "ru", "ja")) {
            assertFalse("voice must not be claimed for $code", Languages.supportsVoice(code))
        }
    }

    @Test
    fun translationIsNotClaimedForAnyLanguage() {
        for (lang in Languages.ALL) {
            assertFalse("translation must not be claimed for ${lang.code}", lang.translation)
            assertFalse(Languages.supportsTranslation(lang.code))
        }
    }

    @Test
    fun layoutForModes() {
        assertEquals("num", Languages.layoutFor("fa", "num").id)
        assertEquals("sym", Languages.layoutFor("en", "sym").id)
        assertEquals("emoji", Languages.layoutFor("en", "emoji").id)
        assertEquals("fa", Languages.layoutFor("fa", "letters").id)
        assertEquals("hi", Languages.layoutFor("hi", "letters").id)
        // Unknown language falls back to English letters, never crashes.
        assertEquals("en", Languages.layoutFor("xx", "letters").id)
    }

    @Test
    fun nextFavoriteCyclesThroughSupportedLanguages() {
        assertEquals("fa", Languages.nextFavorite("en", listOf("en", "fa")))
        assertEquals("en", Languages.nextFavorite("fa", listOf("en", "fa")))
        assertEquals("es", Languages.nextFavorite("en", listOf("en", "es", "fa")))
        assertEquals("en", Languages.nextFavorite("fa", listOf("en", "es", "fa")))
        // Unsupported codes in favourites are skipped; current unknown starts at first.
        assertEquals("en", Languages.nextFavorite("zh", listOf("zh", "en", "fa")))
        // Empty favourites fall back to en <-> fa.
        assertEquals("fa", Languages.nextFavorite("en", emptyList()))
        assertEquals("en", Languages.nextFavorite("fa", emptyList()))
        // Single favourite stays selected.
        assertEquals("ru", Languages.nextFavorite("ru", listOf("ru")))
    }

    @Test
    fun persianAndEnglishLayoutsKeepTheirScripts() {
        val fa = Layouts.PERSIAN.flatKeys.map { it.output }.toSet()
        for (c in listOf("ض", "ص", "ق", "ف", "غ", "ع", "ه", "خ", "ح", "ج", "ش", "س", "ی", "ب", "ل", "ا", "ت", "ن", "م", "ک", "گ", "پ", "چ", "ژ")) {
            assertTrue("Persian layout lost $c", c in fa || Layouts.PERSIAN.flatKeys.any { k -> k.alt.contains(c) })
        }
        val en = Layouts.ENGLISH.flatKeys.map { it.label }.toSet()
        for (c in "qwertyuiopasdfghjklzxcvbnm") {
            assertTrue("English layout lost $c", c.toString() in en)
        }
        // Russian is Cyrillic.
        assertTrue(Layouts.RUSSIAN.flatKeys.any { it.output == "й" })
        assertTrue(Layouts.RUSSIAN.flatKeys.any { it.output == "я" })
    }
}
