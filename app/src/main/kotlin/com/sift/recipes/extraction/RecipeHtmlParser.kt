package com.sift.recipes.extraction

import com.sift.recipes.domain.model.ExtractedRecipe
import com.sift.recipes.domain.model.ExtractionResult
import com.sift.recipes.domain.model.ExtractionSource
import com.sift.recipes.domain.model.InstructionSection
import com.sift.recipes.domain.model.NutritionInfo
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element

class RecipeHtmlParser(
    private val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    },
) {
    fun parse(html: String, sourceUrl: String): ExtractionResult {
        if (html.isBlank()) {
            return ExtractionResult.Error("The page returned empty content.")
        }

        val doc = Jsoup.parse(html, sourceUrl)

        // Check for anti-bot / Cloudflare verification interstitials first
        if (isBotChallenge(doc, html)) {
            return ExtractionResult.BrowserVerificationRequired(
                url = sourceUrl,
                reason = "This website requires browser verification before showing the recipe.",
            )
        }

        val domain = RecipeTextCleaner.extractDomain(sourceUrl)
        val fallbackImage = extractMetaImage(doc)

        // Tier 1: Schema.org JSON-LD (most reliable, zero SEO fluff)
        extractFromJsonLd(doc, sourceUrl, domain, fallbackImage)?.let {
            return ExtractionResult.Success(it)
        }

        // Tier 2: Schema.org Microdata
        extractFromMicrodata(doc, sourceUrl, domain, fallbackImage)?.let {
            return ExtractionResult.Success(it)
        }

        // Tier 3: Known recipe card containers (WPRM, Tasty, Mediavine, etc.)
        extractFromRecipeCardDom(doc, sourceUrl, domain, fallbackImage)?.let {
            return ExtractionResult.Success(it)
        }

        // Tier 4: Heuristic heading-based DOM extraction
        extractFromHeuristics(doc, sourceUrl, domain, fallbackImage)?.let {
            return ExtractionResult.Success(it)
        }

        return ExtractionResult.Error(
            message = "Couldn't find a structured recipe on this page. You can try opening it in the in-app browser if it loads dynamically.",
            canRetryInBrowser = true,
        )
    }

    internal fun isBotChallenge(doc: Document, rawHtml: String): Boolean {
        val title = doc.title().trim().lowercase()
        val hasChallengeTitle = title == "just a moment..." ||
            title == "attention required! | cloudflare" ||
            title.contains("checking your browser") ||
            title.contains("verify you are human") ||
            title.contains("access to this page has been denied")

        val hasChallengeMarkers = rawHtml.contains("challenges.cloudflare.com", ignoreCase = true) ||
            rawHtml.contains("cf-browser-verification", ignoreCase = true) ||
            rawHtml.contains("/cdn-cgi/challenge-platform", ignoreCase = true) ||
            rawHtml.contains("_cf_chl_opt", ignoreCase = true)

        if (hasChallengeTitle || (hasChallengeMarkers && rawHtml.length < 40_000)) {
            // Double-check there isn't actually a Recipe JSON-LD already present
            val hasRecipeSchema = doc.select("script[type*=ld+json]").any {
                it.data().contains("\"Recipe\"", ignoreCase = true)
            }
            if (!hasRecipeSchema) return true
        }
        return false
    }

    private fun extractFromJsonLd(
        doc: Document,
        sourceUrl: String,
        domain: String,
        fallbackImage: String?,
    ): ExtractedRecipe? {
        val scripts = doc.select("script[type*=ld+json]")
        for (script in scripts) {
            val raw = sanitizeJsonLd(script.data())
            if (raw.isBlank()) continue
            val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: continue
            val recipeObj = findRecipeNode(root) ?: continue
            val parsed = parseRecipeJsonObject(recipeObj, sourceUrl, domain, fallbackImage)
            if (parsed != null) return parsed
        }
        return null
    }

    private fun sanitizeJsonLd(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("<!--")) {
            text = text.removePrefix("<!--").removeSuffix("-->").trim()
        }
        // Strip non-printable control chars (except \n, \r, \t) that break JSON parsing
        return buildString(text.length) {
            for (ch in text) {
                if (ch.code >= 0x20 || ch == '\n' || ch == '\r' || ch == '\t') {
                    append(ch)
                }
            }
        }
    }

    private fun findRecipeNode(element: JsonElement): JsonObject? {
        when (element) {
            is JsonObject -> {
                if (isRecipeType(element["@type"])) {
                    return element
                }
                element["@graph"]?.let { graph ->
                    findRecipeNode(graph)?.let { return it }
                }
                element["mainEntity"]?.let { main ->
                    findRecipeNode(main)?.let { return it }
                }
                for ((key, value) in element) {
                    if (key == "@graph" || key == "mainEntity" || key == "@type") continue
                    if (value is JsonObject || value is JsonArray) {
                        findRecipeNode(value)?.let { return it }
                    }
                }
            }

            is JsonArray -> {
                for (item in element) {
                    findRecipeNode(item)?.let { return it }
                }
            }

            else -> Unit
        }
        return null
    }

    private fun isRecipeType(typeElement: JsonElement?): Boolean {
        return when (typeElement) {
            is JsonPrimitive -> {
                val value = typeElement.contentOrNull?.trim() ?: return false
                value.equals("Recipe", ignoreCase = true) ||
                    value.endsWith("/Recipe", ignoreCase = true)
            }

            is JsonArray -> typeElement.any { isRecipeType(it) }
            else -> false
        }
    }

    private fun parseRecipeJsonObject(
        obj: JsonObject,
        sourceUrl: String,
        domain: String,
        fallbackImage: String?,
    ): ExtractedRecipe? {
        val title = cleanHtmlString(extractFirstString(obj["name"]))
        val ingredients = parseIngredientsJson(obj["recipeIngredient"] ?: obj["ingredients"])
        val instructionSections = parseInstructionsJson(obj["recipeInstructions"])

        if (title.isBlank() || (ingredients.isEmpty() && instructionSections.isEmpty())) {
            return null
        }

        val description = cleanHtmlString(extractFirstString(obj["description"]))
        val author = parseAuthorJson(obj["author"])
        val imageUrl = parseImageJson(obj["image"]) ?: fallbackImage
        val prepMinutes = DurationParser.parseToMinutes(extractFirstString(obj["prepTime"]))
        val cookMinutes = DurationParser.parseToMinutes(extractFirstString(obj["cookTime"]))
        val totalMinutes = DurationParser.parseToMinutes(extractFirstString(obj["totalTime"]))
            ?: if (prepMinutes != null && cookMinutes != null) prepMinutes + cookMinutes else null
        val servings = formatYield(extractFirstString(obj["recipeYield"]))
        val nutrition = parseNutritionJson(obj["nutrition"])

        return ExtractedRecipe(
            sourceUrl = sourceUrl,
            sourceDomain = domain,
            title = title,
            description = description,
            author = author,
            imageUrl = imageUrl,
            prepTimeMinutes = prepMinutes,
            cookTimeMinutes = cookMinutes,
            totalTimeMinutes = totalMinutes,
            servings = servings,
            ingredients = ingredients,
            instructionSections = instructionSections,
            nutrition = nutrition,
            extractionSource = ExtractionSource.JSON_LD,
        )
    }

    private fun parseIngredientsJson(element: JsonElement?): List<String> {
        val rawList = when (element) {
            is JsonArray -> element.mapNotNull { extractFirstString(it) }
            is JsonPrimitive -> element.contentOrNull?.lines() ?: emptyList()
            else -> emptyList()
        }
        return rawList
            .map { cleanHtmlString(it) }
            .filter { it.isNotBlank() }
    }

    private fun parseInstructionsJson(element: JsonElement?): List<InstructionSection> {
        if (element == null) return emptyList()

        return when (element) {
            is JsonPrimitive -> {
                val raw = element.contentOrNull ?: return emptyList()
                val steps = splitPlainInstructions(raw)
                if (steps.isEmpty()) emptyList() else listOf(InstructionSection(title = null, steps = steps))
            }

            is JsonObject -> {
                parseInstructionObject(element)
            }

            is JsonArray -> {
                val sections = mutableListOf<InstructionSection>()
                val looseSteps = mutableListOf<String>()

                fun flushLooseSteps() {
                    if (looseSteps.isNotEmpty()) {
                        sections.add(InstructionSection(title = null, steps = looseSteps.toList()))
                        looseSteps.clear()
                    }
                }

                for (item in element) {
                    when (item) {
                        is JsonPrimitive -> {
                            val text = cleanHtmlString(item.contentOrNull)
                            if (text.isNotBlank()) looseSteps.add(text)
                        }

                        is JsonObject -> {
                            val type = extractFirstString(item["@type"])?.lowercase().orEmpty()
                            if (type.contains("howtosection") || item["itemListElement"] is JsonArray) {
                                flushLooseSteps()
                                val sectionTitle = cleanHtmlString(extractFirstString(item["name"])).ifBlank { null }
                                val sectionSteps = extractStepsFromList(item["itemListElement"])
                                if (sectionSteps.isNotEmpty()) {
                                    sections.add(InstructionSection(title = sectionTitle, steps = sectionSteps))
                                }
                            } else {
                                val stepText = extractStepText(item)
                                if (stepText.isNotBlank()) looseSteps.add(stepText)
                            }
                        }

                        is JsonArray -> {
                            val nested = extractStepsFromList(item)
                            looseSteps.addAll(nested)
                        }
                    }
                }
                flushLooseSteps()
                sections
            }
        }
    }

    private fun parseInstructionObject(obj: JsonObject): List<InstructionSection> {
        val type = extractFirstString(obj["@type"])?.lowercase().orEmpty()
        if (type.contains("howtosection") || obj["itemListElement"] != null) {
            val title = cleanHtmlString(extractFirstString(obj["name"])).ifBlank { null }
            val steps = extractStepsFromList(obj["itemListElement"])
            return if (steps.isEmpty()) emptyList() else listOf(InstructionSection(title = title, steps = steps))
        }
        val text = extractStepText(obj)
        return if (text.isBlank()) emptyList() else listOf(InstructionSection(title = null, steps = listOf(text)))
    }

    private fun extractStepsFromList(element: JsonElement?): List<String> {
        return when (element) {
            is JsonArray -> element.flatMap { item ->
                when (item) {
                    is JsonPrimitive -> listOfNotNull(cleanHtmlString(item.contentOrNull).ifBlank { null })
                    is JsonObject -> {
                        val nested = item["itemListElement"]
                        if (nested != null) {
                            extractStepsFromList(nested)
                        } else {
                            listOfNotNull(extractStepText(item).ifBlank { null })
                        }
                    }

                    is JsonArray -> extractStepsFromList(item)
                }
            }

            is JsonObject -> listOfNotNull(extractStepText(element).ifBlank { null })
            is JsonPrimitive -> splitPlainInstructions(element.contentOrNull.orEmpty())
            null -> emptyList()
        }
    }

    private fun extractStepText(obj: JsonObject): String {
        val primary = extractFirstString(obj["text"]) ?: extractFirstString(obj["name"])
        return cleanHtmlString(primary)
    }

    private fun splitPlainInstructions(raw: String): List<String> {
        val stripped = if (raw.contains("<li", ignoreCase = true) || raw.contains("<p", ignoreCase = true)) {
            val fragment = Jsoup.parseBodyFragment(raw)
            val listItems = fragment.select("li, p").map { cleanHtmlString(it.text()) }.filter { it.isNotBlank() }
            if (listItems.isNotEmpty()) return listItems
            fragment.text()
        } else {
            raw
        }
        return stripped
            .split(Regex("\\r?\\n+"))
            .map { cleanHtmlString(it).removePrefix("-").removePrefix("•").trim() }
            .filter { it.isNotBlank() }
    }

    private fun parseAuthorJson(element: JsonElement?): String? {
        return when (element) {
            is JsonPrimitive -> cleanHtmlString(element.contentOrNull).ifBlank { null }
            is JsonObject -> cleanHtmlString(extractFirstString(element["name"])).ifBlank { null }
            is JsonArray -> element.firstNotNullOfOrNull { parseAuthorJson(it) }
            null -> null
        }
    }

    private fun parseImageJson(element: JsonElement?): String? {
        return when (element) {
            is JsonPrimitive -> element.contentOrNull?.trim()?.takeIf { it.startsWith("http") }
            is JsonObject -> {
                (extractFirstString(element["url"]) ?: extractFirstString(element["contentUrl"]))
                    ?.trim()
                    ?.takeIf { it.startsWith("http") }
            }

            is JsonArray -> element.firstNotNullOfOrNull { parseImageJson(it) }
            null -> null
        }
    }

    private fun parseNutritionJson(element: JsonElement?): NutritionInfo? {
        val obj = element as? JsonObject ?: return null
        val info = NutritionInfo(
            calories = cleanOptional(extractFirstString(obj["calories"])),
            protein = cleanOptional(extractFirstString(obj["proteinContent"])),
            carbohydrates = cleanOptional(extractFirstString(obj["carbohydrateContent"])),
            fat = cleanOptional(extractFirstString(obj["fatContent"])),
            fiber = cleanOptional(extractFirstString(obj["fiberContent"])),
            sugar = cleanOptional(extractFirstString(obj["sugarContent"])),
            sodium = cleanOptional(extractFirstString(obj["sodiumContent"])),
            servingSize = cleanOptional(extractFirstString(obj["servingSize"])),
        )
        return info.takeIf { it.hasAnyData() }
    }

    private fun extractFromMicrodata(
        doc: Document,
        sourceUrl: String,
        domain: String,
        fallbackImage: String?,
    ): ExtractedRecipe? {
        val root = doc.selectFirst("[itemtype*=schema.org/Recipe]") ?: return null

        val title = cleanHtmlString(
            root.selectFirst("[itemprop=name]")?.text()
                ?: doc.selectFirst("h1")?.text()
                ?: doc.title(),
        )
        val ingredients = root.select("[itemprop=recipeIngredient], [itemprop=ingredients]")
            .map { cleanHtmlString(it.text()) }
            .filter { it.isNotBlank() }

        val instructionEls = root.select("[itemprop=recipeInstructions]")
        val steps = instructionEls.flatMap { el ->
            val listItems = el.select("li, [itemprop=text], p")
            if (listItems.isNotEmpty()) {
                listItems.map { cleanHtmlString(it.text()) }
            } else {
                splitPlainInstructions(el.text())
            }
        }.filter { it.isNotBlank() }.distinct()

        if (title.isBlank() || (ingredients.isEmpty() && steps.isEmpty())) return null

        val description = cleanHtmlString(root.selectFirst("[itemprop=description]")?.text())
        val author = cleanOptional(root.selectFirst("[itemprop=author]")?.text())
        val imageUrl = root.selectFirst("[itemprop=image]")?.let { el ->
            el.absUrl("src").ifBlank { el.attr("content").ifBlank { el.absUrl("href") } }
        }?.takeIf { it.startsWith("http") } ?: fallbackImage

        val prep = DurationParser.parseToMinutes(extractTimeProp(root, "prepTime"))
        val cook = DurationParser.parseToMinutes(extractTimeProp(root, "cookTime"))
        val total = DurationParser.parseToMinutes(extractTimeProp(root, "totalTime"))
        val servings = formatYield(
            root.selectFirst("[itemprop=recipeYield]")?.let { it.attr("content").ifBlank { it.text() } },
        )

        return ExtractedRecipe(
            sourceUrl = sourceUrl,
            sourceDomain = domain,
            title = title,
            description = description,
            author = author,
            imageUrl = imageUrl,
            prepTimeMinutes = prep,
            cookTimeMinutes = cook,
            totalTimeMinutes = total,
            servings = servings,
            ingredients = ingredients,
            instructionSections = if (steps.isEmpty()) emptyList() else listOf(InstructionSection(null, steps)),
            nutrition = null,
            extractionSource = ExtractionSource.MICRODATA,
        )
    }

    private fun extractTimeProp(root: Element, prop: String): String? {
        val el = root.selectFirst("[itemprop=$prop]") ?: return null
        return el.attr("datetime").ifBlank { el.attr("content").ifBlank { el.text() } }
    }

    private fun extractFromRecipeCardDom(
        doc: Document,
        sourceUrl: String,
        domain: String,
        fallbackImage: String?,
    ): ExtractedRecipe? {
        val container = doc.selectFirst(
            ".wprm-recipe-container, .tasty-recipes, .mv-create-card, .easyrecipe, .wp-block-wpzoom-recipe-card-block-recipe-card, [class*=recipe-card]",
        ) ?: return null

        val title = cleanHtmlString(
            container.selectFirst("h1, h2, h3, .wprm-recipe-name, .tasty-recipes-title, .mv-create-title")?.text()
                ?: doc.selectFirst("h1")?.text(),
        )
        val ingredients = container.select(
            ".wprm-recipe-ingredient, .tasty-recipes-ingredients li, .mv-create-ingredients li, [class*=ingredient] li",
        ).map { cleanHtmlString(it.text()) }.filter { it.isNotBlank() }

        val steps = container.select(
            ".wprm-recipe-instruction-text, .tasty-recipes-instructions li, .mv-create-instructions li, [class*=instruction] li",
        ).map { cleanHtmlString(it.text()) }.filter { it.isNotBlank() }

        if (title.isBlank() || (ingredients.isEmpty() && steps.isEmpty())) return null

        val description = cleanHtmlString(
            container.selectFirst(".wprm-recipe-summary, .tasty-recipes-description, .mv-create-description")?.text(),
        )
        val imageUrl = container.selectFirst("img")?.absUrl("src")?.takeIf { it.startsWith("http") } ?: fallbackImage

        return ExtractedRecipe(
            sourceUrl = sourceUrl,
            sourceDomain = domain,
            title = title,
            description = description,
            author = null,
            imageUrl = imageUrl,
            prepTimeMinutes = null,
            cookTimeMinutes = null,
            totalTimeMinutes = null,
            servings = null,
            ingredients = ingredients,
            instructionSections = if (steps.isEmpty()) emptyList() else listOf(InstructionSection(null, steps)),
            nutrition = null,
            extractionSource = ExtractionSource.RECIPE_CARD_DOM,
        )
    }

    private fun extractFromHeuristics(
        doc: Document,
        sourceUrl: String,
        domain: String,
        fallbackImage: String?,
    ): ExtractedRecipe? {
        val working = doc.clone()
        working.select("script, style, nav, footer, header, aside, form, .comments, #comments").remove()

        val title = cleanHtmlString(
            working.selectFirst("h1")?.text()
                ?: working.selectFirst("meta[property=og:title]")?.attr("content")
                ?: working.title(),
        )

        val (ingredients, instructionSections) = extractSectionsInDocumentOrder(working)
        if (title.isBlank() || ingredients.size < 2 || instructionSections.isEmpty()) return null

        val imageUrl = fallbackImage ?: extractFirstContentImage(working)
        val description = cleanHtmlString(working.selectFirst("meta[name=description]")?.attr("content"))

        return ExtractedRecipe(
            sourceUrl = sourceUrl,
            sourceDomain = domain,
            title = title,
            description = description,
            author = null,
            imageUrl = imageUrl,
            prepTimeMinutes = null,
            cookTimeMinutes = null,
            totalTimeMinutes = null,
            servings = null,
            ingredients = ingredients,
            instructionSections = instructionSections,
            nutrition = null,
            extractionSource = ExtractionSource.HEURISTIC_DOM,
        )
    }

    private enum class HeuristicMode {
        NONE,
        INGREDIENTS,
        INSTRUCTIONS,
    }

    private fun extractSectionsInDocumentOrder(
        doc: Document,
    ): Pair<List<String>, List<InstructionSection>> {
        val ingredientTriggers = listOf("ingredients", "what you need", "what you'll need", "shopping list")
        val instructionTriggers = listOf("instructions", "directions", "method", "preparation", "steps", "how to make")
        val stopTriggers = listOf(
            "recipe notes",
            "notes & tips",
            "notes and tips",
            "notes",
            "tips",
            "storage",
            "faq",
            "frequently asked",
            "equipment",
            "tools",
            "nutrition",
            "more recipes",
            "related",
            "explore",
            "follow along",
            "comments",
            "leave a reply",
        )

        var mode = HeuristicMode.NONE
        val ingredients = mutableListOf<String>()
        val instructionSections = mutableListOf<InstructionSection>()
        var currentInstructionTitle: String? = null
        val currentInstructionSteps = mutableListOf<String>()
        val fallbackInstructionParagraphs = mutableListOf<String>()

        fun flushInstructionSection() {
            if (currentInstructionSteps.isNotEmpty()) {
                instructionSections.add(
                    InstructionSection(
                        title = currentInstructionTitle,
                        steps = currentInstructionSteps.toList(),
                    ),
                )
                currentInstructionSteps.clear()
                currentInstructionTitle = null
            }
        }

        val root = doc.selectFirst("main, article") ?: doc.body()
        val nodes = root.select("h1, h2, h3, h4, h5, p, ul, ol")

        for (el in nodes) {
            // Skip nested elements inside list items so we don't double-process <p>/<ul> inside <li>
            if (el.parents().any { it.tagName() == "li" }) continue

            val tag = el.tagName().lowercase()
            if (tag == "ul" || tag == "ol") {
                val listItems = extractDirectListItems(el)
                if (listItems.isEmpty()) continue
                when (mode) {
                    HeuristicMode.INGREDIENTS -> ingredients.addAll(listItems)
                    HeuristicMode.INSTRUCTIONS -> {
                        currentInstructionSteps.addAll(listItems)
                        flushInstructionSection()
                    }

                    HeuristicMode.NONE -> Unit
                }
                continue
            }

            // Heading or paragraph node
            val text = cleanHtmlString(el.text())
            if (text.isBlank()) continue
            val normalized = text.lowercase().trimEnd(':', '!', '.')

            val isShortLabel = text.length <= 50 && (
                tag.startsWith("h") ||
                    el.selectFirst("strong, b") != null ||
                    el.hasClass("sqsrte-large") ||
                    text.all { !it.isLowerCase() }
                )

            if (isShortLabel && matchesTrigger(normalized, ingredientTriggers)) {
                flushInstructionSection()
                mode = HeuristicMode.INGREDIENTS
                continue
            }

            if (isShortLabel && matchesTrigger(normalized, instructionTriggers)) {
                flushInstructionSection()
                mode = HeuristicMode.INSTRUCTIONS
                continue
            }

            if (mode != HeuristicMode.NONE && isShortLabel && matchesTrigger(normalized, stopTriggers)) {
                flushInstructionSection()
                mode = HeuristicMode.NONE
                continue
            }

            if (mode == HeuristicMode.INSTRUCTIONS) {
                val isSubsectionHeading = text.length <= 80 && !text.endsWith(".") && (
                    tag.startsWith("h") ||
                        el.selectFirst("strong, b") != null
                    )
                if (isSubsectionHeading) {
                    flushInstructionSection()
                    currentInstructionTitle = text.trimEnd(':')
                } else if (text.length >= 20) {
                    fallbackInstructionParagraphs.add(text)
                }
            }
        }

        flushInstructionSection()

        val finalSections = if (instructionSections.isNotEmpty()) {
            instructionSections
        } else if (fallbackInstructionParagraphs.isNotEmpty()) {
            listOf(InstructionSection(title = null, steps = fallbackInstructionParagraphs))
        } else {
            emptyList()
        }

        return ingredients.distinct() to finalSections
    }

    private fun extractDirectListItems(listElement: Element): List<String> {
        val result = mutableListOf<String>()
        for (li in listElement.children().filter { it.tagName().equals("li", ignoreCase = true) }) {
            val nestedLists = li.select("> ul, > ol")
            val text = if (nestedLists.isEmpty()) {
                cleanHtmlString(li.text())
            } else {
                val clone = li.clone()
                val subItems = clone.select("> ul > li, > ol > li")
                    .map { cleanHtmlString(it.text()) }
                    .filter { it.isNotBlank() }
                clone.select("> ul, > ol").remove()
                val lead = cleanHtmlString(clone.text()).trimEnd(':')
                if (subItems.isEmpty()) {
                    lead
                } else if (lead.isBlank()) {
                    subItems.joinToString(", ")
                } else {
                    "$lead: ${subItems.joinToString("; ")}"
                }
            }
            if (text.isNotBlank()) {
                result.add(text)
            }
        }
        return result
    }

    private fun matchesTrigger(normalized: String, triggers: List<String>): Boolean =
        triggers.any { trigger ->
            normalized == trigger ||
                normalized.startsWith("$trigger ") ||
                normalized.endsWith(" $trigger")
        }

    private fun extractFirstContentImage(doc: Document): String? {
        val root = doc.selectFirst("main, article") ?: doc.body()
        for (img in root.select("img")) {
            val candidate = img.attr("data-src").ifBlank { img.absUrl("src").ifBlank { img.attr("src") } }.trim()
            if (!candidate.startsWith("http")) continue
            val lower = candidate.lowercase()
            if (lower.contains("logo") || lower.contains("avatar") || lower.contains("icon") || lower.endsWith(".svg")) {
                continue
            }
            return candidate
        }
        return null
    }

    private fun extractMetaImage(doc: Document): String? {
        val og = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
        if (!og.isNullOrBlank() && og.startsWith("http")) return og
        val twitter = doc.selectFirst("meta[name=twitter:image]")?.attr("content")?.trim()
        if (!twitter.isNullOrBlank() && twitter.startsWith("http")) return twitter
        return null
    }

    private fun extractFirstString(element: JsonElement?): String? {
        return when (element) {
            is JsonPrimitive -> element.contentOrNull
            is JsonArray -> element.firstNotNullOfOrNull { extractFirstString(it) }
            is JsonObject -> (element["text"] ?: element["name"] ?: element["url"])?.let { extractFirstString(it) }
            null -> null
        }
    }

    private fun cleanHtmlString(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val withoutTags = if (raw.contains('<') && raw.contains('>')) {
            Jsoup.parseBodyFragment(raw).text()
        } else {
            raw
        }
        return RecipeTextCleaner.cleanText(withoutTags)
    }

    private fun cleanOptional(raw: String?): String? = cleanHtmlString(raw).ifBlank { null }

    private fun formatYield(raw: String?): String? {
        val cleaned = cleanHtmlString(raw)
        if (cleaned.isBlank()) return null
        return if (cleaned.all { it.isDigit() }) {
            val count = cleaned.toIntOrNull() ?: return cleaned
            if (count == 1) "1 serving" else "$count servings"
        } else {
            cleaned
        }
    }
}
