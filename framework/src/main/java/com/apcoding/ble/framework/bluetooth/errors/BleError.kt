/*
 * Created by AmOL-PiNGALE on 29/11/26, 1:44 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.errors

sealed class BleError(
    open val message: String
) {

    data object BluetoothDisabled : BleError("Bluetooth is disabled")

    data object LocationDisabled : BleError("Location is disabled")

    data object BluetoothUnavailable : BleError("Bluetooth is unavailable")

    data object PermissionDenied: BleError("Bluetooth permission denied")

    data object NoLocationPermission: BleError("Does not have Location permission")

    data object NoBluetoothPermission: BleError("Does not have Bluetooth Scan or Connect permission")

    data class ScanFailed(
        override val message: String
    ) : BleError(message)

    data class DeviceNotFound(
        override val message: String = "BLE device not found"
    ) : BleError(message)

    data class ConnectionFailed(
        override val message: String
    ) : BleError(message)

    data object ConnectionTimeout : BleError("Connection timed out")

    data object ConnectionLost : BleError("Connection lost")

    data class GattOperationFailed(
        override val message: String
    ) : BleError(message)

    data class Unknown(
        override val message: String = "Unknown BLE error",
        val cause: Throwable? = null
    ) : BleError(message)
}