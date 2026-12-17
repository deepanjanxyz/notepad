import java.net.URI
import java.security.MessageDigest

plugins {
    id("notepad.android.library")
}

android {
    namespace = "com.deepanjanxyz.notepad.webui"
}

// wasm-pack has no Debian package, so Gradle fetches it itself at a pinned version and checks
// the tarball against a hardcoded digest before using it. Nothing here resolves to "latest".
val wasmPackVersion = "0.15.2"

val wasmPackPlatform: Pair<String, String> = when (System.getProperty("os.arch")) {
    "aarch64", "arm64" -> "aarch64-unknown-linux-musl" to
        "67add01f837e0f1596606dd03aa7ff923dbc66abc2504ae2b480c31d6702307a"
    else -> "x86_64-unknown-linux-musl" to
        "2de6f571dc0dcaa5e141930310b2ac63be16d93712f74897c110399a16203adf"
}
val wasmPackTarget = wasmPackPlatform.first
val wasmPackSha256 = wasmPackPlatform.second

val wasmPackHome = layout.buildDirectory.dir("wasm-pack/$wasmPackVersion-$wasmPackTarget")

val ensureWasmPack by tasks.registering {
    group = "build"
    description = "Fetches the pinned wasm-pack and checks its digest."
    outputs.dir(wasmPackHome)
    doLast {
        val dir = wasmPackHome.get().asFile
        val binary = File(dir, "wasm-pack")
        if (binary.isFile && binary.canExecute()) return@doLast
        dir.mkdirs()
        val tarball = File(dir, "wasm-pack.tar.gz")
        val url = "https://github.com/rustwasm/wasm-pack/releases/download/v$wasmPackVersion/" +
            "wasm-pack-v$wasmPackVersion-$wasmPackTarget.tar.gz"
        URI(url).toURL().openStream().use { input ->
            tarball.outputStream().use { output -> input.copyTo(output) }
        }
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(tarball.readBytes())
            .joinToString("") { byte -> "%02x".format(byte) }
        if (digest != wasmPackSha256) {
            throw GradleException(
                "wasm-pack $wasmPackVersion did not match its digest: expected $wasmPackSha256, got $digest"
            )
        }
        val extract = ProcessBuilder(
            "tar", "-xzf", tarball.absolutePath, "-C", dir.absolutePath, "--strip-components=1"
        ).redirectErrorStream(true).start()
        val output = extract.inputStream.bufferedReader().readText()
        if (extract.waitFor() != 0) {
            throw GradleException("could not extract wasm-pack: $output")
        }
        binary.setExecutable(true)
        tarball.delete()
    }
}

// The browser workspace imports a WebAssembly package that wasm-pack generates from the Rust
// crate in rust/. It is not in the repository, so a plain build used to produce an APK whose
// engine never loads and whose note list stays empty. Building it here means assembleDebug and
// assembleRelease both carry a working workspace with no separate step to remember.
val buildWasmWorkspace by tasks.registering(Exec::class) {
    group = "build"
    description = "Builds the browser workspace with wasm-pack."
    dependsOn(ensureWasmPack)
    workingDir = file("rust")
    inputs.files(fileTree("rust") { include("src/**", "Cargo.toml") })
    outputs.dir("src/main/assets/webui/pkg")
    doFirst {
        commandLine(
            wasmPackHome.get().file("wasm-pack").asFile.absolutePath,
            "build", "--release", "--target", "web",
            "--out-dir", file("src/main/assets/webui/pkg").absolutePath
        )
    }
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
