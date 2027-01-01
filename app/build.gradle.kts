import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.aistudio.asthasomiti.kbmrnx"
    minSdk = 24
    targetSdk = 36
    versionCode = 9
    versionName = "2.7"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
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
      isCrunchPngs = true
      isDebuggable = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
  lint {
    checkReleaseBuilds = false
  }
  androidResources {
    localeFilters += listOf("en", "bn")
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  packaging {
    jniLibs {
      useLegacyPackaging = true
    }
    resources {
      excludes += listOf(
        "**/*.proto",
        "META-INF/**/LICENSE.txt",
        "DebugProbesKt.bin"
      )
    }
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

composeCompiler {
  includeComposeMappingFile.set(false)
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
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
  // implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.auth)
  implementation(libs.firebase.messaging)
  implementation(libs.firebase.storage)
  implementation(libs.androidx.credentials)
  implementation(libs.androidx.credentials.play.services)
  implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation(libs.stream.webrtc)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)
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
  // debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}

tasks.matching { it.name == "assembleDebug" }.configureEach {
  val builtApkProvider = layout.buildDirectory.file("outputs/apk/debug/app-debug.apk")
  val apkDownloadTarget = rootProject.file("APK_DOWNLOAD/BMAS-Mobile.apk")
  val legacyDownloadTarget = rootProject.file("APK_DOWNLOAD/app-debug.apk")
  val buildOutputsTarget = rootProject.file(".build-outputs/app-debug.apk")
  val sdkDirProvider = androidComponents.sdkComponents.sdkDirectory
  val debugKeystore = rootProject.file("debug.keystore")
  val tempDir = layout.buildDirectory.dir("tmp/apk_download").get().asFile
  doLast {
    val builtApk = builtApkProvider.get().asFile
    if (builtApk.exists()) {
      buildOutputsTarget.parentFile?.mkdirs()
      builtApk.copyTo(buildOutputsTarget, overwrite = true)

      apkDownloadTarget.parentFile?.mkdirs()
      legacyDownloadTarget.delete()
      File(apkDownloadTarget.parentFile, "${legacyDownloadTarget.name}.idsig").delete()
      val sdkDir = sdkDirProvider.get().asFile
      val buildToolsDir = File(sdkDir, "build-tools")
        .listFiles()
        ?.filter { it.isDirectory }
        ?.maxByOrNull { it.name }
      val zipalignExe = buildToolsDir?.let { File(it, "zipalign") }?.takeIf { it.exists() }
      val apksignerExe = buildToolsDir?.let { File(it, "apksigner") }?.takeIf { it.exists() }

      if (zipalignExe != null && apksignerExe != null && debugKeystore.exists()) {
        tempDir.mkdirs()
        val strippedApk = File(tempDir, "app-arm64-unsigned.apk")
        val alignedApk = File(tempDir, "app-arm64-aligned.apk")
        strippedApk.delete()
        alignedApk.delete()

        ZipFile(builtApk).use { zin ->
          ZipOutputStream(strippedApk.outputStream().buffered()).use { zout ->
            zout.setLevel(9)
            val entries = zin.entries()
            while (entries.hasMoreElements()) {
              val entry = entries.nextElement()
              val name = entry.name
              val isExcludedAbi = name.startsWith("lib/x86/") ||
                name.startsWith("lib/x86_64/") ||
                name.startsWith("lib/armeabi-v7a/")
              val isOldSig = name.startsWith("META-INF/") && (
                name.endsWith(".SF") ||
                name.endsWith(".RSA") ||
                name.endsWith(".DSA") ||
                name.endsWith(".EC") ||
                name == "META-INF/MANIFEST.MF"
              )
              if (!isExcludedAbi && !isOldSig) {
                val outEntry = ZipEntry(name)
                if (entry.method == ZipEntry.STORED) {
                  outEntry.method = ZipEntry.STORED
                  outEntry.size = entry.size
                  outEntry.compressedSize = entry.compressedSize
                  outEntry.crc = entry.crc
                } else {
                  outEntry.method = ZipEntry.DEFLATED
                }
                zout.putNextEntry(outEntry)
                if (!entry.isDirectory) {
                  zin.getInputStream(entry).use { it.copyTo(zout) }
                }
                zout.closeEntry()
              }
            }
          }
        }

        val alignProc = ProcessBuilder(
          zipalignExe.absolutePath, "-f", "-p", "4",
          strippedApk.absolutePath, alignedApk.absolutePath
        ).inheritIO().start()
        val alignExit = alignProc.waitFor()

        File(apkDownloadTarget.parentFile, "${apkDownloadTarget.name}.idsig").delete()
        if (alignExit == 0 && alignedApk.exists()) {
          val signProc = ProcessBuilder(
            apksignerExe.absolutePath, "sign",
            "--ks", debugKeystore.absolutePath,
            "--ks-pass", "pass:android",
            "--ks-key-alias", "androiddebugkey",
            "--key-pass", "pass:android",
            "--min-sdk-version", "24",
            "--v1-signing-enabled", "false",
            "--v2-signing-enabled", "true",
            "--v3-signing-enabled", "true",
            "--v4-signing-enabled", "false",
            "--out", apkDownloadTarget.absolutePath,
            alignedApk.absolutePath
          ).inheritIO().start()
          val signExit = signProc.waitFor()
          File(apkDownloadTarget.parentFile, "${apkDownloadTarget.name}.idsig").delete()
          if (signExit != 0 || !apkDownloadTarget.exists()) {
            builtApk.copyTo(apkDownloadTarget, overwrite = true)
          }
        } else {
          builtApk.copyTo(apkDownloadTarget, overwrite = true)
        }
        strippedApk.delete()
        alignedApk.delete()
      } else {
        builtApk.copyTo(apkDownloadTarget, overwrite = true)
      }
    }
  }
}
