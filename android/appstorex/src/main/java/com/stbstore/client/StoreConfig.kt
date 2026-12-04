package com.stbstore.client

object StoreConfig {
  private const val LOCAL_FALLBACK = "http://192.168.0.101:3000"

  @Volatile
  var activeBaseUrl: String = BuildConfig.STORE_URL

  fun candidates(): List<String> =
    listOf(activeBaseUrl, BuildConfig.STORE_URL, LOCAL_FALLBACK)
      .map { it.trimEnd('/') }
      .distinct()

  fun resolve(path: String): String = activeBaseUrl.trimEnd('/') + "/" + path.trimStart('/')
}
