import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
  alias(libs.plugins.androidApplication)
  alias(libs.plugins.kotlinCompose)
  alias(libs.plugins.ktfmt)
  alias(libs.plugins.sonar)
  id("jacoco")
  alias(libs.plugins.gms)
  alias(libs.plugins.secrets.gradle.plugin)
}

val ciKeystorePath = System.getenv("ANDROID_KEYSTORE_PATH")
val ciStorePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
val ciKeyAlias = System.getenv("ANDROID_KEY_ALIAS")
val ciKeyPassword = System.getenv("ANDROID_KEY_PASSWORD")
val ciSigningValues = listOf(ciKeystorePath, ciStorePassword, ciKeyAlias, ciKeyPassword)
val ciSigningConfigured = ciSigningValues.any { !it.isNullOrBlank() }

require(!ciSigningConfigured || ciSigningValues.all { !it.isNullOrBlank() }) {
  "All ANDROID_KEYSTORE_PATH, ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, and " +
      "ANDROID_KEY_PASSWORD values must be set to use CI signing."
}

android {
  namespace = "com.android.festivar"
  compileSdk = 37

  defaultConfig {
    applicationId = "com.android.festivar"
    minSdk = 28
    targetSdk = 34
    versionCode = 1
    versionName = "1.0"

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    vectorDrawables { useSupportLibrary = true }

    // The secrets plugin fills MAPS_API_KEY on the app variants only; the unit test manifest
    // merge reads this DSL value instead, so Robolectric gets the committed placeholder.
    manifestPlaceholders["MAPS_API_KEY"] = "DEFAULT_API_KEY"
  }

  signingConfigs {
    if (ciSigningConfigured) {
      create("ci") {
        storeFile = file(requireNotNull(ciKeystorePath))
        storePassword = requireNotNull(ciStorePassword)
        keyAlias = requireNotNull(ciKeyAlias)
        keyPassword = requireNotNull(ciKeyPassword)
      }
    }
  }

  buildTypes {
    release {
      isMinifyEnabled = false
      proguardFiles(
          getDefaultProguardFile("proguard-android-optimize.txt"),
          "proguard-rules.pro",
      )
    }

    debug {
      enableUnitTestCoverage = true
      enableAndroidTestCoverage = true
      if (ciSigningConfigured) {
        signingConfig = signingConfigs.getByName("ci")
      }
      isPseudoLocalesEnabled = true
    }
  }

  testCoverage { jacocoVersion = "0.8.14" }

  buildFeatures {
    compose = true
    buildConfig = true
  } // Enable buildConfig generation for the app module

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }

  packaging {
    resources {
      excludes +=
          listOf(
              "/META-INF/{AL2.0,LGPL2.1}",
              "/META-INF/LICENSE*",
              "/META-INF/NOTICE*",
          )
    }
  }

  testOptions {
    unitTests {
      isIncludeAndroidResources = true
      isReturnDefaultValues = true
    }
  }

  // Robolectric needs to be run only in debug. But its tests are placed in the shared source set
  // (test)
  // The next lines transfers the src/test/* from shared to the testDebug one
  //
  // This prevent errors from occurring during unit tests
  sourceSets.getByName("testDebug") {
    val test = sourceSets.getByName("test")

    java.directories.clear()
    java.directories.addAll(test.java.directories)
    res.directories.clear()
    res.directories.addAll(test.res.directories)
    resources.directories.clear()
    resources.directories.addAll(test.resources.directories)
  }

  sourceSets.getByName("test") {
    java.directories.clear()
    res.directories.clear()
    resources.directories.clear()
  }
}

secrets {
  propertiesFileName = "local.properties"
  defaultPropertiesFileName = "local.defaults.properties"
}

// With AGP 9 the JVM target is set outside the android block.
kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

sonar {
  properties {
    property("sonar.projectKey", "SwEnt-FestivAR_FestivAR")
    property("sonar.organization", "swent-festivar")
    property("sonar.projectName", "FestivAR")
    property("sonar.host.url", "https://sonarcloud.io")
    // Comma-separated paths to the various directories containing the *.xml JUnit report files.
    // Each path may be absolute or relative to the project base directory.
    property(
        "sonar.junit.reportPaths",
        "${project.layout.buildDirectory.get()}/test-results/testDebugunitTest/",
    )
    // Paths to xml files with Android Lint issues. If the main flavor is changed, this file
    // will
    // have to be changed too.
    property(
        "sonar.androidLint.reportPaths",
        "${project.layout.buildDirectory.get()}/reports/lint-results-debug.xml",
    )
    // Paths to JaCoCo XML coverage report files.
    property(
        "sonar.coverage.jacoco.xmlReportPaths",
        "${project.layout.buildDirectory.get()}/reports/jacoco/jacocoTestReport/jacocoTestReport.xml",
    )
    // Files that cannot run in a test, left out of the coverage only. ArCamera.kt is the camera
    // view of AR: it needs a live ARCore session, which neither a unit test nor the CI emulator
    // has.
    property("sonar.coverage.exclusions", "**/ui/ar/ArCamera.kt")
  }
}

