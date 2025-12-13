package com.ghosttouch.blocker.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import com.ghosttouch.blocker.service.TouchBlockerService
import com.ghosttouch.blocker.utils.LogManager
import com.ghosttouch.blocker.utils.PreferencesManager

class BootReceiver : BroadcastReceiver() {
    
    companion object {
        private const val TAG = "BootReceiver"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            LogManager.i(TAG, "Boot completed received")
            
            val prefsManager = PreferencesManager(context)
            if (prefsManager.serviceEnabled) {
                LogManager.i(TAG, "Service was enabled, starting TouchBlockerService...")
                
                val serviceIntent = Intent(context, TouchBlockerService::class.java).apply {
                    action = TouchBlockerService.ACTION_START
                }
                
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(serviceIntent)
                } else {
                    context.startService(serviceIntent)
                }
            } else {
                LogManager.i(TAG, "Service was disabled, not starting.")
            }
        }
    }
}
