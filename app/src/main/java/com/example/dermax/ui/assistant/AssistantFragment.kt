package com.example.dermax.ui.assistant

import android.os.Bundle
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.BuildConfig
import com.example.dermax.R
import com.example.dermax.ai.AssistantChat
import com.example.dermax.ai.LlmService
import com.example.dermax.data.AppDatabase
import com.example.dermax.databinding.FragmentAssistantBinding
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class AssistantFragment : Fragment() {
    private var _binding: FragmentAssistantBinding? = null
    private val binding get() = _binding!!

    private lateinit var chat: AssistantChat
    private var waiting = false

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    // Adds one chat bubble. User bubbles are on the right, assistant bubbles on the left.
    private fun addBubble(message: String, fromUser: Boolean): TextView {
        val bubble = TextView(requireContext()).apply {
            text = message
            setTextAppearance(R.style.Text_DermaX_Body)
            setBackgroundResource(if (fromUser) R.drawable.bg_dx_box_mint else R.drawable.bg_dx_row)
            setPadding(dp(12), dp(12), dp(12), dp(12))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = if (fromUser) Gravity.END else Gravity.START
                topMargin = dp(12)
                if (fromUser) marginStart = dp(48) else marginEnd = dp(48)
            }
        }
        binding.chatContainer.addView(bubble)
        scrollToBottom()
        return bubble
    }

    private fun scrollToBottom() {
        binding.scroll.post { _binding?.scroll?.fullScroll(View.FOCUS_DOWN) }
    }

    private fun setWaiting(value: Boolean) {
        waiting = value
        binding.btnSend.isEnabled = !value
        binding.btnSend.alpha = if (value) 0.5f else 1f
    }

    // Shows the question, asks the AI, then shows the answer in the same place.
    private fun send(message: String) {
        val question = message.trim()
        if (question.isEmpty() || waiting) return

        setWaiting(true)
        addBubble(question, fromUser = true)
        binding.etMessage.text.clear()
        val answerBubble = addBubble("Thinking...", fromUser = false)

        viewLifecycleOwner.lifecycleScope.launch {
            val result = chat.ask(question)
            if (_binding == null) return@launch // screen was closed while waiting
            answerBubble.text = when (result) {
                is LlmService.Result.Success -> result.text
                is LlmService.Result.Failure -> result.message
            }
            setWaiting(false)
            scrollToBottom()
        }
    }

    // Shows the earlier conversation when the screen opens.
    private fun showGreeting() {
        val appContext = requireContext().applicationContext

        viewLifecycleOwner.lifecycleScope.launch {
            val user = withContext(Dispatchers.IO) {
                AppDatabase.getInstance(appContext).userDao().getCurrent()
            }
            if (_binding == null) return@launch

            val first = user?.name?.trim()?.split(" ")?.firstOrNull().orEmpty()
            val hello = if (first.isEmpty()) "Hi!" else "Hi $first!"

            val start = user?.routineStartDate
                ?.takeIf { it.isNotBlank() }
                ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            val day = start?.let { ChronoUnit.DAYS.between(it, LocalDate.now()) + 1 }

            binding.tvGreeting.text = if (day != null && day >= 1) {
                "$hello It\u2019s day $day of your routine. How is your skin feeling?"
            } else {
                "$hello How is your skin feeling today? Ask me anything about your routine or products."
            }
        }
    }

    private fun showHistory() {
        viewLifecycleOwner.lifecycleScope.launch {
            val old = chat.loadHistory()
            if (_binding == null) return@launch
            old.forEach {
                addBubble(it.message, fromUser = true)
                addBubble(it.response, fromUser = false)
            }
        }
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

        waiting = false
        chat = AssistantChat(
            AppDatabase.getInstance(requireContext().applicationContext),
            LlmService(BuildConfig.GROQ_API_KEY, BuildConfig.GROQ_MODEL)
        )

        binding.replyCalm.setOnClickListener { send(binding.replyCalm.text.toString()) }
        binding.replyTingling.setOnClickListener { send(binding.replyTingling.text.toString()) }
        binding.btnSend.setOnClickListener { send(binding.etMessage.text.toString()) }

        showGreeting()
        showHistory()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}