/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:35 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import android.content.Context
import com.apcoding.logger.api.APCodingLogger

/**
 * Main factory object for initializing the APCoding BLE framework.
 */
object BleFramework {

    /**
     * Creates and returns a process-lifecycle-aware [BleConnectionCoordinator] instance.
     *
     * @param context The application or component [Context].
     * @param loggingConfig Optional logging flags to enable/disable logging and file output.
     * @return An initialized [BleConnectionCoordinator] instance.
     */
    fun create(context: Context, loggingConfig: BleLoggingConfig = BleLoggingConfig()): BleConnectionCoordinator {
        val appContext = context.applicationContext
        APCodingLogger.initialize(appContext, loggingConfig.toLoggerConfig())
        return BleConnectionCoordinatorImpl(appContext)
    }

    /**
     * Updates the active logging configuration at runtime.
     *
     * @param loggingConfig New logging flags controlling console and file output.
     */
    fun updateLoggingConfig(loggingConfig: BleLoggingConfig) {
        APCodingLogger.updateConfig(loggingConfig.toLoggerConfig())
    }
}
