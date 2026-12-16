plugins {
    `java-gradle-plugin`
    kotlin("jvm") version "2.5.0"
}

group = "com.deepanjanxyz.notepad.buildlogic"

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_21)
    }
}

dependencies {
    compileOnly(gradleKotlinDsl())
    implementation("com.android.tools.build:gradle:9.5.3")
}

gradlePlugin {
    plugins {
        register("androidLibrary") {
            id = "notepad.android.library"
            implementationClass = "NotepadAndroidLibraryPlugin"
        }
        register("androidApplication") {
            id = "notepad.android.application"
            implementationClass = "NotepadAndroidApplicationPlugin"
        }
    }
}
