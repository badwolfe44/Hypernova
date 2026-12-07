package com.hypernova.launcher.ui.settings

import android.app.Activity
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan
import androidx.annotation.StringRes
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.hypernova.launcher.R

// About > Ideas from other forks: the other forks of the original project
// whose features Hypernova took up, each with its author, what came from
// it and a link to it. The ideas were taken from those projects' change
// histories and written fresh here; all of them are AGPL-3.0, as Hypernova is.
object ForkCredits {

    data class Fork(
        @StringRes val name: Int,
        @StringRes val author: Int,
        @StringRes val url: Int,
        @StringRes val ideas: Int
    )

    val forks: List<Fork> = listOf(
        Fork(R.string.fork_novaredux, R.string.fork_novaredux_author, R.string.fork_novaredux_url, R.string.fork_novaredux_ideas),
        Fork(R.string.fork_kilonova, R.string.fork_kilonova_author, R.string.fork_kilonova_url, R.string.fork_kilonova_ideas),
        Fork(R.string.fork_frostyoni, R.string.fork_frostyoni_author, R.string.fork_frostyoni_url, R.string.fork_frostyoni_ideas),
        Fork(R.string.fork_fnova, R.string.fork_fnova_author, R.string.fork_fnova_url, R.string.fork_fnova_ideas),
        Fork(R.string.fork_tidalmist, R.string.fork_tidalmist_author, R.string.fork_tidalmist_url, R.string.fork_tidalmist_ideas)
    )

    // A tap on a fork opens its page.
    fun show(activity: Activity) {
        val items = forks.map { fork ->
            SpannableStringBuilder().apply {
                val start = length
                append(activity.getString(R.string.fork_by, activity.getString(fork.name), activity.getString(fork.author)))
                setSpan(StyleSpan(Typeface.BOLD), start, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                append('\n')
                val detail = length
                append(activity.getString(fork.ideas))
                append('\n')
                append(activity.getString(fork.url).removePrefix("https://"))
                setSpan(RelativeSizeSpan(DETAIL_SIZE), detail, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }.toTypedArray<CharSequence>()
        MaterialAlertDialogBuilder(activity)
            .setTitle(R.string.about_fork_credits)
            .setItems(items) { _, which -> AboutLinks.open(activity, activity.getString(forks[which].url)) }
            .setPositiveButton(R.string.ok, null)
            .show()
    }

    private const val DETAIL_SIZE = 0.85f
}
