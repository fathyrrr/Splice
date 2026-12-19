package com.splice.app

import com.splice.app.data.db.SourcePlatform
import com.splice.app.engine.router.UrlRouter
import okhttp3.OkHttpClient
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlRouterTest {
    private val router = UrlRouter(OkHttpClient())

    @Test
    fun `detectPlatform recognizes major platforms and short links`() {
        assertEquals(SourcePlatform.YOUTUBE, router.detectPlatform("https://youtu.be/abc123"))
        assertEquals(SourcePlatform.YOUTUBE, router.detectPlatform("https://music.youtube.com/watch?v=1"))
        assertEquals(SourcePlatform.TIKTOK, router.detectPlatform("https://vt.tiktok.com/ZSN123/"))
        assertEquals(SourcePlatform.INSTAGRAM, router.detectPlatform("https://www.instagram.com/reel/xyz/"))
        assertEquals(SourcePlatform.FACEBOOK, router.detectPlatform("https://fb.watch/abc123/"))
        assertEquals(SourcePlatform.GENERIC, router.detectPlatform("https://example.org/audio/sample.mp3"))
    }

    @Test
    fun `isShortLink flags known redirectors`() {
        assertTrue(router.isShortLink("https://youtu.be/abc123"))
        assertTrue(router.isShortLink("https://vt.tiktok.com/ZSN123/"))
        assertTrue(router.isShortLink("https://fb.watch/abc/"))
        assertFalse(router.isShortLink("https://www.youtube.com/watch?v=abc123"))
    }

    @Test
    fun `isValidHttpUrl rejects non-http schemes and blanks`() {
        assertTrue(router.isValidHttpUrl("https://example.com/media.mp4"))
        assertFalse(router.isValidHttpUrl("javascript:alert(1)"))
        assertFalse(router.isValidHttpUrl("file:///sdcard/test.mp3"))
        assertFalse(router.isValidHttpUrl(""))
    }
}
