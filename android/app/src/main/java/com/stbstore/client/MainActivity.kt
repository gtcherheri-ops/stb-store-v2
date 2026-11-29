package com.stbstore.client

import android.app.Activity
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONObject
import java.net.URL

class MainActivity : Activity() {
  private lateinit var status: TextView
  private lateinit var adapter: AppAdapter

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(R.layout.activity_main)

    status = findViewById(R.id.status)
    adapter = AppAdapter { app ->
      Thread { UpdateManager.checkAndUpdate(this, app) }.start()
    }

    findViewById<RecyclerView>(R.id.recycler).apply {
      layoutManager = LinearLayoutManager(this@MainActivity)
      adapter = this@MainActivity.adapter
    }

    loadApps()
  }

  private fun loadApps() {
    Thread {
      try {
        val response = URL("${StoreConfig.BASE_URL}/api/apps").readText()
        val array = JSONObject(response).getJSONArray("data")
        val apps = mutableListOf<AppInfo>()

        for (i in 0 until array.length()) {
          val item = array.getJSONObject(i)
          val latest = item.optJSONObject("latest")
          apps.add(
            AppInfo(
              id = item.getString("id"),
              name = item.getString("name"),
              packageName = item.getString("package_name"),
              description = item.optString("description"),
              versionCode = latest?.optLong("versionCode") ?: 0L,
            ),
          )
        }

        runOnUiThread {
          adapter.submit(apps)
          status.text = "${apps.size} aplikasi ditemukan"
        }
      } catch (e: Exception) {
        runOnUiThread {
          status.text = "Gagal memuat: ${e.message}"
          Toast.makeText(this, "Cek alamat server di StoreConfig", Toast.LENGTH_LONG).show()
        }
      }
    }.start()
  }
}
