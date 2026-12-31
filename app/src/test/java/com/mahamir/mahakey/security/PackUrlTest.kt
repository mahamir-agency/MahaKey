package com.mahamir.mahakey.security

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class PackUrlTest {

    @Test
    fun acceptsHttpsLinks() {
        assertNull(PackUrl.validate("https://example.com/packs/fa.mhkp"))
        assertNull(PackUrl.validate("  https://cdn.mahamir.com/lang/es-1.0.mhkp  "))
        assertNull(PackUrl.validate("https://example.com:8443/a/b.mhkp?x=1"))
    }

    @Test
    fun rejectsPlainHttpAndOtherSchemes() {
        assertNotNull(PackUrl.validate("http://example.com/pack.mhkp"))
        assertNotNull(PackUrl.validate("ftp://example.com/pack.mhkp"))
        assertNotNull(PackUrl.validate("file:///sdcard/pack.mhkp"))
        assertNotNull(PackUrl.validate("content://media/pack.mhkp"))
    }

    @Test
    fun rejectsBadHostsAndCredentials() {
        assertNotNull(PackUrl.validate(""))
        assertNotNull(PackUrl.validate("   "))
        assertNotNull(PackUrl.validate("https://"))
        assertNotNull(PackUrl.validate("https://localhost/pack.mhkp"))
        assertNotNull(PackUrl.validate("https://user:pass@example.com/pack.mhkp"))
        assertNotNull(PackUrl.validate("https://example.com/a b.mhkp"))
        assertNotNull(PackUrl.validate("https://exa mple.com/pack.mhkp"))
        assertNotNull(PackUrl.validate("https://.example.com/pack.mhkp"))
    }

    @Test
    fun rejectsOverlongUrls() {
        val long = "https://example.com/" + "a".repeat(PackUrl.MAX_LENGTH)
        assertNotNull(PackUrl.validate(long))
    }
}
