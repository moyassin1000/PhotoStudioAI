package com.photostudioai.editor
import org.junit.Assert.assertEquals
import org.junit.Test
class ImportSizingTest{
 @Test fun landscape(){assertEquals(2048 to 1536,ImportSizing.fit(4000,3000,2048))}
 @Test fun portrait(){assertEquals(960 to 1280,ImportSizing.fit(3000,4000,1280))}
 @Test fun tiny(){assertEquals(12 to 10,ImportSizing.fit(12,10,2048))}
 @Test fun panorama(){assertEquals(2048 to 1,ImportSizing.fit(100000,1,2048))}
}
