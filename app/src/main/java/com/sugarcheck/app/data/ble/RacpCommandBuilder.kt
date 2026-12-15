package com.sugarcheck.app.data.ble

sealed class RacpResponse {
    data class Complete(val isSuccess: Boolean, val noRecordsFound: Boolean, val rawStatus: Int) : RacpResponse()
    data class NumberOfRecords(val count: Int) : RacpResponse()
}

/**
 * Builds and parses Bluetooth SIG Record Access Control Point (0x2A52) packets.
 */
object RacpCommandBuilder {
    private const val OPCODE_REPORT_STORED_RECORDS: Byte = 0x01
    private const val OPCODE_NUMBER_OF_STORED_RECORDS_RESPONSE: Byte = 0x05
    private const val OPCODE_RESPONSE_CODE: Byte = 0x06

    private const val OPERATOR_ALL_RECORDS: Byte = 0x01
    private const val OPERATOR_GREATER_OR_EQUAL: Byte = 0x03
    private const val FILTER_SEQUENCE_NUMBER: Byte = 0x01

    const val RESPONSE_SUCCESS = 0x01
    const val RESPONSE_NO_RECORDS_FOUND = 0x06

    fun reportAllRecords(): ByteArray =
        byteArrayOf(OPCODE_REPORT_STORED_RECORDS, OPERATOR_ALL_RECORDS)

    fun reportRecordsFromSequence(minSequenceInclusive: Int): ByteArray {
        val seq = minSequenceInclusive.coerceAtLeast(0)
        return byteArrayOf(
            OPCODE_REPORT_STORED_RECORDS,
            OPERATOR_GREATER_OR_EQUAL,
            FILTER_SEQUENCE_NUMBER,
            (seq and 0xFF).toByte(),
            ((seq ushr 8) and 0xFF).toByte()
        )
    }

    fun parseResponse(bytes: ByteArray): RacpResponse? {
        if (bytes.size < 4) return null
        return when (bytes[0]) {
            OPCODE_RESPONSE_CODE -> {
                val status = bytes[3].toInt() and 0xFF
                RacpResponse.Complete(
                    isSuccess = status == RESPONSE_SUCCESS || status == RESPONSE_NO_RECORDS_FOUND,
                    noRecordsFound = status == RESPONSE_NO_RECORDS_FOUND,
                    rawStatus = status
                )
            }
            OPCODE_NUMBER_OF_STORED_RECORDS_RESPONSE -> {
                val count = (bytes[2].toInt() and 0xFF) or ((bytes[3].toInt() and 0xFF) shl 8)
                RacpResponse.NumberOfRecords(count)
            }
            else -> null
        }
    }
}
