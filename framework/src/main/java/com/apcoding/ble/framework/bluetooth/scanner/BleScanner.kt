/*
 * Created by AmOL-PiNGALE on 29/11/26, 6:06 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.scanner

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import androidx.core.util.size
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleDevice
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import com.apcoding.ble.framework.utils.BlePermissionChecker
import com.apcoding.logger.api.APCodingLogger
import com.apcoding.logger.api.Logger
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

/**
 * Manages Bluetooth Low Energy (BLE) scanning, reporting discovered devices and scan states.
 *
 * @param context The application or component [Context].
 */
class BleScanner(private val context: Context) {

    private val logger: Logger = APCodingLogger
    private val permissionChecker = BlePermissionChecker(context)
    private val bluetoothManager: BluetoothManager by lazy {
        context.getSystemService(BluetoothManager::class.java)
    }

    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager.adapter

    private val discoveredDevices = ConcurrentHashMap<String, BleDevice>()

    private var scanCallback: ScanCallback? = null

    private var timeoutJob: Job? = null
    private val scannerScope = CoroutineScope(Dispatchers.Default + SupervisorJob())

    /**
     * Starts scanning for BLE devices matching the optional [serviceUUIDs] and returns a [Flow] emitting [BleScanResult]s.
     *
     * @param serviceUUIDs Optional list of service UUID strings to filter discovered devices.
     * @param timeout Duration after which scanning stops automatically. Default is 10 seconds.
     * @return A [Flow] emitting [BleScanResult] events during the scan session.
     */
    @SuppressLint("MissingPermission")
    fun startScan(serviceUUIDs: List<String> = emptyList(), timeout: Duration = 10.seconds): Flow<BleScanResult> =
        callbackFlow {
            if (!permissionChecker.checkAllRequiredPermission()) {
                val error = BleError.PermissionDenied
                trySend(BleScanResult.ScanError(error))
                close()
                return@callbackFlow
            }

            val adapter = bluetoothAdapter
            if (adapter == null) {
                logger.e(TAG, message = "Bluetooth adapter is unavailable on this device")
                val error = BleError.BluetoothUnavailable
                trySend(BleScanResult.ScanError(error))
                close()
                return@callbackFlow
            }

            if (!adapter.isEnabled) {
                logger.e(TAG, message = "Bluetooth is disabled")
                val error = BleError.BluetoothDisabled
                trySend(BleScanResult.ScanError(error))
                close()
                return@callbackFlow
            }

            val scanner = adapter.bluetoothLeScanner
            if (scanner == null) {
                logger.e(TAG, message = "BluetoothLeScanner is unavailable")
                val error = BleError.BluetoothUnavailable
                trySend(BleScanResult.ScanError(error))
                close()
                return@callbackFlow
            }

            discoveredDevices.clear()

            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()

            val filters = serviceUUIDs.mapNotNull { uuidString ->
                try {
                    ScanFilter.Builder()
                        .setServiceUuid(ParcelUuid.fromString(uuidString))
                        .build()
                } catch (e: IllegalArgumentException) {
                    logger.e(TAG, e, "Invalid service UUID format: $uuidString")
                    null
                }
            }

            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult?) {
                    result?.let {
                        val device = parseScanResult(it)
                        if (device != null) {
                            discoveredDevices[device.address] = device
                            val currentList = discoveredDevices.values.toList()
                            trySend(BleScanResult.DeviceFound(device))
                            trySend(BleScanResult.DevicesDiscovered(currentList))
                        }
                    }
                }

                override fun onBatchScanResults(results: MutableList<ScanResult>?) {
                    results?.forEach { result ->
                        val device = parseScanResult(result)
                        if (device != null) {
                            discoveredDevices[device.address] = device
                            trySend(BleScanResult.DeviceFound(device))
                        }
                    }
                    val currentList = discoveredDevices.values.toList()
                    trySend(BleScanResult.DevicesDiscovered(currentList))
                }

