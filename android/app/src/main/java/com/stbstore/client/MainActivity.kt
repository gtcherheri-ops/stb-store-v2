package com.stbstore.client

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import kotlin.math.ceil

class MainActivity : Activity() {
  private lateinit var status: TextView
  private lateinit var updateInfo: TextView
  private lateinit var search: EditText
  private lateinit var categories: LinearLayout
  private lateinit var adapter: AppAdapter
  private var allApps: List<CatalogApp> = emptyList()
  private var mode = "all"

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(R.layout.activity_main)

    status = findViewById(R.id.status)
    updateInfo = findViewById(R.id.updateInfo)
    search = findViewById(R.id.search)
    categories = findViewById(R.id.categories)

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
      override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = filter()
      override fun afterTextChanged(s: Editable?) {}
    })

    findViewById<Button>(R.id.menu).setOnClickListener { showMenu() }
  }

  override fun onResume() {
    super.onResume()
    checkAccess()
  }

  private fun prefs() = getSharedPreferences("stbstore", MODE_PRIVATE)

  private fun deviceId(): String = prefs().getString("deviceId", null) ?: ""

  private fun hardwareId(): String =
    Settings.Secure.getString(contentResolver, Settings.Secure.ANDROID_ID) ?: "unknown"

  private fun autoUpdateEnabled(): Boolean = prefs().getBoolean("autoUpdate", true)

  private fun daysLeft(): Long {
    val expires = prefs().getLong("expiresAt", 0L)
    return ceil((expires - System.currentTimeMillis()) / 86_400_000.0).toLong().coerceAtLeast(0)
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
        val serverDays = response.optInt("daysLeft")
        prefs().edit()
          .putLong("expiresAt", response.optLong("expiresAt", prefs().getLong("expiresAt", 0L)))
          .apply()
        runOnUiThread {
          status.text = "Masa aktif sisa $serverDays hari · " +
            if (autoUpdateEnabled()) "Update otomatis aktif" else "Update otomatis nonaktif"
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
          buildCategories()
          filter()
          updateInfo.text = "Pembaruan: ${updatable().size} aplikasi · ${apps.size} di katalog"
        }
        if (autoUpdateEnabled()) autoUpdate(apps)
      } catch (e: Exception) {
        runOnUiThread { updateInfo.text = "Katalog gagal: ${e.message}" }
      }
    }.start()
  }

  private fun buildCategories() {
    categories.removeAllViews()
    val names = mutableListOf("Semua", "Terpasang", "Pembaruan")
    names.addAll(
      allApps.map { it.category }.filter { it.isNotBlank() }.distinct().sorted(),
    )

    for (name in names) {
      val button = Button(this)
      button.text = name
      button.isFocusable = true
      button.setOnClickListener {
        mode = when (name) {
          "Semua" -> "all"
          "Terpasang" -> "installed"
          "Pembaruan" -> "update"
          else -> "category:$name"
        }
        filter()
      }
      categories.addView(button)
    }
  }

  private fun updatable(): List<CatalogApp> = allApps.filter { app ->
    val latest = app.latest?.versionCode ?: 0L
    latest > UpdateManager.installedCode(this, app.packageName)
  }

  private fun filter() {
    val base = when {
      mode == "installed" -> allApps.filter { UpdateManager.installedCode(this, it.packageName) > 0L }
      mode == "update" -> updatable()
      mode.startsWith("category:") -> {
        val category = mode.removePrefix("category:")
        allApps.filter { it.category == category }
      }
      else -> allApps
    }

    val query = search.text.toString().trim()
    val data = if (query.isBlank()) {
      base
    } else {
      base.filter {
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
        if (UpdateManager.install(this, app, latest).startsWith("Menginstal")) updated++
      }
    }
    if (updated > 0) {
      runOnUiThread {
        status.text = "Masa aktif sisa ${daysLeft()} hari · $updated update dipasang"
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

  private fun showMenu() {
    val toggle = if (autoUpdateEnabled()) "nonaktif" else "aktif"
    val items = arrayOf(
      "Beranda",
      "Kategori",
      "Semua aplikasi",
      "Aplikasi Saya",
      "Cari aplikasi",
      "Status aplikasi",
      "Pembaruan",
      "Riwayat update",
      "Perangkat Anda",
      "Login dan masa aktif",
      "Update otomatis: ${if (autoUpdateEnabled()) "Aktif" else "Nonaktif"} (ketuk untuk $toggle)",
      "Unduh / Pasang banyak",
      "Pasang APK lokal",
      "Hubungkan katalog",
      "Segarkan katalog",
      "Hapus unduhan",
      "Update STB Store",
      "Bantuan dan pengaduan",
      "Tentang",
    )

    AlertDialog.Builder(this)
      .setTitle("Menu STB Store")
      .setItems(items) { _, which -> handleMenu(items[which]) }
      .show()
  }

  private fun handleMenu(label: String) {
    when {
      label == "Beranda" || label == "Semua aplikasi" -> {
        mode = "all"
        filter()
      }
      label == "Kategori" -> {
        mode = "all"
        filter()
        Toast.makeText(this, "Pilih kategori di baris atas", Toast.LENGTH_SHORT).show()
      }
      label == "Aplikasi Saya" -> {
        mode = "installed"
        filter()
      }
      label == "Cari aplikasi" -> {
        search.requestFocus()
        Toast.makeText(this, "Ketik nama aplikasi di kolom pencarian", Toast.LENGTH_SHORT).show()
      }
      label == "Status aplikasi" -> appStatusDialog()
      label == "Pembaruan" -> {
        mode = "update"
        filter()
      }
      label == "Riwayat update" -> updateHistoryDialog()
      label == "Perangkat Anda" -> deviceDialog()
      label == "Login dan masa aktif" -> loginDialog()
      label.startsWith("Update otomatis") -> {
        val next = !autoUpdateEnabled()
        prefs().edit().putBoolean("autoUpdate", next).apply()
        status.text = "Masa aktif sisa ${daysLeft()} hari · " +
          if (next) "Update otomatis aktif" else "Update otomatis nonaktif"
        Toast.makeText(this, "Update otomatis di${if (next) "aktifkan" else "nonaktifkan"}", Toast.LENGTH_SHORT).show()
      }
      label == "Unduh / Pasang banyak" -> bulkUpdateDialog()
      label == "Pasang APK lokal" -> localApkDialog()
      label == "Hubungkan katalog" -> catalogDialog()
      label == "Segarkan katalog" -> loadCatalog()
      label == "Hapus unduhan" -> clearDownloads()
      label == "Update STB Store" -> selfUpdateDialog()
      label == "Bantuan dan pengaduan" -> helpDialog()
      label == "Tentang" -> aboutDialog()
    }
  }

  private fun appStatusDialog() {
    val text = if (allApps.isEmpty()) {
      "Katalog belum dimuat. Buka Segarkan katalog dulu."
    } else {
      allApps.joinToString("\n") { app ->
        val installed = UpdateManager.installedCode(this, app.packageName)
        val state = when {
          installed == 0L && app.latest != null -> "tersedia"
          app.latest != null && app.latest.versionCode > installed -> "update tersedia"
          installed > 0L -> "terpasang v$installed"
          else -> "belum ada versi"
        }
        "${app.name}: $state"
      }
    }
    AlertDialog.Builder(this)
      .setTitle("Status aplikasi")
      .setMessage(text)
      .setPositiveButton("OK", null)
      .show()
  }

  private fun updateHistoryDialog() {
    if (allApps.isEmpty()) {
      Toast.makeText(this, "Katalog belum dimuat", Toast.LENGTH_SHORT).show()
      return
    }
    status.text = "Mengambil riwayat update…"
    Thread {
      val lines = mutableListOf<String>()
      for (app in allApps) {
        try {
          val data = JSONObject(Api.get("/api/apps/${app.id}/versions").first).getJSONArray("data")
          lines.add("【${app.name}】")
          for (i in 0 until data.length()) {
            val v = data.getJSONObject(i)
            val changelog = v.optString("changelog").ifBlank { "-" }
            lines.add("${v.optString("version")} (${v.optInt("version_code")}) · $changelog")
          }
        } catch (_: Exception) {
          lines.add("【${app.name}】riwayat tidak tersedia")
        }
      }
      runOnUiThread {
        status.text = "Masa aktif sisa ${daysLeft()} hari"
        AlertDialog.Builder(this)
          .setTitle("Riwayat update")
          .setMessage(lines.joinToString("\n"))
          .setPositiveButton("OK", null)
          .show()
      }
    }.start()
  }

  private fun selfUpdateDialog() {
    val packageName = packageName
    val installed = UpdateManager.installedCode(this, packageName)
    val installedName = try {
      packageManager.getPackageInfo(packageName, 0).versionName ?: "?"
    } catch (_: Exception) {
      "?"
    }
    val candidate = allApps.find { it.packageName == packageName || it.id == "stbstore-client" }
    val text = buildString {
      append("Versi terpasang: $installedName ($installed)")
      append("\nKatalog: ")
      if (candidate?.latest == null) {
        append("belum ada entri STB Store. Daftarkan app dengan package $packageName di admin.")
      } else {
        append("${candidate.latest.version} (${candidate.latest.versionCode})")
        if (candidate.latest.versionCode > installed) append("\nAda pembaruan.")
      }
    }

    val builder = AlertDialog.Builder(this)
      .setTitle("Update STB Store")
      .setMessage(text)
      .setNegativeButton("Tutup", null)
    if (candidate?.latest != null && candidate.latest.versionCode > installed) {
      builder.setPositiveButton("Pasang") { _, _ ->
        val latest = candidate.latest
        Thread {
          val result = UpdateManager.install(this, candidate, latest)
          runOnUiThread { Toast.makeText(this, result, Toast.LENGTH_LONG).show() }
        }.start()
      }
    } else {
      builder.setPositiveButton("Segarkan") { _, _ -> loadCatalog() }
    }
    builder.show()
  }

  private fun deviceDialog() {
    val text = "Perangkat: ${Build.MODEL}\n" +
      "Merek: ${Build.BRAND}\n" +
      "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
      "ID perangkat: ${hardwareId()}\n" +
      "Masa aktif: ${daysLeft()} hari"
    AlertDialog.Builder(this).setTitle("Perangkat Anda").setMessage(text).setPositiveButton("OK", null).show()
  }

  private fun loginDialog() {
    val text = "Status: ${if (deviceId().isNotBlank()) "Aktif" else "Belum aktif"}\n" +
      "Masa aktif sisa: ${daysLeft()} hari\n\n" +
      "ID perangkat: ${hardwareId()}"
    AlertDialog.Builder(this)
      .setTitle("Login dan masa aktif")
      .setMessage(text)
      .setPositiveButton("Tutup", null)
      .setNeutralButton("Ganti kode") { _, _ ->
        prefs().edit().remove("deviceId").remove("expiresAt").apply()
        goLogin()
      }
      .show()
  }

  private fun bulkUpdateDialog() {
    val apps = updatable()
    val text = if (apps.isEmpty()) {
      "Belum ada pembaruan aplikasi."
    } else {
      apps.joinToString("\n") { "${it.name} → ${it.latest?.version}" }
    }
    AlertDialog.Builder(this)
      .setTitle("Unduh / Pasang banyak (${apps.size})")
      .setMessage(text)
      .setNegativeButton("Batal", null)
      .setPositiveButton("Pasang semua") { _, _ ->
        Thread {
          var count = 0
          for (app in apps) {
            val latest = app.latest ?: continue
            if (UpdateManager.install(this, app, latest).startsWith("Menginstal")) count++
          }
          runOnUiThread { Toast.makeText(this, "$count pemasangan dimulai", Toast.LENGTH_LONG).show() }
        }.start()
      }
      .show()
  }

  private fun localApkDialog() {
    AlertDialog.Builder(this)
      .setTitle("Pasang APK lokal")
      .setMessage("Pilih file APK dari penyimpanan internal atau flashdisk.")
      .setNegativeButton("Batal", null)
      .setPositiveButton("Pilih file") { _, _ ->
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
          addCategory(Intent.CATEGORY_OPENABLE)
          type = "application/vnd.android.package-archive"
        }
        startActivityForResult(intent, 1001)
      }
      .show()
  }

  override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
    super.onActivityResult(requestCode, resultCode, data)
    if (requestCode != 1001 || resultCode != RESULT_OK) return
    val uri: Uri = data?.data ?: return
    Thread {
      try {
        val file = File(filesDir, "lokal-${System.currentTimeMillis()}.apk")
        contentResolver.openInputStream(uri).use { input ->
          FileOutputStream(file).use { output -> input?.copyTo(output) }
        }
        val result = UpdateManager.installFile(this, file)
        runOnUiThread { Toast.makeText(this, result, Toast.LENGTH_LONG).show() }
      } catch (e: Exception) {
        runOnUiThread { Toast.makeText(this, "Gagal: ${e.message}", Toast.LENGTH_LONG).show() }
      }
    }.start()
  }

  private fun catalogDialog() {
    AlertDialog.Builder(this)
      .setTitle("Hubungkan katalog")
      .setMessage("Server: ${StoreConfig.BASE_URL}\n\nKatalog diverifikasi dengan HMAC-SHA256.")
      .setPositiveButton("Segarkan") { _, _ -> loadCatalog() }
      .setNegativeButton("Tutup", null)
      .show()
  }

  private fun clearDownloads() {
    val files = filesDir.listFiles { it.name.endsWith(".apk") }?.toList().orEmpty()
    files.forEach { it.delete() }
    Toast.makeText(this, "${files.size} unduhan dihapus", Toast.LENGTH_SHORT).show()
  }

  private fun helpDialog() {
    AlertDialog.Builder(this)
      .setTitle("Bantuan dan pengaduan")
      .setMessage(
        "Hubungi admin/reseller STB Store Anda.\n\n" +
          "Sertakan ID perangkat, model TV box, dan versi Android agar mudah dibantu.\n\n" +
          "ID: ${hardwareId()}",
      )
      .setPositiveButton("OK", null)
      .show()
  }

  private fun aboutDialog() {
    AlertDialog.Builder(this)
      .setTitle("Tentang")
      .setMessage("STB Store 2.1\nApp store untuk Android TV / box.\n\nLogin, katalog bertanda tangan, pasang APK, dan update otomatis.")
      .setPositiveButton("OK", null)
      .show()
  }
}
