package com.photostudioai.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.URL
import javax.net.ssl.HttpsURLConnection

object AiGateway {
    data class Result(val image:Bitmap?,val text:String?)
    fun request(endpoint:String,token:String,task:String,source:Bitmap?,prompt:String,x:Float,y:Float,radius:Float):Result {
        val url=URL(endpoint.trim().trimEnd('/')+"/v1/process")
        require(url.protocol=="https" && url.userInfo==null && url.query==null && url.ref==null)
        require(token.isNotBlank())
        val json=JSONObject().put("task",task).put("prompt",prompt.take(500)).put("x",x.toDouble()).put("y",y.toDouble()).put("radius",radius.toDouble())
        source?.let {
            val b=ByteArrayOutputStream()
            check(it.compress(Bitmap.CompressFormat.PNG,100,b))
            require(b.size()<=18*1024*1024){"Image too large"}
            json.put("image",Base64.encodeToString(b.toByteArray(),Base64.NO_WRAP))
        }
        val connection=url.openConnection() as HttpsURLConnection
        try {
            connection.instanceFollowRedirects=false
            connection.connectTimeout=15000;connection.readTimeout=180000
            connection.requestMethod="POST";connection.doOutput=true
            connection.setRequestProperty("Authorization","Bearer "+token)
            connection.setRequestProperty("Content-Type","application/json")
            connection.outputStream.use{it.write(json.toString().toByteArray(Charsets.UTF_8))}
            check(connection.responseCode==200){"AI server error "+connection.responseCode}
            val response=ByteArrayOutputStream()
            connection.inputStream.use{stream->
                val buf=ByteArray(8192)
                while(true){val n=stream.read(buf);if(n<0)break;require(response.size()+n<=40*1024*1024);response.write(buf,0,n)}
            }
            val data=JSONObject(response.toString("UTF-8"))
            if(data.has("text"))return Result(null,data.getString("text"))
            val raw=Base64.decode(data.getString("image"),Base64.DEFAULT)
            val opts=BitmapFactory.Options().apply{inJustDecodeBounds=true}
            BitmapFactory.decodeByteArray(raw,0,raw.size,opts)
            require(opts.outWidth in 1..4096 && opts.outHeight in 1..4096)
            return Result(BitmapFactory.decodeByteArray(raw,0,raw.size)?:error("Invalid image"),null)
        }finally{connection.disconnect()}
    }
}
