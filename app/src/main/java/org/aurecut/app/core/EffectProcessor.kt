package org.aurecut.app.core

import android.content.Context
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.min

/**
 * Applies an [Effect] to a [PcmClip], writing the result to a new file in [WorkDir].
 *
 * The original clip is left untouched. The caller is responsible for removing unreferenced
 * temp files (see [WorkDir.clear]).
 */
object EffectProcessor {

    fun apply(
        context: Context,
        clip: PcmClip,
        effect: Effect,
        onProgress: (Float) -> Unit = {},
        isCancelled: () -> Boolean = { false },
    ): PcmClip {
        return when (effect) {
            is Effect.TrimEdges -> trimEdges(context, clip, effect, onProgress, isCancelled)
            is Effect.Normalize -> normalize(context, clip, effect, onProgress, isCancelled)
        }
    }

    /** Copies frames [startFrame, endFrame) to a new raw PCM file. */
    private fun trimEdges(
        context: Context,
        clip: PcmClip,
        effect: Effect.TrimEdges,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean,
    ): PcmClip {
        val out = WorkDir.newFile(context, "trim", "pcm")
        val ch = clip.channels
        val startByte = effect.startFrame * 2L * ch
        val endByte = effect.endFrame * 2L * ch
        val totalBytes = (endByte - startByte).toInt()

        val rafIn = RandomAccessFile(clip.file, "r")
        val outStream = FileOutputStream(out)
        try {
            rafIn.seek(startByte)
            val buf = ByteArray(min(65536, totalBytes))
            var copied = 0L
            while (copied < totalBytes && !isCancelled()) {
                val remaining = (totalBytes - copied).toInt()
                val n = rafIn.read(buf, 0, min(buf.size, remaining))
                if (n < 0) break
                outStream.write(buf, 0, n)
                copied += n
                onProgress((copied / totalBytes.toDouble()).toFloat())
            }
        } finally {
            rafIn.close()
            outStream.close()
        }
        if (isCancelled()) {
            out.delete()
            throw OperationCancelled()
        }
        return PcmClip(out, clip.sampleRate, ch)
    }

    /** Normalizes peak level of the whole clip to [targetDb] and writes to a new raw PCM file. */
    private fun normalize(
        context: Context,
        clip: PcmClip,
        effect: Effect.Normalize,
        onProgress: (Float) -> Unit,
        isCancelled: () -> Boolean,
    ): PcmClip {
        val ch = clip.channels
        val reader = PcmReader(clip)

        // Scan peak over the whole clip.
        val peak = Normalizer.peakAbs(reader, ch, 0, clip.frames, isCancelled)
        if (isCancelled()) {
            reader.close()
            throw OperationCancelled()
        }
        val gain = Normalizer.gainFor(peak, effect.targetDb) ?: 1.0

        // Write gained frames to a new file.
        val out = WorkDir.newFile(context, "normalize", "pcm")
        val outStream = FileOutputStream(out)
        try {
            val buf = ShortArray(8192 * ch)
            var pos = 0L
            val total = clip.frames
            while (pos < total && !isCancelled()) {
                val n = reader.read(pos, min(8192, total - pos).toInt(), buf)
                if (n == 0) break
                if (gain != 1.0) GainSource.applyGain(buf, n * ch, gain)
                val samples = n * ch
                val bb = ByteBuffer.allocate(samples * 2).order(ByteOrder.LITTLE_ENDIAN)
                bb.asShortBuffer().put(buf, 0, samples)
                outStream.write(bb.array())
                pos += n
                onProgress((pos.toFloat() / total).coerceIn(0f, 1f))
            }
        } finally {
            reader.close()
            outStream.close()
        }
        if (isCancelled()) {
            out.delete()
            throw OperationCancelled()
        }
        return PcmClip(out, clip.sampleRate, ch)
    }
}
