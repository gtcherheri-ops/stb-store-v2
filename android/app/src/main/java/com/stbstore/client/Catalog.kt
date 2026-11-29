package com.stbstore.client

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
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
  fun parse(context: Context, raw: String, signature: String?): List<CatalogApp> {
    if (signature.isNullOrBlank()) throw Exception("Katalog tidak bertanda tangan")
    if (!verifyRsa(context, raw, signature) && !verifyLegacy(raw, signature)) {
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

  private fun verifyRsa(context: Context, raw: String, signature: String): Boolean {
    return try {
      val pem = context.assets.open("catalog_public.pem").bufferedReader().use { it.readText() }
      val body = pem
        .replace("-----BEGIN PUBLIC KEY-----", "")
        .replace("-----END PUBLIC KEY-----", "")
        .replace(Regex("\\s"), "")
      val key: PublicKey = KeyFactory.getInstance("RSA")
        .generatePublic(X509EncodedKeySpec(Base64.decode(body, Base64.DEFAULT)))
      val verifier = Signature.getInstance("SHA256withRSA")
      verifier.initVerify(key)
      verifier.update(raw.toByteArray())
      verifier.verify(Base64.decode(signature.trim(), Base64.DEFAULT))
    } catch (_: Exception) {
      false
    }
  }

  private fun verifyLegacy(raw: String, signature: String): Boolean {
    return try {
      val mac = Mac.getInstance("HmacSHA256")
      mac.init(SecretKeySpec(StoreConfig.CATALOG_SECRET.toByteArray(), "HmacSHA256"))
      val expected = mac.doFinal(raw.toByteArray()).joinToString("") { "%02x".format(it.toInt() and 0xff) }
      MessageDigest.isEqual(expected.toByteArray(), signature.trim().toByteArray())
    } catch (_: Exception) {
      false
    }
  }
}
