plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)   // Q9: List<String> <-> JSON
    alias(libs.plugins.ksp)                    // Q2: Room's annotation processor runs with KSP, not kapt
}

android {
    namespace = "uz.ttpu.notes"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "uz.ttpu.notes"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        isCoreLibraryDesugaringEnabled = true   // java.time.Instant on API 24-25 (Q9)
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    // Q23-Q25: MigrationTestHelper reads the exported schema JSON files from the test APK's assets.
    sourceSets {
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

// Q23: export every schema version to app/schemas/<version>.json (commit these files!).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

dependencies {
    // Q2: Room through the version catalog, compiler via ksp(...)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    kspAndroidTest(libs.room.compiler)          // Q18: a small test-only database with a RESTRICT key

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.retrofit)               // Q29: offline-first GitHub users
    implementation(libs.retrofit.converter.gson)
    implementation(libs.okhttp)                 // 4.10, same as MockWebServer (Retrofit 2.9 alone would pull 3.14)
    coreLibraryDesugaring(libs.desugar.jdk.libs)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)

    // JVM tests (Q9, Q12, Q15, Q28): ./gradlew test, no device
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)

    // Instrumented tests (Q4, Q18, Q19, Q21, Q24-Q27, Q29): need an emulator
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)
    androidTestImplementation(libs.turbine)
    androidTestImplementation(libs.okhttp.mockwebserver)
    androidTestImplementation(libs.kotlin.test)   // assertFailsWith
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
