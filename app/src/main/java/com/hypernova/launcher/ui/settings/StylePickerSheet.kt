package com.hypernova.launcher.ui.settings

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.LayoutInflater
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import androidx.core.view.isNotEmpty
import androidx.core.view.isVisible
import com.hypernova.launcher.R
import com.hypernova.launcher.data.Pref
import com.hypernova.launcher.databinding.SheetStylePickerBinding
import com.hypernova.launcher.ui.LauncherViewModel
import com.hypernova.launcher.ui.Steppers
import com.hypernova.launcher.ui.dp
import com.hypernova.launcher.ui.showTracked
import com.hypernova.launcher.ui.textSizeOf
import com.hypernova.launcher.ui.theme.AccentColor
import com.hypernova.launcher.ui.theme.ColorSpec
import com.hypernova.launcher.ui.theme.PaletteFactory
import com.hypernova.launcher.ui.theme.PaletteRole
import com.hypernova.launcher.ui.theme.PaletteSourceMode
import com.hypernova.launcher.ui.theme.StyleConfig
import com.hypernova.launcher.ui.theme.Styles
import com.hypernova.launcher.ui.theme.SurfaceId
import com.hypernova.launcher.ui.theme.SurfaceShapes
import com.hypernova.launcher.ui.theme.ThemeEngine
import com.hypernova.launcher.ui.theme.ToneRamp

// Per-surface style editor: Surface/Text/Accent color slots (and the popup
// menu's Icons, #33) picked from the
// active tonal palette, fixed swatches or any color, plus opacity.
// Every change persists through prefs.styleConfig immediately; the strip at
// the top re-resolves from a prefs copy so it always shows the real result.
object StylePickerSheet {

    // The palette's rows. SECONDARY has none: only the themed icons and the
    // search bars tinted to match use it.
    private val ROLE_ROWS = listOf(
        PaletteRole.PRIMARY to R.string.style_role_primary,
        PaletteRole.NEUTRAL to R.string.style_role_neutral,
        PaletteRole.NEUTRAL_VARIANT to R.string.style_role_neutral_variant
    )

    // Mirrors the curated list in SettingsActivity's color picker, minus the
    // Default entry - clearing a slot is the Default chip's job here.
    private val FIXED = listOf(
        "#FFFFFFFF", "#FF000000", "#FFE53935", "#FFFB8C00", "#FFFDD835",
        "#FF43A047", "#FF00ACC1", "#FF1E88E5", "#FF8E24AA"
    )

    // ICONS is the popup menu's alone (#33): the tint of its icons.
    private enum class Slot { SURFACE, TEXT, ACCENT, ICONS }

    // The home bar's opacity is on its own page, with its radius.
    private val OPACITY_SURFACES = SurfaceStyleCopy.OPACITY_SURFACES

    // Surfaces whose opacity with none set is read off the colour as drawn.
    private val RESOLVED_OPACITY_SURFACES = setOf(SurfaceId.HOME, SurfaceId.DRAWER_SEARCH_BAR, SurfaceId.FEED)

    private val BAR_SURFACES = setOf(SurfaceId.SEARCH_BAR, SurfaceId.DRAWER_SEARCH_BAR, SurfaceId.FEED_SEARCH_BAR)

    private fun barGlassOn(surfaceId: SurfaceId, prefs: com.hypernova.launcher.data.LauncherPrefs): Boolean {
        val bars = com.hypernova.launcher.ui.SearchBarConfig.decode(prefs.searchBarConfig)
        val glass = when (surfaceId) {
            // The feed's bar wears the desktop bar's glass.
            SurfaceId.SEARCH_BAR, SurfaceId.FEED_SEARCH_BAR -> bars.desktop.glass
            SurfaceId.DRAWER_SEARCH_BAR -> bars.drawer.glass
            else -> return false
        }
        return com.hypernova.launcher.data.IconGlass.fromName(glass) != com.hypernova.launcher.data.IconGlass.OFF
    }

