plugins {
  id("com.android.application")
}

android {
  namespace = "com.gtc.homelite"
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
    // Launcher minimal yang kecil (puluhan KB) supaya tetap bisa dipasang di box yang menolak APK besar.
    applicationId = "com.gtc.homelite"
    minSdk = 23
    // targetSdk 25: tidak butuh izin "Install unknown apps" per-app saat dipasang dari app lain.
    targetSdk = 25
    versionCode = 1
    versionName = "1.0"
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
