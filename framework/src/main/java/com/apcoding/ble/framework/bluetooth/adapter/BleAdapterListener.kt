/*
 * Created by AmOL-PiNGALE on 29/11/26, 6:06 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.adapter

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import com.apcoding.logger.api.APCodingLogger
import com.apcoding.logger.api.Logger
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Listens for system Bluetooth adapter state changes and exposes them as a [StateFlow].
 *
 * Call [register] once (e.g. when the framework is initialised) and [unregister] when the
 * framework is torn down to avoid leaking the [BroadcastReceiver].
 */
internal class BleAdapterListener(private val context: Context, private val logger: Logger = APCodingLogger) :
    BleAdapterMonitor {

    private val isRegistered = AtomicBoolean(false)
    private val _adapterState = MutableStateFlow(currentAdapterState())

    /** Emits the current [BleAdapterState] and every subsequent change. */
    override val adapterState: StateFlow<BleAdapterState> = _adapterState.asStateFlow()

    private val adapterStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            handleAdapterStateChanged(intent)
        }
    }

    /** Registers the receiver idempotently. Must be paired with an [unregister] call. */
    override fun register() {
        if (!isRegistered.compareAndSet(false, true)) return
        val filter = IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED)
        try {
            context.registerReceiver(adapterStateReceiver, filter)
        } catch (e: Throwable) {
            isRegistered.set(false)
            throw e
        }
    }

    /** Unregisters the receiver idempotently. Safe to call even if [register] was never called. */
    override fun unregister() {
        if (!isRegistered.compareAndSet(true, false)) return
        runCatching { context.unregisterReceiver(adapterStateReceiver) }
    }

    // ---------------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------------

    private fun handleAdapterStateChanged(intent: Intent?) {
        if (intent?.action != BluetoothAdapter.ACTION_STATE_CHANGED) return

        val state = intent.getIntExtra(
            BluetoothAdapter.EXTRA_STATE,
            BluetoothAdapter.ERROR
        )
        val previousState = _adapterState.value
        val newState = state.toBleAdapterState()
        if (previousState != newState) {
            logger.d(TAG, "Bluetooth adapter state changed: $previousState -> $newState")
        }
        _adapterState.value = newState
    }

    private fun currentAdapterState(): BleAdapterState {
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        return adapter?.state?.toBleAdapterState() ?: BleAdapterState.Unavailable
    }

    private fun Int.toBleAdapterState(): BleAdapterState = when (this) {
        BluetoothAdapter.STATE_ON -> BleAdapterState.On
        BluetoothAdapter.STATE_OFF -> BleAdapterState.Off
        BluetoothAdapter.STATE_TURNING_ON -> BleAdapterState.TurningOn
        BluetoothAdapter.STATE_TURNING_OFF -> BleAdapterState.TurningOff
        else -> BleAdapterState.Unavailable
    }

    companion object {
        private const val TAG = "BleAdapterListener"
    }
}
