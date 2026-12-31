plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    buildFeatures {
        buildConfig = true
    }
    namespace = "com.ejemplo.kurikuri"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.ejemplo.kurikuri"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "1.0"
        // Never point playback at an unrelated public API by default.
        // Set -PCONTENT_API_BASE_URL=https://<your-deployed-backend>.
        val contentApiUrl = providers.gradleProperty("CONTENT_API_BASE_URL")
            .orElse("")
            .get()
            .trim()
            .trimEnd('/')
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
        buildConfigField("String", "CONTENT_API_BASE_URL", "\"$contentApiUrl\"")
    }

    buildTypes {
        release {
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}
