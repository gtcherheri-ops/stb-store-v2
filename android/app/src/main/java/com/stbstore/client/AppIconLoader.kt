package com.stbstore.client

import android.content.Context
import android.graphics.drawable.Drawable
import java.io.File

object AppIconLoader {
  private val cache = mutableMapOf<String, Drawable?>()

  fun load(context: Context, app: CatalogApp): Drawable? {
    val key = "${app.id}:${app.latest?.versionCode ?: 0}"
    if (cache.containsKey(key)) return cache[key]

    val packageManager = context.packageManager
    val icon = try {
      packageManager.getApplicationIcon(app.packageName)
    } catch (_: Exception) {
      val file = File(context.filesDir, "${app.id}-${app.latest?.versionCode ?: 0}.apk")
      if (file.exists()) {
        try {
          val info = packageManager.getPackageArchiveInfo(file.absolutePath, 0)?.applicationInfo
          info?.let {
            it.sourceDir = file.absolutePath
            it.publicSourceDir = file.absolutePath
            packageManager.getApplicationIcon(it)
          }
        } catch (_: Exception) {
          null
        }
      } else {
        null
      }
    }

    cache[key] = icon
    return icon
  }

  fun clear() = cache.clear()
}
