package com.hypernova.launcher.ui

import android.content.Context
import androidx.annotation.StringRes
import com.hypernova.launcher.R
import com.hypernova.launcher.data.imports.UnreadableBackupException

// Why something failed, for the end of a "... failed: %1$s" message. An
// unreadable backup's reason is in strings.xml, so in the user's language;
// any other is the system's own text, or "unknown" when it gives none. Only
// the message changes: the log (Diagnostics, Problems) keeps the exception.
internal fun Throwable.reason(context: Context): String = reason(context::getString)

// The same with the string lookup passed in, so it is tested off a device.
internal fun Throwable.reason(text: (Int) -> String): String =
    ownReason()?.let(text) ?: message?.takeIf { it.isNotBlank() } ?: text(R.string.failure_unknown)

@StringRes
private fun Throwable.ownReason(): Int? = (this as? UnreadableBackupException)?.reason
