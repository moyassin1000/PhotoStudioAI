package com.photostudioai.editor
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.AtomicFile
import java.io.File
import java.io.FilterOutputStream
import java.util.zip.*

object DraftStore{
    data class Draft(val original:Bitmap,val edited:Bitmap,val history:List<Bitmap>)
    private fun file(c:Context)=AtomicFile(File(c.filesDir,"studio-draft.zip"))
    @Synchronized fun exists(c:Context)=file(c).baseFile.exists()
    @Synchronized fun save(c:Context,o:Bitmap,e:Bitmap,history:List<Bitmap>){
        val a=file(c);val stream=a.startWrite()
        try{
            ZipOutputStream(object:FilterOutputStream(stream){override fun close(){flush()}}).use{zip->
                fun write(n:String,b:Bitmap){zip.putNextEntry(ZipEntry(n));check(b.compress(Bitmap.CompressFormat.PNG,100,zip));zip.closeEntry()}
                write("original.png",o);write("edited.png",e)
                if(e.width.toLong()*e.height<=4194304)history.takeLast(2).filter{it.width.toLong()*it.height<=4194304}.forEachIndexed{i,b->write("h"+i+".png",b)}
            }
            a.finishWrite(stream)
        }catch(e:Exception){a.failWrite(stream);throw e}
    }
    @Synchronized fun open(c:Context):Draft{
        var o:Bitmap?=null;var e:Bitmap?=null;val h=mutableListOf<Bitmap>()
        ZipInputStream(file(c).openRead()).use{zip->
            while(true){val entry=zip.nextEntry?:break
                when(entry.name){"original.png"->o=BitmapFactory.decodeStream(zip);"edited.png"->e=BitmapFactory.decodeStream(zip);"h0.png","h1.png"->BitmapFactory.decodeStream(zip)?.let{h.add(it)}}
                zip.closeEntry()
            }
        }
        return Draft(o?:error("Missing original"),e?:error("Missing edit"),h)
    }
    @Synchronized fun clear(c:Context){file(c).delete()}
}
