package de.niposch.immersion

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** The sound of a stretch of the video, one channel */
class Clip(val samples: ShortArray, val rate: Int, /** how much of it was played, 0 to 1 */ val heard: Float)

/**
 * Keeps the last minute and a half of what was played, so a line's audio needs no second download.
 * Each piece is kept with its time in the player's own clock ([offsetUs] is where the video starts in it).
 */
class AudioMemory(private val keepBytes: Int = 90 * 48000 * 2) {
    private class Piece(val startUs: Long, val rate: Int, val samples: ShortArray)

    private val pieces = ArrayDeque<Piece>()
    private var bytes = 0

    @Synchronized
    fun clear() {
        pieces.clear()
        bytes = 0
    }

    @Synchronized
    fun add(startUs: Long, rate: Int, samples: ShortArray) {
        pieces.addLast(Piece(startUs, rate, samples))
        bytes += samples.size * 2
        while (bytes > keepBytes) bytes -= pieces.removeFirst().samples.size * 2
    }

    /** What was played from [startUs] to [endUs] in the player's clock; a stretch heard twice is the newest */
    @Synchronized
    fun clip(startUs: Long, endUs: Long): Clip? {
        val rate = pieces.lastOrNull { it.startUs < endUs && it.endUs() > startUs }?.rate ?: return null
        val out = ShortArray(((endUs - startUs) * rate / 1_000_000).toInt().coerceAtLeast(0))
        if (out.isEmpty()) return null
        val heard = BooleanArray(out.size)
        for (piece in pieces) {
            if (piece.rate != rate || piece.startUs >= endUs || piece.endUs() <= startUs) continue
            val at = ((piece.startUs - startUs) * rate / 1_000_000).toInt()
            for (i in maxOf(0, -at) until minOf(piece.samples.size, out.size - at)) {
                out[at + i] = piece.samples[i]
                heard[at + i] = true
            }
        }
        return Clip(out, rate, heard.count { it }.toFloat() / out.size)
    }

    private fun Piece.endUs() = startUs + samples.size * 1_000_000L / rate
}

/** Passes everything on to the player's own audio output, and what's 16-bit sound to [memory] too. */
class TappedAudioSink(sink: AudioSink, private val onPlay: (TappedAudioSink) -> Unit) : ForwardingAudioSink(sink) {
    val memory = AudioMemory()

    private var format: Format? = null
    private var pending: ByteBuffer? = null // offered before and not taken whole: kept already

    override fun configure(inputFormat: Format, specifiedBufferSize: Int, outputChannels: IntArray?) {
        format = inputFormat.takeIf { it.pcmEncoding == C.ENCODING_PCM_16BIT && it.channelCount > 0 && it.sampleRate > 0 }
        super.configure(inputFormat, specifiedBufferSize, outputChannels)
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        val format = format
        if (format != null && buffer !== pending) memory.add(presentationTimeUs, format.sampleRate, mono(buffer, format.channelCount))
        val taken = super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        pending = if (taken) null else buffer
        return taken
    }

    override fun play() {
        onPlay(this)
        super.play()
    }

    override fun flush() {
        pending = null
        super.flush()
    }

    override fun reset() {
        pending = null
        super.reset()
    }

    private fun mono(buffer: ByteBuffer, channels: Int): ShortArray {
        val all = buffer.duplicate().order(ByteOrder.nativeOrder()).asShortBuffer()
        return ShortArray(all.remaining() / channels) { frame ->
            var sum = 0
            for (c in 0 until channels) sum += all.get(all.position() + frame * channels + c)
            (sum / channels).toShort()
        }
    }
}

/** A clip as an .m4a, which Anki plays on every platform. */
object ClipEncoder {
    fun m4a(clip: Clip, directory: File): ByteArray {
        val file = File.createTempFile("clip", ".m4a", directory)
        try {
            encode(clip, file)
            return file.readBytes()
        } finally {
            file.delete()
        }
    }

    private fun encode(clip: Clip, file: File) {
        val mime = MediaFormat.MIMETYPE_AUDIO_AAC
        val codec = MediaCodec.createEncoderByType(mime)
        val muxer = MediaMuxer(file.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
        var muxing = false
        try {
            codec.configure(MediaFormat.createAudioFormat(mime, clip.rate, 1).apply {
                setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                setInteger(MediaFormat.KEY_BIT_RATE, 96_000)
            }, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            codec.start()
            val info = MediaCodec.BufferInfo()
            var track = -1
            var read = 0
            var fed = false
            while (true) {
                if (!fed) {
                    val index = codec.dequeueInputBuffer(5_000)
                    if (index >= 0) {
                        val buffer = codec.getInputBuffer(index)!!.apply { clear(); order(ByteOrder.nativeOrder()) }
                        val count = minOf(buffer.remaining() / 2, clip.samples.size - read)
                        buffer.asShortBuffer().put(clip.samples, read, count)
                        val time = read * 1_000_000L / clip.rate
                        read += count
                        fed = read == clip.samples.size
                        codec.queueInputBuffer(index, 0, count * 2, time, if (fed) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                    }
                }
                val index = codec.dequeueOutputBuffer(info, 5_000)
                if (index == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.outputFormat)
                    muxer.start()
                    muxing = true
                } else if (index >= 0) {
                    if (info.size > 0 && info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) muxer.writeSampleData(track, codec.getOutputBuffer(index)!!, info)
                    codec.releaseOutputBuffer(index, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
            }
        } finally {
            codec.release()
            if (muxing) muxer.stop()
            muxer.release()
        }
    }
}
