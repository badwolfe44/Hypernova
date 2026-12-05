package com.supernova.launcher.ui

import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.supernova.launcher.R
import com.supernova.launcher.feed.CardCountdown
import com.supernova.launcher.feed.CardCountdowns
import java.time.LocalDate

// One countdown's title, day, optional time and "Every year", typed and
// picked in by hand: the phone's own date and time pickers, no calendar
// access. Used by the card editor and by the card itself (a tap on a date,
// Add countdown in its menu). Save needs a title; Delete shows only where
// the caller can delete.
object CountdownDialog {

    fun show(
        activity: AppCompatActivity,
        countdown: CardCountdown?,
        onDelete: (() -> Unit)? = null,
        onSaved: (CardCountdown) -> Unit
    ) {
        var date: LocalDate = countdown?.let(CardCountdowns::date) ?: LocalDate.now()
        var minute: Int? = countdown?.let(CardCountdowns::minute)

        val title = EditText(activity).apply {
            hint = activity.getString(R.string.card_countdown_title)
            setText(countdown?.title.orEmpty())
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
            setSingleLine()
        }
        val dateButton = Button(activity, null, 0, R.style.Widget_Supernova_Button_Text)
        val timeCheck = CheckBox(activity).apply {
            setText(R.string.card_countdown_set_time)
            minHeight = activity.dp(ROW_MIN_DP)
            setPaddingRelative(activity.dp(BOX_PAD_DP), paddingTop, paddingEnd, paddingBottom)
        }
        val timeButton = Button(activity, null, 0, R.style.Widget_Supernova_Button_Text)
        val yearly = CheckBox(activity).apply {
            setText(R.string.card_countdown_yearly)
            minHeight = activity.dp(ROW_MIN_DP)
            setPaddingRelative(activity.dp(BOX_PAD_DP), paddingTop, paddingEnd, paddingBottom)
            isChecked = countdown?.yearly ?: false
        }

        fun refresh() {
            dateButton.text = activity.getString(
                R.string.card_countdown_date, CardViewBinder.countdownDateText(activity, date, null)
            )
            timeCheck.isChecked = minute != null
            timeButton.visibility = if (minute != null) View.VISIBLE else View.GONE
            minute?.let { timeButton.text = activity.getString(R.string.card_countdown_time, timeText(activity, it)) }
        }

        // The phone's own 12- or 24-hour clock, as the schedules' times.
        fun pickTime() {
            val start = minute ?: DEFAULT_MINUTE
            android.app.TimePickerDialog(
                activity, { _, hour, min ->
                    minute = hour * 60 + min
                    refresh()
                },
                start / 60, start % 60, android.text.format.DateFormat.is24HourFormat(activity)
            ).apply { setOnCancelListener { refresh() } }.show()
        }

        dateButton.setOnClickListener {
            android.app.DatePickerDialog(
                activity, { _, year, month, day ->
                    date = LocalDate.of(year, month + 1, day)
                    refresh()
                },
                date.year, date.monthValue - 1, date.dayOfMonth
            ).show()
        }
        timeCheck.setOnClickListener {
            // Ticked: pick the time, which a cancel leaves unset. Unticked:
            // the countdown is for the whole day.
            if (timeCheck.isChecked) {
                pickTime()
            } else {
                minute = null
            }
            refresh()
        }
        timeButton.setOnClickListener { pickTime() }

        val side = activity.dp(SIDE_DP)
        val fields = LinearLayout(activity).apply {
            orientation = LinearLayout.VERTICAL
            addView(DialogField.wrap(title))
            val rows = LinearLayout(activity).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(side, activity.dp(GAP_DP), side, 0)
                addView(dateButton, wrapParams())
                addView(timeCheck)
                addView(timeButton, wrapParams())
                addView(yearly)
            }
            addView(rows)
        }
        refresh()

        val builder = MaterialAlertDialogBuilder(activity)
            .setTitle(if (countdown == null) R.string.card_countdown_add else R.string.card_countdown_edit)
            .setView(android.widget.ScrollView(activity).apply { addView(fields) })
            .setPositiveButton(R.string.save, null)
            .setNegativeButton(R.string.cancel, null)
        if (countdown != null && onDelete != null) {
            builder.setNeutralButton(R.string.card_countdown_delete) { _, _ -> onDelete() }
        }
        val dialog = builder.showTracked()
        dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE).setOnClickListener {
            val typed = title.text?.toString().orEmpty().trim()
            if (typed.isEmpty()) {
                title.error = activity.getString(R.string.card_countdown_empty)
                return@setOnClickListener
            }
            val saved = CardCountdown(typed, date.toString(), minute, yearly.isChecked)
            // A one-off day already over would never show: say so, and keep
            // the dialog open for a later day or Every year.
            if (CardCountdowns.isOver(saved, LocalDate.now())) {
                android.widget.Toast.makeText(activity, R.string.card_countdown_past, android.widget.Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            onSaved(saved)
            dialog.dismiss()
        }
    }

    private fun wrapParams() =
        LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT)

    private fun timeText(activity: AppCompatActivity, minute: Int): String {
        val time = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, minute / 60)
            set(java.util.Calendar.MINUTE, minute % 60)
        }
        return android.text.format.DateFormat.getTimeFormat(activity).format(time.time)
    }

    // A new time starts at 09:00.
    private const val DEFAULT_MINUTE = 9 * 60
    private const val ROW_MIN_DP = 48
    private const val BOX_PAD_DP = 12
    private const val SIDE_DP = 20
    private const val GAP_DP = 8
}