    fun show(context: Context, viewModel: LauncherViewModel, surfaceId: SurfaceId, onDismiss: () -> Unit = {}) {
        val binding = SheetStylePickerBinding.inflate(LayoutInflater.from(context))
        val dialog = com.hypernova.launcher.ui.Sheets.open(context)
        dialog.setContentView(binding.root)

        val prefs = viewModel.state.value.prefs
        val fallbackSeed = ThemeEngine.accentColor(context, prefs.accentColor)
        val palette = PaletteFactory.resolve(
            context, prefs.paletteSource, prefs.paletteSeed, fallbackSeed
        )
        val density = context.resources.displayMetrics.density

        var config = StyleConfig.decode(prefs.styleConfig)
        var style = config.styleFor(surfaceId)
        var slot = Slot.SURFACE

        binding.styleTitle.setText(EnumLabels.of(surfaceId))

        val stripDot = GradientDrawable().apply { shape = GradientDrawable.OVAL }
        binding.stripAccent.background = stripDot

        fun persist() {
            config = config.with(surfaceId, style)
            viewModel.set(Pref.styleConfig, config.encode())
        }

        // A slider drag saves once it settles, not on every step.
        val persistLater = Runnable { persist() }
        fun persistSoon() {
            binding.root.removeCallbacks(persistLater)
            binding.root.postDelayed(persistLater, CUSTOM_SAVE_DELAY_MS)
        }

        fun activeSpec(): ColorSpec = when (slot) {
            Slot.SURFACE -> style.surface
            Slot.TEXT -> style.text
            Slot.ACCENT -> style.accent
            Slot.ICONS -> style.icons
        }

        fun setActiveSpec(spec: ColorSpec) {
            style = when (slot) {
                Slot.SURFACE -> style.copy(surface = spec)
                Slot.TEXT -> style.copy(text = spec)
                Slot.ACCENT -> style.copy(accent = spec)
                Slot.ICONS -> style.copy(icons = spec)
            }
        }

        // Styles memoizes on the config string, so resolving a candidate
        // copy is how the strip previews the edit end to end.
        // The Dock's and drawer's opacity is a pref, not the style: the
        // bar's position stands in for the write still on its way.
        fun resolvedNow(): com.hypernova.launcher.ui.theme.ResolvedSurface {
            val base = if (SurfaceOpacity.handles(surfaceId)) {
                SurfaceOpacity.preview(prefs, surfaceId, binding.opacitySeek.progress)
            } else {
                prefs
            }
            return Styles.resolve(
                context, base.copy(styleConfig = config.with(surfaceId, style).encode())
            ).of(surfaceId)
        }

        fun renderStrip() {
            val resolved = resolvedNow()
            binding.stripSurface.background = SurfaceShapes.background(
                resolved.surface,
                resolved.cornerRadiiDp?.let { dpArr -> FloatArray(4) { dpArr[it] * density } },
                context.dp(14).toFloat()
            )
            binding.stripText.setTextColor(resolved.text)
            stripDot.setColor(resolved.accent)
            binding.stripIcon.imageTintList = android.content.res.ColorStateList.valueOf(resolved.icon)
        }

        lateinit var renderSwatches: () -> Unit
        lateinit var custom: CustomColorRows

        // The any-color rows start from the slot's color as drawn.
        fun showCustom() {
            val resolved = resolvedNow()
            val color = when (slot) {
                Slot.SURFACE -> resolved.surface
                Slot.TEXT -> resolved.text
                Slot.ACCENT -> resolved.accent
                Slot.ICONS -> resolved.icon
            }
            custom.show(color or OPAQUE)
        }

        fun onPick(spec: ColorSpec, fromCustom: Boolean = false) {
            setActiveSpec(spec)
            if (fromCustom) {
                // The strip resolves the copy, so it can run ahead of the save.
                config = config.with(surfaceId, style)
                persistSoon()
            } else {
                binding.root.removeCallbacks(persistLater)
                persist()
            }
            renderStrip()
            renderSwatches()
            // The home background is transparent by default, the drawer's
            // field a faint tint (solid to match themed icons) and the feed
            // half dim, and a color picked without an opacity is drawn
            // solid: the slider shows the opacity as drawn.
            if (surfaceId in RESOLVED_OPACITY_SURFACES && style.alpha == null) {
                val shown = (resolvedNow().surface ushr ALPHA_SHIFT) * FULL_OPACITY / ALPHA_MAX
                binding.opacitySeek.progress = shown
                binding.opacityValue.text = context.getString(R.string.opacity_percent, shown)
            }
            if (!fromCustom) showCustom()
        }

        renderSwatches = {
            val spec = activeSpec()
            fillSwatches(context, binding, palette, { candidate ->
                if (candidate.fixed != null) {
                    candidate.fixed.equals(spec.fixed, ignoreCase = true)
                } else {
                    spec.fixed == null && spec.role == candidate.role &&
                        spec.tone != null && ToneRamp.indexOfTone(spec.tone) == ToneRamp.indexOfTone(candidate.tone!!)
                }
            }, { onPick(it) })
        }

        fun slotButtonId(target: Slot): Int = when (target) {
            Slot.SURFACE -> R.id.slotSurface
            Slot.TEXT -> R.id.slotText
            Slot.ACCENT -> R.id.slotAccent
            Slot.ICONS -> R.id.slotIcons
        }

        fun renderSlotButtons() {
            val id = slotButtonId(slot)
            if (binding.slotGroup.checkedButtonId != id) binding.slotGroup.check(id)
        }

        // Minimum contrast: 0 to 60 tones in steps of 5, 0 being off.
        fun renderContrast() {
            binding.contrastRow.visibility =
                if (slot == Slot.TEXT) android.view.View.VISIBLE else android.view.View.GONE
            val value = style.minContrast ?: 0
            binding.contrastValue.text = if (value == 0) {
                context.getString(R.string.mode_off)
            } else {
                context.getString(R.string.style_min_contrast_value, value)
            }
            binding.contrastSeek.progress = value / CONTRAST_STEP
        }
        binding.contrastSeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                style = style.copy(minContrast = (progress * CONTRAST_STEP).takeIf { it > 0 })
                persist()
                renderContrast()
                renderStrip()
            }

