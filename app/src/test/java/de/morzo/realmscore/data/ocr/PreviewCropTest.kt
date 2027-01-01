package de.morzo.realmscore.data.ocr

import org.junit.Assert.assertEquals
import org.junit.Test

class PreviewCropTest {

    @Test
    fun `a narrow view cuts the frame's sides evenly`() {
        assertEquals(FrameCrop(180, 0, 720, 1440), visibleCrop(1080, 1440, 1000, 2000))
    }

    @Test
    fun `a wide view cuts the frame's top and bottom evenly`() {
        assertEquals(FrameCrop(0, 180, 1080, 1080), visibleCrop(1080, 1440, 500, 500))
    }

    @Test
    fun `the same shape or an unknown view keeps the whole frame`() {
        assertEquals(FrameCrop(0, 0, 1080, 1440), visibleCrop(1080, 1440, 540, 720))
        assertEquals(FrameCrop(0, 0, 1080, 1440), visibleCrop(1080, 1440, 0, 0))
    }
}
