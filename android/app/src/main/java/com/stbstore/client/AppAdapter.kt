package com.stbstore.client

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
  private val installedCode: (String) -> Long,
  private val onClick: (CatalogApp) -> Unit,
) : RecyclerView.Adapter<AppAdapter.ViewHolder>() {
  private val items = mutableListOf<CatalogApp>()

  fun submit(data: List<CatalogApp>) {
    items.clear()
    items.addAll(data)
    notifyDataSetChanged()
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
    val view = LayoutInflater.from(parent.context).inflate(R.layout.item_app, parent, false)
    return ViewHolder(view)
  }

  override fun onBindViewHolder(holder: ViewHolder, position: Int) = holder.bind(items[position])

  override fun getItemCount(): Int = items.size

  inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
    private val name: TextView = view.findViewById(R.id.name)
    private val description: TextView = view.findViewById(R.id.description)
    private val state: TextView = view.findViewById(R.id.state)

    init {
      view.setOnClickListener {
        val position = bindingAdapterPosition
        if (position != RecyclerView.NO_POSITION) onClick(items[position])
      }
    }

    fun bind(app: CatalogApp) {
      name.text = app.name
      description.text = app.description.ifBlank { app.category }

      val latest = app.latest?.versionCode ?: 0L
      val installed = installedCode(app.packageName)
      when {
        installed == 0L && latest > 0L ->
          setState("Tersedia · ${app.latest?.version}", Color.rgb(21, 101, 192))
        installed > 0L && latest > installed ->
          setState("Update tersedia · ${app.latest?.version}", Color.rgb(230, 81, 0))
        installed > 0L ->
          setState("Terpasang · v$installed", Color.rgb(46, 125, 50))
        else ->
          setState("Belum ada versi", Color.rgb(97, 97, 97))
      }
    }

    private fun setState(text: String, color: Int) {
      state.text = text
      state.setTextColor(color)
      val badge = GradientDrawable()
      badge.setColor(Color.argb(28, Color.red(color), Color.green(color), Color.blue(color)))
      badge.cornerRadius = 8f
      state.background = badge
      state.setPadding(12, 6, 12, 6)
    }
  }
}
