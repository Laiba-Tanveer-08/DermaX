package com.example.dermax.ui.scan

import android.content.ActivityNotFoundException
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentScanBinding
import java.io.File

class ScanFragment : Fragment() {
    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!

    private val handler = Handler(Looper.getMainLooper())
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
        startDemoAnalysis()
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

    // Demo only: waits, then opens the sample result. Camera and AI come later.
    private val openResult = Runnable {
        findNavController().navigate(R.id.action_scan_to_result)
    }

    private fun startDemoAnalysis() {
        showAnalyzing(true)
        handler.postDelayed(openResult, 2500L)
    }

    private fun showAnalyzing(analyzing: Boolean) {
        handler.removeCallbacks(openResult)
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
    }

    override fun onDestroyView() {
        super.onDestroyView()
        handler.removeCallbacks(openResult)
        _binding = null
    }
}
