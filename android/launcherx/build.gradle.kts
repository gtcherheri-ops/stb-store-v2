plugins {
  id("com.android.application")
}

android {
  namespace = "com.gtc.launcherx"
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
    applicationId = "com.gtc.launcherx"
    minSdk = 21
    targetSdk = 29
    versionCode = 4
    versionName = "1.3-lite-3d"
  }

  buildTypes {
    getByName("debug") {
      signingConfig = signingConfigs.getByName("debug")
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}
