package com.example.dermax.data

/**
 * Turns the text printed on a label into a stable "key" so the same ingredient is never
 * stored twice in the Ingredients table.
 *
 *   "Niacinamide"                          -> key "niacinamide"
 *   "NIACINAMIDE 5%"                       -> key "niacinamide"
 *   "Niacinamide (Vitamin B3, Nicotinamide)" -> key "niacinamide"
 *   "  Glycerin "                          -> key "glycerin"
 *
 * No Android code here, so it can be unit tested on a normal computer.
 */
object IngredientNames {

    private val brackets = Regex("""\([^)]*\)|\[[^\]]*]""")
    private val percentages = Regex("""\d+(?:[.,]\d+)?\s*%""")
    private val spaces = Regex("""\s+""")

    /** Label text with extra spaces removed. This is what the product label really said. */
    fun cleanLabel(label: String): String =
        label.replace(spaces, " ").trim()

    /** The ingredient name without "(...)" notes and without percentages. */
    fun baseName(label: String): String {
        val stripped = label
            .replace(brackets, " ")
            .replace(percentages, " ")
            .replace(spaces, " ")
            .trim()
            .trim('.', ',', ';', ':', '*', '-', '|')
            .trim()

        // A label like "(Water)" would become empty: fall back to the full text
        return stripped.ifBlank { cleanLabel(label) }
    }

    /** Lower-case key used by the UNIQUE index on Ingredients.normalizedName. */
    fun key(label: String): String = baseName(label).lowercase()

    /** Name stored in the Ingredients table. ALL CAPS labels become "Title Case". */
    fun displayName(label: String): String {
        val base = baseName(label)
        val isShouting = base.length > 3 && base.any { it.isLetter() } && base == base.uppercase()
        return if (isShouting) {
            base.lowercase().split(" ").joinToString(" ") { word ->
                word.replaceFirstChar { it.uppercase() }
            }
        } else {
            base
        }
    }

    /** Cleans a list of labels and removes duplicates (same key), keeping the first one. */
    fun cleanList(labels: List<String>): List<String> =
        labels.map { cleanLabel(it) }
            .filter { it.isNotBlank() }
            .distinctBy { key(it) }
}
