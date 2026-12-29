import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.kotlin.multiplatform)
  alias(libs.plugins.android.kotlin.multiplatform.library)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.compose.multiplatform)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.androidx.room)
}

kotlin {
  androidLibrary {
    namespace = "com.example.shared"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    minSdk = 24

    androidResources {
      enable = true
    }

    withHostTestBuilder {}.configure {}

    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_11)
    }
  }

  jvm("desktop") {
    compilerOptions {
      jvmTarget.set(JvmTarget.JVM_11)
    }
  }

  sourceSets {
    commonMain.dependencies {
      implementation(libs.compose.multiplatform.runtime)
      implementation(libs.compose.multiplatform.foundation)
      implementation(libs.compose.multiplatform.material3)
      implementation(libs.compose.multiplatform.ui)
      implementation(libs.compose.multiplatform.components.resources)
      implementation(libs.compose.multiplatform.material.icons.core)
      implementation(libs.compose.multiplatform.material.icons.extended)
      implementation(libs.jetbrains.lifecycle.viewmodel.compose)
      implementation(libs.jetbrains.lifecycle.runtime.compose)
      implementation(libs.jetbrains.navigation.compose)
      implementation(libs.kotlinx.coroutines.core)
      implementation(libs.androidx.room.runtime)
      implementation(libs.androidx.sqlite.bundled)
      implementation(libs.androidx.datastore.preferences.core)
    }

    commonTest.dependencies {
      implementation(kotlin("test"))
      implementation(libs.kotlinx.coroutines.test)
    }

    val jvmCommonMain =
      create("jvmCommonMain") {
        dependsOn(commonMain.get())
        dependencies {
          compileOnly(libs.org.json)
        }
      }

    androidMain {
      dependsOn(jvmCommonMain)
      dependencies {
        implementation(libs.androidx.core.ktx)
        implementation(libs.androidx.activity.compose)
        implementation(libs.androidx.room.ktx)
        implementation(libs.kotlinx.coroutines.android)
      }
    }

    val desktopMain =
      getByName("desktopMain") {
        dependsOn(jvmCommonMain)
        dependencies {
          implementation(libs.kotlinx.coroutines.swing)
          implementation(libs.org.json)
        }
      }

    getByName("desktopTest") {
      dependencies {
        implementation(libs.junit)
      }
    }
  }
}

room {
  schemaDirectory("$projectDir/schemas")
}

compose.resources {
  packageOfResClass = "com.example.shared.resources"
  publicResClass = true
}

dependencies {
  add("kspAndroid", libs.androidx.room.compiler)
  add("kspDesktop", libs.androidx.room.compiler)
}
