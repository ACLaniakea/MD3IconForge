package com.md3iconforge.app.pack

import org.json.JSONArray
import org.json.JSONObject

object WhitelistCodec {

    private val PKG_REGEX = Regex("^[a-zA-Z0-9._]+$")
    private val XML_PKG_REGEX = Regex("""<package_name>\s*([a-zA-Z0-9._]+)""")

    fun encodeJson(
        packages: Collection<String>,
        name: String = "MD3IconForge Whitelist"
    ): String {
        val sorted = packages.map { it.trim() }.filter { isValidPkg(it) }.distinct().sorted()
        return JSONObject().apply {
            put("format", "md3iconforge-whitelist-v1")
            put("name", name)
            put("exportedAt", System.currentTimeMillis())
            put("packages", JSONArray(sorted))
        }.toString(2)
    }

    fun parseAny(rawText: String): Set<String> {
        val trimmed = rawText.trim()
        if (trimmed.isEmpty()) return emptySet()

        if (trimmed.startsWith("{")) {
            val parsed = runCatching {
                val arr = JSONObject(trimmed).optJSONArray("packages") ?: return emptySet()
                extractFromJsonArray(arr)
            }.getOrNull()
            if (parsed != null) return parsed
        }

        if (trimmed.startsWith("[")) {
            val parsed = runCatching {
                extractFromJsonArray(JSONArray(trimmed))
            }.getOrNull()
            if (parsed != null) return parsed
        }

        if (trimmed.contains("<package_name>")) {
            return XML_PKG_REGEX.findAll(trimmed)
                .map { it.groupValues[1].trim() }
                .filter { isValidPkg(it) }
                .toCollection(linkedSetOf())
        }

        // Plain text: newline or comma separated package names
        return trimmed.split('\n', '\r', ',', ';')
            .map { it.trim() }
            .filter { isValidPkg(it) }
            .toCollection(linkedSetOf())
    }

    private fun extractFromJsonArray(arr: JSONArray): Set<String> {
        val set = linkedSetOf<String>()
        for (i in 0 until arr.length()) {
            val pkg = arr.optString(i, "").trim()
            if (isValidPkg(pkg)) set.add(pkg)
        }
        return set
    }

    private fun isValidPkg(pkg: String): Boolean {
        return pkg.contains('.') && PKG_REGEX.matches(pkg)
    }
}
