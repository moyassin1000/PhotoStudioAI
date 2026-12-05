package com.photostudioai.editor

import android.graphics.Bitmap
import android.graphics.Color
import kotlin.math.roundToInt

/** Absolute strength applied to a stable input, not cumulative per slider event. */
object AdjustmentEngine {
    fun factor(percent:Int):Float=percent.coerceIn(0,100)/100f
    fun apply(src:Bitmap,tool:String,percent:Int):Bitmap{
        val f=factor(percent)
        if(f==0f)return src
        return when(tool){
            "brighten"->ImageEngine.adjust(src,80f*f,1f,1f)
            "darken"->ImageEngine.adjust(src,-80f*f,1f,1f)
            "contrast"->ImageEngine.adjust(src,0f,1f+.8f*f,1f)
            "softContrast"->ImageEngine.adjust(src,0f,1f-.5f*f,1f)
            "saturate"->ImageEngine.adjust(src,0f,1f,1f+f)
            "desaturate"->ImageEngine.adjust(src,0f,1f,1f-f)
            else->{
                val effect=when(tool){
                    "enhance"->AdvancedEngine.enhance(src)
                    "sharpen"->AdvancedEngine.detail(src,true)
                    "smooth"->AdvancedEngine.detail(src,false)
                    "vignette"->AdvancedEngine.vignette(src)
                    "sepia","warm","cool"->AdvancedEngine.filter(src,tool)
                    else->error("Unknown adjustment")
                }
                if(effect===src||f==1f)effect else mix(src,effect,f)
            }
        }
    }
    private fun mix(src:Bitmap,effect:Bitmap,f:Float):Bitmap{
        val w=src.width;val h=src.height
        require(w==effect.width&&h==effect.height)
        val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888)
        val a=IntArray(w);val b=IntArray(w)
        fun blend(x:Int,y:Int)=(x+(y-x)*f).roundToInt().coerceIn(0,255)
        for(row in 0 until h){
            src.getPixels(a,0,w,0,row,w,1);effect.getPixels(b,0,w,0,row,w,1)
            for(i in 0 until w){
                val x=a[i];val y=b[i]
                a[i]=Color.argb(blend(Color.alpha(x),Color.alpha(y)),blend(Color.red(x),Color.red(y)),blend(Color.green(x),Color.green(y)),blend(Color.blue(x),Color.blue(y)))
            }
            out.setPixels(a,0,w,0,row,w,1)
        }
        return out
    }
}
