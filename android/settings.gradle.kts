pluginManagement {
  repositories {
    google()
    mavenCentral()
    gradlePluginPortal()
  }
}

dependencyResolutionManagement {
  repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
  repositories {
    google()
    mavenCentral()
  }
}

rootProject.name = "STBStore"
include(":app")
include(":stbinfo")
include(":launcherx")
include(":launcherx6")
include(":appstorex")
include(":homeguard")
include(":homelite")
