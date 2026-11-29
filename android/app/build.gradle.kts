plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
}

val storeUrl = project.findProperty("storeUrl")?.toString()
  ?: System.getenv("STORE_URL")
  ?: "http://10.0.2.2:3000"

android {
  namespace = "com.stbstore.client"
  compileSdk = 35

  defaultConfig {
    applicationId = "com.stbstore.client"
    minSdk = 24
    targetSdk = 35
    versionCode = 1
    versionName = "1.0"
    buildConfigField("String", "STORE_URL", "\"$storeUrl\"")
  }

  buildFeatures {
    buildConfig = true
  }
}

dependencies {
  implementation("androidx.recyclerview:recyclerview:1.3.2")
}
