package com.stbstore.client

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
  private val onClick: (AppInfo) -> Unit,
) : RecyclerView.Adapter<AppAdapter.ViewHolder>() {
  private val items = mutableListOf<AppInfo>()

  fun submit(data: List<AppInfo>) {
    items.clear()
    items.addAll(data)
    notifyDataSetChanged()
  }

  override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
    val view = LayoutInflater.from(parent.context)
      .inflate(R.layout.item_app, parent, false)
    return ViewHolder(view)
  }

  override fun onBindViewHolder(holder: ViewHolder, position: Int) {
    holder.bind(items[position])
  }

  override fun getItemCount(): Int = items.size

  inner class ViewHolder(view: View) : RecyclerView.ViewHolder(view) {
    private val name: TextView = view.findViewById(R.id.name)
    private val description: TextView = view.findViewById(R.id.description)
    private val version: TextView = view.findViewById(R.id.version)

    init {
      view.setOnClickListener {
        val position = bindingAdapterPosition
        if (position != RecyclerView.NO_POSITION) onClick(items[position])
      }
    }

    fun bind(app: AppInfo) {
      name.text = app.name
      description.text = app.description.ifBlank { "Tanpa deskripsi" }
      version.text = "Versi: ${app.versionCode}"
    }
  }
}
