package com.mailphonemanager.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneUtilsTest {
    @Test
    fun parsesBrazilianNumber() {
        val parsed = PhoneUtils.parse("(11) 91234-5678", "BR")
        assertNotNull(parsed)
        assertEquals("+5511912345678", parsed!!.e164)
        assertEquals("BR", parsed.countryIso)
        assertEquals("+55", parsed.callingCode)
        assertTrue(parsed.internationalFormat.startsWith("+55"))
    }

    @Test
    fun parsesInternationalWithPlusRegardlessOfRegion() {
        val parsed = PhoneUtils.parse("+1 415 555 2671", "BR")
        assertNotNull(parsed)
        assertEquals("+14155552671", parsed!!.e164)
        assertEquals("US", parsed.countryIso)
    }

    @Test
    fun rejectsInvalidNumber() {
        assertNull(PhoneUtils.parse("123", "BR"))
        assertNull(PhoneUtils.parse("000000", "BR"))
    }

    @Test
    fun validatesE164() {
        assertTrue(PhoneUtils.isValidE164("+5511912345678"))
        assertFalse(PhoneUtils.isValidE164("555"))
        assertFalse(PhoneUtils.isValidE164("+55 11"))
    }
}
