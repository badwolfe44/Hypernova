package com.hypernova.launcher.ui.theme

// E-ink mode's look (ui/LauncherModes.eink): every panel the style engine
// colours, the home screen's own background among them, white and solid
// with black text, over whatever the style settings say. Laid over the
// settings as they are resolved (SurfaceStyleResolver), never written into
// them, so turning the mode off puts each surface back as it was. Settings
// keeps its own look.
object EinkLook {
    private const val WHITE = "#FFFFFFFF"
    private const val BLACK = "#FF000000"

    private val plate = SurfaceStyle(
        surface = ColorSpec(fixed = WHITE),
        text = ColorSpec(fixed = BLACK),
        accent = ColorSpec(fixed = BLACK),
        alpha = 1f,
        icons = ColorSpec(fixed = BLACK)
    )

    fun over(config: StyleConfig): StyleConfig = SurfaceId.entries
        .filter { it != SurfaceId.SETTINGS }
        .fold(config) { next, id -> next.with(id, plate.copy(cornerRadii = config.styleFor(id).cornerRadii)) }
}
