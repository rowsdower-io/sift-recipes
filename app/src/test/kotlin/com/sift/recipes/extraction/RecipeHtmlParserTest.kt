package com.sift.recipes.extraction

import com.sift.recipes.domain.model.ExtractionResult
import com.sift.recipes.domain.model.ExtractionSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeHtmlParserTest {
    private val parser = RecipeHtmlParser()

    @Test
    fun extractsRealSampleRecipe1_GoHealthyEverAfter() {
        val html = loadFixture("fixtures/gohealthyeverafter_sesame_chicken.html")
        val url = "https://www.gohealthyeverafter.com/easy-healthy-sesame-chicken-stir-fry/"

        val result = parser.parse(html, url)
        assertTrue("Expected Success but got $result", result is ExtractionResult.Success)
        val recipe = (result as ExtractionResult.Success).recipe

        assertEquals(ExtractionSource.JSON_LD, recipe.extractionSource)
        assertEquals("Sweet and spicy sesame chicken stir fry recipe", recipe.title)
        assertEquals("gohealthyeverafter.com", recipe.sourceDomain)
        assertEquals("Sheeba", recipe.author)
        assertEquals(5, recipe.prepTimeMinutes)
        assertEquals(15, recipe.cookTimeMinutes)
        assertEquals(40, recipe.totalTimeMinutes)
        assertEquals("3 servings", recipe.servings)
        assertNotNull(recipe.imageUrl)
        assertTrue(recipe.imageUrl!!.startsWith("https://"))

        // Ingredients cleaned of double parens and blog fluff
        assertEquals(14, recipe.ingredients.size)
        assertEquals("500 grams Boneless chicken (1.1 pounds)", recipe.ingredients.first())

        // Preserves HowToSection structure (3 sections, 8 total steps)
        assertEquals(3, recipe.instructionSections.size)
        assertEquals("Tenderize chicken", recipe.instructionSections[0].title)
        assertEquals("Marinate the chicken", recipe.instructionSections[1].title)
        assertEquals("Sweet and spicy chicken stir-fry", recipe.instructionSections[2].title)
        assertEquals(8, recipe.instructionSections.sumOf { it.steps.size })

        // Verifies cleaned step punctuation (minutes.Turn -> minutes. Turn)
        val thirdSectionSteps = recipe.instructionSections[2].steps
        assertTrue(thirdSectionSteps[2].contains("5 more minutes. Turn off the flame."))

        // Verifies nutrition parsed
        assertNotNull(recipe.nutrition)
        assertEquals("348.8 kcal", recipe.nutrition?.calories)
        assertEquals("37.9 g", recipe.nutrition?.protein)
    }

    @Test
    fun detectsCloudflareGateOnSampleRecipe2_OffersBrowserFallback() {
        val html = loadFixture("fixtures/acouplecooks_cloudflare_gate.html")
        val url = "https://www.acouplecooks.com/apple-cider-margarita/"

        val result = parser.parse(html, url)
        assertTrue(
            "Expected BrowserVerificationRequired for Cloudflare gate, got $result",
            result is ExtractionResult.BrowserVerificationRequired,
        )
        val gate = result as ExtractionResult.BrowserVerificationRequired
        assertEquals(url, gate.url)
    }

    @Test
    fun extractsAppleCiderMargaritaJsonLdAfterBrowserLoad() {
        val html = """
            <!doctype html>
            <html>
              <head>
                <title>Apple Cider Margarita - A Couple Cooks</title>
                <script type="application/ld+json">
                {
                  "@context": "https://schema.org",
                  "@type": "Recipe",
                  "name": "Apple Cider Margarita",
                  "author": { "@type": "Person", "name": "Sonja Overhiser" },
                  "prepTime": "PT5M",
                  "totalTime": "PT5M",
                  "recipeYield": "1 drink",
                  "image": {
                    "@type": "ImageObject",
                    "url": "https://www.acouplecooks.com/wp-content/uploads/2020/09/Apple-Cider-Margarita-002.jpg"
                  },
                  "recipeIngredient": [
                    "2 ounces blanco or reposado tequila",
                    "2 ounces apple cider",
                    "1 ounce Cointreau",
                    "1/2 ounce fresh lime juice",
                    "Cinnamon sugar for the rim"
                  ],
                  "recipeInstructions": [
                    { "@type": "HowToStep", "text": "Cut a notch in a lime wedge and run it around the rim of a glass, then dip in cinnamon sugar." },
                    { "@type": "HowToStep", "text": "Place the tequila, apple cider, Cointreau, and lime juice in a cocktail shaker with ice and shake 15 seconds until cold." },
                    { "@type": "HowToStep", "text": "Strain into the prepared glass with ice and garnish with an apple slice." }
                  ]
                }
                </script>
              </head>
              <body>
                <article><p>Long SEO essay about autumn foliage and childhood apple picking memories...</p></article>
              </body>
            </html>
        """.trimIndent()

        val result = parser.parse(html, "https://www.acouplecooks.com/apple-cider-margarita/")
        assertTrue(result is ExtractionResult.Success)
        val recipe = (result as ExtractionResult.Success).recipe
        assertEquals("Apple Cider Margarita", recipe.title)
        assertEquals("acouplecooks.com", recipe.sourceDomain)
        assertEquals(5, recipe.totalTimeMinutes)
        assertEquals("1 drink", recipe.servings)
        assertEquals(5, recipe.ingredients.size)
        assertEquals(3, recipe.instructionSections.single().steps.size)
    }

    @Test
    fun fallsBackToMicrodataWhenJsonLdMissing() {
        val html = """
            <html><body>
              <div class="blog-story"><p>2000 words of story fluff here</p></div>
              <section itemscope itemtype="https://schema.org/Recipe">
                <h2 itemprop="name">Crispy Garlic Potatoes</h2>
                <meta itemprop="prepTime" content="PT10M" />
                <meta itemprop="cookTime" content="PT30M" />
                <span itemprop="recipeYield">4</span>
                <ul>
                  <li itemprop="recipeIngredient">2 lbs Yukon gold potatoes</li>
                  <li itemprop="recipeIngredient">3 tbsp olive oil</li>
                </ul>
                <ol itemprop="recipeInstructions">
                  <li>Boil cubed potatoes for 8 minutes.</li>
                  <li>Roast at 425°F until golden and crisp.</li>
                </ol>
              </section>
            </body></html>
        """.trimIndent()

        val result = parser.parse(html, "https://kitchenblog.example/potatoes")
        assertTrue(result is ExtractionResult.Success)
        val recipe = (result as ExtractionResult.Success).recipe
        assertEquals(ExtractionSource.MICRODATA, recipe.extractionSource)
        assertEquals("Crispy Garlic Potatoes", recipe.title)
        assertEquals(10, recipe.prepTimeMinutes)
        assertEquals(30, recipe.cookTimeMinutes)
        assertEquals("4 servings", recipe.servings)
        assertEquals(2, recipe.ingredients.size)
        assertEquals(2, recipe.instructionSections.single().steps.size)
    }

    @Test
    fun fallsBackToHeuristicHeadingsWhenNoSchemaPresent() {
        val html = """
            <html><body>
              <header><nav><a href="/">Home</a></nav></header>
              <main>
                <h1>Simple Lemon Pasta</h1>
                <p>My grandmother used to grow lemons in the backyard and every summer we talked about SEO keywords.</p>
                <h2>Ingredients</h2>
                <ul>
                  <li>12 oz spaghetti</li>
                  <li>1 lemon, zested and juiced</li>
                  <li>1/2 cup grated parmesan</li>
                </ul>
                <h2>Instructions</h2>
                <ol>
                  <li>Cook pasta in salted water until al dente.</li>
                  <li>Toss with lemon juice, zest, parmesan, and splash of pasta water.</li>
                </ol>
              </main>
            </body></html>
        """.trimIndent()

        val result = parser.parse(html, "https://plainblog.example/lemon-pasta")
        assertTrue(result is ExtractionResult.Success)
        val recipe = (result as ExtractionResult.Success).recipe
        assertEquals(ExtractionSource.HEURISTIC_DOM, recipe.extractionSource)
        assertEquals("Simple Lemon Pasta", recipe.title)
        assertEquals(3, recipe.ingredients.size)
        assertEquals(2, recipe.instructionSections.single().steps.size)
    }

    @Test
    fun extractsSquarespaceBlockRecipe_TheBergerFeed() {
        val html = loadFixture("fixtures/thebergerfeed_bratoberfest_focaccia.html")
        val url = "https://www.thebergerfeed.com/bratoberfestfocaccia"

        val result = parser.parse(html, url)
        assertTrue("Expected Success but got $result", result is ExtractionResult.Success)
        val recipe = (result as ExtractionResult.Success).recipe

        assertEquals(ExtractionSource.HEURISTIC_DOM, recipe.extractionSource)
        assertEquals("Bratoberfest Focaccia", recipe.title)
        assertEquals("thebergerfeed.com", recipe.sourceDomain)
        assertNotNull(recipe.imageUrl)
        assertTrue(recipe.imageUrl!!.contains("squarespace-cdn.com"))

        // Collects all 4 ingredient lists cleanly without duplicating nested sub-bullets
        assertEquals(16, recipe.ingredients.size)
        assertEquals("4 cups bread flour, spooned and leveled (500 g)", recipe.ingredients.first())
        assertTrue(recipe.ingredients.any { it.contains("6 pork bratwursts, raw") })
        assertTrue(recipe.ingredients.any { it.contains("3 tbsp extra-virgin olive oil, divided: 2 tbsp for the pan; 1 tbsp for the top") })

        // Preserves all 5 named instruction sections and stops before RECIPE NOTES & TIPS
        assertEquals(5, recipe.instructionSections.size)
        assertEquals("Make the Focaccia Dough", recipe.instructionSections[0].title)
        assertEquals("Cook the Bratwursts During the Folding Rest", recipe.instructionSections[1].title)
        assertEquals("Perform the Coil Folds & Bulk Rise", recipe.instructionSections[2].title)
        assertEquals("Prepare the Pan & Complete Pan Proof", recipe.instructionSections[3].title)
        assertEquals("Finish the Focaccia & Bake", recipe.instructionSections[4].title)
        assertEquals(33, recipe.instructionSections.sumOf { it.steps.size })
    }

    private fun loadFixture(path: String): String {
        val stream = requireNotNull(javaClass.classLoader?.getResourceAsStream(path)) {
            "Missing test fixture: $path"
        }
        return stream.bufferedReader().use { it.readText() }
    }
}
