plugins {
    id("notepad.android.library")
}

android {
    namespace = "com.deepanjanxyz.notepad.webui"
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
        "bash", rootProject.file("scripts/wasm-toolchain.sh").absolutePath,
        "build", file("rust").absolutePath,
        file("src/main/assets/webui/pkg").absolutePath
    )
}


// preBuild runs before this module's assets are merged, so the package is in place by the
// time the APK is put together.
tasks.named("preBuild").configure { dependsOn(buildWasmWorkspace) }
