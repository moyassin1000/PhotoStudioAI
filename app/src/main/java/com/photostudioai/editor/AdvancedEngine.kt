package com.photostudioai.editor

import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.MediaStore
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.tasks.await
import kotlin.math.*
import java.io.IOException

object AdvancedEngine {
    suspend fun subject(src: Bitmap): Bitmap {
        val client = SubjectSegmentation.getClient(SubjectSegmenterOptions.Builder().enableForegroundBitmap().build())
        try {
            val result = client.process(InputImage.fromBitmap(src, 0)).await()
            return result.foregroundBitmap ?: error("No foreground; model may still be downloading.")
        } finally { client.close() }
    }
    suspend fun text(src: Bitmap): String {
        val client = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        try { return client.process(InputImage.fromBitmap(src, 0)).await().text }
        finally { client.close() }
    }
    fun dimensions(w:Int,h:Int,longEdge:Int): Pair<Int,Int> {
        require(w>0 && h>0 && longEdge>0)
        val f=longEdge.toDouble()/max(w,h)
        return max(1,(w*f).roundToInt()) to max(1,(h*f).roundToInt())
    }
    fun resize(src: Bitmap, edge: Int): Bitmap {
        val (w,h)=dimensions(src.width,src.height,edge.coerceIn(64,4096))
        return Bitmap.createScaledBitmap(src,w,h,true)
    }
    fun filter(src:Bitmap, kind:String): Bitmap {
        val matrix=when(kind){
            "sepia" -> ColorMatrix(floatArrayOf(.393f,.769f,.189f,0f,0f,.349f,.686f,.168f,0f,0f,.272f,.534f,.131f,0f,0f,0f,0f,0f,1f,0f))
            "warm" -> ColorMatrix(floatArrayOf(1.08f,0f,0f,0f,6f,0f,1.02f,0f,0f,0f,0f,0f,.90f,0f,0f,0f,0f,0f,1f,0f))
            "cool" -> ColorMatrix(floatArrayOf(.92f,0f,0f,0f,0f,0f,1f,0f,0f,0f,0f,0f,1.10f,0f,5f,0f,0f,0f,1f,0f))
            else -> ColorMatrix(floatArrayOf(-1f,0f,0f,0f,255f,0f,-1f,0f,0f,255f,0f,0f,-1f,0f,255f,0f,0f,0f,1f,0f))
        }
        return Bitmap.createBitmap(src.width,src.height,Bitmap.Config.ARGB_8888).also { Canvas(it).drawBitmap(src,0f,0f,Paint().apply{colorFilter=ColorMatrixColorFilter(matrix)}) }
    }
    private fun pixels(src:Bitmap)=IntArray(src.width*src.height).also { src.getPixels(it,0,src.width,0,0,src.width,src.height) }
    fun enhance(src:Bitmap):Bitmap {
        val p=pixels(src);val hist=IntArray(256)
        var total=0
        for(v in p){if(Color.alpha(v)>32){hist[(Color.red(v)*77+Color.green(v)*150+Color.blue(v)*29)/256]++;total++}}
        if(total==0)return src
        val trim=(total*.01).toInt()
        var lo=0; var hi=255;var n=0
        while(lo<254 && n+hist[lo]<=trim){n+=hist[lo];lo++}
        n=0
        while(hi>1 && n+hist[hi]<=trim){n+=hist[hi];hi--}
        if(hi-lo<12)return src
        val scale=255f/(hi-lo)
        for(i in p.indices){val v=p[i]
            fun channel(x:Int)=((x-lo)*scale).roundToInt().coerceIn(0,255)
            p[i]=Color.argb(Color.alpha(v),channel(Color.red(v)),channel(Color.green(v)),channel(Color.blue(v)))
        }
        return Bitmap.createBitmap(p,src.width,src.height,Bitmap.Config.ARGB_8888)
    }
    fun detail(src:Bitmap, sharpen:Boolean):Bitmap {
        val w=src.width;val h=src.height;val p=pixels(src);val out=p.copyOf()
        for(y in 1 until h-1) for(x in 1 until w-1){
            val i=y*w+x;val v=p[i]
            if(Color.alpha(v)!=255 || listOf(p[i-1],p[i+1],p[i-w],p[i+w]).any{Color.alpha(it)!=255})continue
            fun c(read:(Int)->Int):Int {
                val center=read(v);val around=read(p[i-1])+read(p[i+1])+read(p[i-w])+read(p[i+w])
                return (if(sharpen) 2*center-around/4 else (2*center+around)/6).coerceIn(0,255)
            }
            out[i]=Color.argb(255,c(Color::red),c(Color::green),c(Color::blue))
        }
        return Bitmap.createBitmap(out,w,h,Bitmap.Config.ARGB_8888)
    }
    fun background(src:Bitmap,color:Int):Bitmap = Bitmap.createBitmap(src.width,src.height,Bitmap.Config.ARGB_8888).also {
        Canvas(it).apply { drawColor(color);drawBitmap(src,0f,0f,null) }
    }
    fun addText(src:Bitmap,text:String):Bitmap {
        val out=src.copy(Bitmap.Config.ARGB_8888,true)
        val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=Color.WHITE;textAlign=Paint.Align.CENTER;textSize=max(12f,src.width*.055f);typeface=Typeface.DEFAULT_BOLD;setShadowLayer(3f,1f,1f,Color.BLACK)}
        if(p.measureText(text)>src.width*.9f) p.textSize*=src.width*.9f/p.measureText(text)
        Canvas(out).drawText(text,src.width/2f,src.height*.9f,p)
        return out
    }
    fun vignette(src:Bitmap):Bitmap {
        val out=src.copy(Bitmap.Config.ARGB_8888,true)
        val p=Paint().apply{shader=RadialGradient(src.width/2f,src.height/2f,hypot(src.width/2f,src.height/2f),intArrayOf(Color.TRANSPARENT,0xAA000000.toInt()),floatArrayOf(.45f,1f),Shader.TileMode.CLAMP)}
        Canvas(out).drawRect(0f,0f,src.width.toFloat(),src.height.toFloat(),p)
        return out
    }
    fun retouch(src:Bitmap,nx:Float,ny:Float,fraction:Float):Bitmap {
        val w=src.width;val h=src.height;val p=pixels(src);val out=p.copyOf()
        val cx=(nx.coerceIn(0f,1f)*(w-1)).roundToInt();val cy=(ny.coerceIn(0f,1f)*(h-1)).roundToInt()
        val r=max(2,(min(w,h)*fraction.coerceIn(.015f,.18f)).roundToInt())
        for(y in max(0,cy-r)..min(h-1,cy+r)) for(x in max(0,cx-r)..min(w-1,cx+r)){
            val dx=(x-cx).toDouble();val dy=(y-cy).toDouble();val dist=hypot(dx,dy)
            if(dist>r)continue
            val samples=IntArray(8){j->
                val angle=j*PI/4
                val sx=(cx+cos(angle)*r*1.18).roundToInt().coerceIn(0,w-1)
                val sy=(cy+sin(angle)*r*1.18).roundToInt().coerceIn(0,h-1)
                p[sy*w+sx]
            }
            val weights=DoubleArray(8){j-> val angle=j*PI/4; 1.0/(1.0+hypot(dx-cos(angle)*r,dy-sin(angle)*r))}
            val mix=((r-dist)/max(1.0,r*.25)).coerceIn(0.0,1.0)
            val old=p[y*w+x]
            fun c(read:(Int)->Int):Int = (read(old)*(1-mix)+samples.indices.sumOf{read(samples[it])*weights[it]}/weights.sum()*mix).roundToInt().coerceIn(0,255)
            out[y*w+x]=Color.argb(c(Color::alpha),c(Color::red),c(Color::green),c(Color::blue))
        }
        return Bitmap.createBitmap(out,w,h,Bitmap.Config.ARGB_8888)
    }
    fun export(context:Context,src:Bitmap,format:String,quality:Int):Uri {
        if(format=="PNG" || format=="JPEG")return ImageEngine.export(context,src,format=="PNG",quality)
        val pdf=format=="PDF"
        val mime=if(pdf)"application/pdf" else "image/webp"
        val resolver=context.contentResolver
        val uri=resolver.insert(if(pdf) MediaStore.Downloads.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI,ContentValues().apply{
            put(MediaStore.MediaColumns.DISPLAY_NAME,"PSAI_"+System.currentTimeMillis()+if(pdf)".pdf" else ".webp")
            put(MediaStore.MediaColumns.MIME_TYPE,mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH,if(pdf)"Download/PhotoStudioAI" else "Pictures/PhotoStudioAI")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        })?:throw IOException("Cannot create file")
        try{
            resolver.openOutputStream(uri)?.use{stream->
                if(pdf){
                    PdfDocument().useDoc { doc->
                        val page=doc.startPage(PdfDocument.PageInfo.Builder(src.width,src.height,1).create())
                        page.canvas.drawColor(Color.WHITE);page.canvas.drawBitmap(src,0f,0f,null)
                        doc.finishPage(page);doc.writeTo(stream)
                    }
                }else{
                    @Suppress("DEPRECATION")
                    val codec=if(android.os.Build.VERSION.SDK_INT>=30)Bitmap.CompressFormat.WEBP_LOSSY else Bitmap.CompressFormat.WEBP
                    if(!src.compress(codec,quality,stream))throw IOException("Encoding failed")
                }
            }?:throw IOException("Cannot write")
            resolver.update(uri,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null)
            return uri
        }catch(e:Exception){resolver.delete(uri,null,null);throw e}
    }
    private inline fun <T> PdfDocument.useDoc(block:(PdfDocument)->T):T = try{block(this)}finally{close()}
}
