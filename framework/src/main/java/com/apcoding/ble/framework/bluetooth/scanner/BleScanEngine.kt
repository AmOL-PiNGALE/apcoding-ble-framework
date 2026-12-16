/*
 * Created by AmOL-PiNGALE on 15/12/26, 11:20 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.scanner

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import androidx.core.util.size
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleDevice
import com.apcoding.logger.api.APCodingLogger
import com.apcoding.logger.api.Logger
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thin internal platform seam isolating Android [BluetoothLeScanner] operations from [BleScanner].
 */
internal interface BleScanEngine {

    /**
     * Handle representing an active platform scan registration that can be stopped once.
     */
    interface ScanHandle {
        /**
         * Stops and releases the underlying platform scan callback. Safe to call multiple times.
         */
        fun stop()
    }

    /**
     * Callback listener invoked by [BleScanEngine] when scan results or errors arrive.
     */
    interface ScanListener {
        fun onDeviceFound(device: BleDevice)
        fun onBatchDevicesFound(devices: List<BleDevice>)
        fun onScanFailed(errorMessage: String)
    }

    /**
     * Checks whether the Bluetooth adapter and BLE scanner are available and enabled.
     *
     * @return `null` if scanning can start, or a [BleError] describing why it cannot.
     */
    fun checkAvailabilityError(): BleError?

    /**
     * Starts a platform BLE scan for the given [serviceUuids] and delivers results to [listener].
     */
    fun startScan(serviceUuids: List<String>, canReadConnectedDeviceName: Boolean, listener: ScanListener): ScanHandle
}

/**
 * Android platform implementation of [BleScanEngine] backed by [BluetoothLeScanner].
 */
internal class AndroidBleScanEngine(private val context: Context, private val logger: Logger = APCodingLogger) :
    BleScanEngine {

    private val bluetoothManager: BluetoothManager? by lazy {
        context.getSystemService(BluetoothManager::class.java)
    }

    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    override fun checkAvailabilityError(): BleError? {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            logger.e(TAG, message = "Bluetooth adapter is unavailable on this device")
            return BleError.BluetoothUnavailable
        }

        if (!adapter.isEnabled) {
            logger.e(TAG, message = "Bluetooth is disabled")
            return BleError.BluetoothDisabled
        }

        if (adapter.bluetoothLeScanner == null) {
            logger.e(TAG, message = "BluetoothLeScanner is unavailable")
            return BleError.BluetoothUnavailable
        }

        return null
    }

    @SuppressLint("MissingPermission")
    override fun startScan(
        serviceUuids: List<String>,
        canReadConnectedDeviceName: Boolean,
        listener: BleScanEngine.ScanListener
    ): BleScanEngine.ScanHandle {
        val scanner: BluetoothLeScanner = bluetoothAdapter?.bluetoothLeScanner
            ?: throw IllegalStateException("BluetoothLeScanner is unavailable")

        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .build()

        val filters = serviceUuids.map { uuidString ->
            ScanFilter.Builder()
                .setServiceUuid(ParcelUuid.fromString(uuidString))
                .build()
        }

        val callback = ActiveScanCallback(
            initialListener = listener,
            canReadConnectedDeviceName = canReadConnectedDeviceName,
            logger = logger
        )

        scanner.startScan(filters.ifEmpty { null }, settings, callback)

        return object : BleScanEngine.ScanHandle {
            private val isStopped = AtomicBoolean(false)

            override fun stop() {
                if (!isStopped.compareAndSet(false, true)) return
                callback.clearListener()
                try {
                    bluetoothAdapter?.bluetoothLeScanner?.stopScan(callback)
                    logger.d(TAG, "BLE scan stopped successfully")
                } catch (e: Exception) {
                    logger.e(TAG, e, "Error while stopping BLE scan")
                }
            }
        }
    }

    private class ActiveScanCallback(
        initialListener: BleScanEngine.ScanListener,
        private val canReadConnectedDeviceName: Boolean,
        private val logger: Logger
    ) : ScanCallback() {

        @Volatile
        private var listener: BleScanEngine.ScanListener? = initialListener

        fun clearListener() {
            listener = null
        }

        override fun onScanResult(callbackType: Int, result: ScanResult?) {
            val activeListener = listener ?: return
            val scanResult = result ?: return
            val device = parseScanResult(scanResult, canReadConnectedDeviceName) ?: return
            activeListener.onDeviceFound(device)
        }

        override fun onBatchScanResults(results: MutableList<ScanResult>?) {
            val activeListener = listener ?: return
            val parsedDevices = results
                ?.mapNotNull { parseScanResult(it, canReadConnectedDeviceName) }
                .orEmpty()
            if (parsedDevices.isNotEmpty()) {
                activeListener.onBatchDevicesFound(parsedDevices)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            val activeListener = listener ?: return
            val errorMessage = getScanFailedErrorMessage(errorCode)
            logger.e(TAG, message = "BLE scan failed: $errorMessage (code: $errorCode)")
            activeListener.onScanFailed(errorMessage)
        }
    }

    companion object {
        private const val TAG = "AndroidBleScanEngine"

        @SuppressLint("MissingPermission")
        private fun parseScanResult(scanResult: ScanResult, canReadConnectedDeviceName: Boolean): BleDevice? {
            val device = scanResult.device ?: return null
            val address = device.address ?: return null

            val scanRecord = scanResult.scanRecord
            val advertisedName = scanRecord?.deviceName
            val name = advertisedName ?: if (canReadConnectedDeviceName) {
                try {
                    device.name
                } catch (_: SecurityException) {
                    null
                }
            } else {
                null
            }

            val serviceUuids = scanRecord?.serviceUuids?.map { it.uuid.toString() } ?: emptyList()

            val manufacturerData = mutableMapOf<Int, ByteArray>()
            scanRecord?.manufacturerSpecificData?.let { sparseArray ->
                for (i in 0 until sparseArray.size) {
                    val key = sparseArray.keyAt(i)
                    val value = sparseArray.valueAt(i)
                    if (value != null) {
                        manufacturerData[key] = value
                    }
                }
            }

            return BleDevice(
                name = name,
                address = address,
                rssi = scanResult.rssi,
                serviceUuids = serviceUuids,
                manufacturerData = manufacturerData,
                isConnectable = scanResult.isConnectable,
                timestampNanos = scanResult.timestampNanos,
                rawScanRecord = scanRecord?.bytes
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
    }
}
