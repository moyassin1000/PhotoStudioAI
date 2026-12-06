package com.photostudioai.editor
import android.content.Context
import java.io.File
object CrashReport{
    fun install(c:Context){
        val previous=Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler{thread,error->
            try{record(c,error)}catch(_:Throwable){}
            previous?.uncaughtException(thread,error)?:android.os.Process.killProcess(android.os.Process.myPid())
        }
    }
    fun record(c:Context,error:Throwable){
        try{
            val text=buildString{
                appendLine("Photo Studio AI "+BuildConfig.VERSION_NAME+" / "+BuildConfig.VERSION_CODE)
                appendLine("Android SDK "+android.os.Build.VERSION.SDK_INT)
                var cause:Throwable?=error
                repeat(4){
                    val t=cause?:return@repeat
                    appendLine(t.javaClass.name)
                    t.stackTrace.take(40).forEach{appendLine(it.toString())}
                    cause=t.cause
                }
            }
            File(c.filesDir,"last-local-error.txt").writeText(text.take(16000))
        }catch(_:Throwable){}
    }
    fun read(c:Context):String=try{File(c.filesDir,"last-local-error.txt").readText().take(16000)}catch(_:Exception){""}
}
