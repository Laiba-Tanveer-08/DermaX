package com.example.dermax.ui.scan

import android.animation.ObjectAnimator
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.animation.ValueAnimator
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.TooltipCompat
import androidx.core.os.bundleOf
import androidx.fragment.app.Fragment
import androidx.fragment.app.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.data.repository.SkinAnalysisRepository
import com.example.dermax.databinding.FragmentScanBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Scan screen (entry point of the skin scan).
 *
 * It no longer makes up numbers. The photo goes to [SkinAnalysisViewModel], which runs the REAL
 * pipeline (ML Kit face detection -> skin mask -> pixel measurements) and saves the result.
 *
 *   photo (camera or gallery) -> viewModel.analyze() -> state:
 *       Analyzing -> spinner
 *       Rejected  -> red message with the reason (no face, too dark, blurry ...)
 *       Saved(id) -> open the result screen for that exact scan
 */
class ScanFragment : Fragment() {
    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!

    private val viewModel: SkinAnalysisViewModel by viewModels()

    // Scanning visuals (moving line + changing status text) while the analysis runs
    private var scanAnimator: ObjectAnimator? = null
    private var statusJob: Job? = null
    private val statusSteps = listOf(
        "Detecting your face...",
        "Mapping the skin area...",
        "Looking for spots and redness...",
        "Measuring tone and texture...",
        "Preparing your report..."
    )

    // Runs after the user picks an image. "uri" is null if the user cancelled.
    private val pickPhoto =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            uri?.let { startScan(it, SkinAnalysisRepository.SOURCE_GALLERY) }
        }

    // Opens our own camera screen (it has a back button and tooltips).
    private fun openCamera() {
        findNavController().navigate(R.id.action_scan_to_camera)
    }

    /** Shows the photo in the preview box, then hands it to the analysis. */
    private fun startScan(uri: Uri, source: String) {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val preview = withContext(Dispatchers.IO) { runCatching { loadPreview(appContext, uri) }.getOrNull() }
            if (_binding == null) return@launch
            if (preview != null) binding.imgPreview.setImageBitmap(preview)
            viewModel.analyze(uri, source)
        }
    }

    // A smaller copy, only for showing on screen. The analysis loads its own copy.
    private fun loadPreview(context: android.content.Context, uri: Uri): Bitmap? {
        val resolver = context.contentResolver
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

    // ---- screen state ----

    private fun render(state: SkinAnalysisViewModel.UiState) {
        when (state) {
            is SkinAnalysisViewModel.UiState.Idle -> {
                showAnalyzing(false)
                showMessage(null)
            }
            is SkinAnalysisViewModel.UiState.Analyzing -> {
                showAnalyzing(true)
                showMessage(null)
            }
            is SkinAnalysisViewModel.UiState.Rejected -> {
                showAnalyzing(false)
                showMessage(state.message)
            }
            is SkinAnalysisViewModel.UiState.Saved -> {
                // Reset first: this screen stays in the back stack, and a leftover "Saved" state
                // would open the result again when the user comes back.
                viewModel.reset()
                if (findNavController().currentDestination?.id == R.id.scanFragment) {
                    findNavController().navigate(
                        R.id.action_scan_to_result,
                        bundleOf(ScanResultFragment.ARG_SCAN_ID to state.scanId)
                    )
                }
            }
        }
    }

    private fun showAnalyzing(analyzing: Boolean) {
        binding.layoutAnalyzing.visibility = if (analyzing) View.VISIBLE else View.GONE
        binding.layoutActions.visibility = if (analyzing) View.GONE else View.VISIBLE
        if (analyzing) startScanVisuals() else stopScanVisuals()
    }

    /** A bright line sweeps up and down over the photo, and the status text changes step by step. */
    private fun startScanVisuals() {
        if (scanAnimator?.isRunning == true) return
        binding.scanTint.visibility = View.VISIBLE
        binding.scanLine.visibility = View.VISIBLE
        binding.scanFrame.post {
            if (_binding == null) return@post
            val distance = (binding.scanFrame.height - binding.scanLine.height).toFloat()
            scanAnimator = ObjectAnimator.ofFloat(binding.scanLine, View.TRANSLATION_Y, 0f, distance).apply {
                duration = 1400L
                repeatCount = ValueAnimator.INFINITE
                repeatMode = ValueAnimator.REVERSE
                interpolator = LinearInterpolator()
                start()
            }
        }
        statusJob?.cancel()
        statusJob = viewLifecycleOwner.lifecycleScope.launch {
            var i = 0
            while (true) {
                binding.tvAnalyzingStatus.text = statusSteps[minOf(i, statusSteps.lastIndex)]
                i++
                delay(650L)
            }
        }
    }

    private fun stopScanVisuals() {
        scanAnimator?.cancel()
        scanAnimator = null
        statusJob?.cancel()
        statusJob = null
        _binding?.let {
            it.scanTint.visibility = View.GONE
            it.scanLine.visibility = View.GONE
            it.scanLine.translationY = 0f
        }
    }

    private fun showMessage(text: String?) {
        binding.tvMessage.text = text.orEmpty()
        binding.tvMessage.visibility = if (text.isNullOrBlank()) View.GONE else View.VISIBLE
    }

    private fun openLastScan() {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val repo = SkinAnalysisRepository(appContext)
            val user = repo.currentUser()
            val latest = user?.let { repo.latestReal(it.id) }
            if (_binding == null) return@launch
            if (latest == null) {
                Toast.makeText(appContext, "No saved scan yet. Take your first scan.", Toast.LENGTH_SHORT).show()
            } else {
                findNavController().navigate(
                    R.id.action_scan_to_result,
                    bundleOf(ScanResultFragment.ARG_SCAN_ID to latest.id)
                )
            }
        }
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

        // The camera screen sends the photo back through the navigation back stack.
        val savedState = findNavController().currentBackStackEntry?.savedStateHandle
        savedState?.getLiveData<String>(CameraFragment.RESULT_PHOTO_URI)
            ?.observe(viewLifecycleOwner) { uriString ->
                savedState.remove<String>(CameraFragment.RESULT_PHOTO_URI)
                if (uriString != null) startScan(Uri.parse(uriString), SkinAnalysisRepository.SOURCE_CAMERA)
            }

        // Follow the analysis state (spinner / error message / open result).
        viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect { render(it) }
            }
        }

        // Top-right button: clear the message and the photo, start over.
        binding.btnAction.setOnClickListener {
            viewModel.reset()
            binding.imgPreview.setImageResource(R.drawable.ill_scan_face)
        }
        binding.btnCapture.setOnClickListener { openCamera() }
        binding.btnUpload.setOnClickListener { pickPhoto.launch("image/*") }
        binding.btnLastResult.setOnClickListener { openLastScan() }

        // Tooltips (long-press to see them)
        TooltipCompat.setTooltipText(binding.btnCapture, "Take a photo of your face in good, even light")
        TooltipCompat.setTooltipText(binding.btnUpload, "Pick an existing face photo from your gallery")
        TooltipCompat.setTooltipText(binding.btnAction, "Clear this photo and start over")
        TooltipCompat.setTooltipText(binding.btnLastResult, "Open your most recent saved scan")
    }

    override fun onDestroyView() {
        stopScanVisuals()
        super.onDestroyView()
        _binding = null
    }
}