            override fun onStartTrackingTouch(seekBar: SeekBar) = Unit
            override fun onStopTrackingTouch(seekBar: SeekBar) = Unit
        })

        // The bar's minus and plus: a tone at a time, held to run on, and
        // the write waits for the press to end.
        fun stepContrast(delta: Int): Boolean {
            val current = style.minContrast ?: 0
            val target = (current + delta).coerceIn(0, binding.contrastSeek.max * CONTRAST_STEP)
            if (target == current) return false
            style = style.copy(minContrast = target.takeIf { it > 0 })
            renderContrast()
            renderStrip()
            return true
        }
        nameSteppers(context, binding.contrastDown, binding.contrastUp, R.string.style_min_contrast)
        Steppers.hold(binding.contrastDown, { stepContrast(-CONTRAST_STEP) }, { persist() })
        Steppers.hold(binding.contrastUp, { stepContrast(CONTRAST_STEP) }, { persist() })

        fun selectSlot(target: Slot) {
            slot = target
            renderSlotButtons()
            renderSwatches()
            renderContrast()
            showCustom()
        }

        binding.slotGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val target = Slot.entries.first { slotButtonId(it) == checkedId }
            if (target != slot) selectSlot(target)
        }
        // Default puts back what the slot's page shows besides the colour:
        // the opacity on Surface (#298), the minimum contrast on Text (#349).
        binding.styleDefault.setOnClickListener {
            val surfaceSlot = slot == Slot.SURFACE
            if (slot == Slot.TEXT) style = style.copy(minContrast = null)
            if (surfaceSlot) {
                style = style.copy(alpha = null)
                if (SurfaceOpacity.handles(surfaceId)) {
                    val percent = SurfaceOpacity.defaultPercent(surfaceId)
                    SurfaceOpacity.setPref(viewModel, surfaceId, percent)
                    binding.opacitySeek.progress = percent
                }
            }
            onPick(ColorSpec())
            renderContrast()
            if (surfaceSlot && binding.opacityRow.isVisible) {
                val shown = if (SurfaceOpacity.handles(surfaceId)) {
                    binding.opacitySeek.progress
                } else {
                    (resolvedNow().surface ushr ALPHA_SHIFT) * FULL_OPACITY / ALPHA_MAX
                }
                binding.opacitySeek.progress = shown
                binding.opacityValue.text = context.getString(R.string.opacity_percent, shown)
            }
        }

        fun applyOpacity(percent: Int) {
            if (SurfaceOpacity.handles(surfaceId)) {
                // The page's own slider holds it; one stored here
                // before goes, or it would override that for good.
                SurfaceOpacity.setPref(viewModel, surfaceId, percent)
                style = style.copy(alpha = null)
            } else {
                style = style.copy(alpha = percent / 100f)
            }
            persist()
            renderStrip()
        }

        // A color from the sliders or the hex field goes in as a fixed one;
        // an AARRGGBB hex sets the surface's opacity as well.
        // Pins go into the config this sheet writes whole, so its next
        // save keeps them.
        custom = CustomColorRows(context, binding.customRows, PinnedColors.of(config), { pins ->
            binding.root.removeCallbacks(persistLater)
            config = PinnedColors.into(config, pins)
            persist()
        }) { rgb, alpha ->
            onPick(ColorSpec(fixed = String.format(java.util.Locale.ROOT, "#%08X", rgb or OPAQUE)), fromCustom = true)
            if (alpha != null && slot == Slot.SURFACE && binding.opacityRow.isVisible) {
                val percent = (alpha * 100 / 255).coerceAtLeast(binding.opacitySeek.min)
                binding.opacitySeek.progress = percent
                binding.opacityValue.text = context.getString(R.string.opacity_percent, percent)
                applyOpacity(percent)
            }
        }
        dialog.setOnDismissListener {
            if (binding.root.removeCallbacks(persistLater)) persist()
            custom.remember()
            onDismiss()
        }

        // Copy to (#95): this surface's colors and opacity on the surfaces
        // ticked, with an Undo that puts back just those. The config held
        // here is the one later edits write whole, so it takes the copy too.
        fun applyCopy(targets: List<SurfaceId>) {
            binding.root.removeCallbacks(persistLater)
            val live = viewModel.state.value.prefs
            // The slider stands in for an opacity write still on its way.
            val shown = if (SurfaceOpacity.handles(surfaceId) && binding.opacityRow.isVisible) {
                SurfaceOpacity.preview(live, surfaceId, binding.opacitySeek.progress)
            } else {
                live
            }
            val before = shown.copy(styleConfig = config.with(surfaceId, style).encode())
            // The opacity this surface is drawn at, in whole percents as
            // the slider shows it, for the Dock and the drawer to take.
            val drawnOpacity = Math.round(
                (resolvedNow().surface ushr ALPHA_SHIFT) * FULL_OPACITY / ALPHA_MAX.toFloat()
            ) / FULL_OPACITY.toFloat()
            val after = SurfaceStyleCopy.copied(before, surfaceId, targets, drawnOpacity)
            fun write(next: com.hypernova.launcher.data.LauncherPrefs) {
                config = StyleConfig.decode(next.styleConfig)
                viewModel.setAll(
                    listOf(com.hypernova.launcher.data.PrefWrite(Pref.styleConfig, next.styleConfig)) +
                        targets.filter(SurfaceOpacity::handles).map {
                            if (it == SurfaceId.DOCK) {
                                com.hypernova.launcher.data.PrefWrite(Pref.dockBgOpacity, next.dockBgOpacity)
                            } else {
                                com.hypernova.launcher.data.PrefWrite(Pref.drawerBgOpacity, next.drawerBgOpacity)
                            }
                        }
                )
            }
            write(after)
            com.google.android.material.snackbar.Snackbar
                .make(
                    binding.root,
                    context.resources.getQuantityString(R.plurals.style_copy_done, targets.size, targets.size),
                    com.google.android.material.snackbar.Snackbar.LENGTH_LONG
                )
                .setAction(R.string.undo) {
                    binding.root.removeCallbacks(persistLater)
                    val now = viewModel.state.value.prefs.copy(styleConfig = config.with(surfaceId, style).encode())
                    write(SurfaceStyleCopy.undone(now, before, targets))
                }
                .show()
        }

        binding.styleCopy.visibility = android.view.View.VISIBLE
        binding.styleCopy.contentDescription =
            context.getString(R.string.style_copy_title, context.getString(EnumLabels.of(surfaceId)))
        binding.styleCopy.setOnClickListener {
            val choices = SurfaceStyleCopy.targets(surfaceId)
            val checked = BooleanArray(choices.size)
            val labels = choices.map { context.getString(EnumLabels.of(it)) }.toTypedArray()
            com.google.android.material.dialog.MaterialAlertDialogBuilder(context)
                .setTitle(context.getString(R.string.style_copy_title, context.getString(EnumLabels.of(surfaceId))))
                .setMultiChoiceItems(labels, checked) { _, which, isChecked -> checked[which] = isChecked }
                .setPositiveButton(R.string.style_copy_apply) { _, _ ->
                    val targets = choices.filterIndexed { index, _ -> checked[index] }
                    if (targets.isNotEmpty()) applyCopy(targets)
                }
                .setNegativeButton(R.string.cancel, null)
                .showTracked()
        }

        if (surfaceId in OPACITY_SURFACES) {
            // The resolved surface's alpha channel already folds style.alpha
            // over the legacy per-surface opacity default.
            val shared = SurfaceOpacity.handles(surfaceId)
            val initial = if (shared) {
                SurfaceOpacity.effective(prefs, surfaceId)
            } else {
                (Styles.resolve(context, prefs).of(surfaceId).surface ushr 24) * 100 / 255
            }
            binding.opacitySeek.min = 0
            binding.opacitySeek.progress = initial
            binding.opacityValue.text = context.getString(R.string.opacity_percent, initial)
            binding.opacitySeek.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                private var dragging = false

                override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                    binding.opacityValue.text = context.getString(R.string.opacity_percent, progress)
                    // TalkBack, Switch Access and arrow keys move the bar
                    // with no touch to end: applied per step.
                    if (fromUser && !dragging) applyOpacity(progress)
                }

                override fun onStartTrackingTouch(seekBar: SeekBar) {
                    dragging = true
                }

                override fun onStopTrackingTouch(seekBar: SeekBar) {
                    dragging = false
                    applyOpacity(seekBar.progress)
                }
            })
            // A percent a tap, or held; the bar's own listener keeps the
            // label, and the write waits for the press to end.
            nameSteppers(context, binding.opacityDown, binding.opacityUp, R.string.style_opacity)
            val settleOpacity = { applyOpacity(binding.opacitySeek.progress) }
            Steppers.bar(binding.opacityDown, binding.opacitySeek, -1, settleOpacity) { renderStrip() }
            Steppers.bar(binding.opacityUp, binding.opacitySeek, 1, settleOpacity) { renderStrip() }
        } else {
            binding.opacityRow.visibility = android.view.View.GONE
        }

        if (surfaceId == SurfaceId.HOME) {
            // A background behind the icons: a color and how much of the
            // wallpaper it hides, and nothing that needs text.
            listOf(
                binding.slotGroup, binding.stripText, binding.stripAccent, binding.contrastRow
            ).forEach { it.visibility = android.view.View.GONE }
        }
        if (surfaceId == SurfaceId.DOCK) {
            // The dock's Text colours its labels on a plate; nothing on it
            // takes an accent.
            listOf(binding.slotAccent, binding.stripAccent).forEach { it.visibility = android.view.View.GONE }
        }
        if (surfaceId == SurfaceId.POPUP) {
            // The popup menu's icons take a colour of their own (#33).
            listOf(binding.slotIcons, binding.stripIcon).forEach { it.visibility = android.view.View.VISIBLE }
        }
        if (surfaceId in BAR_SURFACES) {
            if (barGlassOn(surfaceId, prefs)) {
                binding.styleGlassNote.visibility = android.view.View.VISIBLE
                binding.opacityRow.visibility = android.view.View.GONE
            }
        }
        renderSlotButtons()
        renderSwatches()
        renderContrast()
        renderStrip()
        showCustom()
        dialog.show()
    }

    // A stepper pair read out as the bar it belongs to.
    internal fun nameSteppers(
        context: Context,
        down: android.view.View,
        up: android.view.View,
        @androidx.annotation.StringRes label: Int
    ) {
        val name = context.getString(label)
        down.contentDescription = context.getString(R.string.a11y_decrease, name)
        up.contentDescription = context.getString(R.string.a11y_increase, name)
    }

    // The palette's tone rows and the fixed colors, a check on the selected one.
    internal fun fillSwatches(
        context: Context,
        binding: SheetStylePickerBinding,
        palette: com.hypernova.launcher.ui.theme.TonalPalette,
        isSelected: (ColorSpec) -> Boolean,
        onPick: (ColorSpec) -> Unit
    ) {
        // The same palette as the rows were built from: only the ticks move,
        // in place, so the rows keep their scroll and nothing is rebuilt for
        // a pick (B111).
        if (binding.swatchRows.tag === palette && binding.swatchRows.isNotEmpty()) {
            for (i in 0 until binding.swatchRows.childCount) {
                val row = (binding.swatchRows.getChildAt(i) as? HorizontalScrollView)?.getChildAt(0) as? LinearLayout
                    ?: continue
                for (j in 0 until row.childCount) {
                    val view = row.getChildAt(j) as? ImageView ?: continue
                    val (spec, color) = view.tag as? Pair<*, *> ?: continue
                    if (spec !is ColorSpec || color !is Int) continue
                    markSwatch(view, color, isSelected(spec))
                    view.setOnClickListener { onPick(spec) }
                }
            }
            return
        }
        binding.swatchRows.tag = palette
        // Each row's scroll, put back after a rebuild for a new palette: a
        // pick from the far end of a row snapped it back to its start, the
        // new tick off screen (B111).
        val scrolls = (0 until binding.swatchRows.childCount)
            .mapNotNull { binding.swatchRows.getChildAt(it) as? HorizontalScrollView }
            .map { it.scrollX }
        binding.swatchRows.removeAllViews()
        var rowIndex = 0
        val swatchParams = LinearLayout.LayoutParams(context.dp(40), context.dp(40)).apply {
            marginEnd = context.dp(8)
        }
        val labelParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = context.dp(10) }

        fun addRow(labelRes: Int, fill: (LinearLayout) -> Unit) {
            binding.swatchRows.addView(rowLabel(context, labelRes), labelParams)
            val row = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, context.dp(6), 0, context.dp(2))
            }
            fill(row)
            val scroller = HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled = false
                addView(row)
            }
            scrolls.getOrNull(rowIndex++)?.takeIf { it > 0 }?.let { x -> scroller.post { scroller.scrollTo(x, 0) } }
            binding.swatchRows.addView(
                scroller,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        for ((role, labelRes) in ROLE_ROWS) {
            addRow(labelRes) { row ->
                ToneRamp.TONES.forEach { tone ->
                    val spec = ColorSpec(role = role, tone = tone)
                    val color = palette.tone(role, tone)
                    row.addView(
                        swatch(
                            context, color, isSelected(spec),
                            context.getString(R.string.a11y_swatch_tone, context.getString(labelRes), tone)
                        ) { onPick(spec) }.apply { tag = spec to color },
                        swatchParams
                    )
                }
            }
        }
        addRow(R.string.style_fixed_colors) { row ->
            FIXED.forEach { hex ->
                val spec = ColorSpec(fixed = hex)
                val color = Color.parseColor(hex)
                row.addView(
                    swatch(context, color, isSelected(spec), hex) { onPick(spec) }.apply { tag = spec to color },
                    swatchParams
                )
            }
        }
    }

    private fun swatch(
        context: Context,
        color: Int,
        selected: Boolean,
        name: String,
        onClick: () -> Unit
    ): ImageView {
        val view = ImageView(context)
        // Its colour by name for a screen reader, and whether it's the pick.
        view.contentDescription = name
        view.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(color)
        }
        view.scaleType = ImageView.ScaleType.CENTER_INSIDE
        view.setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
        markSwatch(view, color, selected)
        view.setOnClickListener { onClick() }
        return view
    }

    // The tick on the picked swatch, or none.
    private fun markSwatch(view: ImageView, color: Int, selected: Boolean) {
        if (view.isSelected == selected && (view.drawable != null) == selected) return
        view.isSelected = selected
        if (selected) {
            view.setImageResource(R.drawable.ic_check)
            // Check contrast follows the swatch, not the theme.
            val bright = Color.red(color) * 299 + Color.green(color) * 587 + Color.blue(color) * 114 > 160_000
            view.setColorFilter(if (bright) Color.BLACK else Color.WHITE)
        } else {
            view.setImageDrawable(null)
            view.clearColorFilter()
        }
    }

    private fun rowLabel(context: Context, textRes: Int): TextView = TextView(context).apply {
        setText(textRes)
        setTextColor(context.getColor(R.color.textSecondary))
        textSizeOf(R.dimen.text_secondary)
    }

    private const val OPAQUE = 0xFF000000.toInt()
    private const val CUSTOM_SAVE_DELAY_MS = 300L
    private const val CONTRAST_STEP = 5
    private const val FULL_OPACITY = 100
    private const val ALPHA_SHIFT = 24
    private const val ALPHA_MAX = 255
    // The feed page's own dim: half black.
}
