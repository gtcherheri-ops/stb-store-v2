package com.stbstore.client

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class UpdateAlertReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val pending = goAsync()
    Thread {
      try {
        val alerts = UpdateAlerts.fetch(context).first
        UpdateAlerts.notify(context, alerts)
      } catch (_: Exception) {
      } finally {
        pending.finish()
      }
    }.start()
  }
}
