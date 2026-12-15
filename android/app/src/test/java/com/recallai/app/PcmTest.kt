package com.recallai.app

import com.recallai.app.voice.Pcm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Audio conversion used to drive the video avatar's lip sync. */
class PcmTest {
    private fun wav(rate: Int, channels: Int, samples: ShortArray): ByteArray {
        val data = samples.size * 2
        val b = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
        b.put("RIFF".toByteArray()); b.putInt(36 + data); b.put("WAVE".toByteArray())
        b.put("fmt ".toByteArray()); b.putInt(16); b.putShort(1); b.putShort(channels.toShort()); b.putInt(rate)
        b.putInt(rate * channels * 2); b.putShort((channels * 2).toShort()); b.putShort(16)
        b.put("data".toByteArray()); b.putInt(data); samples.forEach { b.putShort(it) }
        return b.array()
    }

    @Test fun rawPcmFromTheVoiceServiceResamplesTo16k() {
        val raw = ByteBuffer.allocate(24_000 * 2).order(ByteOrder.LITTLE_ENDIAN).apply { repeat(24_000) { putShort(500) } }.array()
        val out = Pcm.toMono16k(Pcm.fromPcm16(raw, 24_000))
        assertEquals(16_000 * 2, out.size)
        assertEquals(500, ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).getShort(200).toInt())
    }

    @Test fun parsesAndResamplesTo16kMono() {
        val parsed = Pcm.parseWav(wav(24_000, 2, ShortArray(48_000) { 1000 }))
        assertNotNull(parsed)
        assertEquals(24_000, parsed!!.sampleRate)
        val out = Pcm.toMono16k(parsed)
        assertEquals(16_000 * 2, out.size) // 1 second of 16 kHz PCM16
        assertEquals(1000, ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN).getShort(100).toInt())
    }

    @Test fun rejectsNonWavData() {
        assertNull(Pcm.parseWav(ByteArray(10)))
        assertNull(Pcm.parseWav(ByteArray(64) { 1 }))
    }
}
