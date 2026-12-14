package com.example.dermax.ui.assistant

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.databinding.FragmentAssistantBinding

class AssistantFragment : Fragment() {
    private var _binding: FragmentAssistantBinding? = null
    private val binding get() = _binding!!

    // Shows the user's message on screen. The AI reply will be added later.
    private fun addMessage(message: String) {
        val bubble = TextView(requireContext()).apply {
            text = message
            setTextAppearance(R.style.Text_DermaX_Body)
            setBackgroundResource(R.drawable.bg_dx_box_mint)
            val pad = (12 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad, pad, pad)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = Gravity.END
                topMargin = pad
            }
        }
        binding.chatContainer.addView(bubble)
        binding.scroll.post { binding.scroll.fullScroll(View.FOCUS_DOWN) }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAssistantBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnAction.setOnClickListener { findNavController().navigate(R.id.rescanFragment) }
        binding.btnRescan.setOnClickListener { findNavController().navigate(R.id.rescanFragment) }
        binding.replySchedule.setOnClickListener { findNavController().navigate(R.id.rescanFragment) }

        binding.replyCalm.setOnClickListener { addMessage(binding.replyCalm.text.toString()) }
        binding.replyTingling.setOnClickListener { addMessage(binding.replyTingling.text.toString()) }
        binding.btnSend.setOnClickListener {
            val message = binding.etMessage.text.toString().trim()
            if (message.isNotEmpty()) {
                addMessage(message)
                binding.etMessage.text.clear()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
