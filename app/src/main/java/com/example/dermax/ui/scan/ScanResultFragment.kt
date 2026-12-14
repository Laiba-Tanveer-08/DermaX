package com.example.dermax.ui.scan

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentScanResultBinding
import com.example.dermax.ui.common.PastelMeshView
import com.example.dermax.ui.common.applyTopSystemBarInset

class ScanResultFragment : Fragment() {
    private var _binding: FragmentScanResultBinding? = null
    private val binding get() = _binding!!

    private val favorites = booleanArrayOf(false, false, false)

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentScanResultBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.meshBg.preset = PastelMeshView.Preset.RESULT
        binding.contentRoot.applyTopSystemBarInset(extraTopDp = 6)

        binding.btnBack.setOnClickListener {
            findNavController().navigateUp()
        }
        binding.btnRescan.setOnClickListener {
            findNavController().navigate(R.id.scanFragment)
        }
        binding.tvSeeAllProducts.setOnClickListener {
            findNavController().navigate(R.id.productsFragment)
        }
        binding.btnBuildRoutine.setOnClickListener {
            findNavController().navigate(R.id.routineFragment)
        }

        bindFavoriteToggle(binding.cardProduct1, binding.heartProduct1, 0)
        bindFavoriteToggle(binding.cardProduct2, binding.heartProduct2, 1)
        bindFavoriteToggle(binding.cardProduct3, binding.heartProduct3, 2)
    }

    private fun bindFavoriteToggle(card: View, heart: ImageView, index: Int) {
        card.setOnClickListener {
            favorites[index] = !favorites[index]
            heart.setImageResource(
                if (favorites[index]) R.drawable.ic_heart_filled else R.drawable.ic_heart_outline
            )
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
