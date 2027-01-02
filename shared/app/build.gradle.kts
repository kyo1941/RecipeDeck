import com.mikepenz.aboutlibraries.plugin.StrictMode
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kotlin.multiplatform.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.metro)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.aboutlibraries)
}

val openSourceLibraryResources = layout.buildDirectory.dir("generated/openSourceLibraries")

aboutLibraries {
    offlineMode = true
    collect {
        configPath = rootProject.file("config/aboutlibraries")
        includeTargets = true
    }
    export {
        outputFile = openSourceLibraryResources.map { it.file("files/open_source_libraries.json") }
        excludeFields.addAll("description", "developers", "funding", "organization", "scm")
    }
    license {
        strictMode = StrictMode.FAIL
        allowedLicenses.add("Apache-2.0")
    }
    library {
        mergePlatformArtifacts = true
        requireLicense = true
    }
}

compose.resources {
    packageOfResClass = "com.example.recipedeck.app.resources"
    customDirectory(
        sourceSetName = "commonMain",
        directoryProvider = tasks.named("exportLibraryDefinitions").map { openSourceLibraryResources.get() },
    )
}

kotlin {
    android {
        namespace = "com.example.recipedeck.app"
        compileSdk = 37
        minSdk = 24
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
        }
        androidResources.enable = true
    }
    listOf(
        iosArm64(),
        iosSimulatorArm64(),
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "Shared"
            isStatic = true
        }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared:ui"))
            implementation(project(":shared:usecase"))
            implementation(project(":shared:data"))
            implementation(libs.compose.runtime)
            implementation(libs.compose.components.resources)
            implementation(libs.androidx.datastore.core.okio)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kermit)
        }
        iosMain.dependencies {
            implementation(libs.compose.ui)
        }
        commonTest.dependencies {
            implementation(project(":shared:testing"))
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
    }
}
