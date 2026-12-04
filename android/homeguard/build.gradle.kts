plugins {
  id("com.android.application")
}

android {
  namespace = "com.gtc.homeguard"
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
    // Home Guard: workaround tanpa root/ADB. Kalau launcher operator muncul, GTC dibawa ke depan.
    applicationId = "com.gtc.homeguard"
    minSdk = 23
    targetSdk = 34
    versionCode = 3
    versionName = "1.2"
  }

  buildTypes {
    getByName("debug") { signingConfig = signingConfigs.getByName("debug") }
    getByName("release") { signingConfig = signingConfigs.getByName("debug") }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}
