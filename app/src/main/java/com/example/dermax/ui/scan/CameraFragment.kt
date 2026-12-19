package com.example.dermax.ui.scan

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.widget.TooltipCompat
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentCameraBinding
import java.io.File

/**
 * In-app camera for the face scan.
 *
 * Unlike the phone's own camera app, this screen always has a Back button, a
 * switch-camera button and tooltips, so the user can never get stuck.
 * The photo is handed back to ScanFragment through the navigation back stack
 * (see [RESULT_PHOTO_URI]).
 */
class CameraFragment : Fragment() {
    private var _binding: FragmentCameraBinding? = null
    private val binding get() = _binding!!

    private var imageCapture: ImageCapture? = null
    private var lensFacing = CameraSelector.LENS_FACING_FRONT // selfie camera first
    private var askedOnce = false
    private var cameraRequested = false // true once startCamera() was called for this view

    private val requestPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            if (_binding == null) return@registerForActivityResult
            if (granted) {
                showPermissionPanel(false)
                startCamera()
            } else {
                // If the system will not ask again, the only way is the app settings page.
                val canAskAgain = shouldShowRequestPermissionRationale(Manifest.permission.CAMERA)
                showPermissionPanel(true, showSettings = !canAskAgain)
            }
        }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCameraBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnGoBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnFlip.setOnClickListener { flipCamera() }
        binding.btnShutter.setOnClickListener { takePhoto() }
        binding.btnAllow.setOnClickListener { requestPermission.launch(Manifest.permission.CAMERA) }
        binding.btnSettings.setOnClickListener {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.fromParts("package", requireContext().packageName, null)
                }
            )
        }

        // Tooltips (long-press to see them)
        TooltipCompat.setTooltipText(binding.btnBack, getString(R.string.cam_tip_back))
        TooltipCompat.setTooltipText(binding.btnFlip, getString(R.string.cam_tip_flip))
        TooltipCompat.setTooltipText(binding.btnShutter, getString(R.string.cam_tip_shutter))

        ensureCameraPermission()
    }

    override fun onResume() {
        super.onResume()
        // The user may have granted the permission from the settings page.
        if (_binding != null && hasCameraPermission() && !cameraRequested) {
            showPermissionPanel(false)
            startCamera()
        }
    }

    private fun hasCameraPermission() =
        ContextCompat.checkSelfPermission(requireContext(), Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED

    private fun ensureCameraPermission() {
        if (hasCameraPermission()) {
            startCamera()
        } else if (!askedOnce) {
            askedOnce = true
            requestPermission.launch(Manifest.permission.CAMERA)
        } else {
            showPermissionPanel(true)
        }
    }

    private fun showPermissionPanel(show: Boolean, showSettings: Boolean = false) {
        binding.layoutPermission.visibility = if (show) View.VISIBLE else View.GONE
        binding.btnSettings.visibility = if (show && showSettings) View.VISIBLE else View.GONE
        binding.btnAllow.visibility = if (show && showSettings) View.GONE else View.VISIBLE
        binding.btnShutter.isEnabled = !show
        binding.btnFlip.isEnabled = !show
    }

    private fun startCamera() {
        cameraRequested = true
        val context = requireContext()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            if (_binding == null) return@addListener
            val provider = runCatching { providerFuture.get() }.getOrNull()
            if (provider == null) {
                cameraRequested = false
                toast(R.string.cam_error_start)
                return@addListener
            }

            // Use the other camera if this phone has no camera facing the chosen way.
            if (!provider.has(lensFacing)) {
                lensFacing = otherLens(lensFacing)
            }
            binding.btnFlip.alpha = if (
                provider.has(CameraSelector.LENS_FACING_FRONT) &&
                provider.has(CameraSelector.LENS_FACING_BACK)
            ) 1f else 0.4f

            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(binding.preview.surfaceProvider)
            }
            val capture = ImageCapture.Builder()
                .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
                .build()

            try {
                provider.unbindAll()
                provider.bindToLifecycle(viewLifecycleOwner, selector(lensFacing), preview, capture)
                imageCapture = capture
            } catch (e: Exception) {
                imageCapture = null
                cameraRequested = false
                toast(R.string.cam_error_start)
            }
        }, ContextCompat.getMainExecutor(context))
    }

    private fun flipCamera() {
        if (binding.btnFlip.alpha < 1f) return // phone has only one camera
        lensFacing = otherLens(lensFacing)
        startCamera()
    }

    private fun takePhoto() {
        val capture = imageCapture ?: return
        val context = requireContext()
        binding.btnShutter.isEnabled = false // avoid double taps

        val file = File(context.cacheDir, "face_scan.jpg")
        val options = ImageCapture.OutputFileOptions.Builder(file).build()
        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(context),
            object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(output: ImageCapture.OutputFileResults) {
                    if (_binding == null) return
                    val uri = FileProvider.getUriForFile(
                        context, "${context.packageName}.fileprovider", file
                    )
                    val nav = findNavController()
                    nav.previousBackStackEntry?.savedStateHandle?.set(RESULT_PHOTO_URI, uri.toString())
                    nav.navigateUp()
                }

                override fun onError(exception: ImageCaptureException) {
                    if (_binding == null) return
                    binding.btnShutter.isEnabled = true
                    toast(R.string.cam_error_capture)
                }
            }
        )
    }

    private fun ProcessCameraProvider.has(facing: Int) =
        runCatching { hasCamera(selector(facing)) }.getOrDefault(false)

    private fun selector(facing: Int) = CameraSelector.Builder().requireLensFacing(facing).build()

    private fun otherLens(facing: Int) =
        if (facing == CameraSelector.LENS_FACING_FRONT) CameraSelector.LENS_FACING_BACK
        else CameraSelector.LENS_FACING_FRONT

    private fun toast(message: Int) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        imageCapture = null
        cameraRequested = false
        _binding = null
    }

    companion object {
        /** Key used to send the photo's Uri (as a String) back to ScanFragment. */
        const val RESULT_PHOTO_URI = "camera_photo_uri"
    }
}