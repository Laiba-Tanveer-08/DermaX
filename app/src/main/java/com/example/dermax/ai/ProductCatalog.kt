package com.example.dermax.ai

import com.example.dermax.data.Db

/**
 * One real product the app can suggest.
 *
 * priceTier is NOT a price: 1 = low cost, 2 = medium, 3 = high. Real prices change often and
 * differ between shops, so the app compares tiers with the user's budget instead.
 *
 * keyIngredients is only filled when the main ingredient is certain. If it is empty, the
 * Recommend screen tells the user to read the label before buying.
 */
data class CatalogProduct(
    val id: String,
    val name: String,
    val brand: String,
    val category: String,               // one of Db.PRODUCT_CATEGORIES
    val origin: String,                 // Db.LOCAL (Pakistani brand) or Db.INTERNATIONAL
    val priceTier: Int,                 // 1, 2 or 3
    val keyIngredients: List<String>,
    val helpsWith: Set<String>,         // words from Db.CONCERNS
    val note: String = ""
)

/**
 * STARTER LIST. Check names, ingredients and availability before release, and keep adding
 * products. Nothing else in the app needs to change when this list grows.
 */
object ProductCatalog {

    private val acneGroup = setOf("Acne", "Blackheads", "Comedones", "Whiteheads")

    val all: List<CatalogProduct> = listOf(

        // ---------------- Cleansers ----------------
        CatalogProduct(
            "cerave_foaming", "Foaming Facial Cleanser", "CeraVe", "Cleanser", Db.INTERNATIONAL, 2,
            listOf("Ceramides", "Niacinamide", "Hyaluronic Acid"), acneGroup,
            "For normal to oily skin."
        ),
        CatalogProduct(
            "cerave_hydrating", "Hydrating Facial Cleanser", "CeraVe", "Cleanser", Db.INTERNATIONAL, 2,
            listOf("Ceramides", "Hyaluronic Acid", "Glycerin"), setOf("Dryness & barrier"),
            "For normal to dry skin."
        ),
        CatalogProduct(
            "cetaphil_gentle", "Gentle Skin Cleanser", "Cetaphil", "Cleanser", Db.INTERNATIONAL, 2,
            emptyList(), setOf("Dryness & barrier"),
            "Widely sold in Pakistan. Gentle choice for sensitive skin."
        ),
        CatalogProduct(
            "bioderma_sebium", "Sébium Gel Moussant", "Bioderma", "Cleanser", Db.INTERNATIONAL, 2,
            emptyList(), acneGroup,
            "Foaming gel for oily, blemish-prone skin."
        ),
        CatalogProduct(
            "jenpharm_mandelac", "Mandelac Face Wash", "Jenpharm", "Cleanser", Db.LOCAL, 1,
            listOf("Mandelic Acid"), setOf("Acne", "Blackheads", "Skin texture"),
            "Pakistani brand. Mild exfoliating wash."
        ),
        CatalogProduct(
            "mazton_metafil", "Metafil Gentle Cleanser", "Mazton", "Cleanser", Db.LOCAL, 1,
            emptyList(), setOf("Dryness & barrier"),
            "Pakistani brand. Gentle cleanser for sensitive skin."
        ),

        // ---------------- Serums and treatments ----------------
        CatalogProduct(
            "ordinary_niacinamide", "Niacinamide 10% + Zinc 1%", "The Ordinary", "Serum", Db.INTERNATIONAL, 1,
            listOf("Niacinamide", "Zinc PCA"),
            setOf("Acne", "Dark spots", "Blackheads", "Comedones", "Skin texture"),
            "Calms oil and redness, helps fade marks."
        ),
        CatalogProduct(
            "ordinary_salicylic", "Salicylic Acid 2% Solution", "The Ordinary", "Serum", Db.INTERNATIONAL, 1,
            listOf("Salicylic Acid"), acneGroup,
            "Strong active. The routine puts it on its own nights."
        ),
        CatalogProduct(
            "ordinary_azelaic", "Azelaic Acid Suspension 10%", "The Ordinary", "Serum", Db.INTERNATIONAL, 1,
            listOf("Azelaic Acid"), setOf("Acne", "Dark spots"),
            "Gentler choice for breakouts and marks."
        ),
        CatalogProduct(
            "ordinary_lactic", "Lactic Acid 5% + HA", "The Ordinary", "Serum", Db.INTERNATIONAL, 1,
            listOf("Lactic Acid", "Hyaluronic Acid"), setOf("Skin texture", "Dark spots"),
            "Mild exfoliating serum for rough texture."
        ),

        // ---------------- Toners and pads ----------------
        CatalogProduct(
            "medicube_zero_pore", "Zero Pore Pad", "Medicube", "Toner", Db.INTERNATIONAL, 3,
            emptyList(), setOf("Blackheads", "Comedones", "Skin texture"),
            "Exfoliating pad. Read the label for acids before you buy."
        ),

        // ---------------- Moisturizers ----------------
        CatalogProduct(
            "neutrogena_hydroboost", "Hydro Boost Water Gel", "Neutrogena", "Moisturizer", Db.INTERNATIONAL, 2,
            listOf("Hyaluronic Acid", "Glycerin"), setOf("Dryness & barrier"),
            "Light gel. Good for oily and combination skin."
        ),
        CatalogProduct(
            "cerave_cream", "Moisturizing Cream", "CeraVe", "Moisturizer", Db.INTERNATIONAL, 2,
            listOf("Ceramides", "Hyaluronic Acid"), setOf("Dryness & barrier"),
            "Richer cream that supports the skin barrier."
        ),

        // ---------------- Sunscreens ----------------
        CatalogProduct(
            "lrp_anthelios", "Anthelios SPF 50+", "La Roche-Posay", "Sunscreen", Db.INTERNATIONAL, 3,
            emptyList(), setOf("Dark spots"),
            "Strong protection, also for sensitive skin."
        ),
        CatalogProduct(
            "estelin_invisible", "Ultra Light Hydrating Invisible Sunscreen SPF 50", "Estelin", "Sunscreen",
            Db.LOCAL, 1, emptyList(), setOf("Dark spots"),
            "Pakistani brand. Light texture."
        ),
        CatalogProduct(
            "accufix_ultimate", "The Ultimate Sunscreen SPF 50+ PA++++", "Accufix", "Sunscreen",
            Db.LOCAL, 1, emptyList(), setOf("Dark spots"),
            "Pakistani brand."
        ),
        CatalogProduct(
            "lushorganix_bare", "The Bare Sunscreen Gel SPF 50+", "Lush Organix", "Sunscreen",
            Db.LOCAL, 1, listOf("Vitamin C"), setOf("Dark spots"),
            "Pakistani brand. Gel texture."
        )
    )
}
