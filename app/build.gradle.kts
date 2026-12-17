plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "com.ziquetic.labsai"
    compileSdk = 35
    defaultConfig {
        applicationId = "com.ziquetic.labsai"
        minSdk = 26
        targetSdk = 35
        versionCode = 2
        versionName = "1.1"
        // Phones only: keeps the APK small (LiteRT-LM native libs are large).
        ndk { abiFilters += listOf("arm64-v8a") }
    }
    // Optional fixed signing key (set by CI from repo secrets) so updates install over the old app.
    val ksPath: String? = System.getenv("LABS_KEYSTORE_PATH")
    if (ksPath != null && File(ksPath).exists()) {
        signingConfigs {
            create("labs") {
                storeFile = File(ksPath)
                storePassword = System.getenv("LABS_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("LABS_KEY_ALIAS")
                keyPassword = System.getenv("LABS_KEY_PASSWORD")
            }
        }
        buildTypes {
            getByName("debug") { signingConfig = signingConfigs.getByName("labs") }
        }
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
    }
}
kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.02.00"))
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    // On-device LLM runtime (Gemma 4 E2B .litertlm)
    implementation("com.google.ai.edge.litertlm:litertlm-android:latest.release")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
