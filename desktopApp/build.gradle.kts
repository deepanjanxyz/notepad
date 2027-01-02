import java.io.FileInputStream
import java.util.Properties
import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    kotlin("jvm")
    id("org.jetbrains.compose")
    id("org.jetbrains.kotlin.plugin.compose")
}

val versionProps = Properties().apply {
    val file = rootProject.file("version.properties")
    require(file.isFile) { "Missing root version.properties" }
    FileInputStream(file).use { load(it) }
}
val sharedVersionCode = versionProps.getProperty("versionCode").trim().toInt()
val sharedVersionName = versionProps.getProperty("versionName").trim()

/**
 * jpackage installers (Windows MSI/EXE, Linux DEB, future macOS DMG/PKG) reject
 * pre-release text suffixes like "-alpha01" or "-beta02".
 * - Stable (e.g. "1.3.0") -> "1.3.0"
 * - Pre-release (e.g. "1.3.0-beta02") -> "1.3.<versionCode>" so every new test
 *   build cleanly upgrades over the previous one.
 */
fun toInstallerPackageVersion(versionName: String, versionCode: Int): String {
    val semverPrefix = Regex("""^(\d+)\.(\d+)\.(\d+)""").find(versionName)
        ?: error("versionName '$versionName' must start with MAJOR.MINOR.PATCH")
    val (major, minor, patch) = semverPrefix.destructured
    val hasSuffix = versionName.length > semverPrefix.value.length
    return if (hasSuffix) "$major.$minor.$versionCode" else "$major.$minor.$patch"
}

val desktopPackageVersion = toInstallerPackageVersion(sharedVersionName, sharedVersionCode)
val generatedVersionDir = layout.buildDirectory.dir("generated/source/version")

val generatedI18nDir = layout.buildDirectory.dir("generated/resources/i18n")

val copySharedStrings by tasks.registering {
    val androidResDir = rootProject.file("app/src/main/res")
    inputs.dir(androidResDir)
    outputs.dir(generatedI18nDir)
    doLast {
        val localeMap = mapOf(
            "values" to "en",
            "values-bn" to "bn",
            "values-es" to "es",
            "values-b+es+419" to "es-419",
            "values-hi" to "hi"
        )
        val outBase = generatedI18nDir.get().asFile
        outBase.mkdirs()
        localeMap.forEach { (androidDir, langTag) ->
            val srcFile = File(androidResDir, "$androidDir/strings.xml")
            if (srcFile.isFile) {
                val targetFile = File(outBase, "i18n/$langTag/strings.xml")
                targetFile.parentFile.mkdirs()
                srcFile.copyTo(targetFile, overwrite = true)
            }
        }
    }
}

val generateAppVersion by tasks.registering {
    outputs.dir(generatedVersionDir)
    inputs.property("versionCode", sharedVersionCode)
    inputs.property("versionName", sharedVersionName)
    inputs.property("packageVersion", desktopPackageVersion)
    doLast {
        val outFile = generatedVersionDir.get()
            .file("com/deepanjanxyz/notepad/desktop/AppVersion.kt")
            .asFile
        outFile.parentFile.mkdirs()
        outFile.writeText(
            """
            |package com.deepanjanxyz.notepad.desktop
            |
            |object AppVersion {
            |    const val VERSION_CODE: Int = $sharedVersionCode
            |    const val VERSION_NAME: String = "$sharedVersionName"
            |    const val PACKAGE_VERSION: String = "$desktopPackageVersion"
            |}
            |""".trimMargin()
        )
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21
}

sourceSets.named("main") {
    java.srcDir(generatedVersionDir)
    resources.srcDir(generatedI18nDir)
}

tasks.named("processResources") {
    dependsOn(copySharedStrings)
}

tasks.withType<KotlinCompile>().configureEach {
    dependsOn(generateAppVersion)
    compilerOptions.jvmTarget.set(JvmTarget.JVM_21)
}

dependencies {
    implementation(project(":domain"))
    implementation(compose.desktop.currentOs)
    implementation("org.jetbrains.compose.material3:material3:1.9.0")
    implementation("org.jetbrains.compose.material:material-icons-extended:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")
    testImplementation("junit:junit:4.13.2")
}

compose.desktop {
    application {
        mainClass = "com.deepanjanxyz.notepad.desktop.MainKt"

        nativeDistributions {
            targetFormats(
                TargetFormat.Msi,
                TargetFormat.Exe,
                TargetFormat.Deb,
                TargetFormat.AppImage
            )
            packageName = "EliteMemoPro"
            packageVersion = desktopPackageVersion
            description = "Elite Memo Pro Desktop ($sharedVersionName)"
            vendor = "EliteMemoPro"

            windows {
                menuGroup = "EliteMemoPro"
                shortcut = true
                iconFile.set(project.file("packaging/icons/app_icon.ico"))
            }

            linux {
                packageName = "elitememopro"
                shortcut = true
                menuGroup = "Office"
                iconFile.set(project.file("packaging/icons/app_icon.png"))
            }

            macOS {
                packageName = "EliteMemoPro"
                bundleID = "com.deepanjanxyz.notepad.desktop"
            }
        }
    }
}
