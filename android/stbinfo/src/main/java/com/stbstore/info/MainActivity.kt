package com.stbstore.info

import android.app.Activity
import android.os.Build
import android.os.Bundle
import android.widget.TextView
import java.net.Inet4Address
import java.net.NetworkInterface

class MainActivity : Activity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(R.layout.activity_info)

    val metrics = resources.displayMetrics
    val info = listOf(
      "Perangkat: ${Build.MODEL}",
      "Merek: ${Build.BRAND}",
      "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
      "Alamat IP: ${localIp()}",
      "Layar: ${metrics.widthPixels} x ${metrics.heightPixels} px",
      "dpi: ${metrics.densityDpi}",
    )

    findViewById<TextView>(R.id.info).text = info.joinToString("\n\n")
  }

  private fun localIp(): String {
    return NetworkInterface.getNetworkInterfaces().toList()
      .flatMap { it.inetAddresses.toList() }
      .filterIsInstance<Inet4Address>()
      .firstOrNull { !it.isLoopbackAddress }
      ?.hostAddress ?: "(tidak tersedia)"
  }
}
