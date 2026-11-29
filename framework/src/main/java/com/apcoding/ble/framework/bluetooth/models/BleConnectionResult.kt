/*
 * Created by AmOL-PiNGALE on 29/11/26, 5:49 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.models

import com.apcoding.ble.framework.bluetooth.errors.BleError

/**
 * Represents events or state changes during a BLE device connection session.
 */
sealed interface BleConnectionResult {

    /**
     * Emitted when a connection request is initiated for [deviceId].
     */
    data class Connecting(val deviceId: String) : BleConnectionResult

    /**
     * Emitted when GATT connection is successfully established and services discovered.
     */
    data class Connected(val deviceId: String) : BleConnectionResult

    /**
     * Emitted when disconnection is initiated for [deviceId].
     */
    data class Disconnecting(val deviceId: String) : BleConnectionResult

    /**
     * Emitted when [deviceId] is disconnected.
     */
    data class Disconnected(val deviceId: String) : BleConnectionResult

    /**
     * Emitted when a connection attempt or GATT operation encounters an error.
     */
    data class Error(val deviceId: String, val error: BleError) : BleConnectionResult
}
