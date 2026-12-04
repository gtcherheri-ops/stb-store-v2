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
    // targetSdk 25 on purpose: sejak targetSdk 26, sideload butuh izin per-app "Install unknown apps"
    // yang sering tidak ada di Settings STB operator. Dengan targetSdk 25 sistem memakai toggle global
    // "Unknown sources" yang biasanya sudah ON karena box ini memang dipakai install APK dari flashdisk.
    targetSdk = 25
    versionCode = 11
    versionName = "1.10"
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
