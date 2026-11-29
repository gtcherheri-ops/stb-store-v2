package com.stbstore.client

object StoreConfig {
  // Diambil dari buildConfigField / env STORE_URL saat build.
  val BASE_URL: String = BuildConfig.STORE_URL
}
