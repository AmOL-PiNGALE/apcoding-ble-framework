/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:35 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterState
import com.apcoding.ble.framework.bluetooth.connection.BleConnectionManager
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Internal implementation of [BleConnectionCoordinator] that owns system Bluetooth adapter listener
 * registration and delegates lifecycle management to [BleConnectionManager].
 */
internal class BleConnectionCoordinatorImpl(private val bleConnectionManager: BleConnectionManager) :
    BleConnectionCoordinator {

    override val adapterState: StateFlow<BleAdapterState>
        get() = bleConnectionManager.adapterState

    init {
        bleConnectionManager.registerAdapterListener()
    }

    override fun startScan(serviceUUIDs: List<String>, timeout: Duration): Flow<BleScanResult> =
        bleConnectionManager.startScan(serviceUUIDs, timeout)

    override fun stopScan() {
        bleConnectionManager.stopScan()
    }

    override fun connect(deviceId: String, timeout: Duration): Flow<BleConnectionResult> =
        bleConnectionManager.connect(deviceId, timeout)

    override fun disconnect(deviceId: String) {
        bleConnectionManager.disconnect(deviceId)
    }

    override fun disconnectAll() {
        bleConnectionManager.disconnectAll()
    }

    override fun release() {
        bleConnectionManager.release()
    }
}
