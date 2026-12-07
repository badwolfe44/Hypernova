package com.supernova.launcher.ui

import android.content.Context
import android.util.AttributeSet
import android.view.View
import androidx.recyclerview.widget.RecyclerView

// RecyclerView with a runtime height cap: content-sized until the cap, then it
// scrolls. RecyclerView has no maxHeight of its own, and sizing a list from an
// estimated row height left an empty band under short lists. The folder popup
// (FolderGridView) and the floating search window both size a card this way.
open class BoundedRecyclerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : RecyclerView(context, attrs, defStyleAttr) {

    // NO_CAP = no cap. Zero is a real cap: a card with no room gets no list.
    var maxHeight: Int = NO_CAP
        set(value) {
            if (field == value) return
            field = value
            requestLayout()
        }

    override fun onMeasure(widthSpec: Int, heightSpec: Int) {
        val mode = View.MeasureSpec.getMode(heightSpec)
        val capped = cappedHeight(mode, View.MeasureSpec.getSize(heightSpec), maxHeight)
        val spec = if (capped == null) {
            heightSpec
        } else {
            View.MeasureSpec.makeMeasureSpec(capped, View.MeasureSpec.AT_MOST)
        }
        super.onMeasure(widthSpec, spec)
    }

    companion object {
        const val NO_CAP = -1

        // The AT_MOST height a list is measured to, or null to leave the
        // parent's spec alone. An exact height (the folder's horizontal
        // paging viewport, the full-screen search sheet) is never capped.
        fun cappedHeight(mode: Int, size: Int, maxHeight: Int): Int? = when {
            maxHeight < 0 || mode == View.MeasureSpec.EXACTLY -> null
            mode == View.MeasureSpec.UNSPECIFIED -> maxHeight
            else -> minOf(size, maxHeight)
        }
    }
}
