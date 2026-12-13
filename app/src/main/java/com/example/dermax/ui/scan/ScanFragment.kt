package com.example.dermax.ui.scan

import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentScanBinding
import com.example.dermax.ui.common.PastelMeshView
import com.example.dermax.ui.common.applyBottomSystemBarInset
import com.example.dermax.ui.common.applyTopSystemBarInset

class ScanFragment : Fragment() {
    private var _binding: FragmentScanBinding? = null
    private val binding get() = _binding!!

    private val handler = Handler(Looper.getMainLooper())
    private val animators = mutableListOf<ObjectAnimator>()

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

        binding.meshBg.preset = PastelMeshView.Preset.SCAN
        binding.contentRoot.applyTopSystemBarInset(extraTopDp = 6)
        binding.contentRoot.applyBottomSystemBarInset(extraBottomDp = 16)

        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }
        binding.btnHistory.setOnClickListener {
            findNavController().navigate(R.id.progressFragment)
        }
        binding.btnPleaseWait.setOnClickListener {
            navigateToResult()
        }

        startSpinning(binding.statusOiliness)
        startSpinning(binding.statusHydration)
        startSpinning(binding.statusTexture)

        scheduleAnalysisSteps()
    }

    private fun startSpinning(view: ImageView) {
        val animator = ObjectAnimator.ofFloat(view, View.ROTATION, 0f, 360f).apply {
            duration = 1200L
            repeatCount = ValueAnimator.INFINITE
            interpolator = LinearInterpolator()
            start()
        }
        animators.add(animator)
    }

    private fun markCompleted(view: ImageView) {
        view.animate().cancel()
        view.rotation = 0f
        view.setBackgroundResource(R.drawable.bg_circle_teal)
        val pad = (5 * resources.displayMetrics.density).toInt()
        view.setPadding(pad, pad, pad, pad)
        view.setImageResource(R.drawable.ic_check_white)
    }

    private fun scheduleAnalysisSteps() {
        handler.postDelayed({
            if (_binding != null) markCompleted(binding.statusOiliness)
        }, 1200L)
        handler.postDelayed({
            if (_binding != null) markCompleted(binding.statusHydration)
        }, 2100L)
        handler.postDelayed({
            if (_binding != null) {
                markCompleted(binding.statusTexture)
                binding.tvPleaseWait.text = "View Results \u2192"
            }
        }, 3000L)
        handler.postDelayed({
            navigateToResult()
        }, 3800L)
    }

    private fun navigateToResult() {
        if (!isAdded) return
        val nav = findNavController()
        if (nav.currentDestination?.id == R.id.scanFragment) {
            nav.navigate(R.id.scanResultFragment)
        }
    }

    override fun onDestroyView() {
        handler.removeCallbacksAndMessages(null)
        animators.forEach { it.cancel() }
        animators.clear()
        _binding = null
        super.onDestroyView()
    }
}
