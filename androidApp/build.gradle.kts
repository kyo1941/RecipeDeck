plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val trialId = providers.gradleProperty("recipedeck.trial.id")

android {
    namespace = "com.example.recipedeck"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.kyo1941.recipedeck"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"
        manifestPlaceholders["appLabel"] = "@string/app_name"
    }

    buildTypes {
        debug {
            if (trialId.isPresent) {
                applicationIdSuffix = ".trial.${trialId.get()}"
                manifestPlaceholders["appLabel"] = providers.gradleProperty("recipedeck.trial.name").get()
            }
        }
        release {
            optimization {
                enable = true
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation(project(":shared:app"))
    implementation(libs.androidx.activity.compose)
    debugImplementation(libs.compose.ui.tooling)
}
