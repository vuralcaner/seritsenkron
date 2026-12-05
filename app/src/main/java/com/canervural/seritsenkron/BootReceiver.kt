package com.canervural.seritsenkron

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** TV acildiginda senkronu otomatik baslatir. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!Prefs.autoStart(ctx) || Prefs.userStopped(ctx) || Prefs.address(ctx) == null) return
        if (SyncService.capturing) return
        MainActivity.launchAuto(ctx)
    }
}
