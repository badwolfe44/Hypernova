package com.hypernova.launcher.ui

import android.content.Context
import android.util.TypedValue
import android.view.View
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.TextView
import androidx.core.widget.NestedScrollView
import com.hypernova.launcher.R
import com.hypernova.launcher.data.RestoreParts

// The "Restore this backup?" dialog's choice of what comes back (#110):
// the home screen and the settings, as it always was, the home screen
// layout only, or the settings only. Shown under the dialog's message, in
// the same view.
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

    // The dialog's message and the choice under it, in one view that
    // scrolls, set as the dialog's only content: a message beside a custom
    // view makes AlertDialogLayout measure them in turn, so a long message
    // (landscape, a large font) squeezed the choice and the Restore and
    // Cancel buttons out of the window (#110 review). Alone, it is measured
    // after the title and the buttons, and scrolls in what is left.
    // `context` is the dialog builder's, for its text style and padding.
    fun view(
        context: Context,
        selected: RestoreParts,
        message: (RestoreParts) -> String,
        onChange: (RestoreParts) -> Unit
    ): View {
        val density = context.resources.displayMetrics.density
        fun dp(value: Int) = (value * density).toInt()
        val side = TypedValue().let { value ->
            if (context.theme.resolveAttribute(androidx.appcompat.R.attr.dialogPreferredPadding, value, true)) {
                TypedValue.complexToDimensionPixelSize(value.data, context.resources.displayMetrics)
            } else {
                dp(DIALOG_SIDE_DP)
            }
        }
        val text = TextView(context, null, com.google.android.material.R.attr.materialAlertDialogBodyTextStyle).apply {
            setPadding(side, 0, side, 0)
            this.text = message(selected)
        }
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
            (radios.findViewById<View>(checkedId)?.tag as? RestoreParts)?.let { chosen ->
                text.text = message(chosen)
                onChange(chosen)
            }
        }
        return NestedScrollView(context).apply {
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(text)
                addView(group)
            })
        }
    }

    private const val SIDE_DP = 18
    private const val GAP_DP = 8
    private const val ROW_MIN_DP = 48
    // The dialog's own side padding, should the theme not say.
    private const val DIALOG_SIDE_DP = 24
}
