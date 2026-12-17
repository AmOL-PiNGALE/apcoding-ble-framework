/*
 * Created by AmOL-PiNGALE on 29/11/26, 5:49 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.peripheral

import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow

/**
 * Low-level platform interface wrapping Bluetooth GATT peripheral connection lifecycle operations.
 */
internal interface BlePeripheral {

    /** The MAC address or unique device identifier. */
    val deviceId: String

    /**
     * Connects to the GATT server on the peripheral device.
     *
     * @param timeout Connection timeout duration.
     * @param onTerminated Callback invoked once when the connection session terminates.
     * @return A [Flow] emitting [BleConnectionResult] updates.
     */
    fun connectGatt(timeout: Duration = 10.seconds, onTerminated: () -> Unit = {}): Flow<BleConnectionResult>

    /**
     * Disconnects and closes the GATT connection idempotently.
     *
     * @param error Optional terminal [BleError] to emit instead of [BleConnectionResult.Disconnected].
     */
    fun disconnectGatt(error: BleError? = null)
}
