/*
 * Created by AmOL-PiNGALE on 29/11/26, 3:30 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.models

import android.bluetooth.BluetoothDevice

/**
 * Represents a discovered Bluetooth Low Energy (BLE) device with its scan record details.
 *
 * @property device The underlying Android [BluetoothDevice].
 * @property name The advertised device name or device name, or null if unadvertised.
 * @property address The MAC address or unique identifier of the device.
 * @property rssi The Received Signal Strength Indicator in dBm.
 * @property serviceUuids List of advertised service UUID strings.
 * @property manufacturerData Map of manufacturer IDs to their raw payload byte arrays.
 * @property isConnectable Whether the device advertises as connectable.
 * @property timestampNanos System timestamp in nanoseconds when this scan result was received.
 * @property rawScanRecord Raw advertisement bytes payload, or null if unavailable.
 */
data class BleDevice(
    val device: BluetoothDevice,
    val name: String?,
    val address: String,
    val rssi: Int,
    val serviceUuids: List<String> = emptyList(),
    val manufacturerData: Map<Int, ByteArray> = emptyMap(),
    val isConnectable: Boolean = true,
    val timestampNanos: Long = 0L,
    val rawScanRecord: ByteArray? = null,
) {
    /**
     * User-friendly display name, returning [name] if available and non-blank,
     * or a fallback string containing the device address.
     */
    val displayName: String
        get() = name?.takeIf { it.isNotBlank() } ?: "Unnamed Device ($address)"

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as BleDevice

        if (address != other.address) return false
        if (rssi != other.rssi) return false
        if (timestampNanos != other.timestampNanos) return false

        return true
    }

    override fun hashCode(): Int {
        var result = address.hashCode()
        result = 31 * result + rssi
        result = 31 * result + timestampNanos.hashCode()
        return result
    }
}
