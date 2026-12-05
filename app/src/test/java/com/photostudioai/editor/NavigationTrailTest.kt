package com.photostudioai.editor
import org.junit.Assert.*
import org.junit.Test
class NavigationTrailTest {
 @Test fun returnsInReverseOrder(){val h=mutableListOf<String>();NavigationTrail.push(h,"adjust","crop");NavigationTrail.push(h,"crop","export");assertEquals("crop",NavigationTrail.pop(h));assertEquals("adjust",NavigationTrail.pop(h));assertNull(NavigationTrail.pop(h))}
 @Test fun sameScreenNotDuplicated(){val h=mutableListOf<String>();NavigationTrail.push(h,"crop","crop");assertTrue(h.isEmpty())}
 @Test fun bounded(){val h=mutableListOf<String>();repeat(100){NavigationTrail.push(h,"a"+it,"b"+it)};assertEquals(40,h.size);assertEquals("a99",NavigationTrail.pop(h))}
}
