package com.stbstore.client

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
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

    applyGradientToBrand(R.id.loginBrand)

    codeInput = findViewById(R.id.code)
    message = findViewById(R.id.message)

    val deviceId = deviceId()
    val info = "Masa aktif: Belum aktif\n\n" +
      "Perangkat: ${Build.MODEL}\n" +
      "Android ${Build.VERSION.RELEASE} · API ${Build.VERSION.SDK_INT}\n" +
      "ID perangkat: $deviceId"
    findViewById<TextView>(R.id.device_info).text = info

    val prefs = getSharedPreferences("stbstore", MODE_PRIVATE)
    if (prefs.getInt("identitySchema", 0) != 1) {
      prefs.edit()
        .remove("deviceId")
        .remove("expiresAt")
        .putInt("identitySchema", 1)
        .apply()
    }

    prefs.getString("deviceId", null)
      ?.takeIf { it.isNotBlank() }
      ?.let { checkExisting(it) }

    findViewById<Button>(R.id.login).setOnClickListener { login() }
    findViewById<Button>(R.id.admin).setOnClickListener { showAdminDialog() }
  }

  private fun deviceId(): String = DeviceIdentity.id(this)

  private fun showAdminDialog() {
    Thread {
      var contact = "Hubungi admin/reseller GTC*APP*STORE Anda."
      try {
        val config = JSONObject(Api.get("/api/config").first)
        contact = config.optString("adminContact").ifBlank { contact }
        val telegram = config.optString("adminTelegram")
        if (telegram.isNotBlank()) contact += "\nTelegram: $telegram"
      } catch (_: Exception) {
      }
      val id = deviceId()
      runOnUiThread {
        AlertDialog.Builder(this)
          .setTitle("Hubungi ADMIN")
          .setMessage("$contact\n\nSertakan ID perangkat ini:\n$id")
          .setPositiveButton("OK", null)
          .show()
      }
    }.start()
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

  private fun applyGradientToBrand(id: Int) {
    val tv = findViewById<TextView>(id) ?: return
    tv.post {
      val w = (tv.width - tv.paddingLeft - tv.paddingRight).coerceAtLeast(1).toFloat()
      tv.paint.shader = android.graphics.LinearGradient(
        0f, 0f, w, 0f,
        intArrayOf(0xFF22D3EE.toInt(), 0xFF22C55E.toInt(), 0xFFFFFFFF.toInt(), 0xFF22D3EE.toInt()),
        null, android.graphics.Shader.TileMode.CLAMP
      )
      tv.invalidate()
      tv.setShadowLayer(6f, 0f, 2f, 0x99000000.toInt())
      tv.startAnimation(android.view.animation.AnimationUtils.loadAnimation(tv.context, com.stbstore.client.R.anim.anime_in))
    }
  }
}
