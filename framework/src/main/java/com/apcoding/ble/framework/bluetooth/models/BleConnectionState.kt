/*
 * Created by AmOL-PiNGALE on 29/11/26, 5:32 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.models

/**
 * Represents the GATT connection state of a BLE device.
 */
enum class BleConnectionState {
    /** Disconnected from the device. */
    Disconnected,

    /** Attempting to establish a GATT connection. */
    Connecting,

    /** GATT connection established and GATT services discovered. */
    Connected,

    /** Disconnection in progress. */
    Disconnecting,
}
