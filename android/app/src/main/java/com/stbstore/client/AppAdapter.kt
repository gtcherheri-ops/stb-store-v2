package com.stbstore.client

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
      state.text = when {
        installed == 0L && latest > 0L -> "Tersedia · ${app.latest?.version}"
        installed > 0L && latest > installed -> "Update tersedia · ${app.latest?.version}"
        installed > 0L -> "Terpasang · v$installed"
        else -> "Belum ada versi"
      }
    }
  }
}
