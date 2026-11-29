/*
 * Created by AmOL-PiNGALE on 29/11/26, 5:51 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.bluetooth.models

import com.apcoding.ble.framework.bluetooth.errors.BleError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BleConnectionResultTest {

    @Test
    fun testConnectionStatesEnum() {
        val states = BleConnectionState.entries
        assertEquals(4, states.size)
        assertTrue(states.contains(BleConnectionState.Disconnected))
        assertTrue(states.contains(BleConnectionState.Connecting))
        assertTrue(states.contains(BleConnectionState.Connected))
        assertTrue(states.contains(BleConnectionState.Disconnecting))
    }

    @Test
    fun testConnectionResultClasses() {
        val deviceId = "00:11:22:33:44:55"

        val connecting = BleConnectionResult.Connecting(deviceId)
        assertEquals(deviceId, connecting.deviceId)

        val connected = BleConnectionResult.Connected(deviceId)
        assertEquals(deviceId, connected.deviceId)

        val disconnecting = BleConnectionResult.Disconnecting(deviceId)
        assertEquals(deviceId, disconnecting.deviceId)

        val disconnected = BleConnectionResult.Disconnected(deviceId)
        assertEquals(deviceId, disconnected.deviceId)

        val errorResult = BleConnectionResult.Error(deviceId, BleError.BluetoothDisabled)
        assertEquals(deviceId, errorResult.deviceId)
        assertEquals(BleError.BluetoothDisabled, errorResult.error)
    }
}
