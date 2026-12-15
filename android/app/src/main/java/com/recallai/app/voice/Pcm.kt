package com.recallai.app.voice

import java.nio.ByteBuffer
import java.nio.ByteOrder

/** WAV parsing and resampling to the 16 kHz mono PCM16 stream the video avatar expects. */
object Pcm {
    data class Wav(val sampleRate: Int, val channels: Int, val samples: ShortArray)

    /** Raw little-endian 16-bit mono PCM (as returned by the voice service) as a [Wav]. */
    fun fromPcm16(bytes: ByteArray, sampleRate: Int): Wav {
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        return Wav(sampleRate, 1, ShortArray(bytes.size / 2) { b.getShort(it * 2) })
    }

    fun parseWav(bytes: ByteArray): Wav? {
        if (bytes.size < 44) return null
        val b = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF" || String(bytes, 8, 4, Charsets.US_ASCII) != "WAVE") return null
        var pos = 12
        var rate = 0
        var channels = 1
        var bits = 16
        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = b.getInt(pos + 4)
            val body = pos + 8
            if (size < 0) return null
            when (id) {
                "fmt " -> {
                    channels = b.getShort(body + 2).toInt()
                    rate = b.getInt(body + 4)
                    bits = b.getShort(body + 14).toInt()
                }
                "data" -> {
                    if (bits != 16 || rate <= 0 || channels <= 0) return null
                    val end = minOf(bytes.size, body + size)
                    val count = (end - body) / 2
                    val out = ShortArray(count)
                    for (i in 0 until count) out[i] = b.getShort(body + i * 2)
                    return Wav(rate, channels, out)
                }
            }
            pos = body + size + (size and 1)
        }
        return null
    }

    /** Downmixes to mono and linearly resamples to [targetRate]; returns little-endian PCM16 bytes. */
    fun toMono16k(wav: Wav, targetRate: Int = 16_000): ByteArray {
        val frames = wav.samples.size / wav.channels
        val mono = FloatArray(frames) { f ->
            var s = 0f
            for (c in 0 until wav.channels) s += wav.samples[f * wav.channels + c]
            s / wav.channels
        }
        val outLen = if (frames == 0) 0 else ((frames.toLong() * targetRate) / wav.sampleRate).toInt()
        val out = ByteBuffer.allocate(outLen * 2).order(ByteOrder.LITTLE_ENDIAN)
        val ratio = wav.sampleRate.toDouble() / targetRate
        for (i in 0 until outLen) {
            val src = i * ratio
            val i0 = src.toInt().coerceAtMost(frames - 1)
            val i1 = (i0 + 1).coerceAtMost(frames - 1)
            val t = (src - i0).toFloat()
            val v = mono[i0] * (1 - t) + mono[i1] * t
            out.putShort(v.toInt().coerceIn(-32768, 32767).toShort())
        }
        return out.array()
    }
}
