plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
}

val storeUrl = project.findProperty("storeUrl")?.toString()
  ?: System.getenv("STORE_URL")
  ?: "http://192.168.0.101:3000"

android {
  // appstorex: GTC*APP*STORE app store kayak lama, paket baru, TIDAK digabung.
  namespace = "com.stbstore.client"
  compileSdk = 35

  signingConfigs {
    getByName("debug") {
      storeFile = rootProject.file("debug.keystore")
      storePassword = "android"
      keyAlias = "stbdebug"
      keyPassword = "android"
      storeType = "PKCS12"
    }
  }

  defaultConfig {
    applicationId = "com.gtc.appstorex"
    minSdk = 24
    targetSdk = 35
    versionCode = 2
    versionName = "appstorex"
    buildConfigField("String", "STORE_URL", "\"$storeUrl\"")
  }

  buildFeatures { buildConfig = true }
  compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
  kotlinOptions { jvmTarget = "17" }
}

dependencies {
  implementation("androidx.recyclerview:recyclerview:1.3.2")
  implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
}
