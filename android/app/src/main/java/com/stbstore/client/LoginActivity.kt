package com.stbstore.client

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject

class LoginActivity : Activity() {
  private lateinit var codeInput: EditText
  private lateinit var message: TextView

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(R.layout.activity_login)

    codeInput = findViewById(R.id.code)
    message = findViewById(R.id.message)

    val deviceId = deviceId()
    val info = "Masa aktif: Belum aktif\n\n" +
      "Perangkat: ${Build.MODEL}\n" +
      "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}\n" +
      "ID perangkat: $deviceId"
    findViewById<TextView>(R.id.device_info).text = info

    getSharedPreferences("stbstore", MODE_PRIVATE)
      .getString("deviceId", null)
      ?.takeIf { it.isNotBlank() }
      ?.let { checkExisting(it) }

    findViewById<Button>(R.id.login).setOnClickListener { login() }
    findViewById<Button>(R.id.admin).setOnClickListener {
      AlertDialog.Builder(this)
        .setTitle("Hubungi ADMIN")
        .setMessage("Minta kode akses kepada admin/reseller STB Store Anda. Sertakan ID perangkat di bawah ini.")
        .setPositiveButton("OK", null)
        .show()
    }
  }

  private fun deviceId(): String {
    return Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"
  }

  private fun checkExisting(id: String) {
    Thread {
      try {
        val response = JSONObject(Api.get("/api/login/status?deviceId=$id").first)
        if (response.optBoolean("active")) {
          runOnUiThread {
            startActivity(Intent(this, MainActivity::class.java))
            finish()
          }
        }
      } catch (_: Exception) {
      }
    }.start()
  }

  private fun login() {
    val code = codeInput.text.toString().trim()
    if (code.isBlank()) {
      message.text = "Kode akses wajib diisi"
      return
    }

    message.text = "Memeriksa kode login…"
    findViewById<Button>(R.id.login).isEnabled = false

    Thread {
      try {
        val payload = JSONObject()
          .put("code", code)
          .put("deviceId", deviceId())
          .put("model", Build.MODEL)
          .put("android", Build.VERSION.RELEASE)
        val response = JSONObject(Api.postJson("/api/login", payload))
        val expiresAt = response.getLong("expiresAt")

        getSharedPreferences("stbstore", MODE_PRIVATE).edit()
          .putString("deviceId", deviceId())
          .putLong("expiresAt", expiresAt)
          .apply()

        runOnUiThread {
          Toast.makeText(this, "Login berhasil", Toast.LENGTH_SHORT).show()
          startActivity(Intent(this, MainActivity::class.java))
          finish()
        }
      } catch (e: Exception) {
        runOnUiThread {
          message.text = e.message ?: "Login gagal"
          findViewById<Button>(R.id.login).isEnabled = true
        }
      }
    }.start()
  }
}
