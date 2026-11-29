/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:29 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterState
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

/**
 * Main coordinator interface for managing Bluetooth Low Energy (BLE) scanning,
 * device connections, and adapter states.
 */
interface BleConnectionCoordinator {

    /**
     * Emits the current [BleAdapterState] and any subsequent state changes (e.g. On, Off, TurningOn).
     */
    val adapterState: StateFlow<BleAdapterState>

    /**
     * Starts scanning for BLE devices matching the optional [serviceUUIDs].
     *
     * @param serviceUUIDs Optional list of service UUID strings to filter discovered devices.
     * @param timeout Duration after which scanning stops automatically. Default is 10 seconds.
     * @return A [Flow] emitting [BleScanResult] events during the scan session.
     */
    fun startScan(
        serviceUUIDs: List<String> = emptyList(),
        timeout: Duration = 10.seconds,
    ): Flow<BleScanResult>

    /**
     * Stops the currently active BLE scan manually.
     */
    fun stopScan()

    /**
     * Connects to a BLE device with the specified [deviceId] (MAC address).
     *
     * @param deviceId The MAC address or unique identifier of the BLE device.
     * @param autoConnect Whether to connect directly (false) or automatically connect when available (true).
     * @return A [Flow] emitting [BleConnectionResult] lifecycle events.
     */
    fun connect(
        deviceId: String,
        autoConnect: Boolean = false,
    ): Flow<BleConnectionResult>

    /**
     * Disconnects from the BLE device with the specified [deviceId].
     *
     * @param deviceId The MAC address or unique identifier of the BLE device.
     */
    fun disconnect(deviceId: String)

    /**
     * Disconnects all active BLE device connections.
     */
    fun disconnectAll()
}
