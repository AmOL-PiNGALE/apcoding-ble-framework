/*
 * Created by AmOL-PiNGALE on 16/12/26, 10:58 pm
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
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.logger.api.APCodingLogger
import com.apcoding.logger.api.Logger
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Thin internal platform seam isolating Android [BluetoothGatt] operations from [BlePeripheralImpl].
 */
internal interface BleGattEngine {

    /**
     * Handle representing an active platform GATT connection that can discover services and be closed once.
     */
    interface GattHandle {
        /**
         * Initiates service discovery on the connected GATT client.
         */
        fun discoverServices(): Boolean

        /**
         * Disconnects and closes the underlying GATT client. Safe to call multiple times.
         */
        fun close()
    }

    /**
     * Callback listener invoked by [BleGattEngine] when GATT connection or discovery events arrive.
     */
    interface GattListener {
        fun onConnected()
        fun onDisconnecting()
        fun onDisconnected(status: Int)
        fun onConnectionFailed(status: Int)
        fun onServicesDiscovered(isSuccess: Boolean, status: Int)
    }

    /**
     * Checks whether the Bluetooth adapter is available and enabled.
     *
     * @return `null` if GATT connection can start, or a [BleError] describing why it cannot.
     */
    fun checkAvailabilityError(): BleError?

    /**
     * Initiates a GATT connection to [deviceId] and delivers lifecycle callbacks to [listener].
     */
    fun connect(deviceId: String, autoConnect: Boolean, listener: GattListener): GattHandle
}

/**
 * Android platform implementation of [BleGattEngine] backed by [BluetoothGatt].
 */
internal class AndroidBleGattEngine(private val context: Context, private val logger: Logger = APCodingLogger) :
    BleGattEngine {

    private val bluetoothManager: BluetoothManager? by lazy {
        context.getSystemService(BluetoothManager::class.java)
    }

    private val bluetoothAdapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    override fun checkAvailabilityError(): BleError? {
        val adapter = bluetoothAdapter
        if (adapter == null) {
            logger.e(TAG, message = "Bluetooth adapter is unavailable on this device")
            return BleError.BluetoothUnavailable
        }

        if (!adapter.isEnabled) {
            logger.e(TAG, message = "Bluetooth is disabled")
            return BleError.BluetoothDisabled
        }

        return null
    }

    @SuppressLint("MissingPermission")
    override fun connect(
        deviceId: String,
        autoConnect: Boolean,
        listener: BleGattEngine.GattListener
    ): BleGattEngine.GattHandle {
        val adapter = bluetoothAdapter
            ?: throw IllegalStateException("Bluetooth adapter is unavailable")

        val device = adapter.getRemoteDevice(deviceId)
        val callback = ActiveGattCallback(listener, logger)
        val gatt = connectDeviceGatt(device, autoConnect, callback)
            ?: throw IllegalStateException("connectGatt returned null for $deviceId")

        return object : BleGattEngine.GattHandle {
            private val isClosed = AtomicBoolean(false)

            override fun discoverServices(): Boolean {
                if (isClosed.get()) return false
                return gatt.discoverServices()
            }

            override fun close() {
                if (!isClosed.compareAndSet(false, true)) return
                callback.clearListener()
                try {
                    gatt.disconnect()
                } catch (e: Exception) {
                    logger.e(TAG, e, "Error disconnecting GATT for $deviceId")
                }
                try {
                    gatt.close()
                    logger.d(TAG, "Closed GATT for $deviceId")
                } catch (e: Exception) {
                    logger.e(TAG, e, "Error closing GATT for $deviceId")
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    private fun connectDeviceGatt(
        device: BluetoothDevice,
        autoConnect: Boolean,
        callback: BluetoothGattCallback
    ): BluetoothGatt? = device.connectGatt(context, autoConnect, callback, BluetoothDevice.TRANSPORT_LE)

    private class ActiveGattCallback(initialListener: BleGattEngine.GattListener, private val logger: Logger) :
        BluetoothGattCallback() {

        @Volatile
        private var listener: BleGattEngine.GattListener? = initialListener

        fun clearListener() {
            listener = null
        }

        override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
            val activeListener = listener ?: return
            logger.d(TAG, "onConnectionStateChange: status=$status, newState=$newState")

            if (status != BluetoothGatt.GATT_SUCCESS) {
                logger.e(TAG, message = "GATT status error: $status")
                activeListener.onConnectionFailed(status)
                return
            }

            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> activeListener.onConnected()
                BluetoothProfile.STATE_DISCONNECTING -> activeListener.onDisconnecting()
                BluetoothProfile.STATE_DISCONNECTED -> activeListener.onDisconnected(status)
            }
        }

        override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
            val activeListener = listener ?: return
            activeListener.onServicesDiscovered(
                isSuccess = status == BluetoothGatt.GATT_SUCCESS,
                status = status
            )
        }
    }

    companion object {
        private const val TAG = "AndroidBleGattEngine"
    }
}
