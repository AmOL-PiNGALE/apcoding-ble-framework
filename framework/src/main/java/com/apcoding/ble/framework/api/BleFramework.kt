/*
 * Created by AmOL-PiNGALE on 29/11/26, 12:35 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.api

import android.content.Context

object BleFramework {

    fun create(context: Context): BleConnectionCoordinator {
        return BleConnectionCoordinatorImpl(
            context.applicationContext
        )
    }
}