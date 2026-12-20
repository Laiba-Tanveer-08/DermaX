package com.example.dermax.data

/**
 * Fixed words stored in the database.
 * Use these instead of typing the text again, so a spelling mistake cannot break a screen.
 */
object Db {
    // Routines.type  (AM / PM tabs on the Routine screen)
    const val MORNING = "MORNING"
    const val NIGHT = "NIGHT"

    // Products.status
    const val OWNED = "OWNED"              // My Products screen
    const val RECOMMENDED = "RECOMMENDED"  // "Recommended additions" on the Routine screen
    const val SCANNED = "SCANNED"          // Product Scan screen
    const val PLANNED = "PLANNED"          // Chosen on the Recommend screen, not bought yet

    // Products.source
    const val SRC_CAMERA = "CAMERA"
    const val SRC_GALLERY = "GALLERY"
    const val SRC_MANUAL = "MANUAL"
    const val SRC_SCAN = "SCAN"
    const val SRC_CATALOG = "CATALOG"      // picked from the recommended products list

    // Products.verdict (Keep / Reconsider on the Routine screen)
    const val KEEP = "KEEP"
    const val CAUTION = "CAUTION"
    const val REPLACE = "REPLACE"

    // Products.origin and Users.productPreference
    const val LOCAL = "LOCAL"
    const val INTERNATIONAL = "INTERNATIONAL"
    const val BOTH = "BOTH"

    // Routines.days / Reminders.days
    const val DAILY = "DAILY"              // otherwise "MON,WED,FRI"

    // Products.category : same words as the spinner in the Add Product dialog
    val PRODUCT_CATEGORIES = listOf("Moisturizer", "Cleanser", "Serum", "Sunscreen", "Toner")

    // Users.concerns : same words as the chips on the Concerns screen (comma separated)
    val CONCERNS = listOf(
        "Dark spots", "Blackheads", "Acne", "Comedones",
        "Whiteheads", "Skin texture", "Dryness & barrier"
    )
}
