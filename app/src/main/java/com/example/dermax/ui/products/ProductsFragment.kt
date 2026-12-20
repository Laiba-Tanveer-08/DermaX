package com.example.dermax.ui.products

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.CompatibilityChecker
import com.example.dermax.ai.ProductInput
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Product
import com.example.dermax.data.model.SavedProduct
import com.example.dermax.data.repository.ProductRepository
import com.example.dermax.databinding.FragmentProductsBinding
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * "My Products": shows the products the user owns (OWNED) and the products saved
 * from the Product Scan screen (SCANNED). Reads and writes go through ProductRepository, so
 * every product keeps its ingredient links. RECOMMENDED rows are suggestions and are not listed.
 *
 * Tap a card to read the ingredient list, or choose "Check compatibility" to compare that
 * product's stored ingredients with all of your other saved products.
 */
class ProductsFragment : Fragment() {

    private var _binding: FragmentProductsBinding? = null
    private val binding get() = _binding!!

    private val checker = CompatibilityChecker()

    // Loaded by loadProducts(); used by the "Check compatibility" button
    private var savedProducts: List<SavedProduct> = emptyList()
    private var sensitivities: List<String> = emptyList()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProductsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnScanNew.setOnClickListener { findNavController().navigate(R.id.productScanFragment) }
        binding.btnAddManual.setOnClickListener { showAddDialog() }

        // Step 6 -> step 7: check the products, then choose new ones, then get the routine
        binding.btnContinue.setOnClickListener { findNavController().navigate(R.id.shelfCheckFragment) }

