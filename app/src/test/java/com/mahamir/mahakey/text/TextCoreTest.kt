package com.mahamir.mahakey.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TextCoreTest {
    @Test fun currentWordPrefixFindsLastWord() {
        assertEquals("hel", TextCore.currentWordPrefix("hello hel"))
        assertEquals("", TextCore.currentWordPrefix("hello "))
        assertEquals("سلام", TextCore.currentWordPrefix("خوبی سلام"))
        assertEquals("می\u200Cروم", TextCore.currentWordPrefix("می\u200Cروم"))
    }

    @Test fun editDistanceWorks() {
        assertEquals(0, TextCore.editDistance("سلام", "سلام"))
        assertEquals(1, TextCore.editDistance("سلام", "سلم"))
        assertEquals(1, TextCore.editDistance("كتاب", "کتاب"))
        assertEquals(1, TextCore.editDistance("hello", "helo", 2))
        assertEquals(3, TextCore.editDistance("abc", "xyz", 2)) // capped at limit + 1
        assertEquals(3, TextCore.editDistance("hello", "world", 2)) // capped at limit + 1
    }

    @Test fun suggestionsArePrefixMatched() {
        val words = listOf("سلام", "سلامت", "سلمانی", "کتاب")
        assertEquals(listOf("سلام", "سلامت"), TextCore.suggest(words, "سل", 3).filter { it != "سلمانی" })
        // Arabic yeh input must still match Persian words
        val fa = listOf("یاد", "یار", "کار")
        assertEquals(listOf("یاد", "یار"), TextCore.suggest(fa, "يا", 3))
        assertEquals(emptyList<String>(), TextCore.suggest(words, "", 3))
    }

    @Test fun correctFindsSingleEditMatch() {
        val words = listOf("keyboard", "keyboards", "message")
        assertEquals("keyboard", TextCore.correct(words, "keybord"))
        assertNull(TextCore.correct(words, "keyboard"))
        assertNull(TextCore.correct(words, "zzzzzz"))
    }
}
