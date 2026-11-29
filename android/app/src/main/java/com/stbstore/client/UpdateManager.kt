package com.stbstore.client

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.widget.Toast
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.net.URL

object UpdateManager {
  fun checkAndUpdate(activity: Activity, app: AppInfo) {
    try {
      val manifestText = URL("${StoreConfig.BASE_URL}/api/apps/${app.id}/manifest").readText()
      val manifest = JSONObject(manifestText)
      val serverCode = manifest.getLong("versionCode")

      val installedCode = try {
        val info = activity.packageManager.getPackageInfo(app.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()
      } catch (e: Exception) {
        0L
      }

      if (serverCode <= installedCode) {
        toast(activity, "${app.name} sudah versi terbaru")
        return
      }

      toast(activity, "Mengunduh ${app.name} versi $serverCode…")

      val file = File(activity.filesDir, "${app.id}-${serverCode}.apk")
      val downloadUrl = StoreConfig.BASE_URL + manifest.getString("downloadUrl")
      URL(downloadUrl).openStream().use { input ->
        FileOutputStream(file).use { output -> input.copyTo(output) }
      }

      val expected = manifest.getString("checksum")
      val actual = sha256(file)
      if (!actual.equals(expected, ignoreCase = true)) {
        file.delete()
        toast(activity, "Checksum tidak cocok, update dibatalkan")
        return
      }

      install(activity, file)
    } catch (e: Exception) {
      toast(activity, "Update gagal: ${e.message}")
    }
  }

  private fun sha256(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { raw ->
      DigestInputStream(raw, digest).use { stream ->
        val buffer = ByteArray(8192)
        while (stream.read(buffer) != -1) { }
      }
    }
    return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
  }

  private fun install(activity: Activity, file: File) {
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
    val pendingIntent = PendingIntent.getBroadcast(activity, sessionId, intent, flags)
    session.commit(pendingIntent.intentSender)
    session.close()

    toast(activity, "Menginstal update…")
  }

  private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
  }
}
