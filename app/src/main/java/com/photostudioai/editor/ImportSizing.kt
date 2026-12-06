package com.photostudioai.editor
import kotlin.math.roundToInt
object ImportSizing {
    fun fit(w:Int,h:Int,edge:Int):Pair<Int,Int>{
        require(w>0&&h>0&&edge>0)
        val ratio=minOf(1.0,edge.toDouble()/maxOf(w,h))
        return (w*ratio).roundToInt().coerceAtLeast(1) to (h*ratio).roundToInt().coerceAtLeast(1)
    }
}
