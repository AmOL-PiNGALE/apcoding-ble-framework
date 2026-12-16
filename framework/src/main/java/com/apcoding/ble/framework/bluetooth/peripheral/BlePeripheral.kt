/*
 * Created by AmOL-PiNGALE on 29/11/26, 5:49 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.peripheral

import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import kotlinx.coroutines.flow.Flow

/**
 * Low-level platform interface wrapping Android Bluetooth GATT peripheral operations.
 */
internal interface BlePeripheral {

    /** The MAC address or unique device identifier. */
    val deviceId: String

    /**
     * Connects to the GATT server on the peripheral device.
     *
     * @param autoConnect Whether to directly connect (false) or automatically connect when device becomes available (true).
     * @return A [Flow] emitting [BleConnectionResult] updates.
     */
    fun connectGatt(autoConnect: Boolean = false): Flow<BleConnectionResult>

    /**
     * Disconnects and closes the GATT connection.
     */
    fun disconnectGatt()
}