// When a library is used both by robolectric and connected tests, use this function
fun DependencyHandlerScope.globalTestImplementation(dep: Any) {
  androidTestImplementation(dep)
  testImplementation(dep)
}

dependencies {
  implementation(platform(libs.firebase.bom))
  implementation(libs.androidx.navigation.compose)
  implementation(libs.maps.compose)
  implementation(libs.play.services.maps)
  implementation(libs.arsceneview)
  implementation(libs.arcore)
  implementation(libs.credentials)
  implementation(libs.credentials.play.services.auth)
  implementation(libs.firebase.firestore)
  implementation(libs.firebase.storage)
  implementation(libs.googleid)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.core.splashscreen)
  implementation(libs.androidx.appcompat)
  implementation(libs.firebase.auth)
  implementation(libs.material)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.okhttp)
  implementation(platform(libs.compose.bom))
  testImplementation(libs.junit)
  testImplementation(libs.mockk)
  testImplementation(libs.kotlinx.coroutines.test)
  globalTestImplementation(libs.androidx.junit)
  globalTestImplementation(libs.androidx.espresso.core)

  // ------------- Jetpack Compose ------------------
  val composeBom = platform(libs.compose.bom)
  implementation(composeBom)
  globalTestImplementation(composeBom)

  implementation(libs.compose.ui)
  implementation(libs.compose.ui.graphics)
  implementation(libs.compose.material.icons.extended)
  androidTestImplementation(libs.mockk.android)
  // Image display
  implementation(libs.glide.compose)
  // Settings
  implementation(libs.androidx.preference.ktx)
  // Material Design 3
  implementation(libs.compose.material3)
  // Integration with activities
  implementation(libs.compose.activity)
  // Integration with ViewModels
  implementation(libs.compose.viewmodel)
  // Android Studio Preview support
  implementation(libs.compose.preview)
  debugImplementation(libs.compose.tooling)
  // UI Tests
  globalTestImplementation(libs.compose.test.junit)
  debugImplementation(libs.compose.test.manifest)
  testImplementation(libs.mockk)

  // --------- Kaspresso test framework ----------
  globalTestImplementation(libs.kaspresso)
  globalTestImplementation(libs.kaspresso.compose)

  // ----------       Robolectric     ------------
  testImplementation(libs.robolectric)
}

dependencyLocking { lockAllConfigurations() }

// Exclude protobuf-lite from all configurations to avoid conflicts with protobuf-javalite.
// This is necessary because Firebase Firestore depends on protobuf-lite, while other libraries may
// depend on protobuf-javalite, leading to version conflicts.
configurations.configureEach { exclude(group = "com.google.protobuf", module = "protobuf-lite") }

tasks.withType<Test> {
  // Configure Jacoco for each tests
  configure<JacocoTaskExtension> {
    isIncludeNoLocationClasses = true
    excludes = listOf("jdk.internal.*")
  }
}

tasks.register(name = "jacocoTestReport", type = JacocoReport::class) {
  group = "verification"
  description = "Generates the Jacoco code coverage report for the debug build."
  dependsOn("compileDebugKotlin")
  mustRunAfter("testDebugUnitTest", "connectedDebugAndroidTest")

  reports {
    xml.required = true
    html.required = true
  }

  val fileFilter =
      listOf(
          "**/R.class",
          "**/R$*.class",
          "**/BuildConfig.*",
          "**/Manifest*.*",
          "**/*Test*.*",
          "**/navigation/AppScreens*.class",
          "android/**/*.*",
      )

  val debugTree =
      fileTree(project.layout.buildDirectory) {
        include(
            // AGP 9 compiles Kotlin with its built-in compiler, which writes here
            "intermediates/built_in_kotlinc/debug/compileDebugKotlin/classes/**",
        )
        exclude(fileFilter)
      }

  val mainSrc = "${project.layout.projectDirectory}/src/main/java"
  sourceDirectories.setFrom(files(mainSrc))
  classDirectories.setFrom(files(debugTree))
  executionData.setFrom(
      fileTree(project.layout.buildDirectory.get()) {
        include("outputs/unit_test_code_coverage/debugUnitTest/testDebugUnitTest.exec")
        include("outputs/code_coverage/debugAndroidTest/connected/*/coverage.ec")
      }
  )
}
