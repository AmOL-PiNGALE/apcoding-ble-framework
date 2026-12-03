/*
 * Created by AmOL-PiNGALE on 29/11/26, 5:49 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.peripheral

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.ble.framework.bluetooth.models.BleConnectionResult
import com.apcoding.ble.framework.utils.BlePermissionChecker
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Implementation of [BlePeripheral] wrapping Android's [BluetoothDevice] and [BluetoothGatt].
 */
internal class BlePeripheralImpl(
    private val context: Context,
    override val deviceId: String,
    private val bluetoothAdapter: BluetoothAdapter?
) : BlePeripheral {

    private val permissionChecker = BlePermissionChecker(context)
    private var bluetoothGatt: BluetoothGatt? = null

    @SuppressLint("MissingPermission")
    override fun connectGatt(autoConnect: Boolean): Flow<BleConnectionResult> = callbackFlow {
        if (!permissionChecker.checkAllRequiredPermission()) {
            val error = BleError.PermissionDenied
            trySend(BleConnectionResult.Error(deviceId, error))
            close()
            return@callbackFlow
        }

        val adapter = bluetoothAdapter
        if (adapter == null) {
            val error = BleError.BluetoothUnavailable
            trySend(BleConnectionResult.Error(deviceId, error))
            close()
            return@callbackFlow
        }

        if (!adapter.isEnabled) {
            val error = BleError.BluetoothDisabled
            trySend(BleConnectionResult.Error(deviceId, error))
            close()
            return@callbackFlow
        }

        val device: BluetoothDevice = try {
            adapter.getRemoteDevice(deviceId)
        } catch (e: IllegalArgumentException) {
            Log.e(TAG, "Invalid Bluetooth device address: $deviceId", e)
            val error = BleError.DeviceNotFound("Invalid device address: $deviceId")
            trySend(BleConnectionResult.Error(deviceId, error))
            close()
            return@callbackFlow
        }

        trySend(BleConnectionResult.Connecting(deviceId))

        val gattCallback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
                Log.d(TAG, "onConnectionStateChange: status=$status, newState=$newState for $deviceId")

                if (status != BluetoothGatt.GATT_SUCCESS) {
                    Log.e(TAG, "GATT status error: $status for $deviceId")
                    val error = BleError.ConnectionFailed("GATT status error: $status")
                    trySend(BleConnectionResult.Error(deviceId, error))
                    closeGattInternal()
                    trySend(BleConnectionResult.Disconnected(deviceId))
                    close()
                    return
                }

                when (newState) {
                    BluetoothProfile.STATE_CONNECTED -> {
                        Log.d(TAG, "Connected to $deviceId, discovering services...")
                        val discovered = gatt?.discoverServices() ?: false
                        if (!discovered) {
                            Log.e(TAG, "Failed to start service discovery for $deviceId")
                            val error = BleError.GattOperationFailed("Failed to start service discovery")
                            trySend(BleConnectionResult.Error(deviceId, error))
                        }
                    }

                    BluetoothProfile.STATE_DISCONNECTING -> {
                        trySend(BleConnectionResult.Disconnecting(deviceId))
                    }

                    BluetoothProfile.STATE_DISCONNECTED -> {
                        Log.d(TAG, "Disconnected from $deviceId")
                        closeGattInternal()
                        trySend(BleConnectionResult.Disconnected(deviceId))
                        close()
                    }
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
                if (status == BluetoothGatt.GATT_SUCCESS) {
                    Log.d(TAG, "Services discovered successfully for $deviceId")
                    trySend(BleConnectionResult.Connected(deviceId))
                } else {
                    Log.e(TAG, "Service discovery failed with status $status for $deviceId")
                    val error = BleError.GattOperationFailed("Service discovery failed with status: $status")
                    trySend(BleConnectionResult.Error(deviceId, error))
                }
            }
        }

        try {
            bluetoothGatt = device.connectGatt(context, autoConnect, gattCallback, BluetoothDevice.TRANSPORT_LE)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to connect GATT for $deviceId", e)
            val error = BleError.Unknown("Failed to connect GATT: ${e.message ?: "Unknown error"}", e)
            trySend(BleConnectionResult.Error(deviceId, error))
            close()
            return@callbackFlow
        }

        awaitClose {
            disconnectGattInternal()
        }
    }

    @SuppressLint("MissingPermission")
    override fun disconnectGatt() {
        disconnectGattInternal()
    }

    @SuppressLint("MissingPermission")
    private fun disconnectGattInternal() {
        val gatt = bluetoothGatt ?: return
        try {
            Log.d(TAG, "Disconnecting GATT for $deviceId")
            gatt.disconnect()
        } catch (e: Exception) {
            Log.e(TAG, "Error disconnecting GATT for $deviceId", e)
        }
    }

    @SuppressLint("MissingPermission")
    private fun closeGattInternal() {
        val gatt = bluetoothGatt ?: return
        try {
            Log.d(TAG, "Closing GATT for $deviceId")
            gatt.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error closing GATT for $deviceId", e)
        } finally {
            bluetoothGatt = null
        }
    }

    companion object {
        private const val TAG = "BlePeripheral"
    }
}
