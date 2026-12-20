package com.example.dermax.data

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.dermax.ai.CompatibilityChecker
import com.example.dermax.ai.OverallStatus
import com.example.dermax.ai.ProductInput
import com.example.dermax.data.entity.Product
import com.example.dermax.data.entity.User
import com.example.dermax.data.repository.ProductRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Task 5 + Task 6 (automatic part). Runs on an emulator or phone with an EMPTY in-memory
 * database, so it never touches your real dermax.db.
 *
 * Android Studio: right-click this file -> Run 'IngredientRelationsTest'.
 */
@RunWith(AndroidJUnit4::class)
class IngredientRelationsTest {

    private lateinit var db: AppDatabase
    private lateinit var repo: ProductRepository
    private var userId = 0L

    @Before
    fun setUp() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = ProductRepository(db)
        userId = db.userDao().insert(User(name = "Test User", sensitivities = "Fragrance"))
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun product(name: String, status: String = Db.OWNED) = Product(
        userId = userId, name = name, brand = "", category = "Serum",
        ingredients = "", status = status
    )

    // ---- saving + associating + retrieving --------------------------------------------------

    @Test
    fun saveProduct_createsIngredientsAndLinks_inLabelOrder() = runBlocking {
        val id = repo.saveProduct(product("A"), listOf("Aqua", "Niacinamide 5%", "Glycerin"))

        val rows = repo.getIngredients(id)
        assertEquals(listOf("Aqua", "Niacinamide", "Glycerin"), rows.map { it.name })
        assertEquals(listOf("Aqua", "Niacinamide 5%", "Glycerin"), rows.map { it.displayLabel })
        assertEquals(listOf(0, 1, 2), rows.map { it.position })

        // The old text column is kept in sync
        assertEquals("Aqua,Niacinamide 5%,Glycerin", db.productDao().getById(id)!!.ingredients)
    }

    // ---- duplicates ---------------------------------------------------------------------------

    @Test
    fun sameIngredientInTwoProducts_isStoredOnce_andReused() = runBlocking {
        val a = repo.saveProduct(product("A"), listOf("Niacinamide", "Glycerin"))
        val b = repo.saveProduct(product("B"), listOf("GLYCERIN", "Glycolic Acid", "glycerin "))

        // Glycerin exists once
        assertEquals(1, db.ingredientDao().getAll().count { it.name.equals("glycerin", ignoreCase = true) })
        assertEquals(
            repo.getIngredients(a).first { it.name == "Glycerin" }.ingredientId,
            repo.getIngredients(b).first { it.name == "Glycerin" }.ingredientId
        )
        // The repeated name inside product B was saved once
        assertEquals(2, repo.getIngredients(b).size)
        assertEquals(3, db.ingredientDao().count()) // Niacinamide, Glycerin, Glycolic Acid
    }

    // ---- products containing an ingredient ---------------------------------------------------

    @Test
    fun getProductsContaining_findsEveryProductWithThatIngredient() = runBlocking {
        repo.saveProduct(product("A"), listOf("Niacinamide", "Glycerin"))
        repo.saveProduct(product("B"), listOf("Glycerin", "Parfum"))
        repo.saveProduct(product("C"), listOf("Retinol"))
        repo.saveProduct(product("Suggestion", Db.RECOMMENDED), listOf("Glycerin"))

        assertEquals(listOf("A", "B"), repo.getProductsContaining(userId, "glycerin").map { it.name })
        assertEquals(listOf("A", "B"), repo.getProductsContaining(userId, "Glycerin 3%").map { it.name })
        assertEquals(listOf("C"), repo.getProductsContaining(userId, "Retinol").map { it.name })
        assertTrue(repo.getProductsContaining(userId, "Squalane").isEmpty())
    }

    // ---- updating associations ----------------------------------------------------------------

    @Test
    fun setIngredients_replacesTheLinks_andKeepsTheIngredientCatalog() = runBlocking {
        val id = repo.saveProduct(product("A"), listOf("Aqua", "Retinol", "Glycerin"))

        repo.setIngredients(id, listOf("Aqua", "Squalane"))

        assertEquals(listOf("Aqua", "Squalane"), repo.getIngredients(id).map { it.name })
        assertEquals("Aqua,Squalane", db.productDao().getById(id)!!.ingredients)
        assertTrue(repo.getProductsContaining(userId, "Retinol").isEmpty())
        // Retinol stays in the shared catalog for other products
        assertTrue(db.ingredientDao().findByKey("retinol") != null)
    }

    @Test
    fun saveProduct_withExistingId_updatesInsteadOfCopying() = runBlocking {
        val id = repo.saveProduct(product("A"), listOf("Aqua"))
        val stored = db.productDao().getById(id)!!

        val sameId = repo.saveProduct(stored.copy(name = "A corrected"), listOf("Aqua", "Glycerin"))

        assertEquals(id, sameId)
        assertEquals(1, db.productDao().getAllForUser(userId).size)
        assertEquals(2, repo.getIngredients(id).size)
    }

