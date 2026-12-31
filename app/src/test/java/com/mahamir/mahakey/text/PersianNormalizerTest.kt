package com.mahamir.mahakey.text

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianNormalizerTest {
    @Test fun arabicYehAndKafAreConverted() {
        assertEquals("کتاب من", PersianNormalizer.normalize("كتاب من"))
        assertEquals("یکی", PersianNormalizer.normalize("يكي"))
        assertEquals("مدرسه", PersianNormalizer.normalize("مدرسة"))
    }

    @Test fun tatweelIsRemoved() {
        assertEquals("سلام", PersianNormalizer.normalize("ســـلام"))
    }

    @Test fun punctuationSpacingIsFixed() {
        assertEquals("سلام، خوبی؟", PersianNormalizer.normalize("سلام ، خوبی ؟"))
        assertEquals("سلام. حال شما؟", PersianNormalizer.normalize("سلام .حال شما؟"))
    }

    @Test fun zwnjSpacesAreRemoved() {
        assertEquals("می\u200Cروم", PersianNormalizer.normalize("می \u200C روم"))
    }

    @Test fun digitsAreConverted() {
        assertEquals("۰۱۲۳", PersianNormalizer.normalize("٠123", persianDigits = true))
        assertEquals("0123", PersianNormalizer.toLatinDigits("۰۱23"))
    }

    @Test fun englishTextIsUnchanged() {
        assertEquals("Hello, world!", PersianNormalizer.normalize("Hello, world!"))
        assertFalse(PersianNormalizer.hasPersian("Hello"))
        assertTrue(PersianNormalizer.hasPersian("سلام"))
    }

    @Test fun halfSpaceIsAppliedToPrefixesAndPlurals() {
        assertEquals("می\u200Cروم", PersianNormalizer.applyHalfSpaces("می روم"))
        assertEquals("نمی\u200Cدانم", PersianNormalizer.applyHalfSpaces("نمی دانم"))
        assertEquals("کتاب\u200Cها", PersianNormalizer.applyHalfSpaces("کتاب ها"))
        assertEquals("Short stays short", PersianNormalizer.applyHalfSpaces("Short stays short"))
    }

    @Test fun multipleSpacesCollapse() {
        assertEquals("سلام دنیا", PersianNormalizer.normalize("سلام   دنیا"))
    }
}
