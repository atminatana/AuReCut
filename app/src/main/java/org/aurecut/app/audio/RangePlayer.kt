package org.aurecut.app.audio

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import org.aurecut.app.core.PcmClip
import org.aurecut.app.core.PcmReader

/** Current playback state of the range player. */
enum class PlaybackState { Idle, Playing, Paused }

/** Plays a frame range of a clip through AudioTrack and reports the playback position. */
class RangePlayer(private val clip: PcmClip) {

    private class Session {
        @Volatile var stop = false
        @Volatile var paused = false
        @Volatile var track: AudioTrack? = null
        val startFrame: Long
        val endFrame: Long
        val onPosition: (Long) -> Unit
        val onEnded: () -> Unit

        constructor(
            startFrame: Long,
            endFrame: Long,
            onPosition: (Long) -> Unit,
            onEnded: () -> Unit,
        ) {
            this.startFrame = startFrame
            this.endFrame = endFrame
            this.onPosition = onPosition
            this.onEnded = onEnded
        }
    }

    @Volatile private var current: Session? = null

    /** Current playback state. */
    val state: PlaybackState
        get() = when {
            current == null -> PlaybackState.Idle
            current!!.paused -> PlaybackState.Paused
            else -> PlaybackState.Playing
        }

    /** Starts playing [startFrame, endFrame). Callbacks come from the player thread and only for the latest session. */
    fun play(
        startFrame: Long,
        endFrame: Long,
        onPosition: (Long) -> Unit,
        onEnded: () -> Unit,
    ) {
        stopQuietly()
        val session = Session(startFrame, endFrame, onPosition, onEnded)
        current = session
        Thread({ run(session) }, "AuReCut-player").start()
    }

    /** Pauses playback. The track stays alive; call [resume] to continue from the same position. */
    fun pause() {
        val s = current ?: return
        if (s.paused) return
        s.paused = true
        try { s.track?.pause() } catch (e: IllegalStateException) { /* already released */ }
    }

    /** Resumes playback after [pause]. No-op when not paused. */
    fun resume() {
        val s = current ?: return
        if (!s.paused) return
        s.paused = false
        try { s.track?.play() } catch (e: IllegalStateException) { /* already released */ }
    }

    /**
     * Seeks to [frame] within the current range and continues playback.
     * The frame is clamped to [startFrame, endFrame] of the current session.
     */
    fun seekTo(frame: Long) {
        val s = current ?: return
        val endFrame = s.endFrame
        val onPosition = s.onPosition
        val onEnded = s.onEnded
        stopQuietly()
        play(frame.coerceIn(s.startFrame, endFrame), endFrame, onPosition, onEnded)
    }

    /** Stops playback and releases the track. Does not fire [onEnded]. */
    fun stop() {
        stopQuietly()
    }

    private fun stopQuietly() {
        val s = current ?: return
        s.stop = true
        current = null
        try { s.track?.pause(); s.track?.flush() } catch (e: IllegalStateException) { /* already released */ }
        try { s.track?.stop() } catch (e: IllegalStateException) { /* never started */ }
        s.track?.release()
    }

    private fun run(s: Session) {
        val ch = clip.channels
        val rate = clip.sampleRate
        var track: AudioTrack? = null
        try {
            PcmReader(clip).use { reader ->
                if (s.stop) return

                val mask = if (ch == 2) AudioFormat.CHANNEL_OUT_STEREO else AudioFormat.CHANNEL_OUT_MONO
                val minBuffer = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT)
                val t = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(rate)
                            .setChannelMask(mask)
                            .build(),
                    )
                    .setBufferSizeInBytes(maxOf(minBuffer, rate * ch * 2 / 4))
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track = t
                s.track = t
                t.play()

                val chunkFrames = rate / 20
                val shorts = ShortArray(chunkFrames * ch)
                var pos = s.startFrame
                var written = 0L

                fun reportHead() {
                    val head = t.playbackHeadPosition.toLong() and 0xFFFFFFFFL
                    if (current === s) s.onPosition(s.startFrame + minOf(head, written))
                }

                while (pos < s.endFrame && !s.stop) {
                    // Wait while paused, without releasing the track.
                    while (s.paused && !s.stop) {
                        Thread.sleep(20)
                    }
                    if (s.stop) break

                    val n = reader.read(pos, minOf(chunkFrames.toLong(), s.endFrame - pos).toInt(), shorts)
                    if (n <= 0) break
                    var off = 0
                    while (off < n * ch && !s.stop) {
                        val w = t.write(shorts, off, n * ch - off)
                        if (w < 0) {
                            s.stop = true
                            break
                        }
                        off += w
                    }
                    pos += n
                    written += n
                    reportHead()
                }
                // Let the buffered audio finish before closing the track.
                while (!s.stop && !s.paused && (t.playbackHeadPosition.toLong() and 0xFFFFFFFFL) < written) {
                    Thread.sleep(20)
                    reportHead()
                }
            }
        } catch (e: Exception) {
            // playback problems (device busy, track creation failed) just end playback
        } finally {
            try {
                track?.stop()
            } catch (e: IllegalStateException) {
                // never started
            }
            track?.release()
            if (current === s) {
                current = null
                if (!s.paused) {
                    s.onEnded()
                }
            }
        }
    }
}
