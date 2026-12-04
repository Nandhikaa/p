package com.example

import com.example.data.detectPlatform
import com.example.data.extractFirstHttpUrl
import com.example.model.VideoPlatform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun extractUrlFromShareText_andDetectSupportedPlatforms() {
        val tiktokShare = "Check out this video https://vt.tiktok.com/ZS12345/ #reels"
        val extracted = extractFirstHttpUrl(tiktokShare)
        assertEquals("https://vt.tiktok.com/ZS12345/", extracted)
        assertEquals(VideoPlatform.TIKTOK, detectPlatform(extracted!!))

        assertEquals(VideoPlatform.PINTEREST, detectPlatform("https://pin.it/abc123"))
        assertEquals(VideoPlatform.INSTAGRAM, detectPlatform("https://www.instagram.com/reel/Cx123/"))
        assertEquals(VideoPlatform.DIRECT_VIDEO, detectPlatform("https://cdn.example.com/clip.mp4"))
        assertNull(detectPlatform("https://example.com/not-a-video"))
    }

    @Test
    fun extractPinterestImageUrls_upgradesThumbnailsAndFiltersAvatars() {
        val samplePayload = """
            {"url":"https:\/\/i.pinimg.com\/474x\/aa\/bb\/cc\/estetik1.jpg",
             "orig":"https://i.pinimg.com/736x/dd/ee/ff/estetik2.jpg",
             "avatar":"https://i.pinimg.com/75x75_RS/user_avatar.jpg"}
        """.trimIndent()

        val extracted = com.example.data.extractPinterestImageUrlsFromPayload(samplePayload)
        assertEquals(
            listOf(
                "https://i.pinimg.com/736x/aa/bb/cc/estetik1.jpg",
                "https://i.pinimg.com/736x/dd/ee/ff/estetik2.jpg",
            ),
            extracted,
        )
    }

    @Test
    fun watermarkPositions_onlyTopAndBottomCenter20Percent() {
        val positions = com.example.model.WatermarkPosition.entries
        assertEquals(2, positions.size)
        assertEquals(com.example.model.WatermarkPosition.TOP_CENTER, positions[0])
        assertEquals(com.example.model.WatermarkPosition.BOTTOM_CENTER, positions[1])
    }

    @Test
    fun videoCropSpec_calculatesVisibleFractionsSafely() {
        val crop = com.example.model.VideoCropSpec(top = 0.12f, bottom = 0.14f, left = 0.05f, right = 0.05f)
        assertEquals(true, crop.isActive)
        assertEquals(0.90f, crop.visibleWidthFraction, 0.001f)
        assertEquals(0.74f, crop.visibleHeightFraction, 0.001f)
    }
}
