import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun escapeBuildConfigString(value: String?): String {
    val clean = (value ?: "")
        .replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .trim()
    return "\"$clean\""
}

val backendUrlProp = escapeBuildConfigString(
    localProps.getProperty("JARVIS_AI_BACKEND_URL") ?: System.getenv("JARVIS_AI_BACKEND_URL"),
)
val backendTokenProp = escapeBuildConfigString(
    localProps.getProperty("JARVIS_AI_BACKEND_TOKEN") ?: System.getenv("JARVIS_AI_BACKEND_TOKEN"),
)
val localDevGeminiKeyProp = escapeBuildConfigString(
    localProps.getProperty("JARVIS_LOCAL_DEV_GEMINI_KEY") ?: System.getenv("JARVIS_LOCAL_DEV_GEMINI_KEY"),
)
val liveWsUrlProp = escapeBuildConfigString(
    localProps.getProperty("JARVIS_LIVE_WS_URL") ?: System.getenv("JARVIS_LIVE_WS_URL"),
)

android {
    namespace = "com.jarvis.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.jarvis.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.3.0-phase1.4"

        buildConfigField("String", "JARVIS_AI_BACKEND_URL", backendUrlProp)
        buildConfigField("String", "JARVIS_AI_BACKEND_TOKEN", backendTokenProp)
        buildConfigField("String", "JARVIS_LIVE_WS_URL", liveWsUrlProp)
        buildConfigField("String", "JARVIS_LOCAL_DEV_GEMINI_KEY", "\"\"")

        ndk {
            abiFilters += listOf("arm64-v8a", "armeabi-v7a", "x86_64")
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "JARVIS_LOCAL_DEV_GEMINI_KEY", localDevGeminiKeyProp)
        }
        release {
            buildConfigField("String", "JARVIS_LOCAL_DEV_GEMINI_KEY", "\"\"")
            isMinifyEnabled = false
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

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

dependencies {
    implementation(project(":core:domain"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:neuralcore"))
    implementation(project(":core:ai"))
    implementation(project(":core:voice"))
    implementation(project(":core:state"))

    implementation(libs.okhttp)

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.window)
    implementation(libs.androidx.compose.material.icons)

    implementation(libs.filament.android)

    debugImplementation(libs.androidx.compose.ui.tooling)
}
