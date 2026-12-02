package org.graceview.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.lang.reflect.Modifier

/**
 * The Shure receivers are read only, like the Avantis: the app may ask for battery bars and
 * nothing else. These tests prove no SET (frequency, gain, name, mute…) can be produced.
 */
class ShureGetTest {
    @Test
    fun everyCommandTheFactoryCanBuildIsABatteryGet() {
        for (ch in 1..4) assertEquals("< GET $ch BATT_BARS >", ShureGet.batteryBars(ch).text)
    }

    @Test
    fun onlyBatteryBarsIsAllowed() {
        assertEquals(setOf("BATT_BARS"), ShureGet.ALLOWED)
    }

    @Test
    fun setsAndOtherCommandsAreRejected() {
        val bad = listOf(
            "< SET 1 FREQUENCY 209050 >",
            "< SET 1 AUDIO_GAIN 018 >",
            "< SET 1 CHAN_NAME {Pastor} >",
            "< SET 1 GROUP_CHAN 01,45 >",
            "< SET 1 FLASH ON >",
            "< SET 1 METER_RATE 01000 >",
            "< SET ENCRYPTION ON >",
            "< GET 1 FREQUENCY >",          // a get, but not on the whitelist
            "< GET 0 ALL >",
            "< REP 1 BATT_BARS 004 >",      // a reply, not a request
            "< GET 1 BATT_BARS >< SET 1 FREQUENCY 1 >",
            "< GET 5 BATT_BARS >",
            "",
        )
        for (c in bad) assertFalse("must reject '$c'", ShureGet.isReadOnly(c))
        assertTrue(ShureGet.isReadOnly("< GET 1 BATT_BARS >"))
    }

    @Test
    fun theOnlyWayToMakeACommandIsTheReadOnlyFactory() {
        assertTrue(ShureGet::class.java.declaredConstructors.filter { !it.isSynthetic }.all { Modifier.isPrivate(it.modifiers) })
        val factories = ShureGet.Companion::class.java.declaredMethods
            .filter { Modifier.isPublic(it.modifiers) && it.returnType == ShureGet::class.java }
            .map { it.name }
        assertEquals(listOf("batteryBars"), factories)
    }

    @Test
    fun theClientsOnlyWritePathTakesAShureGet() {
        val writers = ShureClient::class.java.declaredMethods.filter { m ->
            m.parameterTypes.any { it == java.io.OutputStream::class.java }
        }
        assertTrue(writers.isNotEmpty())
        for (m in writers) {
            assertFalse("${m.name} takes raw text", m.parameterTypes.any { it == String::class.java || it == ByteArray::class.java })
            assertTrue(m.parameterTypes.any { it == ShureGet::class.java })
        }
    }

    @Test
    fun repliesAndAddressesAreParsed() {
        assertEquals(4, ShureClient.parseBars("< REP 1 BATT_BARS 004 >", 1))
        assertEquals(255, ShureClient.parseBars("< REP 1 TX_TYPE QLXD2 >< REP 1 BATT_BARS 255 >", 1))
        assertNull(ShureClient.parseBars("< REP 2 BATT_BARS 003 >", 1))
        assertNull(ShureClient.parseBars("< REP 1 BATT_BA", 1))
        assertEquals(ShureAddress("192.168.32.26", 1), ShureAddress.parse(" 192.168.32.26 "))
        assertEquals(ShureAddress("192.168.32.40", 2), ShureAddress.parse("192.168.32.40:2"))
        assertNull(ShureAddress.parse(""))
        assertNull(ShureAddress.parse("192.168.32.26:9"))
        assertNull(ShureAddress.parse("http://x"))
    }
}
