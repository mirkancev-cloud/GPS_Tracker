plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.room)
}

android {
    namespace = "com.dannylombardo.gpstracker"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.dannylombardo.gpstracker"
        minSdk = 29
        targetSdk = 35
        versionCode = 9
        versionName = "0.9.0"

        // Shared gas prices talk to Miro's Firebase project. Its config file is NOT in this
        // public repo: drop google-services.json into app/ and these two values are read from
        // it at build time. Without the file they're empty and the app hides shared prices.
        val firebase = sharedPricesConfig(file("google-services.json"))
        resValue("string", "shared_prices_project", firebase.first)
        resValue("string", "shared_prices_key", firebase.second)
    }

    // The app has its own language picker (Settings > Language), so an app bundle must carry
    // both languages to every phone, not only the phone's own language.
    bundle {
        language {
            enableSplit = false
        }
    }

    // The release key is never stored in the repo. CI passes it in through GitHub secrets
    // (see .github/workflows/android.yml); on a computer, set the same four values in
    // ~/.gradle/gradle.properties or as environment variables. Without them, release builds
    // are signed with the standard local debug key, which is fine for testing on your own devices.
    val releaseKeystore = providers.gradleProperty("DRIVEN_KEYSTORE_FILE")
        .orElse(providers.environmentVariable("DRIVEN_KEYSTORE_FILE")).orNull
    fun secret(name: String) = providers.gradleProperty(name).orElse(providers.environmentVariable(name)).orNull

    signingConfigs {
        if (releaseKeystore != null) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = secret("DRIVEN_KEYSTORE_PASSWORD")
                keyAlias = secret("DRIVEN_KEY_ALIAS")
                keyPassword = secret("DRIVEN_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            // The map library ships native code; phones are ARM, x86_64 is for the emulator.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64") }
        }
        release {
            // Strips unused code and resources: the shipped APK drops from ~100 MB to ~20 MB.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // Phones only: the emulator's x86_64 copy of the map library is left out.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    packaging {
        // Store the map library compressed, so the download is about half the size.
        jniLibs { useLegacyPackaging = true }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
    testOptions {
        unitTests {
            // The screen tests (Robolectric) need the app's resources and manifest.
            isIncludeAndroidResources = true
            all {
                // Robolectric keeps a whole Android runtime in memory; the build server is small.
                it.maxHeapSize = "1536m"
            }
        }
    }
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.service)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.extended)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.play.services.location)
    implementation(libs.kotlinx.coroutines.play.services)
    implementation(libs.maplibre)
    // Runs the automatic weekly backup.
    implementation(libs.androidx.work.runtime.ktx)
    // On-device text recognition for "Scan pump display". The Play services variant keeps the
    // model inside Google Play services, so the APK barely grows. Pinned here rather than in
    // the version catalog.
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.1")
    // Google Play's in-app rating card.
    implementation(libs.play.review.ktx)

    testImplementation(libs.junit)
    // The real org.json, since Android's copy is only stubs in plain unit tests.
    testImplementation(libs.org.json)
    // Screen smoke tests: Robolectric runs Compose screens on the JVM, inside testDebugUnitTest.
    testImplementation(libs.robolectric)
    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    // Gives the tests an empty activity to draw in. Debug only: it never reaches a release build.
    debugImplementation(libs.androidx.compose.ui.test.manifest)
}

/**
 * The Firebase project id and web API key out of google-services.json, or two empty
 * strings when the file isn't there (a clone of the public repo) or can't be read.
 */
fun sharedPricesConfig(file: File): Pair<String, String> {
    if (!file.isFile) return "" to ""
    return try {
        @Suppress("UNCHECKED_CAST")
        val json = groovy.json.JsonSlurper().parse(file) as Map<String, Any?>
        val project = (json["project_info"] as Map<String, Any?>)["project_id"] as String
        val client = (json["client"] as List<Map<String, Any?>>).first()
        val key = (client["api_key"] as List<Map<String, Any?>>).first()["current_key"] as String
        project to key
    } catch (e: Exception) {
        logger.warn("google-services.json couldn't be read; building without shared gas prices: ${e.message}")
        "" to ""
    }
}
