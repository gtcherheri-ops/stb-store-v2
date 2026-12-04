package com.stbstore.client

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

object Api {
  private class HttpError(val status: Int, message: String) : Exception(message)

  private fun request(
    method: String,
    path: String,
    body: JSONObject? = null,
  ): Pair<String, String?> {
    var lastError: Exception? = null

    for (base in StoreConfig.candidates()) {
      try {
        val connection = URL(base + path).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 8_000
        connection.readTimeout = 20_000
        if (body != null) {
          connection.setRequestProperty("Content-Type", "application/json")
          connection.doOutput = true
          connection.outputStream.use { it.write(body.toString().toByteArray()) }
        }

        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.readText().orEmpty()
        val signature = connection.getHeaderField("x-catalog-signature")
        connection.disconnect()

        if (code !in 200..299) {
          val message = runCatching { JSONObject(text).optString("error") }.getOrDefault("")
          throw HttpError(code, message.ifBlank { "Server error $code" })
        }

        StoreConfig.activeBaseUrl = base
        return text to signature
      } catch (e: HttpError) {
        throw e
      } catch (e: Exception) {
        lastError = e
      }
    }

    throw lastError ?: Exception("Server tidak dapat dihubungi")
  }

  fun postJson(path: String, body: JSONObject): String = request("POST", path, body).first

  fun get(path: String): Pair<String, String?> = request("GET", path)
}
