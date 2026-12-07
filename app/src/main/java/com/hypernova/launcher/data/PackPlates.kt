package com.hypernova.launcher.data

import android.graphics.Color
import android.graphics.drawable.Drawable
import androidx.core.graphics.createBitmap
import androidx.core.graphics.get

// What a pack puts on the apps it has no icon for, read from its appfilter:
// every image an iconback, iconmask or iconupon names (img1, img2, ..., and
// any named otherwise), and the scale the app's icon is drawn at among them.
// Each app gets one of each list, picked from its component.
class PackPlates(
    private val backs: List<Drawable>,
    private val masks: List<Drawable>,
    private val upons: List<Drawable>,
    private val scale: Float
) {

    // A mask is cut out of the icon; one drawn as a shape (clear at its
    // corner, solid in its middle) is kept instead, the icon cut to it.
    private val maskKeeps = masks.firstOrNull()?.let(::drawnAsShape) == true

    val drawables: List<Drawable> get() = backs + masks + upons

    // The backs' typical width, for a pack with no art of its own to size
    // its plated icons by. Measured once, from the backs already decoded.
    val backsBox: Float? by lazy { PackArtBox.of(backs) }

    // Null for a pack with none of them: its apps keep their own icons.
    fun forComponent(component: String?): IconPackDecoration? {
        if (backs.isEmpty() && masks.isEmpty() && upons.isEmpty()) return null
        return IconPackDecoration(
            back = pick(backs, component),
            mask = pick(masks, component),
            upon = pick(upons, component),
            scale = scale,
            maskKeeps = maskKeeps
        )
    }

    // component is null where there is nothing to key on, which takes the
    // first, the way this always behaved.
    private fun pick(list: List<Drawable>, component: String?): Drawable? = when {
        list.isEmpty() -> null
        component == null -> list.first()
        else -> list[IconPackRepository.backIndex(component, list.size)]
    }

    private fun drawnAsShape(mask: Drawable): Boolean = runCatching {
        val bitmap = createBitmap(PROBE_SIZE, PROBE_SIZE)
        mask.setBounds(0, 0, PROBE_SIZE, PROBE_SIZE)
        mask.draw(android.graphics.Canvas(bitmap))
        val corner = Color.alpha(bitmap[0, 0])
        val middle = Color.alpha(bitmap[PROBE_SIZE / 2, PROBE_SIZE / 2])
        bitmap.recycle()
        keepsInside(corner, middle)
    }.getOrDefault(false)

    companion object {
        // The scale an app's icon is drawn at when the pack names none.
        const val DEFAULT_SCALE = 0.75f

        // The smallest scale a pack may draw an app's icon at.
        const val MIN_SCALE = 0.3f

        private const val PROBE_SIZE = 64
        private const val SOLID = 128

        fun keepsInside(cornerAlpha: Int, middleAlpha: Int): Boolean = cornerAlpha == 0 && middleAlpha >= SOLID

        // The images an iconback, iconmask or iconupon names: every
        // attribute's value, blanks left out. Its img1, img2, ... come first,
        // in their number's order whatever order the file has them in, and
        // packs that start at img0 or skip one still count (B87: only img1
        // was read, so packs meant to vary their plates gave every app the
        // same one). An image under any other name (img="gloss", mask="m")
        // follows them in the file's order; one that names no drawable the
        // pack has is dropped when the plates are decoded.
        fun images(attributes: List<Pair<String, String>>): List<String> {
            val numbered = attributes.mapNotNull { (name, value) ->
                name.takeIf { it.startsWith("img") }?.removePrefix("img")?.toIntOrNull()?.let { it to value }
            }
            val named = attributes.filter { (name, _) ->
                !(name.startsWith("img") && name.removePrefix("img").toIntOrNull() != null)
            }
            return (numbered.sortedBy { it.first }.map { it.second } + named.map { it.second })
                .map { it.trim() }
                .filter { it.isNotEmpty() }
        }

        // A <scale factor>, clamped to what a pack can mean by it; a factor
        // that isn't a positive number leaves the scale as it was.
        fun scaleOf(factor: String?, current: Float): Float =
            factor?.trim()?.toFloatOrNull()?.takeIf { it > 0f && it.isFinite() }?.coerceIn(MIN_SCALE, 1f) ?: current

        val EMPTY = PackPlates(emptyList(), emptyList(), emptyList(), DEFAULT_SCALE)
    }
}
