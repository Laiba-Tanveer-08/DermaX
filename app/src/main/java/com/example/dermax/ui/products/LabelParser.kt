package com.example.dermax.ui.products

/**
 * Turns the raw text that ML Kit read from a product label into:
 *  - a product name
 *  - a list of ingredients
 *
 * This file has NO Android code in it, so it can be tested on a normal computer.
 * The logic of the original ProductScanFragment is kept (Ingredients: heading,
 * Directions/Cautions/Warnings as the end of the list). New: it also copes with
 * a heading without ":", OCR typos such as "lngredients", and labels with no heading.
 */
object LabelParser {

    data class Result(
        val name: String?,               // null when no name could be detected
        val ingredients: List<String>,
        val headingFound: Boolean        // false = list was guessed, ask the user to check it
    )

    // Words that mean "the ingredient list is over"
    private const val STOP_WORDS =
        "Directions?|Cautions?|Warnings?|Precautions?|How\\s+to\\s+use|Suggested\\s+use|" +
                "Keep\\s+out\\s+of\\s+reach|For\\s+external\\s+use|Made\\s+in|Manufactured|Net\\s*(?:wt|weight)"

    // "Ingredients" including common OCR mistakes (i -> l or 1)
    private const val HEADING_WORD = "[il1]ngred[il1]ents?"

    // 1) Normal case: "Ingredients:" (also "Active ingredients:", "INGREDIENTS :")
    private val headingWithColon = Regex("(?i)\\b$HEADING_WORD\\s*[:：]")

    // 2) Heading on its own line, or followed by text but with no colon
    private val headingNoColon = Regex("(?im)^[ \\t]*(?:key\\s+|active\\s+)?$HEADING_WORD\\b[ \\t]*[.\\-–]?")

    private val stopRegex = Regex("(?i)\\b(?:$STOP_WORDS)\\b")

    fun parse(text: String): Result {
        val clean = text.trim()
        if (clean.isEmpty()) return Result(null, emptyList(), false)

        val (ingredients, headingFound, startIndex) = findIngredients(clean)
        val name = extractProductName(clean, startIndex)

        return Result(name, ingredients, headingFound)
    }

    // ------------------------------------------------------------------
    // Ingredients
    // ------------------------------------------------------------------

    private data class Found(val items: List<String>, val headingFound: Boolean, val startIndex: Int)

    private fun findIngredients(text: String): Found {

        // Try heading with colon first, then heading without colon
        val heading = headingWithColon.find(text) ?: headingNoColon.find(text)

        if (heading != null) {
            val afterHeading = text.substring(heading.range.last + 1)
            val section = cutAtStopWord(afterHeading)
            val items = splitIngredients(section)
            if (items.isNotEmpty()) {
                return Found(items, true, heading.range.first)
            }
        }

        // No usable heading: guess the line block that looks like a comma list
        return guessIngredientBlock(text)
    }

    private fun cutAtStopWord(section: String): String {
        val stop = stopRegex.find(section)
        return if (stop != null) section.substring(0, stop.range.first) else section
    }

    /** Fallback when there is no "Ingredients" heading. Result is flagged as a guess. */
    private fun guessIngredientBlock(text: String): Found {

        val lines = text.lines()
        val commaCounts = lines.map { line -> line.count { it == ',' } }
        val best = commaCounts.indices.maxByOrNull { commaCounts[it] } ?: return Found(emptyList(), false, -1)

        // A real ingredient list has many commas
        if (commaCounts[best] < 4) return Found(emptyList(), false, -1)

        var start = best
        while (start > 0 &&
            (commaCounts[start - 1] >= 2 || lines[start - 1].trimEnd().endsWith(","))
        ) {
            start--
        }

        var end = best
        while (end + 1 < lines.size &&
            !stopRegex.containsMatchIn(lines[end + 1]) &&
            (commaCounts[end + 1] >= 1 || lines[end].trimEnd().endsWith(","))
        ) {
            end++
        }

        val block = lines.subList(start, end + 1).joinToString("\n")
        val items = splitIngredients(cutAtStopWord(block))
        val startIndex = lines.take(start).sumOf { it.length + 1 }

        return Found(items, false, if (items.isEmpty()) -1 else startIndex)
    }

