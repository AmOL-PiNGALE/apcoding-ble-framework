/*
 * Created by AmOL-PiNGALE on 15/12/26, 11:20       pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.utils

import com.apcoding.ble.framework.bluetooth.errors.BleError

/**
 * Internal abstraction for checking BLE runtime permissions and location services state.
 */
internal interface PermissionChecker {

    /**
     * Checks whether all permissions and system prerequisites for BLE scanning are satisfied.
     *
     * @return `null` if scanning is permitted, or the corresponding [BleError] otherwise.
     */
    fun checkScanPermissionError(): BleError?

    /**
     * Checks whether all permissions required for BLE GATT connections are satisfied.
     *
     * @return `null` if connecting is permitted, or the corresponding [BleError] otherwise.
     */
    fun checkConnectPermissionError(): BleError?

    /**
     * Returns `true` if reading [android.bluetooth.BluetoothDevice.getName] is permitted.
     */
    fun hasConnectPermission(): Boolean
}
