package com.sugarcheck.app.data.ble

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class BleProtocolParserTest {

    @Test
    fun decodeSfloat_handlesKgPerLiterExponentAndSpecialValues() {
        // 114 * 10^-5 kg/L -> exponent = -5 (0xB in 4-bit two's complement), mantissa = 114 (0x072)
        val raw114 = 0xB072
        val decoded = Ieee11073Parser.decodeSfloat(raw114)!!
        assertEquals(0.00114, decoded, 1e-8)

        // NaN (0x07FF) & NRes (0x0800) must return null
        assertNull(Ieee11073Parser.decodeSfloat(0x07FF))
        assertNull(Ieee11073Parser.decodeSfloat(0x0800))
    }

    @Test
    fun parseGlucoseMeasurement_decodesKgPerLiterAndTimeOffsetCorrectly() {
        // Flags: timeOffsetPresent (0x01) + concentrationPresent (0x02) + unit=kg/L (0x00) = 0x03
        // Seq = 42 (0x2A, 0x00)
        // Base time = 2026-12-14 08:15:00 (year 2026 = 0x07EA -> EA, 07)
        // Time offset = -360 min (0xFE98 -> 98, FE)
        // Concentration = 114 mg/dL (0xB072 -> 72, B0), type/location = 0x11
        val payload = byteArrayOf(
            0x03,
            0x2A, 0x00,
            0xEA.toByte(), 0x07, 12, 14, 8, 15, 0,
            0x98.toByte(), 0xFE.toByte(),
            0x72, 0xB0.toByte(), 0x11
        )
        val zone = ZoneId.of("America/Mexico_City")
        val parsed = Ieee11073Parser.parseGlucoseMeasurement(payload, zone)
        assertNotNull(parsed)
        assertEquals(42, parsed!!.sequenceNumber)
        assertEquals(114, parsed.valueMgDl)

        val expectedEpoch = ZonedDateTime.of(2026, 12, 14, 8, 15, 0, 0, zone)
            .minusMinutes(360)
            .toInstant()
            .toEpochMilli()
        assertEquals(expectedEpoch, parsed.measuredAtEpochMs)
    }

    @Test
    fun parseGlucoseMeasurement_decodesMmolPerLiter() {
        // Flags: concentrationPresent (0x02) + mmol/L (0x04) = 0x06
        // 6.0 mmol/L = 60 * 10^-4 mol/L -> exp = -4 (0xC), mantissa = 60 (0x03C) -> 0xC03C
        // 0.006 * 18018 = 108.108 -> 108 mg/dL
        val payload = byteArrayOf(
            0x06,
            0x05, 0x00,
            0xEA.toByte(), 0x07, 12, 14, 10, 0, 0,
            0x3C, 0xC0.toByte(), 0x11
        )
        val parsed = Ieee11073Parser.parseGlucoseMeasurement(payload, ZoneId.of("UTC"))
        assertNotNull(parsed)
        assertEquals(5, parsed!!.sequenceNumber)
        assertEquals(108, parsed.valueMgDl)
    }

    @Test
    fun racpBuilder_buildsAndParsesCommandsCorrectly() {
        assertArrayEquals(byteArrayOf(0x01, 0x01), RacpCommandBuilder.reportAllRecords())
        assertArrayEquals(
            byteArrayOf(0x01, 0x03, 0x01, 0x2B, 0x00),
            RacpCommandBuilder.reportRecordsFromSequence(43)
        )

        val ok = RacpCommandBuilder.parseResponse(byteArrayOf(0x06, 0x00, 0x01, 0x01)) as RacpResponse.Complete
        assertTrue(ok.isSuccess)
        assertEquals(false, ok.noRecordsFound)

        val noRecords = RacpCommandBuilder.parseResponse(byteArrayOf(0x06, 0x00, 0x01, 0x06)) as RacpResponse.Complete
        assertTrue(noRecords.isSuccess)
        assertTrue(noRecords.noRecordsFound)
    }
}
