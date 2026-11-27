package org.aurecut.app.core

/** A snapshot of the editor state at one point in time. */
data class EditorState(
    val clip: PcmClip,
    val peaks: PeakPyramid,
    val selStart: Long,
    val selEnd: Long,
    val view: ViewWindow,
    val name: String,
    val fromRecording: Boolean,
)

/**
 * The current clip plus its edit history. Each [EditorState] is immutable; applying an effect
 * pushes the current state onto the past stack and creates a new one. [undo] and [redo] move
 * between stacks.
 *
 * Max history depth is 20; older states are dropped.
 */
class EditorDoc(initial: EditorState) {
    private var _current: EditorState = initial
    private var past: MutableList<EditorState> = mutableListOf()
    private var future: MutableList<EditorState> = mutableListOf()

    companion object {
        private const val MAX_DEPTH = 20
    }

    /** Current editor state. */
    val current: EditorState get() = _current

    /** True if [undo] can be called. */
    val canUndo: Boolean get() = past.isNotEmpty()

    /** True if [redo] can be called. */
    val canRedo: Boolean get() = future.isNotEmpty()

    /**
     * Applies [effect] via [processor], producing a new clip and peaks. The current state is
     * pushed onto the past stack; the future stack is cleared.
     */
    fun applyEffect(
        processor: (PcmClip, Effect, (Float) -> Unit, () -> Boolean) -> PcmClip,
        effect: Effect,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): EditorState {
        if (past.size >= MAX_DEPTH) past.removeAt(0)
        past += _current

        val newClip = processor(_current.clip, effect, onProgress, isCancelled)
        val newPeaks = PeakPyramid.build(newClip, onProgress = { onProgress(it) }, isCancelled = isCancelled)
        if (isCancelled()) {
            past.removeAt(past.size - 1)
            throw OperationCancelled()
        }

        future.clear()
        _current = EditorState(
            clip = newClip,
            peaks = newPeaks,
            selStart = 0L,
            selEnd = newClip.frames,
            view = ViewWindow.full(newClip.frames),
            name = _current.name,
            fromRecording = _current.fromRecording,
        )
        return _current
    }

    /** Restores the previous state. Returns the restored state, or null if nothing to undo. */
    fun undo(): EditorState? {
        if (past.isEmpty()) return null
        future += _current
        _current = past.removeAt(past.size - 1)
        return _current
    }

    /** Restores the next state. Returns the restored state, or null if nothing to redo. */
    fun redo(): EditorState? {
        if (future.isEmpty()) return null
        past += _current
        _current = future.removeAt(future.size - 1)
        return _current
    }

    /** Replaces the current state (used when opening a new file or recording). */
    fun replace(state: EditorState) {
        past.clear()
        future.clear()
        _current = state
    }
}
