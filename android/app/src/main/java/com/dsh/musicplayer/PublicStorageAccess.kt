package com.dsh.musicplayer

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.core.content.ContextCompat

/**
 * Android 11+ exposes MANAGE_EXTERNAL_STORAGE, while Android 10 uses legacy shared storage
 * together with READ/WRITE_EXTERNAL_STORAGE. Honor Android 10 does not have the former.
 */
internal object PublicStorageAccess {
    fun isSupported(): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q

    fun canUsePublicDocuments(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager()
        }
        if (Build.VERSION.SDK_INT != Build.VERSION_CODES.Q) return false
        return granted(context, Manifest.permission.READ_EXTERNAL_STORAGE) &&
            granted(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) &&
            Environment.isExternalStorageLegacy()
    }

    @SuppressLint("InlinedApi")
    fun canReadSharedStorage(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager() ||
                granted(context, Manifest.permission.READ_EXTERNAL_STORAGE) ||
                granted(context, Manifest.permission.READ_MEDIA_AUDIO)
        }
        return granted(context, Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    private fun granted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
