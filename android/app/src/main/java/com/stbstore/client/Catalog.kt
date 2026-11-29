package com.stbstore.client

import org.json.JSONObject
import java.security.MessageDigest
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

data class CatalogLatest(
  val version: String,
  val versionCode: Long,
  val changelog: String,
  val size: Long,
  val checksum: String,
  val downloadUrl: String,
)

data class CatalogApp(
  val id: String,
  val name: String,
  val packageName: String,
  val description: String,
  val category: String,
  val iconUrl: String,
  val latest: CatalogLatest?,
)

object Catalog {
  fun parse(raw: String, signature: String?): List<CatalogApp> {
    if (signature.isNullOrBlank()) throw Exception("Katalog tidak bertanda tangan")

    val mac = Mac.getInstance("HmacSHA256")
    mac.init(SecretKeySpec(StoreConfig.CATALOG_SECRET.toByteArray(), "HmacSHA256"))
    val expected = mac.doFinal(raw.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 0xff) }
    if (!MessageDigest.isEqual(expected.toByteArray(), signature.trim().toByteArray())) {
      throw Exception("Tanda tangan katalog tidak valid")
    }

    val root = JSONObject(raw)
    val array = root.getJSONArray("apps")
    val apps = mutableListOf<CatalogApp>()

    for (i in 0 until array.length()) {
      val item = array.getJSONObject(i)
      val latestObject = item.optJSONObject("latest")
      val latest = if (latestObject == null) {
        null
      } else {
        CatalogLatest(
          version = latestObject.optString("version"),
          versionCode = latestObject.optLong("versionCode"),
          changelog = latestObject.optString("changelog"),
          size = latestObject.optLong("size"),
          checksum = latestObject.optString("checksum"),
          downloadUrl = latestObject.optString("downloadUrl"),
        )
      }

      apps.add(
        CatalogApp(
          id = item.getString("id"),
          name = item.getString("name"),
          packageName = item.getString("package_name"),
          description = item.optString("description"),
          category = item.optString("category"),
          iconUrl = item.optString("icon_url"),
          latest = latest,
        ),
      )
    }
    return apps
  }
}
