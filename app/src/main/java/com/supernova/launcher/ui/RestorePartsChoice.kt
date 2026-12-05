package com.supernova.launcher.ui

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import com.supernova.launcher.R
import com.supernova.launcher.data.RestoreParts

// The "Restore this backup?" dialog's choice of what comes back (#110):
// the home screen and the settings, as it always was, the home screen
// layout only, or the settings only. Shown under the dialog's message.
object RestorePartsChoice {

    // The words that say what the choice replaces, for the dialog's message.
    fun effect(parts: RestoreParts): Int = when (parts) {
        RestoreParts.BOTH -> R.string.import_confirm_own
        RestoreParts.LAYOUT -> R.string.import_confirm_own_layout
        RestoreParts.SETTINGS -> R.string.import_confirm_own_settings
    }

    private fun label(parts: RestoreParts): Int = when (parts) {
        RestoreParts.BOTH -> R.string.restore_parts_both
        RestoreParts.LAYOUT -> R.string.restore_parts_layout
        RestoreParts.SETTINGS -> R.string.restore_parts_settings
    }

    fun view(context: Context, selected: RestoreParts, onChange: (RestoreParts) -> Unit): View {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val group = RadioGroup(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(SIDE_DP), dp(GAP_DP), dp(SIDE_DP), 0)
        }
        RestoreParts.entries.forEach { parts ->
            group.addView(RadioButton(context).apply {
                id = View.generateViewId()
                tag = parts
                setText(label(parts))
                minHeight = dp(ROW_MIN_DP)
                // The button drawable has no inset of its own.
                setPaddingRelative(dp(12), paddingTop, paddingEnd, paddingBottom)
            })
        }
        (0 until group.childCount).map { group.getChildAt(it) }
            .firstOrNull { it.tag == selected }?.let { group.check(it.id) }
        group.setOnCheckedChangeListener { radios, checkedId ->
            (radios.findViewById<View>(checkedId)?.tag as? RestoreParts)?.let(onChange)
        }
        return group
    }

    private const val SIDE_DP = 18
    private const val GAP_DP = 8
    private const val ROW_MIN_DP = 48
}
