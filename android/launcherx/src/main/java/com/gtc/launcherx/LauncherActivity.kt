package com.gtc.launcherx

import android.app.Activity
import android.app.AlertDialog
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.BaseAdapter
import android.widget.Button
import android.widget.GridView
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast

data class AppInfo(val label: String, val packageName: String, val className: String)

class LauncherActivity : Activity() {
    private lateinit var grid: GridView
    private var apps: List<AppInfo> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_launcher)

        grid = findViewById(R.id.appGrid)
        loadApps()

        findViewById<Button>(R.id.btnStore).setOnClickListener { openStore() }
        findViewById<Button>(R.id.btnHome).setOnClickListener { openHomeSettings() }

        showHintOnce()
    }

    private fun loadApps() {
        val pm = packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).addCategory(Intent.CATEGORY_LAUNCHER)
        apps = pm.queryIntentActivities(intent, 0)
            .map { ri: ResolveInfo ->
                AppInfo(
                    label = ri.activityInfo.loadLabel(pm).toString(),
                    packageName = ri.activityInfo.applicationInfo.packageName,
                    className = ri.activityInfo.name,
                )
            }
            .sortedBy { it.label.lowercase() }
        grid.adapter = AppAdapter(this, apps)
    }

    private fun openStore() {
        val launch = packageManager.getLaunchIntentForPackage("com.stbstore.client")
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(launch)
            return
        }
        Toast.makeText(this, getString(R.string.store_missing), Toast.LENGTH_LONG).show()
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.STORE_URL)))
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "Browser tidak tersedia", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openHomeSettings() {
        val intent = Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(if (intent.resolveActivity(packageManager) != null) intent else Intent(Settings.ACTION_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun showHintOnce() {
        val prefs = getSharedPreferences("launcherx", MODE_PRIVATE)
        if (prefs.getBoolean("hintShown", false)) return
        AlertDialog.Builder(this)
            .setTitle(R.string.hint_title)
            .setMessage(R.string.hint_body)
            .setPositiveButton(R.string.hint_ok, null)
            .show()
        prefs.edit().putBoolean("hintShown", true).apply()
    }

    private fun launch(app: AppInfo) {
        try {
            val intent = Intent(Intent.ACTION_MAIN)
            intent.setClassName(app.packageName, app.className)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(this, "App tidak bisa dibuka", Toast.LENGTH_SHORT).show()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Launcher: tombol back tidak keluar ke launcher lain.
    }

    private inner class AppAdapter(
        context: Context,
        private val items: List<AppInfo>,
    ) : BaseAdapter() {
        private val inflater = LayoutInflater.from(context)

        override fun getCount(): Int = items.size

        override fun getItem(position: Int): AppInfo = items[position]

        override fun getItemId(position: Int): Long = position.toLong()

        override fun getView(position: Int, convertView: View?, parent: ViewGroup?): View {
            val view = convertView ?: inflater.inflate(R.layout.item_app, parent, false).also { v ->
                v.tag = ViewHolder(v.findViewById(R.id.appIcon), v.findViewById(R.id.appLabel))
            }
            val holder = view.tag as ViewHolder
            val app = getItem(position)
            val pm = packageManager
            holder.icon.setImageDrawable(
                pm.getApplicationIcon(app.packageName) ?: pm.defaultActivityIcon,
            )
            holder.label.text = app.label
            view.setOnClickListener { launch(app) }
            return view
        }

        private data class ViewHolder(val icon: ImageView, val label: TextView)
    }
}
