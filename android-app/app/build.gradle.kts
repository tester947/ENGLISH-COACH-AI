plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("com.google.devtools.ksp")
}

/** Gradle property (also settable from CI as ORG_GRADLE_PROJECT_<NAME>); blank values fall back to [default]. */
fun prop(name: String, default: String = ""): String =
    (project.findProperty(name) as String?)?.takeIf { it.isNotBlank() } ?: default

// Google's official AdMob TEST ids – used whenever real ids are not supplied.
val testAdIds = mapOf(
    "ADMOB_APP_ID" to "ca-app-pub-3940256099942544~3347511713",
    "ADMOB_BANNER_ID" to "ca-app-pub-3940256099942544/9214589741",
    "ADMOB_INTERSTITIAL_ID" to "ca-app-pub-3940256099942544/1033173712",
    "ADMOB_REWARDED_ID" to "ca-app-pub-3940256099942544/5224354917",
)
fun adId(name: String) = prop(name, testAdIds.getValue(name))

android {
    namespace = "com.englishcoach.ai"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.englishcoachai.learn" // Play Console package (com.englishcoach.ai was taken); code package stays com.englishcoach.ai
        minSdk = 24
        targetSdk = 36
        versionCode = prop("VERSION_CODE", "1").toInt()
        versionName = prop("VERSION_NAME", "1.0.0")

        manifestPlaceholders["admobAppId"] = adId("ADMOB_APP_ID")
        buildConfigField("String", "ADMOB_BANNER_ID", "\"${adId("ADMOB_BANNER_ID")}\"")
        buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"${adId("ADMOB_INTERSTITIAL_ID")}\"")
        buildConfigField("String", "ADMOB_REWARDED_ID", "\"${adId("ADMOB_REWARDED_ID")}\"")
        buildConfigField("String", "PREMIUM_PRODUCT_ID", "\"${prop("PREMIUM_PRODUCT_ID", "premium_monthly")}\"")
        buildConfigField("String", "PLAY_LICENSE_KEY", "\"${prop("PLAY_LICENSE_KEY")}\"")
        buildConfigField("boolean", "USING_TEST_ADS", "${adId("ADMOB_BANNER_ID") == testAdIds["ADMOB_BANNER_ID"]}")

        // The on-device LLM runtime ships 64-bit native libraries only.
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }

    signingConfigs {
        // Configure a release keystore via gradle properties (see README):
        // RELEASE_STORE_FILE, RELEASE_STORE_PASSWORD, RELEASE_KEY_ALIAS, RELEASE_KEY_PASSWORD
        val storeFilePath = prop("RELEASE_STORE_FILE")
        if (storeFilePath.isNotBlank()) {
            create("release") {
                storeFile = file(storeFilePath)
                storePassword = prop("RELEASE_STORE_PASSWORD")
                keyAlias = prop("RELEASE_KEY_ALIAS")
                keyPassword = prop("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
        // java.time on API 24-25
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            all {
                // Play Store screenshots are only rendered when asked for:
                // ./gradlew testDebugUnitTest --tests "*StoreScreenshots*" -PstoreScreens=true
                val storeScreens = project.findProperty("storeScreens")?.toString() == "true"
                it.systemProperty("storeScreens", storeScreens.toString())
                if (!storeScreens) it.exclude("**/StoreScreenshots*")
                it.systemProperty("storeScreensDir", rootProject.file("../play-store/raw-screens").absolutePath)
            }
        }
    }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    lint {
        // Cleartext is intentional for the private-LAN PC server (see network_security_config.xml).
        disable += setOf("InsecureBaseConfiguration", "GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion")
    }
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-process:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("androidx.work:work-runtime-ktx:2.10.5")

    implementation("androidx.room:room-runtime:2.8.4")
    implementation("androidx.room:room-ktx:2.8.4")
    ksp("androidx.room:room-compiler:2.8.4")

    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // On-device AI (Google LiteRT-LM)
    implementation("com.google.ai.edge.litertlm:litertlm-android:0.21.0")

    // Monetization
    implementation("com.android.billingclient:billing-ktx:8.3.0")
    implementation("com.google.android.gms:play-services-ads:24.9.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")

    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
    testImplementation("junit:junit:4.13.2")
    // Play Store screenshots rendered on the JVM (Robolectric), see StoreScreenshotsTest
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("androidx.test:core-ktx:1.6.1")
    testImplementation("androidx.test.ext:junit:1.2.1")
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}

