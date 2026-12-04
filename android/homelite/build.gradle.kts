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
    // Launcher minimal yang kecil: TANPA kategori HOME supaya lolos filter installer box operator
    // (box Transvision menolak semua APK yang mendaftar sebagai home). Home Guard yang membawanya ke depan.
    applicationId = "com.gtc.homelite"
    minSdk = 23
    // targetSdk 25: tidak butuh izin "Install unknown apps" per-app saat dipasang dari app lain.
    targetSdk = 25
    versionCode = 2
    versionName = "1.1-no-home"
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
