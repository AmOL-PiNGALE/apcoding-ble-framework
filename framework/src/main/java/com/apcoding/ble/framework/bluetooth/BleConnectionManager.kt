/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:40 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth

import android.content.Context
import kotlin.time.Duration

class BleConnectionManager(context: Context) {

    private val bleAdapterListener = BleAdapterListener(context)
    private val bleScanner = BleScanner(context)

    fun registerAdapterListener() {
        bleAdapterListener.register()
    }

    fun unregisterAdapterListener() {
        bleAdapterListener.unregister()
    }

    fun startScan(serviceUUIDs: List<String>, timeout: Duration) {
        // TODO: guard on adapterState == BleAdapterState.On before scanning
    }

    fun stopScan() {
        // TODO: implement
    }
}
