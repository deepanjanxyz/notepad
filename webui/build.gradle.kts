import java.io.IOException

plugins {
    id("com.android.library")
}

android {
    namespace = "com.deepanjanxyz.notepad.webui"
    compileSdk {
        version = release(37) {
            minorApiLevel = 2
        }
    }

    defaultConfig {
        minSdk = 24
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }
}

// The browser workspace imports a WebAssembly package that wasm-pack generates from the Rust
// crate in rust/. It is not in the repository, so a plain build used to produce an APK whose
// engine never loads and whose note list stays empty. Building it here means assembleDebug and
// assembleRelease both carry a working workspace with no separate step to remember.
val buildWasmWorkspace by tasks.registering(Exec::class) {
    group = "build"
    description = "Builds the browser workspace with wasm-pack."
    workingDir = file("rust")
    inputs.files(fileTree("rust") { include("src/**", "Cargo.toml") })
    outputs.dir("src/main/assets/webui/pkg")
    commandLine(
        "wasm-pack", "build", "--release", "--target", "web",
        "--out-dir", "../src/main/assets/webui/pkg"
    )
    doFirst {
        // A missing toolchain deserves a sentence rather than a stack trace.
        val installed = try {
            ProcessBuilder("wasm-pack", "--version")
                .redirectErrorStream(true)
                .start()
                .waitFor() == 0
        } catch (exception: IOException) {
            // No wasm-pack on PATH; the message below says how to install it.
            logger.info("wasm-pack could not be started: {}", exception.message)
            false
        } catch (exception: InterruptedException) {
            Thread.currentThread().interrupt()
            logger.info("Interrupted while checking for wasm-pack: {}", exception.message)
            false
        }
        if (!installed) {
            throw GradleException(
                "wasm-pack is not installed, so the browser workspace cannot be built. " +
                    "Install it with `cargo install wasm-pack` and run " +
                    "`rustup target add wasm32-unknown-unknown`, then build again."
            )
        }
    }
}

// preBuild runs before this module's assets are merged, so the package is in place by the
// time the APK is put together.
tasks.named("preBuild").configure { dependsOn(buildWasmWorkspace) }
