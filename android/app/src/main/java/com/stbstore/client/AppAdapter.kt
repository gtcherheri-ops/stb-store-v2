package com.stbstore.client

import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.ImageView
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class AppAdapter(
  private val installedCode: (String) -> Long,
  private val onClick: (CatalogApp) -> Unit,
  private val onAction: (CatalogApp) -> Unit,
  private val onUpdate: (CatalogApp) -> Unit,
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
    private val icon: TextView = view.findViewById(R.id.icon)
    private val iconImage: ImageView = view.findViewById(R.id.iconImage)
    private val name: TextView = view.findViewById(R.id.name)
    private val description: TextView = view.findViewById(R.id.description)
    private val state: TextView = view.findViewById(R.id.state)
    private val action: Button = view.findViewById(R.id.action)
    private val updateAction: Button = view.findViewById(R.id.updateAction)
    private val radius = 16f * view.resources.displayMetrics.density

    init {
      view.setOnClickListener {
        val position = bindingAdapterPosition
        if (position != RecyclerView.NO_POSITION) onClick(items[position])
      }
      action.setOnClickListener {
        val position = bindingAdapterPosition
        if (position != RecyclerView.NO_POSITION) onAction(items[position])
      }
      updateAction.setOnClickListener {
        val position = bindingAdapterPosition
        if (position != RecyclerView.NO_POSITION) onUpdate(items[position])
      }
    }

    fun bind(app: CatalogApp) {
      name.text = app.name
      description.text = app.description.ifBlank { app.category }
      icon.text = app.name.trim().take(1).uppercase().ifBlank { "S" }

      val colors = iconColors(app.name)
      val background = GradientDrawable(GradientDrawable.Orientation.TL_BR, colors)
      background.cornerRadius = radius
      icon.background = background

      val realIcon = AppIconLoader.load(itemView.context, app)
      if (realIcon == null) {
        iconImage.visibility = View.GONE
        icon.visibility = View.VISIBLE
      } else {
        iconImage.setImageDrawable(realIcon)
        iconImage.visibility = View.VISIBLE
        icon.visibility = View.GONE
      }

      val latest = app.latest?.versionCode ?: 0L
      val installed = installedCode(app.packageName)
      when {
        installed == 0L && latest > 0L -> {
          setState("Tersedia · ${app.latest?.version}", CYAN)
          action.text = "PASANG"
          showUpdate(false)
        }
        installed > 0L && latest > installed -> {
          setState("Update", ORANGE)
          action.text = "BUKA"
          showUpdate(true)
        }
        installed > 0L -> {
          setState("Terpasang · v$installed", GREEN)
          action.text = "BUKA"
          showUpdate(false)
        }
        else -> {
          setState("Belum ada versi", MUTED)
          action.text = "DETAIL"
          showUpdate(false)
        }
      }
    }

    private fun showUpdate(visible: Boolean) {
      updateAction.visibility = if (visible) View.VISIBLE else View.GONE
      action.nextFocusRightId = if (visible) updateAction.id else View.NO_ID
      updateAction.nextFocusLeftId = action.id
    }

    private fun setState(text: String, color: Int) {
      state.text = text
      state.setTextColor(color)
      val badge = GradientDrawable()
      badge.setColor(Color.argb(30, Color.red(color), Color.green(color), Color.blue(color)))
      badge.cornerRadius = 999f
      state.background = badge
      state.setPadding(14, 6, 14, 6)
    }

    private fun iconColors(seed: String): IntArray {
      val palette = arrayOf(
        intArrayOf(CYAN, Color.rgb(123, 77, 255)),
        intArrayOf(ORANGE, Color.rgb(255, 77, 109)),
        intArrayOf(GREEN, Color.rgb(0, 168, 255)),
        intArrayOf(Color.rgb(155, 89, 255), Color.rgb(255, 77, 160)),
      )
      return palette[(seed.hashCode() and 0x7fffffff) % palette.size]
    }
  }

  companion object {
    private val CYAN = Color.rgb(79, 209, 255)
    private val ORANGE = Color.rgb(255, 154, 61)
    private val GREEN = Color.rgb(91, 232, 139)
    private val MUTED = Color.rgb(168, 182, 216)
  }
}
