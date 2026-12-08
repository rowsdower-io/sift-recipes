package com.sift.recipes.extraction

import org.jsoup.parser.Parser
import java.net.URI

object RecipeTextCleaner {
    private val whitespaceRegex = Regex("""[\s\u00A0]+""")
    private val doubleOpenParenRegex = Regex("""\(\(+""")
    private val doubleCloseParenRegex = Regex("""\)\)+""")
    private val missingSentenceSpaceRegex = Regex("""([a-z0-9])\.([A-Z])""")
    private val urlRegex = Regex("""https?://[^\s<>"']+""", RegexOption.IGNORE_CASE)

    fun cleanText(raw: String?): String {
        if (raw.isNullOrBlank()) return ""

        // Decode all named, decimal, and hex HTML entities reliably via Jsoup
        var text = Parser.unescapeEntities(raw, false)
        // Some recipe blogs double-encode entities (e.g. &amp;#8217;)
        if (text.contains('&') && text.contains(';')) {
            text = Parser.unescapeEntities(text, false)
        }

        text = text
            .replace("\u00A0", " ")
            .replace(doubleOpenParenRegex, "(")
            .replace(doubleCloseParenRegex, ")")
            .replace(missingSentenceSpaceRegex, "$1. $2")
            .replace(whitespaceRegex, " ")
            .trim()

        return text
    }

    fun extractDomain(url: String): String {
        return runCatching {
            val host = URI(url.trim()).host ?: return ""
            host.lowercase().removePrefix("www.")
        }.getOrDefault("")
    }

    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val raw = urlRegex.find(text)?.value ?: return null
        return raw.trimEnd('.', ',', ';', '!', '?', ')', ']', '}')
    }
}