        loadProducts()
    }

    // ------------------------------------------------------------------
    // Show
    // ------------------------------------------------------------------

    private fun loadProducts() {

        val appContext = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {

            val loaded = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(appContext)
                val user = db.userDao().getCurrent() ?: return@withContext null
                val products = ProductRepository(db).getSavedProducts(user.id)
                val words = user.sensitivities.split(",").map { it.trim() }.filter { it.isNotBlank() }
                Pair(products, words)
            }

            if (_binding == null) return@launch

            savedProducts = loaded?.first.orEmpty()
            sensitivities = loaded?.second.orEmpty()

            binding.productList.removeAllViews()
            binding.tvEmpty.visibility = if (savedProducts.isEmpty()) View.VISIBLE else View.GONE

            savedProducts.forEach { addProductCard(it) }
        }
    }

    // Ingredient labels of a saved product (from the relationship table)
    private fun ingredientLabels(saved: SavedProduct): List<String> =
        if (saved.ingredients.isNotEmpty()) {
            saved.ingredients.map { it.displayLabel }
        } else {
            // Safety net: a product that has only the old text list
            LabelParser.splitIngredients(saved.product.ingredients)
        }

    private fun addProductCard(saved: SavedProduct) {

        val product = saved.product

        val card = layoutInflater.inflate(R.layout.item_product, binding.productList, false)

        val ingredientList = ingredientLabels(saved)

        val kind = if (product.status == Db.SCANNED) "Scanned" else "My shelf"

        card.findViewById<TextView>(R.id.tv_item_name).text = product.name
        card.findViewById<TextView>(R.id.tv_item_meta).text = "${product.category}  •  $kind"
        card.findViewById<TextView>(R.id.tv_item_ingredients).text =
            "${ingredientList.size} ingredients: ${ingredientList.joinToString(", ")}"

        // Label photo (loaded in the background)
        if (!product.imagePath.isNullOrBlank()) {
            val imageView = card.findViewById<ImageView>(R.id.img_product)
            val size = (56 * resources.displayMetrics.density).toInt() * 2
            viewLifecycleOwner.lifecycleScope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    ProductImageStore.loadThumbnail(product.imagePath, size)
                }
                if (bitmap != null && _binding != null) {
                    imageView.setPadding(0, 0, 0, 0)
                    imageView.setImageBitmap(bitmap)
                }
            }
        }

        // Tap a card to read the whole ingredient list
        card.setOnClickListener {
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(product.name)
                .setMessage(
                    ingredientList.mapIndexed { i, s -> "${i + 1}. $s" }.joinToString("\n")
                        .ifBlank { "No ingredients saved." }
                )
                .setPositiveButton("Close", null)
                .setNeutralButton("Check compatibility") { _, _ -> showCompatibility(saved) }
                .show()
        }

        card.findViewById<View>(R.id.btn_delete).setOnClickListener {
            confirmDelete(product)
        }

        binding.productList.addView(card)
    }

    // ------------------------------------------------------------------
    // Compatibility (uses the ingredients stored in Room)
    // ------------------------------------------------------------------

    private fun showCompatibility(target: SavedProduct) {

        val inputs = listOf(ProductInput(target.product.name, ingredientLabels(target))) +
                savedProducts
                    .filter { it.product.id != target.product.id }
                    .map { ProductInput(it.product.name, ingredientLabels(it)) }

        val report = checker.analyze(inputs, focusIndex = 0, sensitivities = sensitivities)

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(target.product.name)
            .setMessage(
                "${report.scoreText}  •  ${report.fitText}\n\n" +
                        report.summaryText + "\n\n" + report.cautionText
            )
            .setPositiveButton("Close", null)
            .show()
    }

    // ------------------------------------------------------------------
    // Delete
    // ------------------------------------------------------------------

    private fun confirmDelete(product: Product) {

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Delete product?")
            .setMessage("\"${product.name}\" will be removed from your products.")
            .setPositiveButton("Delete") { _, _ -> deleteProduct(product) }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun deleteProduct(product: Product) {

        val appContext = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {

            withContext(Dispatchers.IO) {
                // Removes the product and its ingredient links in one transaction
                ProductRepository.from(appContext).deleteProduct(product.id)
                ProductImageStore.deleteIfOwned(appContext, product.imagePath)
            }

            if (_binding != null) {
                Toast.makeText(requireContext(), "Product deleted", Toast.LENGTH_SHORT).show()
                loadProducts()
            }
        }
    }

    // ------------------------------------------------------------------
    // Add manually (uses the existing dialog_add_product layout)
    // ------------------------------------------------------------------

    private fun showAddDialog() {

        val dialogView = layoutInflater.inflate(R.layout.dialog_add_product, null)

        val dialog = MaterialAlertDialogBuilder(requireContext())
            .setView(dialogView)
            .create()

        dialogView.findViewById<MaterialButton>(R.id.btn_add).setOnClickListener {

            val nameField = dialogView.findViewById<EditText>(R.id.et_product_name)
            val name = nameField.text.toString().trim()

            if (name.isBlank()) {
                nameField.error = "Enter a product name"
                return@setOnClickListener
            }

            val category = dialogView.findViewById<Spinner>(R.id.spinner_category)
                .selectedItem?.toString() ?: Db.PRODUCT_CATEGORIES.first()
            val ingredient = dialogView.findViewById<EditText>(R.id.et_ingredient)
                .text.toString().trim()

            val appContext = requireContext().applicationContext

            viewLifecycleOwner.lifecycleScope.launch {

                val saved = withContext(Dispatchers.IO) {
                    val db = AppDatabase.getInstance(appContext)
                    val user = db.userDao().getCurrent() ?: return@withContext false

                    // "Aqua, Glycerin" typed in one box becomes two ingredients
                    ProductRepository(db).saveProduct(
                        Product(
                            userId = user.id,
                            name = name,
                            brand = "",
                            category = category,
                            ingredients = "",   // filled in by the repository
                            source = Db.SRC_MANUAL,
                            status = Db.OWNED
                        ),
                        LabelParser.splitIngredients(ingredient)
                    )
                    true
                }

                if (_binding != null) {
                    Toast.makeText(
                        requireContext(),
                        if (saved) "Product added" else "Please complete your profile first",
                        Toast.LENGTH_SHORT
                    ).show()
                    if (saved) loadProducts()
                }
            }

            dialog.dismiss()
        }

        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
