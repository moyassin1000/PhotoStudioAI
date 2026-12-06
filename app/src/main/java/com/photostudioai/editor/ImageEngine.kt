package com.photostudioai.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.net.Uri
import android.provider.MediaStore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import kotlinx.coroutines.tasks.await
import java.io.IOException
import kotlin.math.roundToInt

object ImageEngine {
    fun decode(context: Context, uri: Uri): Bitmap {
        val manager=context.getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
        val maxEdge=if(manager.isLowRamDevice||manager.memoryClass<=128)1280 else 2048
        fun decodeAt(edge:Int):Bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver,uri)){decoder,info,_->
            val (w,h)=ImportSizing.fit(info.size.width,info.size.height,edge)
            decoder.setTargetSize(w,h)
            decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            decoder.setMemorySizePolicy(ImageDecoder.MEMORY_POLICY_LOW_RAM)
        }
        return try{decodeAt(maxEdge)}catch(e:OutOfMemoryError){decodeAt(768)}
    }
    fun rotate(src: Bitmap): Bitmap = Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postRotate(90f) }, true)
    fun flip(src: Bitmap): Bitmap = Bitmap.createBitmap(src, 0, 0, src.width, src.height, Matrix().apply { postScale(-1f,1f) }, true)
    fun crop(src: Bitmap, ratio: Float): Bitmap {
        val w = minOf(src.width, (src.height*ratio).roundToInt()).coerceAtLeast(1)
        val h = minOf(src.height, (src.width/ratio).roundToInt()).coerceAtLeast(1)
        return Bitmap.createBitmap(src,(src.width-w)/2,(src.height-h)/2,w,h)
    }
    fun adjust(src: Bitmap, brightness: Float, contrast: Float, saturation: Float): Bitmap {
        val matrix = ColorMatrix().apply { setSaturation(saturation) }
        val offset = brightness + 128f*(1f-contrast)
        matrix.postConcat(ColorMatrix(floatArrayOf(contrast,0f,0f,0f,offset,0f,contrast,0f,0f,offset,0f,0f,contrast,0f,offset,0f,0f,0f,1f,0f)))
        val dst = Bitmap.createBitmap(src.width,src.height,Bitmap.Config.ARGB_8888)
        Canvas(dst).drawBitmap(src,0f,0f,Paint().apply { colorFilter = ColorMatrixColorFilter(matrix) })
        return dst
    }
    suspend fun cutout(src: Bitmap): Bitmap {
        val client = Segmentation.getClient(SelfieSegmenterOptions.Builder().setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE).build())
        try {
            val mask = client.process(InputImage.fromBitmap(src,0)).await()
            val buf = mask.buffer
            buf.rewind()
            val confidence = FloatArray(mask.width*mask.height) { buf.float }
            val pixels = IntArray(src.width*src.height)
            src.getPixels(pixels,0,src.width,0,0,src.width,src.height)
            for (y in 0 until src.height) for (x in 0 until src.width) {
                val mx = (x.toLong()*mask.width/src.width).toInt()
                val my = (y.toLong()*mask.height/src.height).toInt()
                val i = y*src.width+x
                val a = (Color.alpha(pixels[i])*confidence[my*mask.width+mx].coerceIn(0f,1f)).roundToInt()
                pixels[i] = (pixels[i] and 0xffffff) or (a shl 24)
            }
            return Bitmap.createBitmap(pixels,src.width,src.height,Bitmap.Config.ARGB_8888)
        } finally { client.close() }
    }
    fun export(context: Context, bitmap: Bitmap, png: Boolean, quality: Int): Uri {
        val resolver = context.contentResolver
        val ext = if(png) "png" else "jpg"
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME,"PSAI_"+System.currentTimeMillis()+"."+ext)
            put(MediaStore.Images.Media.MIME_TYPE,if(png) "image/png" else "image/jpeg")
            put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/PhotoStudioAI")
            put(MediaStore.Images.Media.IS_PENDING,1)
        }
        val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values) ?: throw IOException("Cannot create image")
        try {
            val output = if(png) bitmap else Bitmap.createBitmap(bitmap.width,bitmap.height,Bitmap.Config.ARGB_8888).also { Canvas(it).apply { drawColor(Color.WHITE); drawBitmap(bitmap,0f,0f,null) } }
            val ok = resolver.openOutputStream(uri)?.use { output.compress(if(png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG,quality,it) } ?: false
            if(!ok) throw IOException("Cannot write image")
            resolver.update(uri,ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING,0) },null,null)
            return uri
        } catch(e: Exception) { resolver.delete(uri,null,null); throw e }
    }
}
