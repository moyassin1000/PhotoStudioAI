package com.photostudioai.editor
import org.junit.Test
import org.junit.Assert.assertEquals
class DimensionsTest {
 @Test fun landscape() { assertEquals(1080 to 540, AdvancedEngine.dimensions(4000,2000,1080)) }
 @Test fun portrait() { assertEquals(540 to 1080, AdvancedEngine.dimensions(2000,4000,1080)) }
 @Test fun minimumPixel() { assertEquals(1 to 64, AdvancedEngine.dimensions(1,4000,64)) }
}
