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
    minSdk = 26
    targetSdk = 34
    versionCode = 14
    versionName = "2.0.7-store"
  }

  // Dua varian:
  //  - "full"   : perilaku launcher normal (mendaftar sebagai HOME)
  //  - "nohome" : tanpa kategori HOME, supaya bisa dipasang di box operator yang menolak launcher
  //               (Transvision/TVStorm DM12). Home Guard yang membawanya ke depan.
  flavorDimensions += "mode"
  productFlavors {
    create("full") {
      dimension = "mode"
    }
    create("nohome") {
      dimension = "mode"
      versionCode = 15
      versionName = "2.0.7-store-nohome"
    }
  }

  buildTypes {
    getByName("debug") {
      signingConfig = signingConfigs.getByName("debug")
    }
    getByName("release") {
      // Sideloaded lewat toko, bukan Play Store: pakai kunci debug yang sama agar update menimpa versi lama.
      signingConfig = signingConfigs.getByName("debug")
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(
        getDefaultProguardFile("proguard-android-optimize.txt"),
        "proguard-rules.pro",
      )
    }
  }

  packaging {
    resources {
      excludes += setOf(
        "kotlin/**",
        "META-INF/*.version",
        "META-INF/*.kotlin_module",
        "DebugProbesKt.bin",
      )
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
}

dependencies {
  implementation("androidx.recyclerview:recyclerview:1.3.2")
  implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
}
