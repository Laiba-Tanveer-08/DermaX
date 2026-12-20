package com.example.dermax.data

import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.dermax.ui.products.LabelParser

/**
 * Raw-SQL helpers that fill the ingredient tables from the OLD comma separated text in
 * Products.ingredients. Used in two places:
 *
 *  1. Migration 3 -> 4  (existing users keep every product and get their links)
 *  2. First creation of the database (the demo products get their links)
 *
 * Everything here is safe to run twice: ingredients are looked up by key before inserting and
 * links use INSERT OR REPLACE.
 *
 * LabelParser.splitIngredients is reused because it understands "Niacinamide (Vitamin B3, X), Aqua"
 * (commas inside brackets do not split an ingredient). It has no Android code in it.
 */
object IngredientBackfill {

    /**
     * Step A (migration only): give every old Ingredients row its key and merge rows that
     * turn out to have the same key, so the UNIQUE index can be created afterwards.
     * The row with the lowest id is kept. If any duplicate was flagged as an irritant, the kept row is too.
     */
    fun fillKeysAndMergeDuplicates(db: SupportSQLiteDatabase) {

        data class Row(val id: Long, val name: String, val irritant: Boolean)

        val rows = mutableListOf<Row>()
        db.query("SELECT id, name, isIrritant FROM Ingredients ORDER BY id").use { c ->
            while (c.moveToNext()) {
                rows.add(Row(c.getLong(0), c.getString(1) ?: "", c.getInt(2) == 1))
            }
        }

        rows.groupBy { IngredientNames.key(it.name) }.forEach { (key, group) ->
            val keep = group.first()
            val anyIrritant = group.any { it.irritant }

            db.execSQL(
                "UPDATE Ingredients SET normalizedName = ?, isIrritant = ? WHERE id = ?",
                arrayOf<Any?>(key, if (anyIrritant) 1 else 0, keep.id)
            )
            group.drop(1).forEach { duplicate ->
                // Nothing points to Ingredients yet at this point of the migration
                db.execSQL("DELETE FROM Ingredients WHERE id = ?", arrayOf<Any?>(duplicate.id))
            }
        }
    }

    /**
     * Step B: read every product's old text list and create the ingredient rows + links.
     */
    fun linkProductsFromText(db: SupportSQLiteDatabase) {

        val products = mutableListOf<Pair<Long, String>>()
        db.query("SELECT id, ingredients FROM Products").use { c ->
            while (c.moveToNext()) {
                products.add(c.getLong(0) to (c.getString(1) ?: ""))
            }
        }

        for ((productId, text) in products) {

            val labels = IngredientNames.cleanList(LabelParser.splitIngredients(text))

            labels.forEachIndexed { index, label ->
                val ingredientId = findOrCreateIngredient(db, label)
                db.execSQL(
                    "INSERT OR REPLACE INTO ProductIngredients (productId, ingredientId, position, labelName) " +
                            "VALUES (?, ?, ?, ?)",
                    arrayOf<Any?>(productId, ingredientId, index, label)
                )
            }
        }
    }

    private fun findOrCreateIngredient(db: SupportSQLiteDatabase, label: String): Long {

        val key = IngredientNames.key(label)

        findIdByKey(db, key)?.let { return it }

        db.execSQL(
            "INSERT OR IGNORE INTO Ingredients (name, purpose, precautions, conflictsWith, isIrritant, normalizedName) " +
                    "VALUES (?, '', '', '', 0, ?)",
            arrayOf<Any?>(IngredientNames.displayName(label), key)
        )

        return findIdByKey(db, key)
            ?: throw IllegalStateException("Could not create ingredient '$label'")
    }

    private fun findIdByKey(db: SupportSQLiteDatabase, key: String): Long? {
        val id: Long? = db.query("SELECT id FROM Ingredients WHERE normalizedName = ?", arrayOf<Any?>(key))
            .use { c -> if (c.moveToFirst()) c.getLong(0) else null }
        return id
    }
}
