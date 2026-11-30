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
    applicationId = "com.stbstore.client"
    minSdk = 24
    targetSdk = 35
    versionCode = 23
    versionName = "4.7"
    buildConfigField("String", "STORE_URL", "\"$storeUrl\"")
  }

  buildFeatures {
    buildConfig = true
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  kotlinOptions {
    jvmTarget = "17"
  }
}

dependencies {
  implementation("androidx.recyclerview:recyclerview:1.3.2")
  implementation("androidx.core:core-ktx:1.13.1")
}
