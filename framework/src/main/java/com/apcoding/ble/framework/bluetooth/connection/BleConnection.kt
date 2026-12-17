/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:41 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.connection

import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.peripheral.BlePeripheral
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow

/**
 * Manages the connection session for an individual BLE device, interacting with [BlePeripheral].
 */
internal class BleConnection(private val peripheral: BlePeripheral) {

    fun interface Factory {
        fun create(deviceId: String): BleConnection
    }

    val deviceId: String
        get() = peripheral.deviceId

    /**
     * Connects to the peripheral device and returns a [Flow] emitting [BleConnectionResult] updates.
     */
    fun connect(timeout: Duration = 10.seconds, onTerminated: () -> Unit = {}): Flow<BleConnectionResult> =
        peripheral.connectGatt(timeout, onTerminated)

    /**
     * Disconnects and terminates the connection to the peripheral device idempotently.
     */
    fun disconnect(error: BleError? = null) {
        peripheral.disconnectGatt(error)
    }
}
