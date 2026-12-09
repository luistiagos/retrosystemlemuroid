package com.swordfish.lemuroid.app.shared.library

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.swordfish.lemuroid.lib.storage.SmartStoragePicker

class MediaMountedReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action == Intent.ACTION_MEDIA_MOUNTED) {
            val appContext = context.applicationContext
            SmartStoragePicker.invalidateCache()
            LibraryIndexScheduler.triggerCatalogQuickLoadAsync(appContext)
            LibraryIndexScheduler.scheduleManualLibrarySync(appContext)
        }
    }
}
