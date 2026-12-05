package com.photostudioai.editor
import org.junit.Assert.assertEquals
import org.junit.Test
class AdjustmentTest {
    @Test fun strengthMapping(){
        assertEquals(0f,AdjustmentEngine.factor(0),0f)
        assertEquals(.01f,AdjustmentEngine.factor(1),.0001f)
        assertEquals(.5f,AdjustmentEngine.factor(50),.0001f)
        assertEquals(1f,AdjustmentEngine.factor(100),0f)
        assertEquals(0f,AdjustmentEngine.factor(-10),0f)
        assertEquals(1f,AdjustmentEngine.factor(200),0f)
    }
}
