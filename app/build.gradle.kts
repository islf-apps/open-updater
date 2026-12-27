import org.gradle.api.GradleException

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val releaseSigningEnv = listOf(
    "ANDROID_KEYSTORE",
    "ANDROID_STORE_PASSWORD",
    "ANDROID_KEY_ALIAS",
    "ANDROID_KEY_PASSWORD",
)

fun releaseSigningValues(): Map<String, String> =
    releaseSigningEnv.mapNotNull { name ->
        System.getenv(name)?.takeIf(String::isNotBlank)?.let { name to it }
    }.toMap()

fun releaseSigningReady(): Boolean {
    val values = releaseSigningValues()
    if (values.size != releaseSigningEnv.size) return false
    return file(values.getValue("ANDROID_KEYSTORE")).isFile
}

fun requireReleaseSigning() {
    val values = releaseSigningValues()
    val missing = releaseSigningEnv.filter { it !in values }
    if (missing.isNotEmpty()) {
        throw GradleException(
            "Release build requires signing environment variables. Missing: ${missing.joinToString(", ")}. " +
                "Set ANDROID_KEYSTORE, ANDROID_STORE_PASSWORD, ANDROID_KEY_ALIAS, " +
                "and ANDROID_KEY_PASSWORD. Refusing to sign a release with the debug key.",
        )
    }
    val keystorePath = values.getValue("ANDROID_KEYSTORE")
    if (!file(keystorePath).isFile) {
        throw GradleException("ANDROID_KEYSTORE is not a file: $keystorePath")
    }
}

val isReleaseTaskRequested = gradle.startParameter.taskNames.any { task ->
    task.contains("Release", ignoreCase = true)
}
if (isReleaseTaskRequested) {
    requireReleaseSigning()
}

android {
    namespace = "com.openupdater.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.openupdater.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 4
        versionName = "1.3.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (releaseSigningReady()) {
                val values = releaseSigningValues()
                storeFile = file(values.getValue("ANDROID_KEYSTORE"))
                storePassword = values.getValue("ANDROID_STORE_PASSWORD")
                keyAlias = values.getValue("ANDROID_KEY_ALIAS")
                keyPassword = values.getValue("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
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
        buildConfig = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")

    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("androidx.security:security-crypto:1.1.0-alpha06")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
}
