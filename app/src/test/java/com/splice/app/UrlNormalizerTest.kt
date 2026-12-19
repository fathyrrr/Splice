package com.splice.app

import com.splice.app.data.repository.UrlNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class UrlNormalizerTest {

    @Test
    fun `extractFirstUrl strips surrounding share text and punctuation`() {
        val raw = "Cek video keren ini: https://youtu.be/abc123?si=XYZ999. Bagus banget!"
        assertEquals("https://youtu.be/abc123?si=XYZ999", UrlNormalizer.extractFirstUrl(raw))
    }

    @Test
    fun `extractFirstUrl returns null when no url present`() {
        assertNull(UrlNormalizer.extractFirstUrl("cuma teks biasa tanpa tautan"))
    }

    @Test
    fun `normalize removes tracking params for deduplication`() {
        val a = UrlNormalizer.normalize("https://www.youtube.com/watch?v=dQw4w9&si=abc&utm_source=share")
        val b = UrlNormalizer.normalize("https://m.youtube.com/watch?v=dQw4w9&feature=youtu.be")
        assertEquals(a, b)
    }
}