    /** Splits "A, B (C, D), E" into [A, B (C, D), E]. Commas inside ( ) are kept. */
    fun splitIngredients(section: String): List<String> {

        // Join words that were cut by a line break, e.g. "Hydroxy-\nethyl"
        var joined = section.replace(Regex("-[ \\t]*\\r?\\n[ \\t]*"), "-")

        // No commas but several lines: assume one ingredient per line
        val hasComma = joined.contains(',') || joined.contains('،')
        joined = if (!hasComma && joined.trim().lines().size >= 3) {
            joined.trim().lines().joinToString(",")
        } else {
            joined.replace(Regex("\\s*\\r?\\n\\s*"), " ")
        }

        val parts = mutableListOf<String>()
        val current = StringBuilder()
        var depth = 0

        for (ch in joined) {
            when {
                ch == '(' || ch == '[' -> { depth++; current.append(ch) }
                ch == ')' || ch == ']' -> { if (depth > 0) depth--; current.append(ch) }
                (ch == ',' || ch == '،' || ch == '•' || ch == '·') && depth == 0 -> {
                    parts.add(current.toString())
                    current.clear()
                }
                else -> current.append(ch)
            }
        }
        parts.add(current.toString())

        return parts
            .map { cleanItem(it) }
            .filter { it.isNotBlank() }
            .distinctBy { it.lowercase() }
    }

    fun cleanItem(raw: String): String =
        raw.replace(Regex("\\s+"), " ")
            .trim()
            .trim('.', ';', ':', '*', '-', '|')
            .trim()

    // ------------------------------------------------------------------
    // Product name
    // ------------------------------------------------------------------

    private val descriptionPatterns = listOf(
        "(?i)\\s+is formulated.*",
        "(?i)\\s+formulated with.*",
        "(?i)\\s+is designed.*",
        "(?i)\\s+helps to.*",
        "(?i)\\s+deeply nourishes.*",
        "(?i)\\s+this lightweight.*"
    ).map { Regex(it) }

    // Lines that are never a product name: sizes, "NET WT 50 g", batch codes, barcodes ...
    private val noiseLine = Regex(
        "(?i)^(?:[\\d\\s.,/-]+|[\\d.,\\s]+(?:ml|g|oz|fl\\.?\\s*oz|kg|l)\\b.*|net\\s*(?:wt|weight|vol).*|" +
                "batch.*|mfg.*|exp.*|lot.*|made in.*)$"
    )

    fun extractProductName(text: String, ingredientsStart: Int): String? {

        // Only look at the text before the ingredient list
        val before = if (ingredientsStart > 0) text.substring(0, ingredientsStart) else if (ingredientsStart == 0) "" else text

        val lines = before.lines()
            .map { it.trim() }
            .filter { it.isNotBlank() && !noiseLine.matches(it) }

        if (lines.isEmpty()) return null

        var candidate = lines.first()

        // Name and description on the same line: cut the description
        for (pattern in descriptionPatterns) {
            candidate = candidate.replace(pattern, "")
        }

        candidate = candidate
            .replace(Regex("(?i)^product\\s*name\\s*:?\\s*"), "")
            .replace(Regex("(?i)^name\\s*:?\\s*"), "")
            .trim()
            .trim('.', ':', '-', '|')
            .trim()

        // Avoid showing a long description as a name
        if (candidate.length > 75) {
            candidate = candidate.take(75).substringBeforeLast(" ")
        }

        return candidate.ifBlank { null }
    }

    // ------------------------------------------------------------------
    // Category guess (only used when saving, the user can change it later)
    // ------------------------------------------------------------------

    fun guessCategory(name: String): String {
        val n = name.lowercase()
        return when {
            Regex("sun\\s*screen|spf|sunblock").containsMatchIn(n) -> "Sunscreen"
            Regex("cleanser|face wash|cleansing|foam").containsMatchIn(n) -> "Cleanser"
            Regex("toner|essence|mist").containsMatchIn(n) -> "Toner"
            Regex("serum|ampoule|booster").containsMatchIn(n) -> "Serum"
            else -> "Moisturizer"
        }
    }
}
