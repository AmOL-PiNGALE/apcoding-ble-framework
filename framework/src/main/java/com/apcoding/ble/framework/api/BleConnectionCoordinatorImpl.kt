/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:35 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import android.content.Context
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import com.apcoding.ble.framework.bluetooth.adapter.BleAdapterState
import com.apcoding.ble.framework.bluetooth.connection.BleConnectionManager
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration

/**
 * Internal implementation of [BleConnectionCoordinator] that self-registers against
 * the process lifecycle ([ProcessLifecycleOwner]) to manage system Bluetooth receiver registration
 * and clean up active device connections on process destruction.
 *
 * @param context The application or component [Context].
 */
internal class BleConnectionCoordinatorImpl(context: Context) :
    BleConnectionCoordinator,
    DefaultLifecycleObserver {

    private val bleConnectionManager = BleConnectionManager(context)

    override val adapterState: StateFlow<BleAdapterState>
        get() = bleConnectionManager.adapterState

    init {
        // Self-register against the process lifecycle — no consumer boilerplate needed.
        ProcessLifecycleOwner.get().lifecycle.addObserver(this)
    }

    // ---------------------------------------------------------------------------
    // Process lifecycle — drives internal register / unregister automatically
    // ---------------------------------------------------------------------------

    override fun onCreate(owner: LifecycleOwner) {
        bleConnectionManager.registerAdapterListener()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        bleConnectionManager.disconnectAll()
        bleConnectionManager.unregisterAdapterListener()
        ProcessLifecycleOwner.get().lifecycle.removeObserver(this)
    }

    // ---------------------------------------------------------------------------
    // Public API
    // ---------------------------------------------------------------------------

    override fun startScan(serviceUUIDs: List<String>, timeout: Duration): Flow<BleScanResult> {
        return bleConnectionManager.startScan(serviceUUIDs, timeout)
    }

    override fun stopScan() {
        bleConnectionManager.stopScan()
    }

    override fun connect(deviceId: String, autoConnect: Boolean): Flow<BleConnectionResult> {
        return bleConnectionManager.connect(deviceId, autoConnect)
    }

    override fun disconnect(deviceId: String) {
        bleConnectionManager.disconnect(deviceId)
    }

    override fun disconnectAll() {
        bleConnectionManager.disconnectAll()
    }
}
