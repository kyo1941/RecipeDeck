import dev.detekt.gradle.Detekt
import dev.detekt.gradle.extensions.DetektExtension
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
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
    alias(libs.plugins.androidx.room) apply false
    alias(libs.plugins.aboutlibraries) apply false
    alias(libs.plugins.ktlint)
    alias(libs.plugins.detekt)
}

allprojects {
    apply(plugin = rootProject.libs.plugins.ktlint.get().pluginId)
    apply(plugin = rootProject.libs.plugins.detekt.get().pluginId)
    tasks.withType<KotlinCompilationTask<*>>().configureEach {
        compilerOptions.allWarningsAsErrors = true
    }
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
        // 既定のタスクは型を調べられず、型の要る規則を黙って飛ばすため、何も調べさせずに、型を調べるタスクを流す入口にする。
        source.setFrom()
    }
    tasks.withType<Detekt>().configureEach {
        exclude { it.file.startsWith(generatedOutput) }
    }
    tasks.named("detekt") {
        dependsOn(tasks.matching { it.name in setOf("detektDebug", "detektMainJvm", "detektMainAndroid") })
    }
}

val allowedModuleDependencies = mapOf(
    ":androidApp" to setOf(":shared:app"),
    ":shared:app" to setOf(":shared:ui", ":shared:usecase", ":shared:data"),
    ":shared:ui" to setOf(":shared:usecase"),
    ":shared:data" to setOf(":shared:domain"),
    ":shared:usecase" to setOf(":shared:domain"),
    ":shared:domain" to emptySet(),
    ":shared:testing" to emptySet(),
)

val modulesOnlyForTests = setOf(":shared:testing")

val dependencyScopes = listOf("api", "implementation", "compileOnly", "runtimeOnly")

abstract class CheckModuleDependencies : DefaultTask() {
    @get:Input
    abstract val module: Property<String>

    @get:Input
    @get:Optional
    abstract val allowedDependencies: SetProperty<String>

    @get:Input
    abstract val allowedOnlyInTests: SetProperty<String>

    @get:Input
    abstract val declaredDependencies: MapProperty<String, Set<String>>

    @TaskAction
    fun check() {
        val allowed = allowedDependencies.orNull
            ?: throw GradleException("${module.get()} の依存の向きが決まっていません。docs/architecture.md の「モジュール構成」で決め、ルートの build.gradle.kts に足してください。")
        val violations = declaredDependencies.get()
            .mapValues { (dependency, configurations) ->
                when (dependency) {
                    in allowedOnlyInTests.get() -> configurations.filterNot { "Test" in it || it.startsWith("test") }
                    in allowed -> emptyList()
                    else -> configurations
                }
            }
            .filterValues { it.isNotEmpty() }
        if (violations.isNotEmpty()) {
            throw GradleException(
                violations.entries.joinToString(
                    separator = "\n",
                    prefix = "docs/architecture.md の「モジュール構成」で決めた向きに反する依存があります。\n",
                ) { (dependency, configurations) -> "${module.get()} -> $dependency（${configurations.sorted().joinToString()}）" },
            )
        }
    }
}

tasks.register("checkModuleDependencies") {
    group = "verification"
    description = "依存の向きの一覧に、今はないモジュールが書かれていないかを確かめる"
    val missingModules = allowedModuleDependencies.keys + allowedModuleDependencies.values.flatten() + modulesOnlyForTests - subprojects.map { it.path }.toSet()
    doLast {
        if (missingModules.isNotEmpty()) {
            throw GradleException("依存の向きの一覧にあるモジュールが見つかりません。ルートの build.gradle.kts を直してください。\n${missingModules.joinToString("\n")}")
        }
    }
}

subprojects {
    if (!buildFile.exists()) return@subprojects
    val modulePath = path
    val moduleConfigurations = configurations
    tasks.register<CheckModuleDependencies>("checkModuleDependencies") {
        group = "verification"
        description = "モジュールの依存が、決めた向きに合っているかを確かめる"
        module = modulePath
        allowedDependencies = allowedModuleDependencies[modulePath]
        allowedOnlyInTests = modulesOnlyForTests
        declaredDependencies = provider {
            // Kotlin のプラグインは、内部で使う configuration に間接の依存も書き足し、属性では見分けられないため、
            // すべての configuration は調べない。
            moduleConfigurations
                .filter { configuration -> dependencyScopes.any { configuration.name.endsWith(it, ignoreCase = true) } }
                .flatMap { configuration ->
                    configuration.dependencies.withType<ProjectDependency>().map { it.path to configuration.name }
                }
                .groupBy({ it.first }, { it.second })
                .mapValues { (_, configurations) -> configurations.toSet() }
        }
    }
}
