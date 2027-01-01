// Top-level build file where you can add configuration options common to all sub-projects/modules.

// AGP 9.x ships built-in Kotlin pinned to KGP 2.2.10, whose compiler can only read
// Kotlin metadata up to 2.3.0. Dependencies compiled with Kotlin 2.4.x therefore fail with "Module was compiled with an incompatible
// version of Kotlin". Putting a newer KGP on the buildscript classpath is the
// documented way to move AGP's built-in Kotlin forward.
buildscript {
    repositories {
        google()
        mavenCentral()
    }
    dependencies {
        // Built-in Kotlin instantiates the Kotlin plugin from this classpath, and that plugin
        // needs com.android.build.gradle.api.BaseVariant, which AGP 9.5.3 still ships inside
        // its own jar. With AGP missing here the lookup runs in a classloader that cannot see
        // it, and the plugin fails to apply.
        classpath("com.android.tools.build:gradle:9.5.3")
        classpath("org.jetbrains.kotlin:kotlin-gradle-plugin:2.5.0")
        // R8 pinned ahead of the one bundled with AGP: R8 9.5.29 (AGP 9.5.x) does not
        // always produce the same dex from identical inputs, which broke F-Droid's
        // reproducible build verification. See Grigoriym/Wallosmobile#177.
        classpath("com.android.tools:r8:9.6.1")
    }
}

plugins {
    id("org.jetbrains.kotlin.plugin.compose") version "2.5.0" apply false
    id("org.jetbrains.compose") version "1.11.1" apply false
    id("com.google.devtools.ksp") version "2.3.14" apply false
    id("androidx.room") version "2.8.5" apply false
    id("dev.detekt") version "2.0.0-alpha.6" apply false
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}

// Static analysis (detekt) for every module. The plugin is applied per module so
// that `./gradlew detekt` analyses each one, and all modules share the single
// configuration and baseline under config/detekt/. The version tracks the project
// toolchain (Kotlin 2.4, AGP 9, Gradle 9), which detekt 2.0.0-alpha.6 is built against.
subprojects {
    // F-Droid documents AGP ArtProfile tasks as a source of non-deterministic
    // baseline.prof output. Apply this to every Android module, not just :app.
    tasks.configureEach {
        if (name.contains("ArtProfile")) {
            enabled = false
        }
    }

    apply(plugin = "dev.detekt")

    configure<dev.detekt.gradle.extensions.DetektExtension> {
        buildUponDefaultConfig.set(true)
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
        baseline.set(rootProject.file("config/detekt/baseline.xml"))
    }

    tasks.withType<dev.detekt.gradle.Detekt>().configureEach {
        jvmTarget.set("21")
    }

    // Treat Kotlin compiler warnings as errors across every Android/Kotlin module.
    // This does not promote Gradle, Android SDK, or third-party tool warnings.
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
        compilerOptions {
            allWarningsAsErrors.set(true)
        }
    }
}
