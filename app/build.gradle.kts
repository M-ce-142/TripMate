import java.net.URI
import java.util.Base64

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
}

android {
  namespace = "com.example"
  compileSdk { version = release(37) { minorApiLevel = 0 } }

  defaultConfig {
    applicationId = "com.aistudio.tripmate.gqkxpn"
    minSdk = 24
    targetSdk = 37
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    val envProps = mutableMapOf<String, String>()
    val dotEnv = rootProject.file(".env")
    if (dotEnv.exists()) {
      dotEnv.readLines().forEach { line ->
        val trimmed = line.trim()
        if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
          val key = trimmed.substringBefore("=").trim()
          val value = trimmed.substringAfter("=").trim().trim('"')
          envProps[key] = value
        }
      }
    }
    fun readRawEnv(name: String): String =
      (envProps[name]?.takeIf { it.isNotBlank() } ?: System.getenv(name).orEmpty()).trim()

    fun escapeForBuildConfig(raw: String): String =
      raw.replace("\\", "\\\\").replace("\"", "\\\"")

    val supabaseUrl = readRawEnv("SUPABASE_URL").trimEnd('/')
    val supabaseAnonKey = readRawEnv("SUPABASE_ANON_KEY")
    val inviteWebBaseUrl = readRawEnv("INVITE_WEB_BASE_URL").trimEnd('/')

    // Refuse to embed a Supabase secret/service_role key inside the client APK.
    if (supabaseAnonKey.startsWith("sb_secret_")) {
      throw org.gradle.api.GradleException(
        "SUPABASE_ANON_KEY must be the public anon/publishable key, never a Supabase secret key (sb_secret_*)."
      )
    }
    if (supabaseAnonKey.count { it == '.' } == 2) {
      val payloadPart = supabaseAnonKey.split(".")[1]
      val decodedPayload = runCatching {
        String(Base64.getUrlDecoder().decode(payloadPart), Charsets.UTF_8)
      }.getOrDefault("")
      if (decodedPayload.contains("\"role\":\"service_role\"") || decodedPayload.contains("\"role\": \"service_role\"")) {
        throw org.gradle.api.GradleException(
          "SUPABASE_ANON_KEY must be the public anon key, never the privileged service_role key."
        )
      }
    }

    val inviteWebHost = runCatching {
      if (inviteWebBaseUrl.startsWith("https://")) {
        URI(inviteWebBaseUrl).host?.lowercase().orEmpty()
      } else {
        ""
      }
    }.getOrDefault("")

    manifestPlaceholders["inviteWebHost"] = inviteWebHost.ifBlank { "invite.tripmate.invalid" }
    manifestPlaceholders["inviteAutoVerify"] = if (inviteWebHost.isNotBlank()) "true" else "false"

    buildConfigField("String", "SUPABASE_URL", "\"${escapeForBuildConfig(supabaseUrl)}\"")
    buildConfigField("String", "SUPABASE_ANON_KEY", "\"${escapeForBuildConfig(supabaseAnonKey)}\"")
    buildConfigField("String", "INVITE_WEB_BASE_URL", "\"${escapeForBuildConfig(inviteWebBaseUrl)}\"")
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = false
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
}

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  // implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.converter.moshi)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
}
