package com.stbstore.client

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import org.json.JSONObject

object UpdateAlerts {
  private const val PREF_SINCE = "alertSince"
  private const val CHANNEL_ID = "stbstore-updates"
  private const val NOTIFICATION_ID = 2001

  data class Alert(
    val appId: String,
    val name: String,
    val packageName: String,
    val version: String,
    val versionCode: Long,
    val changelog: String,
    val createdAt: Long,
  )

  private fun prefs(context: Context) = context.getSharedPreferences("stbstore", Context.MODE_PRIVATE)

  fun schedule(context: Context) {
    val intent = Intent(context, UpdateAlertReceiver::class.java)
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    val pending = PendingIntent.getBroadcast(context, 1001, intent, flags)
    val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    alarm.setInexactRepeating(
      AlarmManager.ELAPSED_REALTIME_WAKEUP,
      SystemClock.elapsedRealtime() + 60_000,
      60_000,
      pending,
    )
  }

  fun fetch(context: Context): Pair<List<Alert>, Long> {
    val since = prefs(context).getLong(PREF_SINCE, 0L)
    val response = JSONObject(Api.get("/api/update-alerts?since=$since").first)
    val serverTime = response.optLong("serverTime", System.currentTimeMillis())
    val array = response.optJSONArray("data")
    val alerts = mutableListOf<Alert>()
    if (array != null) {
      for (i in 0 until array.length()) {
        val item = array.getJSONObject(i)
        val packageName = item.optString("package_name")
        val versionCode = item.optLong("version_code")
        if (versionCode <= UpdateManager.installedCode(context, packageName)) continue
        alerts.add(
          Alert(
            appId = item.optString("app_id"),
            name = item.optString("name"),
            packageName = packageName,
            version = item.optString("version"),
            versionCode = versionCode,
            changelog = item.optString("changelog"),
            createdAt = item.optLong("created_at"),
          ),
        )
      }
    }
    prefs(context).edit().putLong(PREF_SINCE, serverTime).apply()
    return alerts to serverTime
  }

  fun canNotify(context: Context): Boolean {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
    return context.checkSelfPermission(
      android.Manifest.permission.POST_NOTIFICATIONS,
    ) == PackageManager.PERMISSION_GRANTED
  }

  fun requestNotificationPermission(context: Context) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    if (canNotify(context)) return
    if (context is android.app.Activity) {
      context.requestPermissions(
        arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),
        3001,
      )
    }
  }

  fun notify(context: Context, alerts: List<Alert>) {
    if (alerts.isEmpty() || !canNotify(context)) return
    val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      val channel = NotificationChannel(
        CHANNEL_ID,
        "Pembaruan aplikasi",
        NotificationManager.IMPORTANCE_DEFAULT,
      )
      channel.description = "Siaran update aplikasi dari GTC*APP*STORE"
      manager.createNotificationChannel(channel)
    }

    val open = Intent(context, MainActivity::class.java).apply {
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
    }
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    val pending = PendingIntent.getActivity(context, 0, open, flags)

    val title = if (alerts.size == 1) {
      "Update tersedia: ${alerts.first().name}"
    } else {
      "${alerts.size} aplikasi punya pembaruan"
    }
    val text = alerts.joinToString(" · ") { "${it.name} ${it.version}" }

    val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      Notification.Builder(context, CHANNEL_ID)
    } else {
      @Suppress("DEPRECATION")
      Notification.Builder(context)
    }
    val notification = builder
      .setSmallIcon(R.drawable.ic_launcher)
      .setContentTitle(title)
      .setContentText(text)
      .setStyle(Notification.BigTextStyle().bigText(text))
      .setContentIntent(pending)
      .setAutoCancel(true)
      .build()
    manager.notify(NOTIFICATION_ID, notification)
  }
}
