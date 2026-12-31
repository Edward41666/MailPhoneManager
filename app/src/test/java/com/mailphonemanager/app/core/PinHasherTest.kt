package com.mailphonemanager.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    @Test
    fun verifiesMatchingPin() {
        val record = PinHasher.encode("4821".toCharArray())
        assertTrue(PinHasher.verify("4821".toCharArray(), record))
        assertFalse(PinHasher.verify("4822".toCharArray(), record))
    }

    @Test
    fun usesRandomSaltPerRecord() {
        val a = PinHasher.encode("123456".toCharArray())
        val b = PinHasher.encode("123456".toCharArray())
        assertNotEquals(a, b)
        assertTrue(PinHasher.verify("123456".toCharArray(), a))
        assertTrue(PinHasher.verify("123456".toCharArray(), b))
    }

    @Test
    fun rejectsMalformedRecord() {
        assertFalse(PinHasher.verify("1234".toCharArray(), "lixo"))
        assertFalse(PinHasher.verify("1234".toCharArray(), ""))
        assertFalse(PinHasher.verify("1234".toCharArray(), "YWJj:ZGVm"))
    }
}
