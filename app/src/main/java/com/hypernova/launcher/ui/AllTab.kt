package com.hypernova.launcher.ui

import android.content.Context
import android.text.InputFilter
import android.widget.EditText
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R
import com.hypernova.launcher.data.LauncherPrefs

// App drawer's All tab: its name, its place on the tab bar, and the bar's
// text size, kept in the style settings' extras (StyleExtras) as
// LauncherPrefs has no room left. Every place that names the All tab (the
// bar, the settings preview, the default tab picker, Drawer groups, Move to)
// asks here.
object AllTab {

    const val NAME_MAX = 24
    const val TEXT_SIZE_MIN = 10
    const val TEXT_SIZE_MAX = 22
    const val TEXT_SIZE_DEFAULT = 14

    // Its name: the user's own, or All.
    fun name(context: Context, prefs: LauncherPrefs): String =
        LauncherModes.extras(prefs).allTabName.trim().ifEmpty { context.getString(R.string.drawer_all) }

    // Whether it stands after the group tabs.
    fun last(prefs: LauncherPrefs): Boolean = LauncherModes.extras(prefs).allTabLast

    // The bar's text size in sp, 0 for the bar's own.
    fun textSize(prefs: LauncherPrefs): Int = LauncherModes.extras(prefs).tabTextSize

    // The new name, trimmed and held to NAME_MAX; "" puts All back.
    fun cleaned(name: String): String = name.trim().take(NAME_MAX)

    // A dialog to rename it, from Settings and from the tab's own menu.
    // Save with nothing typed puts All back.
    fun rename(context: Context, prefs: LauncherPrefs, save: (String) -> Unit) {
        val input = EditText(context).apply {
            setText(LauncherModes.extras(prefs).allTabName)
            hint = context.getString(R.string.drawer_all)
            setSingleLine()
            filters = arrayOf(InputFilter.LengthFilter(NAME_MAX))
            setSelection(text.length)
        }
        val dialog = MaterialAlertDialogBuilder(context)
            .setTitle(R.string.all_tab_name)
            .setMessage(R.string.all_tab_name_message)
            .setView(DialogField.wrap(input))
            .setPositiveButton(R.string.save) { _, _ -> save(cleaned(input.text?.toString().orEmpty())) }
            .setNegativeButton(R.string.cancel, null)
            .create()
        // The field ready to type in, with the keyboard up.
        dialog.window?.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
        dialog.show()
        input.requestFocus()
    }
}
