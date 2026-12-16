/*
 * Created by AmOL-PiNGALE on 16/12/26, 11:23 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.adapter

import kotlinx.coroutines.flow.StateFlow

/**
 * Observes system Bluetooth adapter state changes and manages underlying listener registration.
 */
internal interface BleAdapterMonitor {

    /** Emits the current [BleAdapterState] and every subsequent change. */
    val adapterState: StateFlow<BleAdapterState>

    /** Registers the adapter listener idempotently. */
    fun register()

    /** Unregisters the adapter listener idempotently. */
    fun unregister()
}
