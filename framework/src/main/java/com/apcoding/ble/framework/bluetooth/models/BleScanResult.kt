/*
 * Created by AmOL-PiNGALE on 29/11/26, 3:48 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.models

import com.apcoding.ble.framework.bluetooth.errors.BleError

/**
 * Represents the result or lifecycle event emitted during a BLE scan operation.
 */
sealed interface BleScanResult {

    /**
     * Emitted when a BLE scan session starts successfully.
     */
    data object ScanStarted : BleScanResult

    /**
     * Emitted when a BLE scan session stops.
     */
    data object ScanStopped : BleScanResult

    /**
     * Emitted when a single BLE device is discovered or updated.
     *
     * @property device The discovered [BleDevice].
     */
    data class DeviceFound(val device: BleDevice) : BleScanResult

    /**
     * Emitted when the cumulative list of discovered devices is updated.
     *
     * @property devices List of all unique [BleDevice]s discovered during the current scan session.
     */
    data class DevicesDiscovered(val devices: List<BleDevice>) : BleScanResult

    /**
     * Emitted when a scan operation encounters an error or fails.
     *
     * @property error The [BleError] describing the failure.
     */
    data class ScanError(val error: BleError) : BleScanResult
}
