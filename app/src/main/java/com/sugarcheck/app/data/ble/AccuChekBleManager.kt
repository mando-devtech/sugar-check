package com.sugarcheck.app.data.ble

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Log
import androidx.core.content.ContextCompat
import com.sugarcheck.app.data.repository.SugarCheckRepository
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import java.util.UUID

data class DiscoveredBleDevice(
    val name: String,
    val address: String,
    val rssi: Int,
    val isAlreadyBonded: Boolean = false
)

sealed class BleSyncResult {
    data class Success(val totalReceived: Int, val newlySaved: Int) : BleSyncResult()
    data class PartialPaired(val message: String) : BleSyncResult()
    data class Error(val message: String) : BleSyncResult()
}

/**
 * Manages pairing (6-digit PIN bonding), sequential GATT operations (0x2A18, 0x2A34, 0x2A52),
 * RACP downloads, and passive background scanning for Accu-Chek Guide (0x1808).
 */
class AccuChekBleManager(
    private val context: Context,
    private val blePreferences: BlePreferences,
    private val repository: SugarCheckRepository
) {
    private val bluetoothManager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager.adapter
    private val syncMutex = Mutex()

    fun isBluetoothEnabled(): Boolean = bluetoothAdapter?.isEnabled == true

    fun hasBlePermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        }
    }

    @SuppressLint("MissingPermission")
    fun getBondedMeters(): List<DiscoveredBleDevice> {
        val adapter = bluetoothAdapter ?: return emptyList()
        if (!hasBlePermissions()) return emptyList()
        return adapter.bondedDevices
            .orEmpty()
            .filter { dev ->
                val name = dev.name.orEmpty().lowercase()
                val hasGlucoseUuid = dev.uuids?.any { it.uuid == BleProtocolConstants.GLUCOSE_SERVICE_UUID } == true
                hasGlucoseUuid || name.contains("accu") || name.contains("guide") || name.contains("meter")
            }
            .map { dev ->
                DiscoveredBleDevice(
                    name = dev.name ?: "Medidor vinculado",
                    address = dev.address,
                    rssi = 0,
                    isAlreadyBonded = true
                )
            }
    }

    @SuppressLint("MissingPermission")
    fun scanForGlucoseMeters(): Flow<List<DiscoveredBleDevice>> = callbackFlow {
        val adapter = bluetoothAdapter
        if (adapter == null || !adapter.isEnabled || !hasBlePermissions()) {
            trySend(emptyList())
            close()
            return@callbackFlow
        }

        val scanner = adapter.bluetoothLeScanner
        val found = linkedMapOf<String, DiscoveredBleDevice>()
        // Include already-bonded Accu-Chek devices first so user can re-attach easily
        getBondedMeters().forEach { bonded ->
            found[bonded.address] = bonded
        }
        if (found.isNotEmpty()) {
            trySend(found.values.toList())
        }

        val filters = listOf(
            ScanFilter.Builder()
                .setServiceUuid(ParcelUuid(BleProtocolConstants.GLUCOSE_SERVICE_UUID))
                .build()
        )
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                val device = result.device ?: return
                val name = device.name ?: result.scanRecord?.deviceName ?: "Medidor BLE"
                found[device.address] = DiscoveredBleDevice(
                    name = name,
                    address = device.address,
                    rssi = result.rssi,
                    isAlreadyBonded = device.bondState == BluetoothDevice.BOND_BONDED
                )
                trySend(found.values.sortedByDescending { it.rssi })
            }

            override fun onScanFailed(errorCode: Int) {
                Log.e(TAG, "onScanFailed errorCode=$errorCode")
                close(IllegalStateException("Error al escanear BLE ($errorCode)"))
            }
        }

        scanner?.startScan(filters, settings, callback)
        awaitClose {
            runCatching { scanner?.stopScan(callback) }
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun pairAndSync(address: String, displayName: String): BleSyncResult {
        val firstAttempt = connectAndSync(
            address = address,
            displayName = displayName,
            isInitialPair = true,
            saveMeterOnBond = true
        )
        if (firstAttempt is BleSyncResult.Success) {
            registerPassiveBackgroundScan()
            return firstAttempt
        }

        // Accu-Chek Guide frequently closes its pairing GATT session right after BOND_BONDED.
        // If the bond succeeded and meter was saved, wait briefly and retry RACP on a clean GATT connection.
        if (blePreferences.getPairedMeter()?.address == address) {
            registerPassiveBackgroundScan()
            delay(800L)
            val retry = connectAndSync(
                address = address,
                displayName = displayName,
                isInitialPair = true,
                saveMeterOnBond = true
            )
            if (retry is BleSyncResult.Success) {
                return retry
            }
            return BleSyncResult.PartialPaired(
                "Medidor emparejado y guardado. Si aún no descargó lecturas, toca 'Sincronizar ahora' mientras el medidor está encendido."
            )
        }
        return firstAttempt
    }

    suspend fun syncPairedMeter(): BleSyncResult {
        val paired = blePreferences.getPairedMeter()
            ?: return BleSyncResult.Error("No hay glucómetro emparejado.")
        return connectAndSync(
            address = paired.address,
            displayName = paired.name,
            isInitialPair = false,
            saveMeterOnBond = false
        )
    }

    @SuppressLint("MissingPermission")
    fun registerPassiveBackgroundScan() {
        val paired = blePreferences.getPairedMeter() ?: return
        val adapter = bluetoothAdapter ?: return
        if (!adapter.isEnabled || !hasBlePermissions()) return

        val scanner = adapter.bluetoothLeScanner ?: return
        val filter = ScanFilter.Builder()
            .setDeviceAddress(paired.address)
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_POWER)
            .build()
        Log.d(TAG, "Registering passive BLE scan for ${paired.address}")
        scanner.startScan(listOf(filter), settings, passiveScanPendingIntent())
    }

    @SuppressLint("MissingPermission")
    fun stopPassiveBackgroundScan() {
        val adapter = bluetoothAdapter ?: return
        if (!hasBlePermissions()) return
        runCatching { adapter.bluetoothLeScanner?.stopScan(passiveScanPendingIntent()) }
    }

    private fun passiveScanPendingIntent(): PendingIntent {
        val intent = Intent(context, BleScanReceiver::class.java).apply {
            action = BleScanReceiver.ACTION_BLE_DEVICE_FOUND
        }
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, 1001, intent, flags)
    }

    @SuppressLint("MissingPermission")
    private suspend fun connectAndSync(
        address: String,
        displayName: String,
        isInitialPair: Boolean,
        saveMeterOnBond: Boolean
    ): BleSyncResult = syncMutex.withLock {
        val adapter = bluetoothAdapter ?: return BleSyncResult.Error("Bluetooth no disponible.")
        if (!adapter.isEnabled) return BleSyncResult.Error("Activa Bluetooth para sincronizar.")
        if (!hasBlePermissions()) return BleSyncResult.Error("Faltan permisos Bluetooth.")

        val device = runCatching { adapter.getRemoteDevice(address) }.getOrNull()
            ?: return BleSyncResult.Error("Dirección Bluetooth inválida.")

        var gatt: BluetoothGatt? = null
        try {
            val connectedDeferred = CompletableDeferred<Unit>()
            val servicesDeferred = CompletableDeferred<Unit>()
            val descriptorDeferred = mutableMapOf<UUID, CompletableDeferred<Boolean>>()
            val racpCompleteDeferred = CompletableDeferred<RacpResponse.Complete>()
            val collected = mutableListOf<ParsedGlucoseMeasurement>()

            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
                    Log.d(TAG, "onConnectionStateChange status=$status newState=$newState")
                    if (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_CONNECTED) {
                        val msg = "Conexión BLE cerrada (status=$status)"
                        if (!connectedDeferred.isCompleted) connectedDeferred.completeExceptionally(IllegalStateException(msg))
                        if (!racpCompleteDeferred.isCompleted) racpCompleteDeferred.completeExceptionally(IllegalStateException(msg))
                        return
                    }
                    if (newState == BluetoothProfile.STATE_CONNECTED && !connectedDeferred.isCompleted) {
                        connectedDeferred.complete(Unit)
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED && !racpCompleteDeferred.isCompleted) {
                        racpCompleteDeferred.completeExceptionally(IllegalStateException("El medidor se desconectó."))
                    }
                }

                override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
                    Log.d(TAG, "onServicesDiscovered status=$status")
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        servicesDeferred.complete(Unit)
                    } else {
                        servicesDeferred.completeExceptionally(IllegalStateException("Fallo discoverServices ($status)"))
                    }
                }

                override fun onDescriptorWrite(g: BluetoothGatt, descriptor: BluetoothGattDescriptor, status: Int) {
                    val charUuid = descriptor.characteristic?.uuid ?: return
                    Log.d(TAG, "onDescriptorWrite uuid=$charUuid status=$status")
                    descriptorDeferred.remove(charUuid)?.complete(status == BluetoothGatt.GATT_SUCCESS)
                }

                override fun onCharacteristicWrite(
                    g: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    status: Int
                ) {
                    Log.d(TAG, "onCharacteristicWrite uuid=${characteristic.uuid} status=$status")
                    if (status != BluetoothGatt.GATT_SUCCESS && !racpCompleteDeferred.isCompleted) {
                        racpCompleteDeferred.completeExceptionally(
                            IllegalStateException("Error al escribir RACP (status=$status)")
                        )
                    }
                }

                override fun onCharacteristicChanged(
                    g: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray
                ) {
                    handleCharacteristicPacket(characteristic.uuid, value, collected, racpCompleteDeferred)
                }

                @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
                override fun onCharacteristicChanged(g: BluetoothGatt, characteristic: BluetoothGattCharacteristic) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                        val value = characteristic.value ?: return
                        handleCharacteristicPacket(characteristic.uuid, value, collected, racpCompleteDeferred)
                    }
                }
            }

            Log.d(TAG, "Connecting GATT to $address ($displayName), bondState=${device.bondState}")
            gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
                ?: return BleSyncResult.Error("No se pudo iniciar conexión GATT.")

            withTimeout(15_000L) { connectedDeferred.await() }

            // Complete 6-digit PIN bonding BEFORE discoverServices() / CCCD writes
            if (device.bondState != BluetoothDevice.BOND_BONDED) {
                val bonded = awaitBonding(device)
                if (!bonded) {
                    return BleSyncResult.Error("No se completó el emparejamiento (PIN de 6 dígitos).")
                }
            }

            if (saveMeterOnBond) {
                blePreferences.savePairedMeter(address, displayName)
                Log.d(TAG, "Saved paired meter $address ($displayName)")
            }

            // Stabilization delay prevents Android GATT 133 / immediate post-bond failures
            delay(500L)

            if (!gatt.discoverServices()) {
                return BleSyncResult.Error("No se pudo iniciar discoverServices().")
            }
            withTimeout(10_000L) { servicesDeferred.await() }

            val service = gatt.getService(BleProtocolConstants.GLUCOSE_SERVICE_UUID)
                ?: return BleSyncResult.Error("El dispositivo no expone Glucose Service (0x1808).")

            val measurementChar = service.getCharacteristic(BleProtocolConstants.GLUCOSE_MEASUREMENT_UUID)
                ?: return BleSyncResult.Error("Falta característica Glucose Measurement (0x2A18).")
            val contextChar = service.getCharacteristic(BleProtocolConstants.GLUCOSE_CONTEXT_UUID)
            val racpChar = service.getCharacteristic(BleProtocolConstants.RACP_UUID)
                ?: return BleSyncResult.Error("Falta característica RACP (0x2A52).")

            // 1. Enable Notify on 0x2A18
            enableCccd(
                gatt = gatt,
                characteristic = measurementChar,
                cccdValue = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE,
                deferredMap = descriptorDeferred
            )

            // 2. Enable Notify on 0x2A34 (Glucose Measurement Context) if present — required by Accu-Chek Guide
            if (contextChar != null && contextChar.getDescriptor(BleProtocolConstants.CCCD_UUID) != null) {
                enableCccd(
                    gatt = gatt,
                    characteristic = contextChar,
                    cccdValue = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE,
                    deferredMap = descriptorDeferred
                )
            }

            // 3. Enable Indicate on 0x2A52 (RACP)
            enableCccd(
                gatt = gatt,
                characteristic = racpChar,
                cccdValue = BluetoothGattDescriptor.ENABLE_INDICATION_VALUE,
                deferredMap = descriptorDeferred
            )

            // 4. Request stored records via RACP
            val paired = blePreferences.getPairedMeter()
            val racpCmd = if (!isInitialPair && paired != null && paired.lastSequenceNumber >= 0) {
                RacpCommandBuilder.reportRecordsFromSequence(paired.lastSequenceNumber + 1)
            } else {
                RacpCommandBuilder.reportAllRecords()
            }
            Log.d(TAG, "Writing RACP command bytes=${racpCmd.joinToString { "%02X".format(it) }}")
            writeCharacteristicCompat(gatt, racpChar, racpCmd)

            val racpDone = withTimeout(30_000L) { racpCompleteDeferred.await() }
            if (!racpDone.isSuccess) {
                return BleSyncResult.Error("RACP respondió error (status=${racpDone.rawStatus}).")
            }

            val savedNew = repository.saveBleReadings(
                deviceName = displayName,
                macAddress = address,
                measurements = collected
            )
            val maxSeq = collected.maxOfOrNull { it.sequenceNumber }
            if (maxSeq != null) {
                blePreferences.updateSyncProgress(maxSeq, System.currentTimeMillis())
            } else {
                blePreferences.updateSyncProgress(paired?.lastSequenceNumber ?: -1, System.currentTimeMillis())
            }

            if (savedNew.isNotEmpty() && repository.shouldNotifyOnBleReading()) {
                GlucoseNotificationHelper.showDiscreteReadingNotification(context, savedNew.last())
            }

            Log.d(TAG, "Sync complete: totalReceived=${collected.size}, savedNew=${savedNew.size}")
            return BleSyncResult.Success(totalReceived = collected.size, newlySaved = savedNew.size)
        } catch (t: Throwable) {
            Log.e(TAG, "connectAndSync failed", t)
            return BleSyncResult.Error(t.message ?: "Error desconocido en sincronización BLE.")
        } finally {
            runCatching { gatt?.disconnect() }
            runCatching { gatt?.close() }
        }
    }

    private fun handleCharacteristicPacket(
        uuid: UUID,
        bytes: ByteArray,
        collected: MutableList<ParsedGlucoseMeasurement>,
        racpCompleteDeferred: CompletableDeferred<RacpResponse.Complete>
    ) {
        when (uuid) {
            BleProtocolConstants.GLUCOSE_MEASUREMENT_UUID -> {
                val parsed = Ieee11073Parser.parseGlucoseMeasurement(bytes)
                Log.d(TAG, "0x2A18 received seq=${parsed?.sequenceNumber} mgDl=${parsed?.valueMgDl}")
                if (parsed != null) collected += parsed
            }
            BleProtocolConstants.RACP_UUID -> {
                val parsed = RacpCommandBuilder.parseResponse(bytes)
                Log.d(TAG, "0x2A52 RACP received: $parsed")
                if (parsed is RacpResponse.Complete && !racpCompleteDeferred.isCompleted) {
                    racpCompleteDeferred.complete(parsed)
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun awaitBonding(device: BluetoothDevice): Boolean {
        val bondedDeferred = CompletableDeferred<Boolean>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action != BluetoothDevice.ACTION_BOND_STATE_CHANGED) return
                val changedDevice: BluetoothDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                }
                if (changedDevice?.address != device.address) return

                val state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                Log.d(TAG, "ACTION_BOND_STATE_CHANGED state=$state")
                if (state == BluetoothDevice.BOND_BONDED && !bondedDeferred.isCompleted) {
                    bondedDeferred.complete(true)
                } else if (state == BluetoothDevice.BOND_NONE && !bondedDeferred.isCompleted) {
                    bondedDeferred.complete(false)
                }
            }
        }

        val filter = IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED)
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)

        return try {
            if (device.bondState == BluetoothDevice.BOND_BONDED) return true
            if (device.bondState == BluetoothDevice.BOND_NONE) {
                device.createBond()
            }
            withTimeout(45_000L) { bondedDeferred.await() }
        } catch (_: Throwable) {
            false
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun enableCccd(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        cccdValue: ByteArray,
        deferredMap: MutableMap<UUID, CompletableDeferred<Boolean>>
    ) {
        gatt.setCharacteristicNotification(characteristic, true)
        val cccd = characteristic.getDescriptor(BleProtocolConstants.CCCD_UUID)
            ?: throw IllegalStateException("Falta descriptor CCCD (0x2902) en ${characteristic.uuid}")

        val deferred = CompletableDeferred<Boolean>()
        deferredMap[characteristic.uuid] = deferred

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeDescriptor(cccd, cccdValue)
        } else {
            @Suppress("DEPRECATION")
            cccd.value = cccdValue
            @Suppress("DEPRECATION")
            gatt.writeDescriptor(cccd)
        }
        val ok = withTimeout(10_000L) { deferred.await() }
        if (!ok) throw IllegalStateException("No se pudo habilitar CCCD en ${characteristic.uuid}")
    }

    @SuppressLint("MissingPermission")
    private fun writeCharacteristicCompat(
        gatt: BluetoothGatt,
        characteristic: BluetoothGattCharacteristic,
        value: ByteArray
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            gatt.writeCharacteristic(characteristic, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT)
        } else {
            @Suppress("DEPRECATION")
            characteristic.value = value
            @Suppress("DEPRECATION")
            characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            @Suppress("DEPRECATION")
            gatt.writeCharacteristic(characteristic)
        }
    }

    companion object {
        private const val TAG = "SugarCheckBLE"
    }
}
