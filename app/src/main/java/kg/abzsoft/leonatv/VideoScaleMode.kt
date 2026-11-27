package kg.abzsoft.leonatv

import androidx.annotation.StringRes

/**
 * How the video picture is fitted into the player surface.
 */
enum class VideoScaleMode(val value: Int, @param:StringRes val labelRes: Int) {
    /** Keep the original aspect ratio, possible black bars. */
    FIT(0, R.string.scale_fit),

    /** Fill the whole screen, cropping the edges. */
    ZOOM(1, R.string.scale_zoom),

    /** Stretch the picture to the screen, may distort it. */
    STRETCH(2, R.string.scale_stretch);

    fun next(): VideoScaleMode = values()[(ordinal + 1) % values().size]

    companion object {
        fun fromValue(value: Int): VideoScaleMode =
            values().firstOrNull { it.value == value } ?: FIT
    }
}
