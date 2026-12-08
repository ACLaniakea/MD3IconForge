package com.md3iconforge.app.icon

object SvgSanitizer {

    private val THINK_BLOCK_REGEX = Regex("<think\\b[\\s\\S]*?</think>", RegexOption.IGNORE_CASE)
    private val SVG_BLOCK_REGEX = Regex("<svg\\b[\\s\\S]*?</svg>", RegexOption.IGNORE_CASE)
    private val FILL_ATTR_REGEX = Regex("""(\bfill\s*=\s*["'])([^"']+)(["'])""", RegexOption.IGNORE_CASE)
    private val STROKE_ATTR_REGEX = Regex("""(\bstroke\s*=\s*["'])([^"']+)(["'])""", RegexOption.IGNORE_CASE)
    private val VIEWBOX_REGEX = Regex("""\bviewBox\s*=""", RegexOption.IGNORE_CASE)
    private val XMLNS_REGEX = Regex("""\bxmlns\s*=""", RegexOption.IGNORE_CASE)

    /**
     * Extracts `<svg>...</svg>` from LLM output (stripping markdown fences/prose),
     * normalizes non-transparent fill/stroke colors to `#FFFFFF`, and ensures `viewBox` and `xmlns`.
     * Returns null if no valid SVG block is found.
     */
    fun sanitize(rawInput: String): String? {
        val cleaned = THINK_BLOCK_REGEX.replace(rawInput, "").trim()
        val match = SVG_BLOCK_REGEX.find(cleaned) ?: return null
        var svg = match.value

        svg = FILL_ATTR_REGEX.replace(svg) { m ->
            val value = m.groupValues[2].trim()
            if (isTransparentValue(value)) {
                m.value
            } else {
                "${m.groupValues[1]}#FFFFFF${m.groupValues[3]}"
            }
        }

        svg = STROKE_ATTR_REGEX.replace(svg) { m ->
            val value = m.groupValues[2].trim()
            if (isTransparentValue(value)) {
                m.value
            } else {
                "${m.groupValues[1]}#FFFFFF${m.groupValues[3]}"
            }
        }

        // Normalize inline style fill/stroke if present
        svg = svg.replace(Regex("""fill\s*:\s*(?!none|transparent)[^;"']+""", RegexOption.IGNORE_CASE), "fill:#FFFFFF")
        svg = svg.replace(Regex("""stroke\s*:\s*(?!none|transparent)[^;"']+""", RegexOption.IGNORE_CASE), "stroke:#FFFFFF")

        val openTagEnd = svg.indexOf('>')
        if (openTagEnd > 0) {
            val openTag = svg.substring(0, openTagEnd)
            val additions = StringBuilder()
            if (!XMLNS_REGEX.containsMatchIn(openTag)) {
                additions.append(""" xmlns="http://www.w3.org/2000/svg"""")
            }
            if (!VIEWBOX_REGEX.containsMatchIn(openTag)) {
                additions.append(""" viewBox="0 0 24 24"""")
            }
            if (additions.isNotEmpty()) {
                svg = svg.substring(0, openTagEnd) + additions.toString() + svg.substring(openTagEnd)
            }
        }

        return svg
    }

    private fun isTransparentValue(value: String): Boolean {
        val lower = value.lowercase()
        return lower == "none" ||
            lower == "transparent" ||
            lower == "rgba(0,0,0,0)" ||
            lower == "#00000000" ||
            lower == "#0000"
    }
}
