/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:29 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import kotlin.time.Duration

interface BleConnectionCoordinator {
    suspend fun startScan(serviceUUIDs: List<String>, timeout: Duration)
    suspend fun stopScan()
}
