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
    // SEPARATE "collection" build: package berbeda, TIDAK digabung dengan com.gtc.launcherx v2.0.6-store.
    applicationId = "com.gtc.launcherx6"
    minSdk = 23            // Android 6.0 (API 23); target Android 7 juga ketutup
    targetSdk = 34
    versionCode = 2
    versionName = "2.0.7-a6"
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
    // Desugar: bawa java.time + API baru ke perangkat Android 6/7.
    isCoreLibraryDesugaringEnabled = true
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
      versionCode = 3
      versionName = "2.0.7-a6-nohome"
    }
  }

  buildTypes {
    getByName("debug") {
      signingConfig = signingConfigs.getByName("debug")
    }
    getByName("release") {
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
}

dependencies {
  implementation("androidx.recyclerview:recyclerview:1.3.2")
  implementation("androidx.dynamicanimation:dynamicanimation:1.0.0")
  coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.4")
}
