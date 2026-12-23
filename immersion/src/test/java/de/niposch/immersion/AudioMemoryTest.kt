package de.niposch.immersion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AudioMemoryTest {
    private fun sound(ms: Int, value: Int) = ShortArray(ms) { value.toShort() } // at 1000 Hz, one sample a millisecond

    @Test fun `a clip is put together from what was played`() {
        val memory = AudioMemory()
        memory.add(0, 1000, sound(100, 1))
        memory.add(100_000, 1000, sound(100, 2))
        val clip = memory.clip(50_000, 150_000)!!
        assertEquals(List(50) { 1 } + List(50) { 2 }, clip.samples.map { it.toInt() })
        assertEquals(1f, clip.heard)
    }

    @Test fun `what wasn't played is silent and counted`() {
        val memory = AudioMemory()
        memory.add(0, 1000, sound(50, 1))
        assertEquals(0.5f, memory.clip(0, 100_000)!!.heard)
        assertNull(memory.clip(200_000, 300_000))
    }

    @Test fun `the oldest goes first, and a stretch heard again is the newest`() {
        val memory = AudioMemory(keepBytes = 400)
        for (i in 0 until 4) memory.add(i * 100_000L, 1000, sound(100, i))
        assertNull(memory.clip(0, 100_000))
        memory.add(200_000, 1000, sound(100, 9))
        assertEquals(9, memory.clip(200_000, 300_000)!!.samples[0].toInt())
    }
}
