package com.example.dermax.ui.routine

import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import android.os.Build
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CompoundButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.navigation.fragment.findNavController
import com.example.dermax.R
import com.example.dermax.ai.RoutineSchedule
import com.example.dermax.data.Db
import com.example.dermax.data.entity.Reminder
import com.example.dermax.data.repository.RoutineTracker
import com.example.dermax.databinding.FragmentWeeklyPlanBinding
import com.example.dermax.databinding.ItemScheduleDayBinding
import com.example.dermax.notify.ReminderReceiver
import com.example.dermax.notify.ReminderScheduler
import com.example.dermax.ui.common.tip
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * The checklist for any day of the week, built from the real routine (the same steps as the Routine
 * screen and Home). Ticks are saved per day. The bottom card sets the real daily reminders.
 */
class WeeklyPlanFragment : Fragment() {
    private var _binding: FragmentWeeklyPlanBinding? = null
    private val binding get() = _binding!!

    private var selectedDate: LocalDate = LocalDate.now()
    private var rows: TodayStepRows? = null
    private var loadJob: Job? = null

    // Reminders, by period (Db.MORNING / Db.NIGHT)
    private val reminders = mutableMapOf<String, Reminder>()
    private var pendingType: String? = null
    private var settingSwitches = false

    // Android 13+ must ask before the app may show notifications
    private val askNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            val type = pendingType ?: return@registerForActivityResult
            pendingType = null
            if (granted) {
                saveReminder(type) { it.copy(enabled = true) }
                askExactAlarmAccess()   // same prompt as the normal path: otherwise the alarm can arrive late
            } else {
                showReminders()   // puts the switch back to off
                showNotificationsOffDialog()
            }
        }

    // Android stops showing the permission pop-up after it was denied, so send the user to the settings page.
    private fun showNotificationsOffDialog() {
        val ctx = context ?: return
        AlertDialog.Builder(ctx)
            .setTitle("Notifications are off")
            .setMessage("Allow notifications for DermaX in your phone settings to get routine reminders.")
            .setPositiveButton("Open settings") { _, _ ->
                val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                runCatching { startActivity(intent) }
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun changeWeek(weeks: Long) {
        selectedDate = selectedDate.plusWeeks(weeks)
        renderWeek()
        loadDay()
    }

    private fun renderWeek() {
        binding.tvMonthYear.text =
            selectedDate.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.ENGLISH))
        binding.weekStripContainer.removeAllViews()

        val monday = selectedDate.with(DayOfWeek.MONDAY)
        for (i in 0L..6L) {
            val date = monday.plusDays(i)
            val day = ItemScheduleDayBinding.inflate(layoutInflater, binding.weekStripContainer, false)
            day.tvDayName.text = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
            day.tvDayNum.text = date.dayOfMonth.toString()
            day.root.isSelected = date == selectedDate
            day.root.setOnClickListener {
                selectedDate = date
                renderWeek()
                loadDay()
            }
            binding.weekStripContainer.addView(day.root)
        }
    }

    // ---- The checklist ----

    private fun loadDay() {
        loadJob?.cancel()
        val appContext = requireContext().applicationContext
        val date = selectedDate
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            val plan = withContext(Dispatchers.IO) { RoutineTracker.planFor(appContext, date) }
            val b = _binding ?: return@launch
            if (date != selectedDate) return@launch   // the user already picked another day

            val user = plan.user
            val canTick = !date.isAfter(LocalDate.now())
            val shown = TodayStepRows(this@WeeklyPlanFragment, user?.id ?: 0L, date, canTick) { updateCounts() }
            rows = shown
            if (user != null) {
                shown.show(b.listMorning, plan.morning, night = false)
                shown.show(b.listNight, plan.night, night = true)
            } else {
                b.listMorning.removeAllViews()
                b.listNight.removeAllViews()
            }
            b.tvLabelMorning.visibility = if (plan.morning.isEmpty()) View.GONE else View.VISIBLE
            b.tvLabelNight.visibility = if (plan.night.isEmpty()) View.GONE else View.VISIBLE

            val note = when {
                user == null -> "Finish your profile to get a routine."
                plan.isEmpty -> "No routine steps are planned for this day."
                !canTick -> "This day is in the future. You can tick its steps on the day."
                else -> null
            }
            val stepCount = plan.morning.size + plan.night.size
            b.tvPlanChip.text = if (user == null) "—" else if (stepCount == 1) "1 step" else "$stepCount steps"
            b.tvPlanNote.text = note.orEmpty()
            b.tvPlanNote.visibility = if (note == null) View.GONE else View.VISIBLE
            updateCounts()
        }
    }

    private fun updateCounts() {
        val b = _binding ?: return
        val all = rows?.rows.orEmpty()
        val morning = all.filter { !it.night }
        val night = all.filter { it.night }
        val done = all.count { it.step.completed }
        b.tvMorningCount.text = "${morning.count { it.step.completed }}/${morning.size}"
        b.tvNightCount.text = "${night.count { it.step.completed }}/${night.size}"
        b.tvCompletedCount.text = "$done/${all.size} Completed"
        b.progressDaily.progress = if (all.isEmpty()) 0 else done * 100 / all.size
    }

    // ---- Reminders ----

    private fun loadReminders() {
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val list = withContext(Dispatchers.IO) {
                val user = com.example.dermax.data.AppDatabase.getInstance(appContext).userDao().getCurrent()
                if (user == null) emptyList<Reminder>() else ReminderScheduler.ensureReminders(appContext, user.id)
            }
            if (_binding == null) return@launch
            reminders.clear()
            list.forEach { reminders[ReminderScheduler.typeOf(it)] = it }
            showReminders()
        }
    }

    private fun showReminders() {
        val b = _binding ?: return
        settingSwitches = true
        fun show(type: String, timeView: TextView, switch: CompoundButton) {
            val r = reminders[type]
            timeView.text = r?.let { RoutineSchedule.clock12(it.time) } ?: "--:--"
            switch.isChecked = r?.enabled == true
            switch.isEnabled = r != null
            timeView.isEnabled = r != null
        }
        show(Db.MORNING, b.tvReminderMorningTime, b.switchReminderMorning)
        show(Db.NIGHT, b.tvReminderNightTime, b.switchReminderNight)
        settingSwitches = false
    }

    private fun onSwitch(type: String, on: Boolean) {
        if (settingSwitches) return
        if (!on) {
            saveReminder(type) { it.copy(enabled = false) }
            return
        }
        val permissionMissing = Build.VERSION.SDK_INT >= 33 &&
                ContextCompat.checkSelfPermission(requireContext(), ReminderScheduler.NOTIFICATION_PERMISSION) !=
                PackageManager.PERMISSION_GRANTED
        when {
            permissionMissing -> {
                pendingType = type
                askNotificationPermission.launch(ReminderScheduler.NOTIFICATION_PERMISSION)
            }
            // permission was given, but notifications are switched off for the app (or its channel) in phone settings
            !NotificationManagerCompat.from(requireContext()).areNotificationsEnabled() -> {
                showReminders()
                showNotificationsOffDialog()
            }
            else -> {
                saveReminder(type) { it.copy(enabled = true) }
                askExactAlarmAccess()
            }
        }
    }

    // Some phones keep "Alarms & reminders" off by default; without it reminders can arrive late.
    private fun askExactAlarmAccess() {
        val ctx = context ?: return
        if (ReminderScheduler.canScheduleExact(ctx)) return
        AlertDialog.Builder(ctx)
            .setTitle("Allow alarms & reminders")
            .setMessage("To get your routine reminder on time, allow \"Alarms & reminders\" for DermaX on the next screen.")
            .setPositiveButton("Open settings") { _, _ ->
                if (Build.VERSION.SDK_INT >= 31) {
                    val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM)
                        .setData(android.net.Uri.parse("package:" + ctx.packageName))
                    runCatching { startActivity(intent) }
                }
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun pickTime(type: String, startMinutes: Int? = null) {
        val current = reminders[type] ?: return
        val minutes = startMinutes ?: RoutineSchedule.minutesOf(current.time)
        ?: RoutineSchedule.minutesOf(ReminderScheduler.defaultTime(type)) ?: (8 * 60)
        TimePickerDialog(requireContext(), { _, hour, minute ->
            val time = "%02d:%02d".format(hour, minute)
            if (ReminderScheduler.isValidTime(type, time)) {
                saveReminder(type) { it.copy(time = time) }
            } else {
                // e.g. 10:23 PM for the morning routine: explain, then open the picker again
                Toast.makeText(requireContext(), ReminderScheduler.windowText(type), Toast.LENGTH_LONG).show()
                pickTime(type, RoutineSchedule.minutesOf(ReminderScheduler.defaultTime(type)))
            }
        }, minutes / 60, minutes % 60, false).apply {
            setTitle(if (type == Db.MORNING) "Morning reminder (AM)" else "Night reminder (PM)")
        }.show()
    }

    private fun saveReminder(type: String, change: (Reminder) -> Reminder) {
        val old = reminders[type] ?: return
        val updated = change(old)
        reminders[type] = updated
        showReminders()

        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch {
            val saved = runCatching {
                withContext(NonCancellable + Dispatchers.IO) { ReminderScheduler.save(appContext, updated) }
            }
            if (saved.isFailure) {
                // never crash the screen because an alarm could not be set
                reminders[type] = old
                context?.let { Toast.makeText(it, "Could not set the reminder. Please try again.", Toast.LENGTH_LONG).show() }
                showReminders()
                return@launch
            }
            if (updated.enabled != old.enabled && updated.enabled) {
                context?.let {
                    Toast.makeText(it, "Reminder set for ${RoutineSchedule.clock12(updated.time)}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWeeklyPlanBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        binding.btnBack.setOnClickListener { findNavController().navigateUp() }
        binding.btnAction.setOnClickListener { findNavController().navigate(R.id.assistantFragment) }

        binding.btnPrevWeek.setOnClickListener { changeWeek(-1) }
        binding.btnNextWeek.setOnClickListener { changeWeek(1) }
        renderWeek()
        loadDay()

        binding.switchReminderMorning.setOnCheckedChangeListener { _, on -> onSwitch(Db.MORNING, on) }
        binding.switchReminderNight.setOnCheckedChangeListener { _, on -> onSwitch(Db.NIGHT, on) }
        binding.tvReminderMorningTime.setOnClickListener { pickTime(Db.MORNING) }
        binding.tvReminderNightTime.setOnClickListener { pickTime(Db.NIGHT) }

        // Tooltips (long-press to see them)
        binding.btnBack.tip("Go back")
        binding.btnAction.tip("Ask the AI assistant about your routine")
        binding.btnPrevWeek.tip("Show the previous week")
        binding.btnNextWeek.tip("Show the next week")
        binding.tvMonthYear.tip("Month of the week you are looking at")
        binding.tvPlanChip.tip("How many routine steps are planned on the selected day")
        binding.tvMorningCount.tip("Morning steps you ticked on this day")
        binding.tvNightCount.tip("Night steps you ticked on this day")
        binding.tvCompletedCount.tip("All steps ticked on this day")
        binding.progressDaily.tip("Share of today's steps you have completed")
        binding.tvReminderMorningTime.tip("Tap to change. " + ReminderScheduler.windowText(Db.MORNING))
        binding.tvReminderNightTime.tip("Tap to change. " + ReminderScheduler.windowText(Db.NIGHT))
        // TEMPORARY test: long-press the night time to show a notification right now
        binding.tvReminderNightTime.setOnLongClickListener {
            ReminderReceiver.sendTest(requireContext())
            Toast.makeText(requireContext(), "Test notification sent", Toast.LENGTH_SHORT).show()
            true
        }
        binding.switchReminderMorning.tip("Turn the morning routine notification on or off")
        binding.switchReminderNight.tip("Turn the night routine notification on or off")
        loadReminders()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        loadJob?.cancel()
        rows = null
        _binding = null
    }
}