package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.detectPlatform
import com.example.data.extractFirstHttpUrl
import com.example.model.VideoPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @Test
    fun `read app name from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Auto Edit Tool", appName)
    }

    @Test
    fun `extract url from social share text and detect platforms`() {
        val tiktokShare = "Check out this video https://vt.tiktok.com/ZS12345/ #reels"
        val extracted = extractFirstHttpUrl(tiktokShare)
        assertEquals("https://vt.tiktok.com/ZS12345/", extracted)
        assertEquals(VideoPlatform.TIKTOK, detectPlatform(extracted!!))

        assertEquals(VideoPlatform.PINTEREST, detectPlatform("https://pin.it/abc123"))
        assertEquals(VideoPlatform.INSTAGRAM, detectPlatform("https://www.instagram.com/reel/Cx123/"))
        assertNull(detectPlatform("https://example.com/not-a-video"))
    }
}
