import java.security.MessageDigest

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


// The browser workspace is built from a pinned Rust toolchain and a pinned wasm-pack, so its
// output should be the same on every machine. This checks the bytes against the expected digest
// and fails the build when they differ, instead of shipping a differently built module.
val expectedWasmSha256 = "9f2f42b3a594f52ae6b558869337e7e82f573d63839d528096521e6a8bd5f268"

val verifyWasmWorkspace by tasks.registering {
    group = "verification"
    description = "Fails the build unless the browser workspace matches the expected digest."
    dependsOn(buildWasmWorkspace)
    val wasm = file("src/main/assets/webui/pkg/elite_memo_web_bg.wasm")
    inputs.file(wasm)
    doLast {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(wasm.readBytes())
            .joinToString("") { byte -> "%02x".format(byte) }
        if (digest != expectedWasmSha256) {
            throw GradleException(
                "The browser workspace does not match the expected digest. " +
                    "expected $expectedWasmSha256, built $digest"
            )
        }
    }
}

// preBuild runs before this module's assets are merged, so the package is in place by the
// time the APK is put together.
tasks.named("preBuild").configure { dependsOn(verifyWasmWorkspace) }
