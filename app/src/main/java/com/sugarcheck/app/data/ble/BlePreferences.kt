package com.sugarcheck.app.data.ble

import android.content.Context

data class PairedMeterInfo(
    val address: String,
    val name: String,
    val lastSequenceNumber: Int,
    val lastSyncEpochMs: Long?
)

class BlePreferences(context: Context) {
    private val prefs = context.getSharedPreferences("sugar_check_ble_prefs", Context.MODE_PRIVATE)

    fun getPairedMeter(): PairedMeterInfo? {
        val address = prefs.getString(KEY_METER_ADDRESS, null) ?: return null
        val name = prefs.getString(KEY_METER_NAME, "Accu-Chek Guide") ?: "Accu-Chek Guide"
        val lastSeq = prefs.getInt(KEY_LAST_SEQ, -1)
        val lastSync = prefs.getLong(KEY_LAST_SYNC, -1L).takeIf { it > 0L }
        return PairedMeterInfo(
            address = address,
            name = name,
            lastSequenceNumber = lastSeq,
            lastSyncEpochMs = lastSync
        )
    }

    fun savePairedMeter(address: String, name: String) {
        prefs.edit()
            .putString(KEY_METER_ADDRESS, address)
            .putString(KEY_METER_NAME, name)
            .apply()
    }

    fun updateSyncProgress(lastSequenceNumber: Int, syncEpochMs: Long) {
        val current = prefs.getInt(KEY_LAST_SEQ, -1)
        val nextSeq = maxOf(current, lastSequenceNumber)
        prefs.edit()
            .putInt(KEY_LAST_SEQ, nextSeq)
            .putLong(KEY_LAST_SYNC, syncEpochMs)
            .apply()
    }

    fun clearPairedMeter() {
        prefs.edit()
            .remove(KEY_METER_ADDRESS)
            .remove(KEY_METER_NAME)
            .remove(KEY_LAST_SEQ)
            .remove(KEY_LAST_SYNC)
            .apply()
    }

    companion object {
        private const val KEY_METER_ADDRESS = "meter_address"
        private const val KEY_METER_NAME = "meter_name"
        private const val KEY_LAST_SEQ = "last_seq"
        private const val KEY_LAST_SYNC = "last_sync_ms"
    }
}