                override fun onScanFailed(errorCode: Int) {
                    val errorMessage = getScanFailedErrorMessage(errorCode)
                    logger.e(TAG, message = "BLE scan failed: $errorMessage (code: $errorCode)")
                    val error = BleError.ScanFailed(errorMessage)
                    trySend(BleScanResult.ScanError(error))
                    close()
                }
            }

            scanCallback = callback

            try {
                scanner.startScan(filters.ifEmpty { null }, settings, callback)
                trySend(BleScanResult.ScanStarted)
                logger.d(TAG, "BLE scan started successfully")
            } catch (e: Exception) {
                logger.e(TAG, e, "Failed to start BLE scan")
                val error = BleError.Unknown("Failed to start BLE scan: ${e.message ?: "Unknown error"}", e)
                trySend(BleScanResult.ScanError(error))
                scanCallback = null
                close()
                return@callbackFlow
            }

            scheduleStopScan(timeout)

            awaitClose {
                stopScanInternal(::trySend)
            }
        }

    /**
     * Schedules the active BLE scan to stop automatically after [timeout].
     * If [timeout] is <= 0, any previously scheduled stop scan is cancelled.
     *
     * @param timeout The duration after which scanning stops normally.
     */
    fun scheduleStopScan(timeout: Duration) {
        timeoutJob?.cancel()
        timeoutJob = null
        if (timeout <= Duration.ZERO) return

        timeoutJob = scannerScope.launch {
            delay(timeout)
            logger.d(TAG, "Scheduled scan timeout reached after $timeout")
            stopScan()
        }
    }

    /**
     * Stops the currently active BLE scan manually.
     */
    fun stopScan() {
        stopScanInternal()
    }

    @SuppressLint("MissingPermission")
    private fun stopScanInternal(trySend: ((BleScanResult) -> Unit)? = null): Boolean {
        timeoutJob?.cancel()
        timeoutJob = null

        val callback = scanCallback ?: return false
        scanCallback = null
        var stopped = false
        try {
            bluetoothAdapter?.bluetoothLeScanner?.stopScan(callback)
            logger.d(TAG, "BLE scan stopped successfully")
            stopped = true
            trySend?.invoke(BleScanResult.ScanStopped)
        } catch (e: Exception) {
            logger.e(TAG, e, "Error while stopping BLE scan")
        }
        return stopped
    }

    private fun parseScanResult(scanResult: ScanResult): BleDevice? {
        val device = scanResult.device ?: return null
        val address = device.address ?: return null

        val name = scanResult.scanRecord?.deviceName ?: runCatching { device.name }.getOrNull()
        val rssi = scanResult.rssi
        val timestampNanos = scanResult.timestampNanos

        val serviceUuids = scanResult.scanRecord?.serviceUuids?.map { it.uuid.toString() } ?: emptyList()

        val manufacturerData = mutableMapOf<Int, ByteArray>()
        scanResult.scanRecord?.manufacturerSpecificData?.let { sparseArray ->
            for (i in 0 until sparseArray.size) {
                val key = sparseArray.keyAt(i)
                val value = sparseArray.valueAt(i)
                if (value != null) {
                    manufacturerData[key] = value
                }
            }
        }

        val isConnectable = scanResult.isConnectable

        return BleDevice(
            device = device,
            name = name,
            address = address,
            rssi = rssi,
            serviceUuids = serviceUuids,
            manufacturerData = manufacturerData,
            isConnectable = isConnectable,
            timestampNanos = timestampNanos,
            rawScanRecord = scanResult.scanRecord?.bytes
        )
    }

    private fun getScanFailedErrorMessage(errorCode: Int): String = when (errorCode) {
        ScanCallback.SCAN_FAILED_ALREADY_STARTED -> "Scan already started"
        ScanCallback.SCAN_FAILED_APPLICATION_REGISTRATION_FAILED -> "Application registration failed"
        ScanCallback.SCAN_FAILED_INTERNAL_ERROR -> "Internal error"
        ScanCallback.SCAN_FAILED_FEATURE_UNSUPPORTED -> "Feature unsupported"
        ScanCallback.SCAN_FAILED_OUT_OF_HARDWARE_RESOURCES -> "Out of hardware resources"
        else -> "Unknown scan error code: $errorCode"
    }

    companion object {
        private const val TAG = "BleScanner"
    }
}
