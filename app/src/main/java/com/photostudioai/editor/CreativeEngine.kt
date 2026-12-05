package com.photostudioai.editor
import android.content.ContentValues
import android.content.Context
import android.graphics.*
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.provider.MediaStore
import kotlin.math.*

object CreativeEngine {
    fun crop(src:Bitmap,l:Float,t:Float,r:Float,b:Float):Bitmap {
        val x=(src.width*l.coerceIn(0f,.45f)).roundToInt().coerceIn(0,src.width-1)
        val y=(src.height*t.coerceIn(0f,.45f)).roundToInt().coerceIn(0,src.height-1)
        val right=(src.width*(1-r.coerceIn(0f,.45f))).roundToInt().coerceIn(x+1,src.width)
        val bottom=(src.height*(1-b.coerceIn(0f,.45f))).roundToInt().coerceIn(y+1,src.height)
        return Bitmap.createBitmap(src,x,y,right-x,bottom-y)
    }
    fun rotate(src:Bitmap,angle:Float)=Bitmap.createBitmap(src,0,0,src.width,src.height,Matrix().apply{postRotate(angle)},true)
    fun circle(src:Bitmap):Bitmap{
        val s=min(src.width,src.height);val out=Bitmap.createBitmap(s,s,Bitmap.Config.ARGB_8888)
        val c=Canvas(out);val p=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        c.drawCircle(s/2f,s/2f,s/2f,p);p.xfermode=PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        c.drawBitmap(src,(s-src.width)/2f,(s-src.height)/2f,p);return out
    }
    fun overlay(base:Bitmap,layer:Bitmap,opacity:Float,scale:Float,x:Float,y:Float):Bitmap{
        val out=base.copy(Bitmap.Config.ARGB_8888,true)
        val k=min(base.width.toFloat()/layer.width,base.height.toFloat()/layer.height)*scale
        val w=layer.width*k;val h=layer.height*k;val l=(base.width-w)*x;val t=(base.height-h)*y
        Canvas(out).drawBitmap(layer,null,RectF(l,t,l+w,t+h),Paint(Paint.FILTER_BITMAP_FLAG).apply{alpha=(255*opacity).roundToInt()})
        return out
    }
    fun template(src:Bitmap,ratio:Float,dark:Boolean,caption:String):Bitmap{
        val w=if(ratio>=1)1200 else (1200*ratio).roundToInt();val h=if(ratio>=1)(1200/ratio).roundToInt() else 1200
        val out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);val c=Canvas(out)
        c.drawColor(if(dark)0xFF17132D.toInt() else Color.WHITE)
        val pad=min(w,h)*.065f;val reserved=if(caption.isBlank())0f else h*.15f
        val k=min((w-2*pad)/src.width,(h-2*pad-reserved)/src.height)
        val iw=src.width*k;val ih=src.height*k;val l=(w-iw)/2;val t=(h-reserved-ih)/2
        c.drawBitmap(src,null,RectF(l,t,l+iw,t+ih),Paint(Paint.FILTER_BITMAP_FLAG))
        if(caption.isNotBlank()){
            val p=Paint(Paint.ANTI_ALIAS_FLAG).apply{color=if(dark)Color.WHITE else Color.BLACK;textAlign=Paint.Align.CENTER;textSize=min(w,h)*.047f;typeface=Typeface.DEFAULT_BOLD}
            if(p.measureText(caption)>w-2*pad)p.textSize*=(w-2*pad)/p.measureText(caption)
            c.drawText(caption,w/2f,h-reserved*.45f,p)
        };return out
    }
    fun palette(src:Bitmap):List<Int>{
        val b=Bitmap.createScaledBitmap(src,48,48,true);val counts=mutableMapOf<Int,Int>()
        for(y in 0 until 48)for(x in 0 until 48){val p=b.getPixel(x,y);if(Color.alpha(p)<128)continue
            val k=Color.rgb(Color.red(p)/32*32+16,Color.green(p)/32*32+16,Color.blue(p)/32*32+16);counts[k]=(counts[k]?:0)+1}
        if(b!==src)b.recycle();return counts.entries.sortedByDescending{it.value}.take(6).map{it.key}
    }
    fun document(src:Bitmap)=ImageEngine.adjust(AdvancedEngine.enhance(src),8f,1.25f,0f)
    fun pdf(context:Context,uris:List<Uri>,clean:Boolean):Uri{
        require(uris.size in 1..9)
        val resolver=context.contentResolver
        val uri=resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,ContentValues().apply{
            put(MediaStore.MediaColumns.DISPLAY_NAME,"PSAI_Document_"+System.currentTimeMillis()+".pdf")
            put(MediaStore.MediaColumns.MIME_TYPE,"application/pdf")
            put(MediaStore.MediaColumns.RELATIVE_PATH,"Download/PhotoStudioAI")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        })?:error("Cannot create PDF")
        val doc=PdfDocument()
        try{
            for((i,input) in uris.withIndex()){
                val src=ImageEngine.decode(context,input)
                val b=AdvancedEngine.resize(if(clean)document(src) else src,1200)
                val page=doc.startPage(PdfDocument.PageInfo.Builder(595,842,i+1).create())
                val c=page.canvas;c.drawColor(Color.WHITE)
                val k=min(559f/b.width,806f/b.height);val w=b.width*k;val h=b.height*k
                c.drawBitmap(b,null,RectF((595-w)/2,(842-h)/2,(595+w)/2,(842+h)/2),Paint(Paint.FILTER_BITMAP_FLAG));doc.finishPage(page)
            }
            resolver.openOutputStream(uri)?.use{doc.writeTo(it)}?:error("Cannot write PDF")
            resolver.update(uri,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null);return uri
        }catch(e:Exception){resolver.delete(uri,null,null);throw e}finally{doc.close()}
    }
}
