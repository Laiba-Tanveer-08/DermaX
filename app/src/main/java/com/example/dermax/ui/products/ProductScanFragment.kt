package com.example.dermax.ui.products

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.core.view.children
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.CompatibilityChecker
import com.example.dermax.ai.CompatibilityReport
import com.example.dermax.ai.OverallStatus
import com.example.dermax.ai.ProductInput
import com.example.dermax.data.AppDatabase
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Product
import com.example.dermax.data.repository.ProductRepository
import com.example.dermax.databinding.FragmentProductScanBinding
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class ProductScanFragment : Fragment() {

    private var _binding: FragmentProductScanBinding? = null
    private val binding get() = _binding!!

    private var cameraImageUri: Uri? = null

    // ---- Result of the current scan (the "truth" the screen shows and saves) ----
    private var scannedName = ""
    private val scannedIngredients = mutableListOf<String>()
    private var scannedImageUri: Uri? = null          // camera photo or gallery image
    private var scannedImagePath: String? = null      // permanent copy, created when saving
    private var scannedSource = Db.SRC_GALLERY        // CAMERA or GALLERY
    private var hasScan = false                       // true only after a successful OCR
    private var savedProductId: Long? = null          // set after saving this scan
    private var isSaving = false

    // Rule-based ingredient analysis (see ai/CompatibilityChecker.kt)
    private val checker = CompatibilityChecker()
    private var analysisJob: Job? = null

    private val textRecognizer by lazy {
        TextRecognition.getClient(
            TextRecognizerOptions.DEFAULT_OPTIONS
        )
    }

    // Open camera and save captured image in app cache
    private val cameraLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->

            if (success) {
                cameraImageUri?.let { uri ->
                    recognizeText(uri, Db.SRC_CAMERA)
                }
            } else {
                toast("Camera capture cancelled")
            }
        }

    // Select an image from gallery
    private val galleryLauncher =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->

            if (uri != null) {
                recognizeText(uri, Db.SRC_GALLERY)
            }
        }

    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // If Android recreated the screen while the camera was open, get the photo Uri back
        cameraImageUri = savedInstanceState?.getParcelable<Uri>("camera_uri")
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putParcelable("camera_uri", cameraImageUri)
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {

        _binding = FragmentProductScanBinding.inflate(
            inflater,
            container,
            false
        )

        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }

        binding.btnAction.setOnClickListener {
            openCamera()
        }

        binding.btnScanCamera.setOnClickListener {
            openCamera()
        }

        binding.btnUpload.setOnClickListener {
            galleryLauncher.launch("image/*")
        }

        // ---- Editing and saving ----
        binding.btnEditProduct.setOnClickListener {
            if (binding.editProductSection.visibility == View.VISIBLE) {
                closeEditor()
            } else {
                openEditor()
            }
        }

        binding.btnAddIngredient.setOnClickListener {
            addIngredientRow("", requestFocus = true)
        }

        binding.btnApplyEdits.setOnClickListener {
            if (readEditorIntoState()) {
                closeEditor()
                refreshScanDisplay(
                    score = "Checking...",
                    fit = "Corrected by you",
                    summary = "Details corrected. Tap Save product to keep them."
                )
                updateSaveButtonText()
                runAnalysis()
            }
        }

        binding.btnSaveProduct.setOnClickListener {
            onSaveClicked()
        }

        // Sample buttons: real ingredient lists run through the REAL checker.
        // They are labelled "Sample" and are never saved.
        binding.sampleSerum.setOnClickListener {
            runSample(
                name = "GlowBoost Niacinamide 5% + Zinc",
                type = "Sample label (not saved)",
                ingredients = listOf("Water", "Niacinamide 5%", "Zinc PCA", "Panthenol", "Glycerin")
            )
        }

        binding.sampleScrub.setOnClickListener {
            runSample(
                name = "Apricot Walnut Facial Scrub",
                type = "Sample label (not saved)",
                ingredients = listOf(
                    "Water", "Juglans Regia (Walnut) Shell Powder", "Glycerin", "Parfum", "Linalool"
                )
            )
        }

        showIdleState()
    }

    // Nothing scanned yet: no analysis, so no result is shown
    private fun showIdleState() {

        binding.tvScore.text = "Not analysed yet"
        binding.tvFit.text = "Scan a label or pick a sample"
        binding.tvProductName.text = "No product scanned yet"
        binding.tvProductType.text = "Scan a label to begin"
        binding.tvSummary.text =
            "Scan a product label or try a sample. The ingredients are checked with the app's " +
                    "rules and the result appears here."
        binding.tvCaution.text = "Warnings and possible concerns will appear here after a scan."

        binding.tvIngredient1.visibility = View.GONE
        binding.tvIngredient2.visibility = View.GONE
        binding.tvIngredient3.visibility = View.GONE
        binding.ingredientContainer.visibility = View.GONE
    }

    // Sample product: analysed by the real checker, clearly marked as a sample
    private fun runSample(name: String, type: String, ingredients: List<String>) {

        clearScanState()

        binding.tvProductName.text = name
        binding.tvProductType.text = type

        binding.tvIngredient1.visibility = View.GONE
        binding.tvIngredient2.visibility = View.GONE
        binding.tvIngredient3.visibility = View.GONE
        displayAllIngredients(ingredients)

        val report = checker.analyze(listOf(ProductInput(name, ingredients)))

        showAnalysis(report, samplePrefix = true)
        binding.tvFit.text = "Sample label, not saved"
    }

    // Open camera
    private fun openCamera() {

        try {

            val imageFile = File.createTempFile(
                "product_label_",
                ".jpg",
                requireContext().cacheDir
            )

            cameraImageUri = FileProvider.getUriForFile(
                requireContext(),
                "${requireContext().packageName}.fileprovider",
                imageFile
            )

            cameraImageUri?.let { uri ->
                cameraLauncher.launch(uri)
            }

        } catch (exception: Exception) {

            toast("Unable to open camera: ${exception.message}")
        }
    }

    // =====================================================================
    // OCR
    // =====================================================================

    // Recognize text from selected or captured image
    private fun recognizeText(imageUri: Uri, source: String) {

        if (_binding == null) return

        // A new scan starts: forget the previous one
        clearScanState()
        scannedImageUri = imageUri
        scannedSource = source

        binding.tvScore.text = "Scanning..."
        binding.tvFit.text = "Reading product label"
        binding.tvProductName.text = "Please wait..."
        binding.tvProductType.text = "ML Kit Text Recognition"
        binding.tvSummary.text = "Extracting text from image..."

        try {

            val image = InputImage.fromFilePath(
                requireContext(),
                imageUri
            )

            textRecognizer.process(image)

                .addOnSuccessListener { visionText ->

                    if (_binding == null) return@addOnSuccessListener

                    val extractedText = visionText.text.trim()

                    if (extractedText.isEmpty()) {

                        showError(
                            "No text found. Try a clearer product label."
                        )

                    } else {

                        showOcrResult(extractedText)
                    }
                }

                .addOnFailureListener { exception ->

                    if (_binding == null) return@addOnFailureListener

                    showError(
                        "Text recognition failed: ${exception.localizedMessage}"
                    )
                }

        } catch (exception: Exception) {

            showError(
                "Unable to read image: ${exception.localizedMessage}"
            )
        }
    }

    // Display OCR result
    private fun showOcrResult(extractedText: String) {

        // LabelParser holds the name / ingredient extraction logic
        val result = LabelParser.parse(extractedText)

        scannedName = result.name.orEmpty()
        scannedIngredients.clear()
        scannedIngredients.addAll(result.ingredients)

        hasScan = true
        savedProductId = null

        val caution = when {
            result.ingredients.isEmpty() ->
                "Could not find an Ingredients section. " +
                        "Tap Edit scanned details to type the ingredients, or scan a clearer label."

            !result.headingFound ->
                "${result.ingredients.size} ingredients found, but no Ingredients heading was " +
                        "detected, so this list is a guess. Please check it with Edit scanned details."

            else ->
                "${result.ingredients.size} ingredients extracted. Checking them now..."
        }

        refreshScanDisplay(
            score = "Checking...",
            fit = "Reading the ingredient list",
            summary = "Product label scanned. Review the extracted ingredients below.",
            caution = caution
        )

        // Show the Edit and Save buttons now that we have a result
        binding.btnEditProduct.visibility = View.VISIBLE
        binding.btnEditProduct.text = "Edit scanned details"
        binding.btnSaveProduct.visibility = View.VISIBLE
        binding.btnSaveProduct.isEnabled = true
        updateSaveButtonText()

        toast("${result.ingredients.size} ingredients extracted")

        // Real compatibility analysis (the stored products are loaded from Room)
        runAnalysis()
    }

    // Redraw the result card from scannedName / scannedIngredients
    private fun refreshScanDisplay(
        score: String,
        fit: String,
        summary: String,
        caution: String? = null
    ) {

        binding.tvScore.text = score
        binding.tvFit.text = fit

        binding.tvProductName.text =
            scannedName.ifBlank { "Product name not detected" }

        binding.tvProductType.text = "Product information extracted"
        binding.tvSummary.text = summary

        // Hide the original three sample ingredient labels
        binding.tvIngredient1.visibility = View.GONE
        binding.tvIngredient2.visibility = View.GONE
        binding.tvIngredient3.visibility = View.GONE

        displayAllIngredients(scannedIngredients)

        binding.tvCaution.text = caution
            ?: if (scannedIngredients.isNotEmpty()) {
                "${scannedIngredients.size} ingredients. Checking them now..."
            } else {
                "No ingredients yet. Tap Edit scanned details to add them."
            }
    }

    // Display all ingredients dynamically
    private fun displayAllIngredients(ingredients: List<String>) {

        val container = binding.ingredientContainer

        // Remove previous ingredients
        container.removeAllViews()

        ingredients.forEachIndexed { index, ingredient ->

            val ingredientView = TextView(requireContext())

            ingredientView.text = "${index + 1}. $ingredient"
            ingredientView.textSize = 13f

            ingredientView.setTextColor(
                requireContext().getColor(R.color.dx_teal_dark)
            )

            ingredientView.setPadding(
                dp(12),
                dp(8),
                dp(12),
                dp(8)
            )

            ingredientView.setBackgroundResource(
                R.drawable.bg_dx_pill_mint
            )

            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )

            params.bottomMargin = dp(6)

            container.addView(ingredientView, params)
        }

        container.visibility =
            if (ingredients.isNotEmpty()) View.VISIBLE else View.GONE
    }

    // =====================================================================
    // Editing
    // =====================================================================

    // Open the editor and fill it with the current name and ingredients
    private fun openEditor() {

        binding.etEditProductName.setText(scannedName)
        binding.editIngredientsContainer.removeAllViews()

        if (scannedIngredients.isEmpty()) {
            addIngredientRow("")
        } else {
            scannedIngredients.forEach { addIngredientRow(it) }
        }

        binding.editProductSection.visibility = View.VISIBLE
        binding.btnEditProduct.text = "Close editor"
    }

    private fun closeEditor() {
        binding.editProductSection.visibility = View.GONE
        binding.btnEditProduct.text = "Edit scanned details"
    }

    // One editable row: text box + remove button
    private fun addIngredientRow(text: String, requestFocus: Boolean = false) {

        val container = binding.editIngredientsContainer

        val row = layoutInflater.inflate(
            R.layout.item_edit_ingredient,
            container,
            false
        )

        val editText = row.findViewById<EditText>(R.id.et_ingredient_row)
        editText.setText(text)

        row.findViewById<View>(R.id.btn_remove_ingredient).setOnClickListener {
            container.removeView(row)
        }

        container.addView(row)

        if (requestFocus) {
            editText.requestFocus()
        }
    }

    /**
     * Reads the name and ingredient rows from the editor into scannedName / scannedIngredients.
     * Returns false (and shows an error) if the name is empty.
     */
    private fun readEditorIntoState(): Boolean {

        val name = binding.etEditProductName.text.toString().trim()

        if (name.isBlank()) {
            binding.etEditProductName.error = "Enter a product name"
            binding.etEditProductName.requestFocus()
            return false
        }

        val ingredients = binding.editIngredientsContainer.children
            .map { it.findViewById<EditText>(R.id.et_ingredient_row).text.toString() }
            // A row like "Aqua, Glycerin" becomes two ingredients
            .flatMap { LabelParser.splitIngredients(it).asSequence() }
            .distinctBy { it.lowercase() }
            .toList()

        scannedName = name
        scannedIngredients.clear()
        scannedIngredients.addAll(ingredients)

        return true
    }

    // =====================================================================
    // Saving to Room
    // =====================================================================

    private fun onSaveClicked() {

        if (!hasScan || isSaving) return

        // If the editor is open, take the user's corrections first
        if (binding.editProductSection.visibility == View.VISIBLE) {
            if (!readEditorIntoState()) return
            closeEditor()
            refreshScanDisplay(
                score = "Checking...",
                fit = "Corrected by you",
                summary = "Details corrected. Saving..."
            )
            runAnalysis()
        }

        if (scannedName.isBlank()) {
            toast("Please enter a product name first")
            openEditor()
            return
        }

        if (scannedIngredients.isEmpty()) {
            toast("Please add at least one ingredient first")
            openEditor()
            return
        }

        val appContext = requireContext().applicationContext
        val name = scannedName
        val alreadySavedId = savedProductId

        isSaving = true
        binding.btnSaveProduct.isEnabled = false

        viewLifecycleOwner.lifecycleScope.launch {

            try {
                // Step 1: find the user and check for an existing product
                val lookup = withContext(Dispatchers.IO) {

                    val db = AppDatabase.getInstance(appContext)
                    val user = db.userDao().getCurrent()
                        ?: return@withContext null

                    val existing = if (alreadySavedId != null) {
                        // Saved earlier from this same scan: update that row, no question asked
                        db.productDao().getById(alreadySavedId)
                    } else {
                        null
                    }

                    val duplicate = if (existing == null) {
                        db.productDao().findByName(user.id, name)
                    } else {
                        null
                    }

                    Triple(user.id, existing, duplicate)
                }

                if (_binding == null) return@launch

                if (lookup == null) {
                    finishSaving()
                    toast("Please complete your profile first, then save the product")
                    return@launch
                }

                val (userId, existing, duplicate) = lookup

                if (duplicate != null) {
                    // Same name already saved: ask instead of creating a copy
                    askAboutDuplicate(appContext, userId, duplicate)
                } else {
                    persistAndReport(appContext, userId, existing)
                }

            } catch (exception: Exception) {
                finishSaving()
                if (_binding != null) {
                    toast("Could not save product: ${exception.localizedMessage}")
                }
            }
        }
    }

    private fun askAboutDuplicate(appContext: Context, userId: Long, duplicate: Product) {

        MaterialAlertDialogBuilder(requireContext())
            .setTitle("Already saved")
            .setMessage(
                "\"${duplicate.name}\" is already in your products. " +
                        "Update it with these details instead of adding a copy?"
            )
            .setPositiveButton("Update existing") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    persistAndReport(appContext, userId, duplicate)
                }
            }
            .setNegativeButton("Cancel") { _, _ ->
                finishSaving()
            }
            .setOnCancelListener {
                finishSaving()
            }
            .show()
    }

    // Writes to Room (insert or update) and shows the result
    private suspend fun persistAndReport(
        appContext: Context,
        userId: Long,
        existing: Product?
    ) {

        val name = scannedName
        val ingredientList = scannedIngredients.toList()
        val imageUri = scannedImageUri
        val source = scannedSource
        val knownImagePath = scannedImagePath

        try {

            // NonCancellable: leaving the screen must not stop a save half way
            val (id, imagePath) = withContext(Dispatchers.IO + NonCancellable) {

                val repository = ProductRepository.from(appContext)

                // Keep a permanent copy of the label photo (once per scan)
                val imagePath = knownImagePath
                    ?: imageUri?.let { ProductImageStore.saveCopy(appContext, it) }

                if (existing == null) {

                    // New product. The repository saves the product, the ingredient rows and the
                    // links between them in ONE transaction.
                    val newId = repository.saveProduct(
                        Product(
                            userId = userId,
                            name = name,
                            brand = "",
                            category = LabelParser.guessCategory(name),
                            ingredients = "",   // filled in by the repository
                            imagePath = imagePath,
                            source = source,
                            status = Db.SCANNED
                        ),
                        ingredientList
                    )

                    Pair(newId, imagePath)

                } else {

                    // Update only what the scan provides, keep everything else
                    // (category, tag, usage, status ...) exactly as it was.
                    // The ingredient links are replaced with the corrected list.
                    repository.saveProduct(
                        existing.copy(
                            name = name,
                            imagePath = imagePath ?: existing.imagePath
                        ),
                        ingredientList
                    )

                    // The old photo is no longer used: remove our copy of it
                    if (imagePath != null && existing.imagePath != imagePath) {
                        ProductImageStore.deleteIfOwned(appContext, existing.imagePath)
                    }

                    Pair(existing.id, imagePath ?: existing.imagePath)
                }
            }

            scannedImagePath = imagePath
            savedProductId = id
            isSaving = false

            if (_binding != null) {
                binding.btnSaveProduct.isEnabled = true
                updateSaveButtonText()
                binding.tvProductType.text = "Saved to My Products"

                // Saved: run the check again so it excludes this product's own copy
                runAnalysis()

                Snackbar.make(binding.root, "Product saved successfully", Snackbar.LENGTH_LONG)
                    .setAction("View") {
                        findNavController().navigate(R.id.productsFragment)
                    }
                    .show()
            } else {
                Toast.makeText(appContext, "Product saved successfully", Toast.LENGTH_SHORT).show()
            }

        } catch (exception: Exception) {

            isSaving = false
            if (_binding != null) {
                binding.btnSaveProduct.isEnabled = true
                toast("Could not save product: ${exception.localizedMessage}")
            }
        }
    }

    // =====================================================================
    // Compatibility analysis (real, uses the stored ingredients)
    // =====================================================================

    /**
     * Compares the CURRENT scan (including the user's corrections) with every product already
     * saved in Room, using the real ingredient lists, and shows the result in
     * tv_score / tv_fit / tv_summary / tv_caution.
     */
    private fun runAnalysis() {

        if (_binding == null || !hasScan) return

        val appContext = requireContext().applicationContext
        val name = scannedName.ifBlank { "Scanned product" }
        val ingredients = scannedIngredients.toList()
        val ownId = savedProductId

        // Nothing to analyse yet
        if (ingredients.isEmpty()) {
            showAnalysis(checker.analyze(listOf(ProductInput(name, emptyList())), focusIndex = 0))
            return
        }

        analysisJob?.cancel()

        binding.tvScore.text = "Checking..."
        binding.tvFit.text = "Comparing ingredients"

        analysisJob = viewLifecycleOwner.lifecycleScope.launch {

            val report: CompatibilityReport? = try {

                withContext(Dispatchers.IO) {

                    val db = AppDatabase.getInstance(appContext)
                    val user = db.userDao().getCurrent()

                    // Other saved products and their stored ingredients (leave this scan's own copy out)
                    val others = if (user != null) {
                        ProductRepository(db).getSavedProducts(user.id, excludeProductId = ownId)
                    } else {
                        emptyList()
                    }

                    val inputs = listOf(ProductInput(name, ingredients)) +
                            others.map { saved ->
                                ProductInput(saved.product.name, saved.ingredients.map { it.displayLabel })
                            }

                    val sensitivities = user?.sensitivities.orEmpty()
                        .split(",")
                        .map { it.trim() }
                        .filter { it.isNotBlank() }

                    checker.analyze(inputs, focusIndex = 0, sensitivities = sensitivities)
                }

            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (exception: Exception) {
                null
            }

            if (_binding == null) return@launch

            if (report == null) {
                binding.tvScore.text = "Check failed"
                binding.tvFit.text = "Could not read saved products"
                binding.tvSummary.text = "The ingredient check could not be completed."
            } else {
                showAnalysis(report)
            }
        }
    }

    // Puts a report into the four result views
    private fun showAnalysis(report: CompatibilityReport, samplePrefix: Boolean = false) {

        binding.tvScore.text =
            if (samplePrefix) "Sample: ${report.scoreText}" else report.scoreText
        binding.tvFit.text = report.fitText
        binding.tvSummary.text = report.summaryText
        binding.tvCaution.text = report.cautionText

        // Colour the status pill: peach for warnings, mint otherwise
        val warning = report.status == OverallStatus.KNOWN_INTERACTION ||
                report.status == OverallStatus.POSSIBLE_IRRITATION

        binding.tvScore.setBackgroundResource(
            if (warning) R.drawable.bg_dx_pill_peach else R.drawable.bg_dx_pill_mint
        )
        binding.tvScore.setTextColor(
            requireContext().getColor(if (warning) R.color.dx_coral_dark else R.color.dx_teal_dark)
        )
        binding.tvScore.setPadding(dp(10), dp(4), dp(10), dp(4))
    }

    private fun finishSaving() {
        isSaving = false
        if (_binding != null) {
            binding.btnSaveProduct.isEnabled = true
        }
    }

    private fun updateSaveButtonText() {
        binding.btnSaveProduct.text =
            if (savedProductId != null) "Update saved product" else "Save product"
    }

    // Forget the current scan and hide Edit / Save (used by new scans and the samples)
    private fun clearScanState() {

        analysisJob?.cancel()
        hasScan = false
        scannedName = ""
        scannedIngredients.clear()
        scannedImageUri = null
        scannedImagePath = null
        savedProductId = null
        isSaving = false

        if (_binding != null) {
            binding.btnEditProduct.visibility = View.GONE
            binding.btnSaveProduct.visibility = View.GONE
            binding.editProductSection.visibility = View.GONE
            binding.editIngredientsContainer.removeAllViews()
        }
    }

    // Convert dp into pixels
    private fun dp(value: Int): Int {
        return (value * resources.displayMetrics.density).toInt()
    }

    // Display error
    private fun showError(message: String) {

        clearScanState()

        binding.tvScore.text = "Scan unsuccessful"
        binding.tvFit.text = "Try another image"
        binding.tvProductName.text = "Unable to read label"
        binding.tvProductType.text = ""

        binding.tvSummary.text = message

        binding.ingredientContainer.visibility = View.GONE

        binding.tvIngredient1.visibility = View.VISIBLE
        binding.tvIngredient2.visibility = View.VISIBLE
        binding.tvIngredient3.visibility = View.VISIBLE

        binding.tvIngredient1.text = ""
        binding.tvIngredient2.text = ""
        binding.tvIngredient3.text = ""

        binding.tvCaution.text =
            "Use a clear, well-lit image with readable product text."

        toast(message)
    }

    private fun toast(message: String) {

        Toast.makeText(
            requireContext(),
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    override fun onDestroy() {
        super.onDestroy()
        textRecognizer.close()
    }
}
