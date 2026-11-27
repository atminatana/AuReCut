package org.aurecut.app

import org.aurecut.app.core.Effect
import org.aurecut.app.core.EditorDoc
import org.aurecut.app.core.EditorState
import org.aurecut.app.core.PcmClip
import org.aurecut.app.core.PeakPyramid
import org.aurecut.app.core.ViewWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class EditorDocTest {

    private fun state(frames: Int): EditorState {
        val file = File.createTempFile("aurecut-test", ".pcm").apply {
            writeBytes(ByteArray(frames * 2)) // mono 16-bit
            deleteOnExit()
        }
        val clip = PcmClip(file, 8000, 1)
        return EditorState(
            clip = clip,
            peaks = PeakPyramid.build(clip),
            selStart = 0L,
            selEnd = clip.frames,
            view = ViewWindow.full(clip.frames),
            name = "test",
            fromRecording = false,
        )
    }

    /** Fake effect: replaces the clip with one of [frames] frames, like a real effect would. */
    private fun EditorDoc.applyTrim(frames: Int): EditorState = applyEffect(
        processor = { _, _, _, _ -> state(frames).clip },
        effect = Effect.TrimEdges(0L, frames.toLong()),
    )

    @Test
    fun freshDocHasEmptyHistory() {
        val doc = EditorDoc(state(100))
        assertFalse(doc.canUndo)
        assertFalse(doc.canRedo)
        assertNull(doc.undo())
        assertNull(doc.redo())
    }

    @Test
    fun applyEffectPushesThePreviousState() {
        val first = state(100)
        val doc = EditorDoc(first)
        val applied = doc.applyTrim(50)
        assertEquals(50L, doc.current.clip.frames)
        assertTrue(doc.canUndo)
        assertFalse(doc.canRedo)
        assertSame(first, doc.undo())
        assertSame(applied, doc.redo())
    }

    @Test
    fun undoRestoresAndRedoReapplies() {
        val doc = EditorDoc(state(100))
        val applied = doc.applyTrim(60)
        val restored = doc.undo()
        assertEquals(100L, restored!!.clip.frames)
        assertTrue(doc.canRedo)
        assertFalse(doc.canUndo)
        assertSame(applied, doc.redo())
        assertEquals(60L, doc.current.clip.frames)
        assertFalse(doc.canRedo)
    }

    @Test
    fun applyingClearsTheFuture() {
        val doc = EditorDoc(state(100))
        doc.applyTrim(50)
        doc.undo()
        assertTrue(doc.canRedo)
        doc.applyTrim(30)
        assertFalse(doc.canRedo)
    }

    @Test
    fun historyIsCappedAtTwenty() {
        val doc = EditorDoc(state(100))
        repeat(25) { i -> doc.applyTrim(50 + i) }
        repeat(20) { assertTrue(doc.undo() != null) }
        assertNull(doc.undo())
    }
}
