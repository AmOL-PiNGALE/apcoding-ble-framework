/*
 * Created by AmOL-PiNGALE on 29/11/26, 1:35 pm
 *
 * Copyright (c) 2026 APCoding
 * All rights reserved.
 */

package com.apcoding.ble.framework.utils

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.ActivityCompat

/**
 * Helper utility for checking required Bluetooth Low Energy (BLE) runtime permissions.
 */
class BlePermissionChecker(private val context: Context) {

    /**
     * Checks whether all required BLE permissions for the device's Android version are granted.
     * Logs an error message for any missing permission.
     *
     * @return `true` if all required permissions are granted, `false` otherwise.
     */
    fun checkAllRequiredPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val hasScanPermission = hasBleScanPermission()
            val hasConnectPermission = hasBleConnectPermission()

            if (!hasScanPermission) Log.e(TAG, "BLUETOOTH_SCAN permission is not granted")
            if (!hasConnectPermission) Log.e(TAG, "BLUETOOTH_CONNECT permission is not granted")

            hasScanPermission && hasConnectPermission
        } else {
            val hasLocationPermission = hasFineLocationPermission()

            if (!hasLocationPermission) Log.e(TAG, "ACCESS_FINE_LOCATION permission is not granted")

            hasLocationPermission
        }
    }

    /**
     * Checks if [Manifest.permission.BLUETOOTH_SCAN] permission is granted (Android 12+ / API 31+).
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun hasBleScanPermission(): Boolean = ActivityCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_SCAN,
    ) == PackageManager.PERMISSION_GRANTED

    /**
     * Checks if [Manifest.permission.BLUETOOTH_CONNECT] permission is granted (Android 12+ / API 31+).
     */
    @RequiresApi(Build.VERSION_CODES.S)
    private fun hasBleConnectPermission(): Boolean = ActivityCompat.checkSelfPermission(
        context,
        Manifest.permission.BLUETOOTH_CONNECT,
    ) == PackageManager.PERMISSION_GRANTED

    /**
     * Checks if [Manifest.permission.ACCESS_FINE_LOCATION] permission is granted (Android 11 & lower).
     */
    private fun hasFineLocationPermission(): Boolean = ActivityCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED

    companion object {
        private const val TAG = "BlePermissionChecker"
    }
}