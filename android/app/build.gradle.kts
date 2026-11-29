plugins {
  id("com.android.application")
  id("org.jetbrains.kotlin.android")
}

val storeUrl = project.findProperty("storeUrl")?.toString()
  ?: System.getenv("STORE_URL")
  ?: "http://10.0.2.2:3000"

val catalogSecret = project.findProperty("catalogSecret")?.toString()
  ?: System.getenv("CATALOG_SECRET")
  ?: "stbstore-demo-secret"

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
    versionCode = 3
    versionName = "2.0"
    buildConfigField("String", "STORE_URL", "\"$storeUrl\"")
    buildConfigField("String", "CATALOG_SECRET", "\"$catalogSecret\"")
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
}
