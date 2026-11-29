/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:41 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.connection

import android.bluetooth.BluetoothAdapter
import android.content.Context
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.peripheral.BlePeripheral
import com.apcoding.ble.framework.bluetooth.peripheral.BlePeripheralImpl
import kotlinx.coroutines.flow.Flow

/**
 * Manages the connection session for an individual BLE device, interacting with [BlePeripheral].
 *
 * @param context The application or component [Context].
 * @param deviceId The MAC address or unique device identifier.
 * @param bluetoothAdapter The system [BluetoothAdapter] instance.
 */
class BleConnection(
    private val context: Context,
    val deviceId: String,
    private val bluetoothAdapter: BluetoothAdapter?,
) {

    private val peripheral: BlePeripheral = BlePeripheralImpl(context, deviceId, bluetoothAdapter)

    /**
     * Connects to the peripheral device and returns a [Flow] emitting [BleConnectionResult] updates.
     *
     * @param autoConnect Whether to directly connect (false) or automatically connect when device becomes available (true).
     * @return A [Flow] emitting connection lifecycle events.
     */
    fun connect(autoConnect: Boolean = false): Flow<BleConnectionResult> {
        return peripheral.connectGatt(autoConnect)
    }

    /**
     * Disconnects and terminates the connection to the peripheral device.
     */
    fun disconnect() {
        peripheral.disconnectGatt()
    }
}
