import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

val localProperties = Properties().apply {
    val localPropFile = projectDir.resolve("local.properties")
    if (localPropFile.isFile) {
        FileInputStream(localPropFile).use { load(it) }
    }
}

val envProperties = Properties().apply {
    val envFile = projectDir.resolve(".env")
    if (envFile.isFile) {
        envFile.forEachLine { line ->
            val trimmed = line.trim()
            if (trimmed.isNotEmpty() && !trimmed.startsWith("#") && trimmed.contains("=")) {
                val parts = trimmed.split("=", limit = 2)
                put(parts[0].trim(), parts[1].trim().removeSurrounding("\"").removeSurrounding("'"))
            }
        }
    }
}

fun findConfig(key: String): String? = sequenceOf(
    envProperties.getProperty(key),
    localProperties.getProperty(key),
    System.getenv(key)
).mapNotNull { it?.trim()?.takeIf(String::isNotEmpty) }.firstOrNull()

android {
    namespace = "com.deepanjanxyz.notepad"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        applicationId = "com.deepanjanxyz.notepad"
        minSdk = 24
        targetSdk = 37
        versionCode = 53
        versionName = "1.2.0.PoC"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val releaseKeystore = projectDir.resolve("keystore.jks")
    val expectedKeystore = projectDir.canonicalFile.resolve("keystore.jks")
    val keystoreIsValid = releaseKeystore.isFile && releaseKeystore.canonicalFile == expectedKeystore
    val releaseStorePass = findConfig("KEYSTORE_PASSWORD")
    val releaseAlias = findConfig("KEY_ALIAS")
    val releaseKeyPass = findConfig("KEY_PASSWORD")
    val hasReleaseSigning = keystoreIsValid && releaseStorePass != null &&
        releaseAlias != null && releaseKeyPass != null

    if (hasReleaseSigning) {
        signingConfigs {
            create("release") {
                storeFile = releaseKeystore
                storePassword = releaseStorePass
                keyAlias = releaseAlias
                keyPassword = releaseKeyPass
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isDebuggable = false
            isMinifyEnabled = true
            isShrinkResources = true
            vcsInfo.include = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    // One APK per ABI present in the app's native libraries, plus a universal
    // APK so a single download still works on any device.
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }

    // Keep debug builds independent from release secrets. When release signing is
    // unavailable, warn loudly and carry on so unsigned / reproducible builds
    // (e.g. F-Droid, IzzyOnDroid) still succeed, instead of failing the build.
    gradle.taskGraph.whenReady {
        if (!hasReleaseSigning && allTasks.any { it.name.endsWith("Release") }) {
            val missing = buildList {
                if (!keystoreIsValid) add("a valid app/keystore.jks")
                if (releaseStorePass == null) add("KEYSTORE_PASSWORD")
                if (releaseAlias == null) add("KEY_ALIAS")
                if (releaseKeyPass == null) add("KEY_PASSWORD")
            }
            println(
                "\n\u26a0\ufe0f  WARNING: Release signing is not configured \u2014 missing ${missing.joinToString()}.\n" +
                    "\u26a0\ufe0f  Building an UNSIGNED release APK instead. Configure the signing values for a signed build.\n"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        compose = true
        aidl = true
    }

    // Disable the Google Play dependency metadata block: it is only consumed by
    // Play and is unnecessary for F-Droid / reproducible builds.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }
}

dependencies {
    implementation(project(":webui"))
    implementation(project(":data"))
    implementation(project(":domain"))

    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.11.1")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.11.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("androidx.core:core-ktx:1.19.1")
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.fragment:fragment-ktx:1.9.1")
    implementation("androidx.biometric:biometric:1.4.0-rc01")

    // WorkManager
    implementation("androidx.work:work-runtime-ktx:2.12.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}

// The browser workspace imports the WebAssembly package that wasm-pack writes into the webui
// module. Nothing in the repository holds it, so a release built without running wasm-pack
// ships a page whose engine never loads and whose list stays empty. Fail the build instead of
// shipping that.
val wasmEngine = rootProject.file("webui/src/main/assets/webui/pkg/elite_memo_web.js")
tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
    doFirst {
        if (!wasmEngine.exists()) {
            throw GradleException(
                "webui/src/main/assets/webui/pkg is missing. Run " +
                    "`wasm-pack build --release --target web --out-dir ../src/main/assets/webui/pkg` " +
                    "in webui/rust before building a release."
            )
        }
    }
}
