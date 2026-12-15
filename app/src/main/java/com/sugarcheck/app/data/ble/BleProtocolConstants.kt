package com.sugarcheck.app.data.ble

import java.util.UUID

object BleProtocolConstants {
    val GLUCOSE_SERVICE_UUID: UUID = UUID.fromString("00001808-0000-1000-8000-00805f9b34fb")
    val GLUCOSE_MEASUREMENT_UUID: UUID = UUID.fromString("00002a18-0000-1000-8000-00805f9b34fb")
    val GLUCOSE_CONTEXT_UUID: UUID = UUID.fromString("00002a34-0000-1000-8000-00805f9b34fb")
    val RACP_UUID: UUID = UUID.fromString("00002a52-0000-1000-8000-00805f9b34fb")
    val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
}
