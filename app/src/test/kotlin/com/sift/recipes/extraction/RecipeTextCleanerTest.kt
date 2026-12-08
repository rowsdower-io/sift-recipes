package com.sift.recipes.extraction

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RecipeTextCleanerTest {

    @Test
    fun decodesEntitiesAndNormalizesFormatting() {
        assertEquals(
            "500 grams Boneless chicken (1.1 pounds)",
            RecipeTextCleaner.cleanText("500 grams Boneless chicken ((1.1 pounds))"),
        )
        assertEquals(
            "1/2 cup Grandma’s sweet & spicy sauce",
            RecipeTextCleaner.cleanText("1/2 cup Grandma&#8217;s sweet &amp; spicy   sauce"),
        )
        assertEquals(
            "½ tsp salt",
            RecipeTextCleaner.cleanText("&frac12;&nbsp;tsp salt"),
        )
        assertEquals(
            "Stir-fry for 5 more minutes. Turn off the flame.",
            RecipeTextCleaner.cleanText("Stir-fry for 5 more minutes.Turn off the flame."),
        )
    }

    @Test
    fun extractsDomainWithoutWww() {
        assertEquals(
            "gohealthyeverafter.com",
            RecipeTextCleaner.extractDomain("https://www.gohealthyeverafter.com/easy-healthy-sesame-chicken-stir-fry/"),
        )
        assertEquals(
            "acouplecooks.com",
            RecipeTextCleaner.extractDomain("https://www.acouplecooks.com/apple-cider-margarita/"),
        )
        assertEquals("", RecipeTextCleaner.extractDomain("not a url"))
    }

    @Test
    fun extractsFirstUrlFromSharedText() {
        assertEquals(
            "https://www.acouplecooks.com/apple-cider-margarita/",
            RecipeTextCleaner.extractFirstUrl("Check out this drink: https://www.acouplecooks.com/apple-cider-margarita/!"),
        )
        assertNull(RecipeTextCleaner.extractFirstUrl("No links here"))
    }
}
