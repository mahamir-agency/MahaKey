package com.mahamir.mahakey.clipboard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClipRulesTest {

    @Test
    fun otpLikeCodesAreRejected() {
        assertTrue(ClipRules.looksSensitive("1234"))
        assertTrue(ClipRules.looksSensitive(" 123456 "))
        assertTrue(ClipRules.looksSensitive("12345678"))
        assertFalse(ClipRules.looksSensitive("123456789"))
        assertFalse(ClipRules.looksSensitive("123"))
        assertNull(ClipRules.normalize("482913"))
    }

    @Test
    fun blankAndLongTextHandling() {
        assertNull(ClipRules.normalize(""))
        assertNull(ClipRules.normalize("   \n "))
        val long = "a".repeat(ClipRules.MAX_TEXT_LENGTH + 500)
        val stored = ClipRules.normalize(long)
        assertNotNull(stored)
        assertEquals(ClipRules.MAX_TEXT_LENGTH, stored!!.length)
        assertEquals("hello", ClipRules.normalize("hello"))
    }

    @Test
    fun sortingPutsPinnedFirstThenNewest() {
        val items = listOf(
            ClipItem(1, "old", 100, false),
            ClipItem(2, "pinned-old", 50, true),
            ClipItem(3, "new", 300, false),
            ClipItem(4, "pinned-new", 200, true)
        )
        val sorted = ClipRules.sorted(items)
        assertEquals(listOf(4L, 2L, 3L, 1L), sorted.map { it.id })
    }

    @Test
    fun unpinnedHistoryIsBoundedAndPinnedItemsAreKept() {
        val items = ArrayList<ClipItem>()
        for (i in 0 until 50) items.add(ClipItem(i.toLong(), "item $i", i.toLong(), false))
        items.add(ClipItem(100, "pinned", 1, true))
        val limited = ClipRules.limited(items)
        assertTrue(limited.any { it.id == 100L && it.pinned })
        assertEquals(1 + ClipRules.MAX_UNPINNED, limited.size)
        assertEquals("item 49", limited[1].text)
    }
}
