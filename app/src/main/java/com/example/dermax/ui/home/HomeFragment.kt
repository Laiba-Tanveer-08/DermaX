package com.example.dermax.ui.home

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentHomeBinding
import com.example.dermax.ui.common.PastelMeshView
import com.example.dermax.ui.common.applyTopSystemBarInset

class HomeFragment : Fragment() {
    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        binding.meshBg.preset = PastelMeshView.Preset.HOME
        binding.contentRoot.applyTopSystemBarInset(extraTopDp = 6)

        binding.btnStartAnalysis.setOnClickListener {
            findNavController().navigate(R.id.scanFragment)
        }
        binding.tileRoutine.setOnClickListener {
            findNavController().navigate(R.id.routineFragment)
        }
        binding.tileProducts.setOnClickListener {
            findNavController().navigate(R.id.productsFragment)
        }
        binding.tileTips.setOnClickListener {
            findNavController().navigate(R.id.assistantFragment)
        }
        binding.tileProfile.setOnClickListener {
            findNavController().navigate(R.id.profileSetupFragment)
        }
        binding.tvSeeAllQuick.setOnClickListener {
            findNavController().navigate(R.id.ingredientsFragment)
        }
        binding.btnNotifications.setOnClickListener {
            Toast.makeText(requireContext(), "No new skin alerts today", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
