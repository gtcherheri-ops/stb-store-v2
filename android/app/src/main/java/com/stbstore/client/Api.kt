package com.stbstore.client

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Api {
  fun postJson(path: String, body: JSONObject): String {
    val connection = URL(StoreConfig.BASE_URL + path).openConnection() as HttpURLConnection
    connection.requestMethod = "POST"
    connection.connectTimeout = 10_000
    connection.readTimeout = 20_000
    connection.setRequestProperty("Content-Type", "application/json")
    connection.doOutput = true
    connection.outputStream.use { it.write(body.toString().toByteArray()) }

    val code = connection.responseCode
    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
    val text = stream?.bufferedReader()?.readText().orEmpty()
    connection.disconnect()

    if (code !in 200..299) {
      val message = runCatching { JSONObject(text).optString("error") }.getOrDefault("")
      throw Exception(message.ifBlank { "Server error $code" })
    }
    return text
  }

  fun get(path: String): Pair<String, String?> {
    val connection = URL(StoreConfig.BASE_URL + path).openConnection() as HttpURLConnection
    connection.connectTimeout = 10_000
    connection.readTimeout = 20_000
    val code = connection.responseCode
    val stream = if (code in 200..299) connection.inputStream else connection.errorStream
    val text = stream?.bufferedReader()?.readText().orEmpty()
    val signature = connection.getHeaderField("x-catalog-signature")
    connection.disconnect()
    if (code !in 200..299) throw Exception("Server error $code")
    return text to signature
  }
}
