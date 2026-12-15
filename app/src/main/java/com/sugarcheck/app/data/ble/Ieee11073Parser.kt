package com.sugarcheck.app.data.ble

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.pow
import kotlin.math.roundToInt

data class ParsedGlucoseMeasurement(
    val sequenceNumber: Int,
    val measuredAtEpochMs: Long,
    val valueMgDl: Int,
    val contextFollows: Boolean
)

/**
 * Decodes Bluetooth SIG Glucose Measurement (0x2A18) payloads and IEEE-11073 16-bit SFLOAT values.
 */
object Ieee11073Parser {

    fun parseGlucoseMeasurement(
        bytes: ByteArray,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): ParsedGlucoseMeasurement? {
        if (bytes.size < 10) return null

        val flags = bytes[0].toInt() and 0xFF
        val timeOffsetPresent = (flags and 0x01) != 0
        val concentrationPresent = (flags and 0x02) != 0
        val isMmolPerLiter = (flags and 0x04) != 0
        val contextFollows = (flags and 0x10) != 0

        val sequenceNumber = readUInt16Le(bytes, 1)
        val year = readUInt16Le(bytes, 3)
        val month = bytes[5].toInt() and 0xFF
        val day = bytes[6].toInt() and 0xFF
        val hour = bytes[7].toInt() and 0xFF
        val minute = bytes[8].toInt() and 0xFF
        val second = bytes[9].toInt() and 0xFF

        if (year < 2000 || month !in 1..12 || day !in 1..31) return null

        var cursor = 10
        val timeOffsetMinutes = if (timeOffsetPresent) {
            if (bytes.size < cursor + 2) return null
            readSInt16Le(bytes, cursor).also { cursor += 2 }
        } else {
            0
        }

        if (!concentrationPresent || bytes.size < cursor + 3) return null
        val rawSfloat = readUInt16Le(bytes, cursor)
        val concentration = decodeSfloat(rawSfloat) ?: return null
        // Convert kg/L (unit=0) or mol/L (unit=1) to mg/dL
        val mgDlDouble = if (isMmolPerLiter) {
            concentration * 18_018.0
        } else {
            concentration * 100_000.0
        }
        val valueMgDl = mgDlDouble.roundToInt()
        if (valueMgDl <= 0 || valueMgDl > 1500) return null

        val baseZdt = ZonedDateTime.of(year, month, day, hour, minute, second, 0, zoneId)
        val measuredAt = baseZdt.plusMinutes(timeOffsetMinutes.toLong()).toInstant().toEpochMilli()

        return ParsedGlucoseMeasurement(
            sequenceNumber = sequenceNumber,
            measuredAtEpochMs = measuredAt,
            valueMgDl = valueMgDl,
            contextFollows = contextFollows
        )
    }

    /**
     * IEEE-11073 16-bit SFLOAT: 4-bit signed exponent (bits 15..12) + 12-bit signed mantissa (bits 11..0).
     */
    fun decodeSfloat(raw: Int): Double? {
        val masked = raw and 0xFFFF
        // Reserved special values in IEEE-11073
        if (masked == 0x07FF || masked == 0x0800 || masked == 0x07FE || masked == 0x0802 || masked == 0x0801) {
            return null
        }
        var mantissa = masked and 0x0FFF
        if ((mantissa and 0x0800) != 0) {
            mantissa = mantissa or -0x1000 // Sign-extend 12-bit signed integer
        }
        var exponent = (masked ushr 12) and 0x0F
        if ((exponent and 0x08) != 0) {
            exponent = exponent or -0x10 // Sign-extend 4-bit signed integer
        }
        return mantissa * 10.0.pow(exponent.toDouble())
    }

    private fun readUInt16Le(bytes: ByteArray, offset: Int): Int {
        return (bytes[offset].toInt() and 0xFF) or ((bytes[offset + 1].toInt() and 0xFF) shl 8)
    }

    private fun readSInt16Le(bytes: ByteArray, offset: Int): Int {
        val unsigned = readUInt16Le(bytes, offset)
        return if ((unsigned and 0x8000) != 0) unsigned or -0x10000 else unsigned
    }
}
