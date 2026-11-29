package com.stbstore.client

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONObject

class MainActivity : Activity() {
  private lateinit var status: TextView
  private lateinit var search: EditText
  private lateinit var adapter: AppAdapter
  private var allApps: List<CatalogApp> = emptyList()

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(R.layout.activity_main)

    status = findViewById(R.id.status)
    search = findViewById(R.id.search)
    adapter = AppAdapter(
      installedCode = { UpdateManager.installedCode(this, it) },
      onClick = { showDetail(it) },
    )

    findViewById<RecyclerView>(R.id.recycler).apply {
      layoutManager = GridLayoutManager(this@MainActivity, 2)
      adapter = this@MainActivity.adapter
    }

    search.addTextChangedListener(object : TextWatcher {
      override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
      override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
        filter()
      }
      override fun afterTextChanged(s: Editable?) {}
    })
  }

  override fun onResume() {
    super.onResume()
    checkAccess()
  }

  private fun deviceId(): String {
    return getSharedPreferences("stbstore", MODE_PRIVATE)
      .getString("deviceId", null) ?: ""
  }

  private fun goLogin() {
    startActivity(Intent(this, LoginActivity::class.java))
    finish()
  }

  private fun checkAccess() {
    val id = deviceId()
    if (id.isBlank()) {
      goLogin()
      return
    }

    status.text = "Memeriksa akses…"
    Thread {
      try {
        val response = JSONObject(Api.get("/api/login/status?deviceId=$id").first)
        if (!response.optBoolean("active")) {
          runOnUiThread { goLogin() }
          return@Thread
        }
        val days = response.optInt("daysLeft")
        runOnUiThread {
          status.text = "Masa aktif sisa $days hari · Update otomatis aktif"
        }
        loadCatalog()
      } catch (e: Exception) {
        runOnUiThread { status.text = "Gagal memeriksa akses: ${e.message}" }
      }
    }.start()
  }

  private fun loadCatalog() {
    Thread {
      try {
        val result = Api.get("/api/catalog")
        val apps = Catalog.parse(result.first, result.second)
        allApps = apps
        runOnUiThread {
          filter()
          Toast.makeText(this, "${apps.size} aplikasi di katalog", Toast.LENGTH_SHORT).show()
        }
        autoUpdate(apps)
      } catch (e: Exception) {
        runOnUiThread { status.text = "Katalog gagal: ${e.message}" }
      }
    }.start()
  }

  private fun filter() {
    val query = search.text.toString().trim()
    val data = if (query.isBlank()) {
      allApps
    } else {
      allApps.filter {
        it.name.contains(query, ignoreCase = true) ||
          it.description.contains(query, ignoreCase = true) ||
          it.category.contains(query, ignoreCase = true)
      }
    }
    adapter.submit(data)
  }

  private fun autoUpdate(apps: List<CatalogApp>) {
    var updated = 0
    for (app in apps) {
      val latest = app.latest ?: continue
      if (latest.versionCode > UpdateManager.installedCode(this, app.packageName)) {
        val result = UpdateManager.install(this, app, latest)
        if (result.startsWith("Menginstal")) updated++
      }
    }
    if (updated > 0) {
      runOnUiThread {
        status.text = "${status.text} · $updated update dipasang"
      }
    }
  }

  private fun showDetail(app: CatalogApp) {
    val latest = app.latest
    val installed = UpdateManager.installedCode(this, app.packageName)
    val message = buildString {
      append(app.description.ifBlank { "Tanpa deskripsi" })
      append("\n\nPackage: ${app.packageName}")
      if (latest != null) {
        append("\nVersi: ${latest.version} (${latest.versionCode})")
        append("\nUkuran: ${latest.size / 1024} KB")
        if (latest.changelog.isNotBlank()) append("\n\nCatatan: ${latest.changelog}")
      }
      if (installed > 0L) append("\n\nTerpasang: v$installed")
    }

    val upToDate = latest != null && installed >= latest.versionCode
    val action = if (installed > 0L && upToDate) "Buka" else "Unduh / Pasang"

    AlertDialog.Builder(this)
      .setTitle(app.name)
      .setMessage(message)
      .setNegativeButton("Batal", null)
      .setPositiveButton(action) { _, _ ->
        if (action == "Buka") {
          UpdateManager.open(this, app.packageName)
        } else if (latest != null) {
          Thread {
            val result = UpdateManager.install(this, app, latest)
            runOnUiThread { Toast.makeText(this, result, Toast.LENGTH_LONG).show() }
          }.start()
        }
      }
      .show()
  }
}
