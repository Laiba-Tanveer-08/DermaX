package com.example.dermax.ui.scan

import android.content.ActivityNotFoundException
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.TooltipCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.SkinAnalyzer
import com.example.dermax.data.AppDatabase
import com.example.dermax.databinding.FragmentScanBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ScanFragment : Fragment() {
    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!

    private val analyzer = SkinAnalyzer()
    private var analysisJob: Job? = null
    private var photoUri: Uri? = null

    // Runs after the camera app closes. "saved" is false if the user cancelled.
    private val takePhoto =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
            if (saved) photoUri?.let { showPhoto(it) }
        }

    // Runs after the user picks an image. "uri" is null if the user cancelled.
    private val pickPhoto =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            uri?.let { showPhoto(it) }
        }

    private fun openCamera() {
        val context = requireContext()
        val file = File(context.cacheDir, "face_scan.jpg")
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        photoUri = uri
        try {
            takePhoto.launch(uri)
        } catch (e: ActivityNotFoundException) {
            Toast.makeText(context, "No camera app found", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showPhoto(uri: Uri) {
        val bitmap = runCatching { loadPhoto(uri) }.getOrNull()
        if (bitmap == null) {
            Toast.makeText(requireContext(), "Could not open the photo", Toast.LENGTH_SHORT).show()
            return
        }
        binding.imgPreview.setImageBitmap(bitmap)
        startAnalysis(uri)
    }

    // Loads a smaller copy of the photo so large pictures do not crash the app.
    private fun loadPhoto(uri: Uri): Bitmap? {
        val resolver = requireContext().contentResolver
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
                val largestSide = maxOf(info.size.width, info.size.height)
                decoder.setTargetSampleSize(maxOf(1, largestSide / 1200))
            }
        } else {
            val options = BitmapFactory.Options().apply { inSampleSize = 4 }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        }
    }

    // Copies the photo into the app's own storage so it is still there later (Progress screen).
    private fun copyPhoto(context: Context, uri: Uri): String? = runCatching {
        val folder = File(context.filesDir, "scans").apply { mkdirs() }
        val file = File(folder, "scan_${System.currentTimeMillis()}.jpg")
        context.contentResolver.openInputStream(uri)?.use { input ->
            file.outputStream().use { output -> input.copyTo(output) }
        }
        file.absolutePath
    }.getOrNull()

    // Analyzes the photo (sample analysis), saves the scan, then opens the result.
    private fun startAnalysis(uri: Uri) {
        showAnalyzing(true)
        val appContext = requireContext().applicationContext

        analysisJob = viewLifecycleOwner.lifecycleScope.launch {
            val saved = withContext(Dispatchers.IO) {
                val db = AppDatabase.getInstance(appContext)
                val user = db.userDao().getCurrent() ?: return@withContext false
                val scanDao = db.skinScanDao()

                val previous = scanDao.getLatest(user.id)
                val imagePath = copyPhoto(appContext, uri)
                val today = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

                val scan = analyzer.analyze(user, previous, imagePath, today, System.currentTimeMillis())
                scanDao.insert(scan)
                true
            }

            delay(1500L) // short pause so the "analyzing" animation is visible
            if (_binding == null) return@launch

            if (saved) {
                findNavController().navigate(R.id.action_scan_to_result)
            } else {
                Toast.makeText(appContext, "Please set up your profile first", Toast.LENGTH_SHORT).show()
                showAnalyzing(false)
            }
        }
    }

    private fun showAnalyzing(analyzing: Boolean) {
        if (!analyzing) analysisJob?.cancel()
        binding.layoutAnalyzing.visibility = if (analyzing) View.VISIBLE else View.GONE
        binding.layoutActions.visibility = if (analyzing) View.GONE else View.VISIBLE
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }

        binding.btnAction.setOnClickListener { showAnalyzing(false) }
        binding.btnCapture.setOnClickListener { openCamera() }
        binding.btnUpload.setOnClickListener { pickPhoto.launch("image/*") }

        // Tooltips (long-press to see them)
        TooltipCompat.setTooltipText(binding.btnCapture, "Take a photo of your face in good, even light")
        TooltipCompat.setTooltipText(binding.btnUpload, "Pick an existing face photo from your gallery")
        TooltipCompat.setTooltipText(binding.btnAction, "Cancel the analysis and go back")
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}