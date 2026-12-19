package com.example.dermax.ui.products

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.DialogAddProductBinding
import com.example.dermax.databinding.FragmentProductsBinding
import com.google.android.material.bottomsheet.BottomSheetDialog

class ProductsFragment : Fragment() {
    private var _binding: FragmentProductsBinding? = null
    private val binding get() = _binding!!

    private fun showAddDialog() {
        val dialog = BottomSheetDialog(requireContext())
        val form = DialogAddProductBinding.inflate(layoutInflater)
        form.btnAdd.setOnClickListener {
            // Saving to the database will be added later.
            toast("Saving will be added later")
            dialog.dismiss()
        }
        dialog.setContentView(form.root)
        dialog.show()
    }

    private fun toast(message: String) {
        Toast.makeText(requireContext(), message, Toast.LENGTH_SHORT).show()
    }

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
        binding.btnBuildRoutine.setOnClickListener { findNavController().navigate(R.id.routineFragment) }
        binding.btnCamera.setOnClickListener { findNavController().navigate(R.id.productScanFragment) }
        binding.btnGallery.setOnClickListener { toast("Gallery upload will be added later") }

        binding.btnAction.setOnClickListener { showAddDialog() }
        binding.btnManual.setOnClickListener { showAddDialog() }

        val rows = listOf(
            binding.itemProduct1 to binding.btnDelete1,
            binding.itemProduct2 to binding.btnDelete2,
            binding.itemProduct3 to binding.btnDelete3
        )
        fun updateCount() {
            binding.tvItemCount.text = "${rows.count { it.first.visibility == View.VISIBLE }} items"
        }
        rows.forEach { (row, delete) ->
            delete.setOnClickListener {
                row.visibility = View.GONE
                updateCount()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
