/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:35 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import android.content.Context

/**
 * Main factory object for initializing the APCoding BLE framework.
 */
object BleFramework {

    /**
     * Creates and returns a process-lifecycle-aware [BleConnectionCoordinator] instance.
     *
     * @param context The application or component [Context].
     * @return An initialized [BleConnectionCoordinator] instance.
     */
    fun create(context: Context): BleConnectionCoordinator {
        return BleConnectionCoordinatorImpl(
            context.applicationContext
        )
    }
}
