import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.jvm)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.compose.multiplatform)
}

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
  compilerOptions {
    jvmTarget.set(JvmTarget.JVM_17)
  }
}

dependencies {
  implementation(project(":shared"))
  implementation(compose.desktop.currentOs)
  implementation(libs.compose.multiplatform.runtime)
  implementation(libs.compose.multiplatform.foundation)
  implementation(libs.compose.multiplatform.material3)
  implementation(libs.compose.multiplatform.ui)
  implementation(libs.compose.multiplatform.material.icons.extended)
  implementation(libs.jetbrains.lifecycle.viewmodel.compose)
  implementation(libs.jetbrains.lifecycle.runtime.compose)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.kotlinx.coroutines.swing)
  implementation(libs.androidx.room.runtime)
  implementation(libs.androidx.sqlite.bundled)
  implementation(libs.org.json)

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
}

compose.desktop {
  application {
    mainClass = "com.example.desktop.MainKt"
    javaHome = System.getenv("JAVA_HOME") ?: System.getProperty("java.home")

    nativeDistributions {
      targetFormats(TargetFormat.Msi, TargetFormat.Exe)
      packageName = "StudyPlanner"
      packageVersion = "1.0.0"
      description = "StudyPlanner - Timetable, Schedule, Pomodoro and Study Analytics"
      vendor = "StudyPlanner"

      modules("java.desktop", "java.sql", "java.logging", "java.net.http", "jdk.httpserver", "jdk.unsupported")

      windows {
        menu = true
        menuGroup = "StudyPlanner"
        shortcut = true
        perUserInstall = true
        dirChooser = true
        upgradeUuid = "8f7e6c42-1a59-4b1e-9d8c-3b2a1904c510"
        val icoFile = file("src/main/resources/icon.ico")
        if (icoFile.exists()) {
          iconFile.set(icoFile)
        }
      }
    }
  }
}
