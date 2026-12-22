import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
import org.jlleitschuh.gradle.ktlint.KtlintExtension

// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.kotlin.multiplatform.library) apply false
    alias(libs.plugins.compose.multiplatform) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.multiplatform) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.metro) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

allprojects {
    apply(plugin = rootProject.libs.plugins.ktlint.get().pluginId)
    apply(plugin = rootProject.libs.plugins.detekt.get().pluginId)
    val generatedOutput = layout.buildDirectory.get().asFile
    configure<KtlintExtension> {
        version = rootProject.libs.versions.ktlint
        filter {
            exclude { it.file.startsWith(generatedOutput) }
        }
    }
    configure<DetektExtension> {
        buildUponDefaultConfig = false
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    }
    tasks.withType<Detekt>().configureEach {
        exclude { it.file.startsWith(generatedOutput) }
    }
    tasks.named("detekt") {
        // 型を調べないと違反を見つけられない規則があり、このタスクは型を調べないため、型を調べるタスクも流す。
        dependsOn(tasks.matching { it.name in setOf("detektDebug", "detektMainJvm", "detektMainAndroid") })
    }
}
