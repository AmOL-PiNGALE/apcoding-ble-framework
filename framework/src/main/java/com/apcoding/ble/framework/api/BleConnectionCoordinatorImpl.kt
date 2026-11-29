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
import com.apcoding.ble.framework.bluetooth.BleAdapterState
import com.apcoding.ble.framework.bluetooth.BleConnectionManager
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration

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
}
