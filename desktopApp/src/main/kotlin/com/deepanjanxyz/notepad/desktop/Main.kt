package com.deepanjanxyz.notepad.desktop

import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.deepanjanxyz.notepad.desktop.data.DesktopNoteStore
import com.deepanjanxyz.notepad.desktop.ui.EliteMemoDesktopApp
import com.deepanjanxyz.notepad.domain.model.ThemeMode
import java.io.File
import javax.imageio.ImageIO
import org.jetbrains.skia.EncodedImageFormat

private const val SCREENSHOT_WIDTH = 1280
private const val SCREENSHOT_HEIGHT = 800

fun main(args: Array<String>) {
    val screenshotIdx = args.indexOf("--screenshot")
    if (screenshotIdx != -1 && screenshotIdx + 1 < args.size) {
        val outputPath = args[screenshotIdx + 1]
        val themeIdx = args.indexOf("--theme")
        val themeArg = if (themeIdx != -1 && themeIdx + 1 < args.size) args[themeIdx + 1] else ThemeMode.DARK
        renderHeadlessScreenshot(File(outputPath), themeArg)
        return
    }

    val store = DesktopNoteStore()
    application {
        val windowIcon = runCatching {
            val stream = object {}.javaClass.classLoader.getResourceAsStream("app_icon.png")
            stream?.use { ImageIO.read(it)?.toComposeImageBitmap()?.let(::BitmapPainter) }
        }.getOrNull()
        Window(
            onCloseRequest = ::exitApplication,
            title = "Elite Memo Pro ${AppVersion.VERSION_NAME}",
            icon = windowIcon,
            state = rememberWindowState(width = SCREENSHOT_WIDTH.dp, height = SCREENSHOT_HEIGHT.dp)
        ) {
            EliteMemoDesktopApp(store = store)
        }
    }
}

private fun renderHeadlessScreenshot(outputFile: File, themeMode: String) {
    val tempStoreFile = File.createTempFile("elitememo-preview-", ".json")
    tempStoreFile.delete()
    val store = DesktopNoteStore(storageFile = tempStoreFile, seedDemoIfEmpty = true)
    val scene = ImageComposeScene(
        width = SCREENSHOT_WIDTH,
        height = SCREENSHOT_HEIGHT,
        density = Density(1f)
    ) {
        EliteMemoDesktopApp(store = store, forcedThemeMode = themeMode)
    }
    try {
        val image = scene.render(nanoTime = 16_000_000L)
        val encoded = image.encodeToData(EncodedImageFormat.PNG)
            ?: error("Failed to encode PNG screenshot")
        outputFile.parentFile?.mkdirs()
        outputFile.writeBytes(encoded.bytes)
        println("Saved screenshot (${encoded.size} bytes) to ${outputFile.absolutePath}")
    } finally {
        scene.close()
        tempStoreFile.delete()
    }
}
