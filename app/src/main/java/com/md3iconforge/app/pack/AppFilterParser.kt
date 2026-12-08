package com.md3iconforge.app.pack

import org.w3c.dom.Element
import java.io.InputStream
import javax.xml.parsers.DocumentBuilderFactory

object AppFilterParser {

    private val COMPONENT_PKG_REGEX = Regex("""ComponentInfo\{([^/]+)/[^}]+\}""")

    /**
     * Parses `appfilter.xml` and returns a map of `packageName -> drawableName`.
     * Later entries for the same package do not overwrite earlier main-activity entries
     * unless the earlier one was blank.
     */
    fun parse(inputStream: InputStream): Map<String, String> {
        val result = linkedMapOf<String, String>()
        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(inputStream)
        val items = doc.getElementsByTagName("item")
        for (i in 0 until items.length) {
            val node = items.item(i)
            if (node is Element) {
                val component = node.getAttribute("component")
                val drawable = node.getAttribute("drawable").trim()
                if (component.isNotBlank() && drawable.isNotBlank()) {
                    val pkg = extractPackageName(component)
                    if (pkg != null && !result.containsKey(pkg)) {
                        result[pkg] = drawable
                    }
                }
            }
        }
        return result
    }

    fun extractPackageName(componentAttr: String): String? {
        val match = COMPONENT_PKG_REGEX.find(componentAttr) ?: return null
        return match.groupValues[1].trim().takeIf { it.isNotEmpty() }
    }
}
