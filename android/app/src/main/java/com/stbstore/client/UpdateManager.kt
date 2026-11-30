package com.stbstore.client

import android.app.Activity
import android.app.AlertDialog
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest

object UpdateManager {
  fun installedCode(context: Context, packageName: String): Long {
    return try {
      val info = context.packageManager.getPackageInfo(packageName, 0)
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
    } catch (_: Exception) {
      0L
    }
  }

  fun install(activity: Activity, app: CatalogApp, latest: CatalogLatest): String {
    try {
      val installed = installedCode(activity, app.packageName)
      if (installed >= latest.versionCode) return "${app.name} sudah versi terbaru"

      val file = File(activity.filesDir, "${app.id}-${latest.versionCode}.apk")
      var actual = if (file.exists()) sha256(file) else ""

      if (!actual.equals(latest.checksum, ignoreCase = true)) {
        val downloadUrl = StoreConfig.BASE_URL + latest.downloadUrl
        val connection = URL(downloadUrl).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 60_000
        connection.inputStream.use { input ->
          FileOutputStream(file).use { output -> input.copyTo(output) }
        }
        connection.disconnect()
        actual = sha256(file)
      }
      if (!actual.equals(latest.checksum, ignoreCase = true)) {
        file.delete()
        return "Checksum tidak cocok, pemasangan dibatalkan"
      }

      return installApk(activity, file, "${app.name} v${latest.version}")
    } catch (e: Exception) {
      return "Gagal: ${e.message}"
    }
  }

  fun installFile(activity: Activity, file: File): String {
    return try {
      installApk(activity, file, "APK lokal")
    } catch (e: Exception) {
      "Gagal: ${e.message}"
    }
  }

  fun open(activity: Activity, packageName: String) {
    val intent = activity.packageManager.getLaunchIntentForPackage(packageName)
    if (intent == null) {
      toast(activity, "Aplikasi tidak bisa dibuka")
      return
    }
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    activity.startActivity(intent)
  }

  private fun installApk(activity: Activity, file: File, label: String): String {
    val unknownBlocked = try {
      Settings.Global.getInt(activity.contentResolver, "install_non_market_apps") == 0
    } catch (_: Exception) {
      false
    }
    if (unknownBlocked || (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !activity.packageManager.canRequestPackageInstalls())) {
      activity.runOnUiThread {
        AlertDialog.Builder(activity)
          .setTitle("Izin pasang APK")
          .setMessage(
            if (unknownBlocked) {
              "STB belum mengizinkan pemasangan dari sumber tidak dikenal. " +
                "Buka Setelan → Keamanan/Privasi → aktifkan Sumber tidak dikenal, " +
                "lalu tekan PASANG/UPDATE lagi."
            } else {
              "GTC*APP*STORE belum diizinkan memasang aplikasi tidak dikenal. " +
                "Pilih Setelan, aktifkan izin untuk GTC*APP*STORE, lalu tekan PASANG/UPDATE lagi."
            },
          )
          .setPositiveButton("Buka Setelan") { _, _ ->
            val appUri = Uri.parse("package:${activity.packageName}")
            try {
              activity.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, appUri))
            } catch (_: Exception) {
              activity.startActivity(Intent(Settings.ACTION_SECURITY_SETTINGS))
            }
          }
          .setNegativeButton("Batal", null)
          .show()
      }
      return "Izinkan pasang aplikasi tidak dikenal dulu"
    }

    val uri = FileProvider.getUriForFile(activity, "${activity.packageName}.fileprovider", file)
    val intent = Intent(Intent.ACTION_VIEW).apply {
      setDataAndType(uri, "application/vnd.android.package-archive")
      addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
      addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    activity.runOnUiThread { activity.startActivity(intent) }
    return "Membuka installer: $label"
  }

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { raw ->
      DigestInputStream(raw, digest).use { stream ->
        val buffer = ByteArray(8192)
        while (stream.read(buffer) != -1) {
        }
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
  }

  private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
  }
}
