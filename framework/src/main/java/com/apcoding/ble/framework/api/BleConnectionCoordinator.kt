/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:29 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import com.apcoding.ble.framework.bluetooth.BleAdapterState
import com.apcoding.ble.framework.bluetooth.models.BleScanResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

interface BleConnectionCoordinator {
    val adapterState: StateFlow<BleAdapterState>

    fun startScan(
        serviceUUIDs: List<String> = emptyList(),
        timeout: Duration = 10.seconds,
    ): Flow<BleScanResult>

    fun stopScan()
}
