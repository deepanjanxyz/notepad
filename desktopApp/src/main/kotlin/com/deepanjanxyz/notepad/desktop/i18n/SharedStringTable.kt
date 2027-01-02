package com.deepanjanxyz.notepad.desktop.i18n

import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

data class SupportedAppLanguage(
    val tag: String,
    val displayName: String
)

/**
 * Loads Android's exact `strings.xml` files packaged into desktop resources by
 * the Gradle `copySharedStrings` task.
 * One XML source of truth drives Android, Windows, Linux, and future macOS.
 */
object SharedStringTable {

    val supportedLanguages: List<SupportedAppLanguage> = listOf(
        SupportedAppLanguage("en", "English"),
        SupportedAppLanguage("bn", "বাংলা"),
        SupportedAppLanguage("es", "Español"),
        SupportedAppLanguage("es-419", "Español (Latinoamérica)"),
        SupportedAppLanguage("hi", "हिन्दी")
    )

    private val cache = mutableMapOf<String, Map<String, String>>()

    fun get(langTag: String, key: String, fallback: String): String {
        val localized = load(langTag)[key]
        if (!localized.isNullOrBlank()) return localized
        return load("en")[key] ?: fallback
    }

    fun load(langTag: String): Map<String, String> = synchronized(cache) {
        cache.getOrPut(langTag) {
            val path = "i18n/$langTag/strings.xml"
            val stream = SharedStringTable::class.java.classLoader.getResourceAsStream(path)
                ?: return@getOrPut emptyMap()
            stream.use(::parseAndroidStringsXml)
        }
    }

    fun parseAndroidStringsXml(stream: InputStream): Map<String, String> {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val doc = factory.newDocumentBuilder().parse(stream)
        val nodes = doc.getElementsByTagName("string")
        val result = LinkedHashMap<String, String>(nodes.length)
        for (i in 0 until nodes.length) {
            val element = nodes.item(i) as? Element ?: continue
            val name = element.getAttribute("name")?.trim().orEmpty()
            if (name.isEmpty()) continue
            val raw = element.textContent.orEmpty()
            result[name] = raw.replace("\\'", "'").replace("\\\"", "\"")
        }
        return result
    }
}
