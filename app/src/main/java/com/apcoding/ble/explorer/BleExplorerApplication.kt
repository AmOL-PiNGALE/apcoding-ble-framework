/*
 * Created by AmOL-PiNGALE on 05/12/26, 10:32 am
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.explorer

import android.app.Application
import com.apcoding.ble.framework.api.BleConnectionCoordinator
import com.apcoding.ble.framework.api.BleFramework
import com.apcoding.ble.framework.api.BleLogLevel
import com.apcoding.ble.framework.api.BleLoggingConfig

class BleExplorerApplication : Application() {

    lateinit var bleCoordinator: BleConnectionCoordinator
        private set

    override fun onCreate() {
        super.onCreate()

        bleCoordinator = BleFramework.create(
            context = this,
            loggingConfig = BleLoggingConfig(
                isEnabled = true,
                consoleMinLogLevel = BleLogLevel.DEBUG,
                isFileLoggingEnabled = true,
                fileMinLogLevel = BleLogLevel.DEBUG,
                fileNamePrefix = "BleExplorer"
            )
        )
    }
}
