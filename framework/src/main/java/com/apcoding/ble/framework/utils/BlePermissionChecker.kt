/*
 * Created by AmOL-PiNGALE on 29/11/26, 1:35 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import com.apcoding.ble.framework.bluetooth.errors.BleError
import com.apcoding.logger.api.APCodingLogger
import com.apcoding.logger.api.Logger

/**
 * Checks BLE runtime permissions (Android 12+ scan/connect split) and
 * Android 10–11 location permission and system location-service prerequisites.
 */
internal class BlePermissionChecker(context: Context, private val logger: Logger = APCodingLogger) :
    PermissionChecker {

    private val appContext = context.applicationContext
    private val locationManager: LocationManager? by lazy {
        appContext.getSystemService(LocationManager::class.java)
    }

    override fun checkScanPermissionError(): BleError? = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (hasPermission(Manifest.permission.BLUETOOTH_SCAN)) {
                null
            } else {
                logger.e(TAG, message = "BLUETOOTH_SCAN permission is not granted")
                BleError.NoBluetoothPermission
            }
        }

        !hasPermission(Manifest.permission.ACCESS_FINE_LOCATION) -> {
            logger.e(TAG, message = "ACCESS_FINE_LOCATION permission is not granted")
            BleError.NoLocationPermission
        }

        !isLocationEnabled() -> {
            logger.e(TAG, message = "Location services are disabled")
            BleError.LocationDisabled
        }

        else -> {
            null
        }
    }

    override fun checkConnectPermissionError(): BleError? = if (hasConnectPermission()) {
        null
    } else {
        logger.e(TAG, message = "BLUETOOTH_CONNECT permission is not granted")
        BleError.NoBluetoothPermission
    }

    override fun hasConnectPermission(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
        hasPermission(Manifest.permission.BLUETOOTH_CONNECT)

    private fun hasPermission(permission: String): Boolean =
        ContextCompat.checkSelfPermission(appContext, permission) == PackageManager.PERMISSION_GRANTED

    private fun isLocationEnabled(): Boolean =
        locationManager?.let { LocationManagerCompat.isLocationEnabled(it) } ?: false

    companion object {
        private const val TAG = "BlePermissionChecker"
    }
}
