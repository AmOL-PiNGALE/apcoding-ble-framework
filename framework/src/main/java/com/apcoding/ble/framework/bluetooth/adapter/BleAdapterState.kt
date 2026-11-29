/*
 * Created by AmOL-PiNGALE on 29/11/26, 6:23 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.adapter

/** Represents the current state of the device's Bluetooth adapter. */
enum class BleAdapterState {
    /** Bluetooth is fully on and ready to use. */
    On,

    /** Bluetooth is fully off. */
    Off,

    /** Bluetooth is in the process of turning on. */
    TurningOn,

    /** Bluetooth is in the process of turning off. */
    TurningOff,

    /** The device does not have a Bluetooth adapter, or the state is unknown. */
    Unavailable,
}
