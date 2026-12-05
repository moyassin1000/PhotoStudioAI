package com.photostudioai.editor

import android.content.Context
import android.graphics.*
import android.net.Uri
import java.io.File
import java.util.UUID
import kotlin.math.*

object ProjectStore {
    data class Entry(val id:String,val name:String,val date:Long)
    private fun base(c:Context)=File(c.filesDir,"projects").apply{mkdirs()}
    fun list(c:Context):List<Entry> = base(c).listFiles()?.filter{it.isDirectory && !it.name.startsWith(".") && File(it,"edited.png").isFile && File(it,"original.png").isFile}?.map{
        Entry(it.name,File(it,"name.txt").takeIf{n->n.isFile}?.readText()?.take(80)?:it.name,it.lastModified())
    }?.sortedByDescending{it.date}?:emptyList()
    fun save(c:Context,name:String,original:Bitmap,edited:Bitmap):Entry {
        val id=UUID.randomUUID().toString()
        val dir=File(base(c),".$id")
        check(dir.mkdir())
        try {
            fun write(b:Bitmap,n:String){File(dir,n).outputStream().use{check(b.compress(Bitmap.CompressFormat.PNG,100,it))}}
            write(original,"original.png");write(edited,"edited.png")
            File(dir,"name.txt").writeText(name.trim().take(80).ifBlank{"Photo project"})
            val final=File(base(c),id);check(dir.renameTo(final))
            return Entry(id,name,final.lastModified())
        }finally{if(dir.exists())dir.deleteRecursively()}
    }
    private fun resolve(c:Context,id:String):File {
        require(UUID.fromString(id).toString()==id)
        return File(base(c),id)
    }
    fun open(c:Context,id:String):Pair<Bitmap,Bitmap> {
        val dir=resolve(c,id)
        return (BitmapFactory.decodeFile(File(dir,"original.png").path)?:error("Original missing")) to (BitmapFactory.decodeFile(File(dir,"edited.png").path)?:error("Edit missing"))
    }
    fun delete(c:Context,id:String):Boolean = resolve(c,id).deleteRecursively()
    fun collage(c:Context,uris:List<Uri>):Bitmap {
        require(uris.size in 2..9)
        val columns=ceil(sqrt(uris.size.toDouble())).toInt();val rows=ceil(uris.size.toDouble()/columns).toInt()
        val tile=640;val gap=12
        val out=Bitmap.createBitmap(columns*tile+(columns+1)*gap,rows*tile+(rows+1)*gap,Bitmap.Config.ARGB_8888)
        val canvas=Canvas(out);canvas.drawColor(Color.WHITE)
        for((index,uri) in uris.withIndex()){
            val src=ImageEngine.decode(c,uri)
            val crop=ImageEngine.crop(src,1f)
            val left=gap+(index%columns)*(tile+gap);val top=gap+(index/columns)*(tile+gap)
            canvas.drawBitmap(crop,null,Rect(left,top,left+tile,top+tile),Paint(Paint.FILTER_BITMAP_FLAG))
            if(crop!==src)crop.recycle();src.recycle()
        }
        return out
    }
}
