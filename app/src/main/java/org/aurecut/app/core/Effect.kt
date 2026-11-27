package org.aurecut.app.core

/**
 * A non-destructive edit operation applied to a [PcmClip], producing a new clip.
 *
 * Effects are applied to the current selection. The result clip is written to the app's private
 * cache ([WorkDir]) and replaces the current clip in the editor. The previous clip is kept on the
 * undo stack so the effect can be rolled back.
 */
sealed interface Effect {

    /** Crop the clip to the frame range [startFrame, endFrame). */
    data class TrimEdges(val startFrame: Long, val endFrame: Long) : Effect

    /** Normalize peak level of the selection to [targetDb] dBFS. */
    data class Normalize(val targetDb: Double) : Effect

    companion object {
        /** Human-readable label for an effect, used in the UI. */
        fun label(e: Effect): String = when (e) {
            is TrimEdges -> "Trim edges"
            is Normalize -> "Normalize"
        }
    }
}
