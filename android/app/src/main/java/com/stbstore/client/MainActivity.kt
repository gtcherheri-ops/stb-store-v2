package com.stbstore.client

import android.animation.AnimatorInflater
import android.app.Activity
import android.app.AlertDialog
import android.graphics.Color
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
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
import java.net.Inet4Address
import java.net.NetworkInterface
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.ceil

class MainActivity : Activity() {
  private lateinit var status: TextView
  private lateinit var updateInfo: TextView
  private lateinit var headerClock: TextView
  private lateinit var search: EditText
  private lateinit var categories: LinearLayout
  private lateinit var adapter: AppAdapter
  private var allApps: List<CatalogApp> = emptyList()
  private var mode = "all"
  private var cacheMode = false
  private var checking = false

  private val handler = Handler(Looper.getMainLooper())
  private val statusRunnable = object : Runnable {
    override fun run() {
      checkAccess(silent = true)
      handler.postDelayed(this, 60_000)
    }
  }
  private val clockFormat = SimpleDateFormat("HH:mm", Locale("id", "ID"))
  private val dateFormat = SimpleDateFormat("EEE, dd MMM yyyy", Locale("id", "ID"))
  private val clockRunnable = object : Runnable {
    override fun run() {
      val now = Date(System.currentTimeMillis())
      headerClock.text = "${clockFormat.format(now)}  ·  ${dateFormat.format(now)}"
      handler.postDelayed(this, 15_000)
    }
  }
  private val installReceiver = object : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
      val ok = intent.getIntExtra("status", -1) == PackageInstaller.STATUS_SUCCESS
      val message = intent.getStringExtra("message") ?: "Hasil pemasangan tidak diketahui"
      Toast.makeText(this@MainActivity, message, Toast.LENGTH_LONG).show()
      status.text = "Masa aktif sisa ${daysLeft()} hari · $message"
      if (ok) loadCatalog(allowAutoUpdate = false)
    }
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setContentView(R.layout.activity_main)
    applyGradientToBrand(com.stbstore.client.R.id.brandTitle)

    status = findViewById(R.id.status)
    updateInfo = findViewById(R.id.updateInfo)
    headerClock = findViewById(R.id.headerClock)
    search = findViewById(R.id.search)
    categories = findViewById(R.id.categories)

    adapter = AppAdapter(
      installedCode = { UpdateManager.installedCode(this, it) },
      onClick = { showDetail(it) },
      onAction = { primaryAction(it) },
      onUpdate = { installUpdate(it) },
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

    findViewById<Button>(R.id.navHome).setOnClickListener { navigate("all", R.id.navHome) }
    findViewById<Button>(R.id.navCategory).setOnClickListener {
      navigate("all", R.id.navCategory)
      Toast.makeText(this, "Pilih kategori di baris atas", Toast.LENGTH_SHORT).show()
    }
    findViewById<Button>(R.id.navInstalled).setOnClickListener { navigate("installed", R.id.navInstalled) }
    findViewById<Button>(R.id.navUpdate).setOnClickListener { navigate("update", R.id.navUpdate) }
    findViewById<Button>(R.id.navHistory).setOnClickListener {
      selectNav(R.id.navHistory)
      updateHistoryDialog()
    }
    findViewById<Button>(R.id.navDevice).setOnClickListener {
      selectNav(R.id.navDevice)
      deviceDialog()
    }
    findViewById<Button>(R.id.navHelp).setOnClickListener {
      selectNav(R.id.navHelp)
      helpDialog()
    }
    findViewById<Button>(R.id.navHelp).nextFocusDownId = R.id.menu
    findViewById<Button>(R.id.menu).nextFocusUpId = R.id.navHelp
    findViewById<Button>(R.id.menu).nextFocusDownId = R.id.search
    search.nextFocusUpId = R.id.menu
    selectNav(R.id.navHome)
    UpdateAlerts.schedule(this)
    UpdateAlerts.requestNotificationPermission(this)
  }

  private fun selectNav(id: Int) {
    for (nav in intArrayOf(
      R.id.navHome,
      R.id.navCategory,
      R.id.navInstalled,
      R.id.navUpdate,
      R.id.navHistory,
      R.id.navDevice,
      R.id.navHelp,
    )) {
      findViewById<Button>(nav).isSelected = nav == id
    }
  }

  private fun navigate(target: String, navId: Int) {
    mode = target
    selectNav(navId)
    filter()
  }

  private fun primaryAction(app: CatalogApp) {
    if (UpdateManager.installedCode(this, app.packageName) > 0L) {
      UpdateManager.open(this, app.packageName)
      return
    }
    val latest = app.latest
    if (latest == null) {
      showDetail(app)
      return
    }
    Thread {
      val result = UpdateManager.install(this, app, latest)
      runOnUiThread { Toast.makeText(this, result, Toast.LENGTH_LONG).show() }
    }.start()
  }

  private fun installUpdate(app: CatalogApp) {
    val latest = app.latest
    if (latest == null) {
      showDetail(app)
      return
    }
    Thread {
      val result = UpdateManager.install(this, app, latest)
      runOnUiThread { Toast.makeText(this, result, Toast.LENGTH_LONG).show() }
    }.start()
  }

  override fun onResume() {
    super.onResume()
    try {
      registerReceiver(installReceiver, IntentFilter(ACTION_INSTALL))
    } catch (_: Exception) {
    }
    checkAccess(silent = false)
    handler.removeCallbacks(statusRunnable)
    handler.postDelayed(statusRunnable, 60_000)
    handler.removeCallbacks(clockRunnable)
    handler.post(clockRunnable)
  }

  override fun onPause() {
    try {
      unregisterReceiver(installReceiver)
    } catch (_: Exception) {
    }
    handler.removeCallbacks(statusRunnable)
    handler.removeCallbacks(clockRunnable)
    super.onPause()
  }

  private fun prefs() = getSharedPreferences("stbstore", MODE_PRIVATE)

  private fun deviceId(): String = prefs().getString("deviceId", null) ?: ""

  private fun hardwareId(): String = DeviceIdentity.id(this)

  private fun daysLeft(): Long {
    val expires = prefs().getLong("expiresAt", 0L)
    return ceil((expires - System.currentTimeMillis()) / 86_400_000.0).toLong().coerceAtLeast(0)
  }

  private fun baseStatus(): String = "Masa aktif sisa ${daysLeft()} hari"

  private fun networkNote(error: Exception): String {
    val message = error.message ?: ""
    return if (message.contains("Failed to connect", ignoreCase = true) ||
      message.contains("timeout", ignoreCase = true)
    ) {
      "server tidak dapat dihubungi"
    } else {
      message.ifBlank { "gagal terhubung" }
    }
  }

  private fun goLogin() {
    startActivity(Intent(this, LoginActivity::class.java))
    finish()
  }

  private fun checkAccess(silent: Boolean) {
    if (checking) return
    val id = deviceId()
    if (id.isBlank()) {
      goLogin()
      return
    }
    checking = true
    if (!silent) status.text = "Memeriksa akses…"

    Thread {
      var serverOk = false
      try {
        val response = JSONObject(Api.get("/api/login/status?deviceId=$id").first)
        if (!response.optBoolean("active")) {
          runOnUiThread { goLogin() }
          return@Thread
        }
        val expires = response.optLong("expiresAt", prefs().getLong("expiresAt", 0L))
        prefs().edit().putLong("expiresAt", expires).apply()
        serverOk = true
        runOnUiThread { status.text = baseStatus() }
        loadCatalog(allowAutoUpdate = !silent)
        try {
          val alerts = UpdateAlerts.fetch(this@MainActivity).first
          if (alerts.isNotEmpty()) {
            runOnUiThread {
              if (!silent) showUpdateAlerts(alerts)
              else UpdateAlerts.notify(this@MainActivity, alerts)
            }
          }
        } catch (_: Exception) {
        }
      } catch (e: Exception) {
        runOnUiThread {
          val cached = File(filesDir, "catalog.json").exists()
          if (!serverOk && !silent && !cached) {
            goLogin()
          } else {
            status.text = "Akses offline · ${networkNote(e)}"
            if (allApps.isEmpty()) loadCatalog(allowAutoUpdate = false)
          }
        }
      } finally {
        checking = false
      }
    }.start()
  }

  private fun loadCatalog(allowAutoUpdate: Boolean = true) {
    Thread {
      var apps: List<CatalogApp>
      var offline = false
      var note = ""
      try {
        val result = Api.get("/api/catalog")
        apps = Catalog.parse(this, result.first, result.second)
        File(filesDir, "catalog.json").writeText(result.first)
        File(filesDir, "catalog.sig").writeText(result.second ?: "")
      } catch (e: Exception) {
        note = networkNote(e)
        try {
          val raw = File(filesDir, "catalog.json").readText()
          val sig = File(filesDir, "catalog.sig").readText()
          apps = Catalog.parse(this, raw, sig)
          offline = true
        } catch (_: Exception) {
          throw e
        }
      }

      allApps = apps
      cacheMode = offline
      runOnUiThread {
        buildCategories()
        filter()
        refreshUpdateIndicators()
        val updates = updatable().size
        updateInfo.text = when {
          offline && updates > 0 ->
            "Tersimpan · $updates pembaruan · ${apps.size} aplikasi"
          offline -> "Tersimpan · $note · ${apps.size} aplikasi"
          updates > 0 -> "Ada $updates pembaruan · PEMBARUAN"
          else -> "Semua terbaru · ${apps.size} di katalog"
        }
        status.text = if (offline) "Mode offline · ${baseStatus()}" else baseStatus()
        if (!offline && updates > 0 && allowAutoUpdate) {
          Toast.makeText(this, "Ada $updates pembaruan. Ketuk UPDATE untuk memasang.", Toast.LENGTH_LONG).show()
        }
      }
      // Auto-install dinonaktifkan: update hanya lewat tombol UPDATE manual.
    }.start()
  }

  private fun buildCategories() {
    categories.removeAllViews()
    val updateCount = updatable().size
    val updateLabel = if (updateCount > 0) "Pembaruan ($updateCount)" else "Pembaruan"
    val names = mutableListOf("Semua", "Terpasang", updateLabel)
    names.addAll(
      allApps.map { it.category }.filter { it.isNotBlank() }.distinct().sorted(),
    )

    var previous: Button? = null
    var first: Button? = null
    for (name in names) {
      val button = Button(this)
      button.id = View.generateViewId()
      button.text = name
      button.textSize = 12f
      button.setBackgroundResource(R.drawable.category_pill)
      button.elevation = 3f
      button.stateListAnimator = AnimatorInflater.loadStateListAnimator(this, R.animator.zoom_focus)
      button.setTextColor(Color.rgb(245, 247, 255))
      button.setShadowLayer(3f, 0f, 2f, Color.argb(153, 0, 0, 0))
      button.setPadding(10, 4, 10, 4)
      button.minHeight = 0
      button.isFocusable = true
      button.nextFocusUpId = R.id.search
      button.nextFocusDownId = R.id.recycler
      previous?.nextFocusRightId = button.id
      button.nextFocusLeftId = previous?.id ?: View.NO_ID
      button.setOnClickListener {
        mode = when (name) {
          "Semua" -> "all"
          "Terpasang" -> "installed"
          else -> if (name.startsWith("Pembaruan")) "update" else "category:$name"
        }
        selectNav(if (mode == "all") R.id.navHome else if (mode == "installed") R.id.navInstalled else R.id.navUpdate)
        filter()
      }
      categories.addView(button)
      if (first == null) first = button
      previous = button
    }
    search.nextFocusDownId = first?.id ?: R.id.recycler
    findViewById<RecyclerView>(R.id.recycler).nextFocusUpId = previous?.id ?: R.id.search
  }

  private fun updatable(): List<CatalogApp> = allApps.filter { app ->
    val installed = UpdateManager.installedCode(this, app.packageName)
    val latest = app.latest?.versionCode ?: 0L
    installed > 0L && latest > installed
  }

  private fun refreshUpdateIndicators() {
    val count = updatable().size
    findViewById<Button>(R.id.navUpdate).text =
      if (count > 0) "Pembaruan ($count)" else "Pembaruan"
    for (i in 0 until categories.childCount) {
      val view = categories.getChildAt(i)
      if (view is Button && view.text.toString().startsWith("Pembaruan")) {
        view.text = if (count > 0) "Pembaruan ($count)" else "Pembaruan"
      }
    }
    updateInfo.setTextColor(
      if (count > 0) Color.rgb(255, 154, 61) else Color.rgb(91, 232, 139),
    )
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

    for (i in 0 until categories.childCount) {
      val button = categories.getChildAt(i) as? Button ?: continue
      val label = button.text.toString()
      button.isSelected = when {
        mode == "all" -> label == "Semua"
        mode == "installed" -> label == "Terpasang"
        mode == "update" -> label.startsWith("Pembaruan")
        mode.startsWith("category:") -> label == mode.removePrefix("category:")
        else -> false
      }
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

  // autoUpdate dinonaktifkan: pemasangan update hanya manual lewat tombol UPDATE.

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

  private fun showUpdateAlerts(alerts: List<UpdateAlerts.Alert>) {
    val lines = alerts.take(6).map { "• ${it.name} ${it.version}${if (it.changelog.isBlank()) "" else " — ${it.changelog}"}" }
    val more = if (alerts.size > 6) "\n+ ${alerts.size - 6} aplikasi lainnya" else ""
    AlertDialog.Builder(this)
      .setTitle(if (alerts.size == 1) "Pembaruan tersedia" else "${alerts.size} pembaruan tersedia")
      .setMessage(lines.joinToString("\n") + more)
      .setNegativeButton("Nanti", null)
      .setPositiveButton("Lihat Pembaruan") { _, _ -> navigate("update", R.id.navUpdate) }
      .show()
  }

  private fun showMenu() {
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
      "Panduan aktifkan ADB",
      "Opsi pengembang / ADB",
      "Login dan masa aktif",
      "Unduh / Pasang banyak",
      "Pasang APK lokal",
      "Izin pasang APK",
      "Hubungkan katalog",
      "Segarkan katalog",
      "Hapus unduhan",
      "Update GTC*APP*STORE",
      "Bantuan dan pengaduan",
      "Tentang",
    )

    val adapter = object : android.widget.ArrayAdapter<String>(
      this, android.R.layout.simple_list_item_1, items
    ) {
      override fun getView(position: Int, convertView: android.view.View?, parent: android.view.ViewGroup): android.view.View {
        val v = super.getView(position, convertView, parent)
        (v as? android.widget.TextView)?.apply {
          textSize = 12f
          setPadding(paddingLeft, (8 * resources.displayMetrics.density).toInt(), paddingRight, (8 * resources.displayMetrics.density).toInt())
        }
        return v
      }
    }
    AlertDialog.Builder(this)
      .setTitle("Menu GTC*APP*STORE")
      .setAdapter(adapter) { _, which -> handleMenu(items[which]) }
      .show()
  }

  private fun handleMenu(label: String) {
    when {
      label == "Beranda" || label == "Semua aplikasi" -> navigate("all", R.id.navHome)
      label == "Kategori" -> {
        navigate("all", R.id.navCategory)
        Toast.makeText(this, "Pilih kategori di baris atas", Toast.LENGTH_SHORT).show()
      }
      label == "Aplikasi Saya" -> navigate("installed", R.id.navInstalled)
      label == "Cari aplikasi" -> {
        search.requestFocus()
        Toast.makeText(this, "Ketik nama aplikasi di kolom pencarian", Toast.LENGTH_SHORT).show()
      }
      label == "Status aplikasi" -> appStatusDialog()
      label == "Pembaruan" -> navigate("update", R.id.navUpdate)
      label == "Riwayat update" -> {
        selectNav(R.id.navHistory)
        updateHistoryDialog()
      }
      label == "Perangkat Anda" -> {
        selectNav(R.id.navDevice)
        deviceDialog()
      }
      label == "Panduan aktifkan ADB" -> adbGuideDialog()
      label == "Opsi pengembang / ADB" ->
        openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "Opsi pengembang")
      label == "Login dan masa aktif" -> loginDialog()
      label == "Unduh / Pasang banyak" -> bulkUpdateDialog()
      label == "Pasang APK lokal" -> localApkDialog()
      label == "Izin pasang APK" -> installPermissionDialog()
      label == "Hubungkan katalog" -> catalogDialog()
      label == "Segarkan katalog" -> loadCatalog(allowAutoUpdate = true)
      label == "Hapus unduhan" -> clearDownloads()
      label == "Update GTC*APP*STORE" -> selfUpdateDialog()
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
        status.text = baseStatus()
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
        append("belum ada entri GTC*APP*STORE. Daftarkan app dengan package $packageName di admin.")
      } else {
        append("${candidate.latest.version} (${candidate.latest.versionCode})")
        if (candidate.latest.versionCode > installed) append("\nAda pembaruan.")
      }
      if (cacheMode) append("\n\nSedang memakai katalog tersimpan.")
    }

    val builder = AlertDialog.Builder(this)
      .setTitle("Update GTC*APP*STORE")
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
      builder.setPositiveButton("Segarkan") { _, _ -> loadCatalog(allowAutoUpdate = true) }
    }
    builder.show()
  }

  private fun openSettings(action: String, fallbackLabel: String) {
    try {
      startActivity(Intent(action))
    } catch (_: Exception) {
      try {
        startActivity(Intent(Settings.ACTION_SETTINGS))
      } catch (_: Exception) {
        Toast.makeText(this, "Tidak bisa membuka $fallbackLabel", Toast.LENGTH_LONG).show()
      }
    }
  }

  private fun adbGuideDialog() {
    val text = "1. Buka Info perangkat → tap 'Build number' 7x sampai developer aktif.\n" +
      "2. Buka Opsi pengembang → aktifkan 'USB debugging'.\n" +
      "3. Aktifkan 'ADB over network' / 'Network ADB', port 5555.\n" +
      "4. Pastikan STB dan server satu WiFi.\n" +
      "5. Setelah aktif, beri tahu admin supaya bisa dicek."
    AlertDialog.Builder(this)
      .setTitle("Aktifkan ADB network")
      .setMessage(text)
      .setNegativeButton("Info perangkat") {
        _, _ -> openSettings(Settings.ACTION_DEVICE_INFO_SETTINGS, "Info perangkat")
      }
      .setNeutralButton("Opsi dev") {
        _, _ -> openSettings(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, "Opsi pengembang")
      }
      .setPositiveButton("OK", null)
      .show()
  }

  private fun localIp(): String {
    val fromConnectivity = try {
      val manager = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
      val network = manager.activeNetwork
      val links = network?.let { manager.getLinkProperties(it) }?.linkAddresses
      links?.map { it.address }
        ?.filterIsInstance<Inet4Address>()
        ?.firstOrNull { !it.isLoopbackAddress }
        ?.hostAddress
    } catch (_: Exception) {
      null
    }
    if (!fromConnectivity.isNullOrBlank()) return fromConnectivity

    return try {
      NetworkInterface.getNetworkInterfaces()
        ?.toList()
        ?.flatMap { it.inetAddresses.toList() }
        ?.filterIsInstance<Inet4Address>()
        ?.firstOrNull { !it.isLoopbackAddress }
        ?.hostAddress ?: "(tidak tersedia)"
    } catch (_: Exception) {
      "(tidak tersedia)"
    }
  }

  private fun cpuHardware(): String = try {
    File("/proc/cpuinfo").readLines()
      .firstOrNull { it.startsWith("Hardware", ignoreCase = true) }
      ?.substringAfter(":")
      ?.trim()
      ?.takeIf { it.isNotBlank() } ?: Build.HARDWARE
  } catch (_: Exception) {
    Build.HARDWARE
  }

  private fun deviceDialog() {
    val text = "Perangkat: ${Build.MODEL}\n" +
      "Merek: ${Build.BRAND}\n" +
      "Chipset: ${cpuHardware()}\n" +
      "Board: ${Build.BOARD}\n" +
      "Hardware: ${Build.HARDWARE}\n" +
      "Bootloader: ${Build.BOOTLOADER.ifBlank { "-" }}\n" +
      "Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})\n" +
      "IP STB: ${localIp()}\n" +
      "Alamat toko: ${BuildConfig.STORE_URL}\n" +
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

  private fun installPermissionDialog() {
    val sources = try {
      android.provider.Settings.Global.getInt(contentResolver, "install_non_market_apps")
    } catch (_: Exception) {
      1
    }
    val allowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
      packageManager.canRequestPackageInstalls()
    } else {
      true
    }
    AlertDialog.Builder(this)
      .setTitle("Izin pasang APK")
      .setMessage(
        if (sources == 1 && allowed) {
          "Izin pemasangan APK sudah aktif. Tombol PASANG/UPDATE siap dipakai."
        } else if (sources == 0) {
          "Sumber tidak dikenal masih nonaktif. Buka Setelan → Keamanan/Privasi → aktifkan Sumber tidak dikenal (Unknown sources)."
        } else {
          "Aktifkan izin Memasang aplikasi tidak dikenal untuk GTC*APP*STORE agar tombol PASANG/UPDATE bisa memasang APK."
        },
      )
      .setPositiveButton("Buka Setelan") { _, _ ->
        val appUri = Uri.parse("package:$packageName")
        try {
          startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, appUri))
        } catch (_: Exception) {
          startActivity(Intent(android.provider.Settings.ACTION_SECURITY_SETTINGS))
        }
      }
      .setNegativeButton("Tutup", null)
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
      .setMessage(
        "Server: ${StoreConfig.activeBaseUrl}\n\n" +
          "Tanda tangan: RSA-2048 / SHA-256\n" +
          "Mode: ${if (cacheMode) "katalog tersimpan" else "online"}",
      )
      .setPositiveButton("Segarkan") { _, _ -> loadCatalog(allowAutoUpdate = true) }
      .setNegativeButton("Tutup", null)
      .show()
  }

  private fun clearDownloads() {
    val files = filesDir.listFiles { it.name.endsWith(".apk") }?.toList().orEmpty()
    files.forEach { it.delete() }
    Toast.makeText(this, "${files.size} unduhan dihapus", Toast.LENGTH_SHORT).show()
  }

  private fun helpDialog() {
    Thread {
      var contact = "Hubungi admin/reseller GTC*APP*STORE Anda."
      try {
        val config = JSONObject(Api.get("/api/config").first)
        contact = config.optString("adminContact").ifBlank { contact }
        val telegram = config.optString("adminTelegram")
        if (telegram.isNotBlank()) contact += "\nTelegram: $telegram"
      } catch (_: Exception) {
      }
      val id = hardwareId()
      runOnUiThread {
        AlertDialog.Builder(this)
          .setTitle("Bantuan dan pengaduan")
          .setMessage("$contact\n\nSertakan ID perangkat:\n$id")
          .setPositiveButton("OK", null)
          .show()
      }
    }.start()
  }

  private fun aboutDialog() {
    AlertDialog.Builder(this)
      .setTitle("Tentang")
      .setMessage(
        "GTC*APP*STORE 6.1\n" +
          "App store untuk Android TV / box.\n\n" +
          "Login, katalog bertanda tangan RSA, pasang APK, update otomatis, " +
          "katalog offline, dan 19 menu.",
      )
      .setPositiveButton("OK", null)
      .show()
  }

  companion object {
    private const val ACTION_INSTALL = "com.stbstore.client.INSTALL_RESULT"
  }

  private fun applyGradientToBrand(id: Int) {
    val tv = findViewById<android.widget.TextView>(id) ?: return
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
