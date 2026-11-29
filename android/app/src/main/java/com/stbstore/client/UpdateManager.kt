package com.stbstore.client

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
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
    val installer = activity.packageManager.packageInstaller
    val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
    val sessionId = installer.createSession(params)
    val session = installer.openSession(sessionId)

    session.openWrite("base.apk", 0, file.length()).use { out ->
      file.inputStream().use { it.copyTo(out) }
      session.fsync(out)
    }

    val intent = Intent(activity, InstallResultReceiver::class.java)
    val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    val pending = PendingIntent.getBroadcast(activity, sessionId, intent, flags)
    session.commit(pending.intentSender)
    session.close()

    return "Menginstal $label…"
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
