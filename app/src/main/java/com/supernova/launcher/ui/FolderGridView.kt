package com.supernova.launcher.ui

import android.content.Context
import android.util.AttributeSet

// The folder popup's grid: content-sized up to the cap FolderPopup sets, then
// it scrolls (see BoundedRecyclerView). The popup's cap is always positive;
// left at NO_CAP (the horizontal pager, sized exactly) it is uncapped.
class FolderGridView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : BoundedRecyclerView(context, attrs, defStyleAttr)
