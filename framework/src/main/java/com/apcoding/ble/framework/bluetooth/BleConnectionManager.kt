/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:40 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth

import android.content.Context
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

class BleConnectionManager(context: Context) {

    private val bleAdapterListener = BleAdapterListener(context)
    private val bleScanner = BleScanner(context)

    val adapterState: StateFlow<BleAdapterState> = bleAdapterListener.adapterState

    fun registerAdapterListener() {
        bleAdapterListener.register()
    }

    fun unregisterAdapterListener() {
        bleAdapterListener.unregister()
    }

    fun startScan(
        serviceUUIDs: List<String> = emptyList(),
        timeout: Duration = 10.seconds,
    ): Flow<BleScanResult> {
        when (adapterState.value) {
            BleAdapterState.Unavailable -> return flowOf(BleScanResult.ScanError(BleError.BluetoothUnavailable))
            BleAdapterState.Off, BleAdapterState.TurningOn, BleAdapterState.TurningOff -> {
                return flowOf(BleScanResult.ScanError(BleError.BluetoothDisabled))
            }
            BleAdapterState.On -> { /* proceed */ }
        }
        return bleScanner.startScan(serviceUUIDs, timeout)
    }

    fun stopScan() {
        bleScanner.stopScan()
    }
}
