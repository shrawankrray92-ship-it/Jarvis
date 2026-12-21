package com.example.jarvis

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            try {
                context.startForegroundService(Intent(context, JarvisService::class.java))
            } catch (e: Exception) {
                // कुछ फ़ोन रीस्टार्ट के बाद अपने-आप चालू होने नहीं देते
            }
        }
    }
}
