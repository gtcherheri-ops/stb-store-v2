package com.stbstore.client

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.widget.Toast

class InstallResultReceiver : BroadcastReceiver() {
  override fun onReceive(context: Context, intent: Intent) {
    val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)

    val message = when (status) {
      PackageInstaller.STATUS_SUCCESS -> "Install berhasil"
      PackageInstaller.STATUS_PENDING_USER_ACTION -> {
        @Suppress("DEPRECATION")
        val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        if (confirm != null) {
          context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        "Perlu konfirmasi user"
      }
      else -> intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        ?: "Install gagal (status $status)"
    }

    Toast.makeText(context, message, Toast.LENGTH_LONG).show()
    context.sendBroadcast(
      Intent("com.stbstore.client.INSTALL_RESULT")
        .setPackage(context.packageName)
        .putExtra("status", status)
        .putExtra("message", message),
    )
  }
}
