# DermaX Phase 2 – install and test guide

## 1. What changed (copy these files into your project, same folders)

New files
- `data/IngredientNames.kt`, `data/IngredientBackfill.kt`
- `data/entity/ProductIngredient.kt` (the new junction table)
- `data/model/ProductIngredientRow.kt`
- `data/dao/ProductIngredientDao.kt`
- `data/repository/ProductRepository.kt`
- `ai/IngredientRules.kt` (the rule book)
- tests: `test/.../ai/CompatibilityCheckerTest.kt`, `test/.../data/IngredientNamesTest.kt`, `androidTest/.../data/IngredientRelationsTest.kt`

Replaced files
- `data/AppDatabase.kt` (version 3 -> 4), `data/Migrations.kt`, `data/SampleData.kt`
- `data/entity/Ingredient.kt`, `data/dao/IngredientDao.kt`
- `ai/CompatibilityChecker.kt`
- `ui/products/ProductScanFragment.kt`, `ui/products/ProductsFragment.kt`
- `res/layout/fragment_product_scan.xml`

All paths start at `F:\Projects\Dermax Project\Dermax\app\src\main\java\com\example\dermax\` (or `...\src\test\...`, `...\src\androidTest\...`, `...\src\main\res\...`).
Then: Build > Rebuild Project.

## 2. Test A – on your computer (no phone) – 31 tests
Right-click `src/test/java` > Run 'Tests in dermax'. Expected: all green.
These test the rule engine, name matching and the label parser.

## 3. Test B – database tests (emulator or phone)
Right-click `IngredientRelationsTest` > Run. Uses a temporary in-memory database, so your real data is untouched.
Covers: saving ingredients, linking to products, reading a product's ingredients, products containing an ingredient,
duplicate names, updating links, deleting products (no orphan links), blocked deletion of an in-use ingredient,
the migration backfill (runs twice safely), and store -> compare -> analyse.

## 4. Test C – upgrade without losing data (do this BEFORE copying the new files if you can)
1. With your CURRENT app version, run it, open Products and add "Old Test" (Moisturizer) with ingredients `Aqua, Niacinamide, Glycerin`.
2. Copy the Phase 2 files. Press Run (do NOT uninstall).
3. The app must open normally and "Old Test" must still be in My Products, now showing 3 ingredients.
4. View > Tool Windows > App Inspection > Database Inspector > dermax.db:
   - `ProductIngredients` has rows for Old Test; `Ingredients` has a `normalizedName` column filled in.
   - Run: `SELECT p.name, i.name FROM ProductIngredients pi JOIN Products p ON p.id=pi.productId JOIN Ingredients i ON i.id=pi.ingredientId ORDER BY p.name, pi.position`
   If the app crashes with "Migration didn't properly handle ..." send me the full message.

## 5. Test D – fresh install (uninstall the app first)
Demo data should now have links. In Database Inspector:
- `SELECT COUNT(*) FROM Ingredients` -> 8 (6 seeded + Glycerin + Zinc Oxide)
- `SELECT COUNT(*) FROM ProductIngredients` -> 8
- `SELECT name, COUNT(*) FROM Ingredients GROUP BY normalizedName HAVING COUNT(*)>1` -> no rows

## 6. Test E – full workflow (Task 6)
Put the three images from `test_labels` on the phone (emulator: drag them onto the emulator window, or Device Explorer > sdcard/Download). Use Product Scan > Upload image.
Expected results on FRESH demo data (5 saved products: Clarifying Cleanser [salicylic acid, glycerin], Night Renewal Serum [retinol], Exfoliating Toner [glycolic acid], Daily Sunscreen [zinc oxide], Hydrating Moisturizer [hyaluronic acid, niacinamide]; your profile sensitivity "Fragrance"):

| Step | Do | Expect |
|---|---|---|
| 1-3 | Upload `label_A_calm_serum.png` | name "Glow Calm Niacinamide Serum", 5 ingredients; tv_score "No known conflict found", tv_fit "Compared with 5 saved products"; summary says "recognised 5 of 5" and shared Glycerin, Niacinamide; caution text lists no warnings plus the limits paragraph |
| 4 | Edit scanned details: delete Zinc PCA and Panthenol, Apply | result re-runs (4 -> 3 ingredients) |
| 5-7 | Save product | "Product saved successfully"; line under name says "Saved to My Products"; Database Inspector shows new ProductIngredients rows |
| 8 | Products screen > tap the card | shows the ingredients from the link table |
| 9-11 | Upload `label_B_peel_toner.png` | tv_score "Possible irritation" (peach pill); warnings for retinoid + exfoliating acid, two exfoliating acids, glycolic acid, fragrance (mentions your sensitivity), drying alcohol, and "doubling up" with Exfoliating Toner |
| 9-11 | Upload `label_C_spot_gel.png` | tv_score "Known potential interaction": benzoyl peroxide vs the retinol serum |
| 12 | Save B, force-stop the app, reopen, Products > B > "Check compatibility" | same warnings, read from the database |
| 13 | Delete B | gone from the list; `SELECT COUNT(*) FROM ProductIngredients WHERE productId NOT IN (SELECT id FROM Products)` -> 0; ingredients like Glycerin remain |
| extra | Tap the "Niacinamide Serum" and "Fragranced Scrub" sample buttons | result is labelled "Sample: ...", "Sample label, not saved"; comes from the real engine; the scrub shows irritation warnings, no percentages |
| extra | Profile, routine, home | open them: they must behave as before |

## 7. How the checker decides (so you can explain it)
Rules are plain lists in `ai/IngredientRules.kt`: ingredient families, pair rules, irritant rules.
Statuses: Known potential interaction > Possible irritation > Needs more context > No known conflict found. "Not enough data" appears when the list is empty or none of the ingredients are in the rule book.
Limits: no ingredient strengths, no knowledge of the user's skin, only the ingredients in the rule list, and "no warning" never means "safe". The same sentence is shown under every result.
