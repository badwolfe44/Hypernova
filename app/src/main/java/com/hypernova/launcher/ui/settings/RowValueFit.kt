package com.hypernova.launcher.ui.settings

// Whether a Settings row's value goes on the right of its title or under
// it. Measured, not only counted: the same letters take more room at a larger
// font size, in a wider typeface or in another script, and a value wider than
// its view would be cut off at the end.
internal object RowValueFit {
    // Values longer than this go under the title, whatever they measure.
    const val MAX_LETTERS = 24

    // room: the widest the value's view may be, in pixels; negative when it
    // has no such limit. width measures the value, and is only asked when the
    // count alone doesn't already send it under.
    fun beside(value: CharSequence, room: Int, width: (CharSequence) -> Float): Boolean =
        value.length <= MAX_LETTERS && '\n' !in value && (room < 0 || width(value) <= room)
}