    // ---- deleting -------------------------------------------------------------------------------

    @Test
    fun deleteProduct_removesItsLinks_keepsOthersIntact_noOrphans() = runBlocking {
        val a = repo.saveProduct(product("A"), listOf("Aqua", "Glycerin"))
        val b = repo.saveProduct(product("B"), listOf("Glycerin", "Retinol"))

        repo.deleteProduct(a)

        assertEquals(0, db.productIngredientDao().countForProduct(a))
        assertEquals(listOf("Glycerin", "Retinol"), repo.getIngredients(b).map { it.name })
        assertEquals(0, db.productIngredientDao().countLinksWithoutProduct())
        assertEquals(0, db.productIngredientDao().countLinksWithoutIngredient())
    }

    @Test
    fun deletingTheProductDirectly_alsoCascadesTheLinks() = runBlocking {
        // Even if some other code deletes through ProductDao, the foreign key cleans up
        val a = repo.saveProduct(product("A"), listOf("Aqua", "Glycerin"))
        db.productDao().deleteById(a)
        assertEquals(0, db.productIngredientDao().countLinksWithoutProduct())
        assertEquals(0, db.productIngredientDao().countForProduct(a))
    }

    @Test
    fun deletingAnIngredientThatIsInUse_isBlocked() = runBlocking {
        repo.saveProduct(product("A"), listOf("Aqua", "Glycerin"))
        val glycerin = db.ingredientDao().findByKey("glycerin")!!
        try {
            db.ingredientDao().delete(glycerin)
            fail("Expected the database to refuse deleting an ingredient that a product uses")
        } catch (expected: SQLiteConstraintException) {
            // good: referential integrity is protected
        }
    }

    // ---- saved products list --------------------------------------------------------------------

    @Test
    fun getSavedProducts_leavesOutRecommended_andTheExcludedProduct() = runBlocking {
        val a = repo.saveProduct(product("A"), listOf("Aqua"))
        repo.saveProduct(product("B", Db.SCANNED), listOf("Glycerin"))
        repo.saveProduct(product("Suggestion", Db.RECOMMENDED), listOf("Retinol"))

        assertEquals(listOf("A", "B"), repo.getSavedProducts(userId).map { it.product.name })
        assertEquals(listOf("B"), repo.getSavedProducts(userId, excludeProductId = a).map { it.product.name })
    }

    // ---- migration / first-run helper ------------------------------------------------------------

    @Test
    fun backfill_turnsOldTextListsIntoLinks_andCanRunTwice() = runBlocking {
        // Simulate a product that exists only as the OLD comma separated text (no links yet)
        val id = db.productDao().insert(
            product("Old product").copy(ingredients = "Aqua,Niacinamide (Vitamin B3, Nicotinamide),Glycerin")
        )
        assertEquals(0, repo.getIngredients(id).size)

        val sqlite = db.openHelper.writableDatabase
        IngredientBackfill.linkProductsFromText(sqlite)
        IngredientBackfill.linkProductsFromText(sqlite) // second run must change nothing

        val rows = repo.getIngredients(id)
        assertEquals(listOf("Aqua", "Niacinamide", "Glycerin"), rows.map { it.name })
        assertEquals("Niacinamide (Vitamin B3, Nicotinamide)", rows[1].displayLabel)
        assertEquals(3, db.ingredientDao().count())
    }

    // ---- Whole workflow: store -> retrieve -> compare -> analyse -------------------------------

    @Test
    fun storedIngredients_areUsedByTheChecker_notProductNames() = runBlocking {
        val checker = CompatibilityChecker()

        repo.saveProduct(product("Product A"), listOf("Niacinamide", "Glycerin", "Zinc PCA"))
        val bId = repo.saveProduct(product("Product B"), listOf("Glycolic Acid", "Fragrance", "Glycerin"))

        val saved = repo.getSavedProducts(userId)
        val inputs = saved.map { p -> ProductInput(p.product.name, p.ingredients.map { it.displayLabel }) }
        val focus = inputs.indexOfFirst { it.name == "Product B" }

        val report = checker.analyze(inputs, focusIndex = focus, sensitivities = listOf("Fragrance"))

        assertEquals(OverallStatus.POSSIBLE_IRRITATION, report.status)
        assertEquals(listOf("Glycerin"), report.sharedIngredients)
        assertTrue(report.findings.any { it.ruleId == "IRRITANT_FRAGRANCE" && it.explanation.contains("You listed") })

        // After deleting B, nothing is left to warn about
        repo.deleteProduct(bId)
        val afterDelete = repo.getSavedProducts(userId).map {
            ProductInput(it.product.name, it.ingredients.map { r -> r.displayLabel })
        }
        val clean = checker.analyze(afterDelete, focusIndex = 0)
        assertEquals(OverallStatus.NO_KNOWN_CONFLICT, clean.status)
        assertFalse(clean.findings.isNotEmpty())
    }
}
