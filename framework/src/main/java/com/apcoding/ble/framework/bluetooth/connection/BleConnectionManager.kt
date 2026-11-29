/*
 * Created by AmOL-PiNGALE on 29/11/26, 6:06 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.connection

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterListener
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterState
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import com.apcoding.ble.framework.bluetooth.scanner.BleScanner
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class BleConnectionManager(private val context: Context) {

    private val bleAdapterListener = BleAdapterListener(context)
    private val bleScanner = BleScanner(context)

    private val bluetoothManager: BluetoothManager? by lazy {
        context.getSystemService(BluetoothManager::class.java)
    }

    private val bluetoothAdapter: BluetoothAdapter? get() = bluetoothManager?.adapter

    private val activeConnections = ConcurrentHashMap<String, BleConnection>()

    val adapterState: StateFlow<BleAdapterState> = bleAdapterListener.adapterState

    fun registerAdapterListener() {
        bleAdapterListener.register()
    }

    fun unregisterAdapterListener() {
        bleAdapterListener.unregister()
    }

    fun startScan(
        serviceUUIDs: List<String> = emptyList(),
        timeout: Duration = 10.seconds,
    ): Flow<BleScanResult> {
        when (adapterState.value) {
            BleAdapterState.Unavailable -> return flowOf(BleScanResult.ScanError(BleError.BluetoothUnavailable))
            BleAdapterState.Off, BleAdapterState.TurningOn, BleAdapterState.TurningOff -> {
                return flowOf(BleScanResult.ScanError(BleError.BluetoothDisabled))
            }
            BleAdapterState.On -> { /* proceed */ }
        }
        return bleScanner.startScan(serviceUUIDs, timeout)
    }

    fun stopScan() {
        bleScanner.stopScan()
    }

    fun connect(
        deviceId: String,
        autoConnect: Boolean = false,
    ): Flow<BleConnectionResult> {
        when (adapterState.value) {
            BleAdapterState.Unavailable -> return flowOf(BleConnectionResult.Error(deviceId, BleError.BluetoothUnavailable))
            BleAdapterState.Off, BleAdapterState.TurningOn, BleAdapterState.TurningOff -> {
                return flowOf(BleConnectionResult.Error(deviceId, BleError.BluetoothDisabled))
            }
            BleAdapterState.On -> { /* proceed */ }
        }

        val connection = activeConnections.getOrPut(deviceId) {
            BleConnection(context, deviceId, bluetoothAdapter)
        }
        return connection.connect(autoConnect)
    }

    fun disconnect(deviceId: String) {
        val connection = activeConnections.remove(deviceId)
        connection?.disconnect()
    }

    fun disconnectAll() {
        activeConnections.forEach { (_, connection) ->
            connection.disconnect()
        }
        activeConnections.clear()
    }
}
