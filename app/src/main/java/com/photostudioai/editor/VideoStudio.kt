package com.photostudioai.editor
import android.content.*
import android.graphics.Color
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.text.style.BackgroundColorSpan
import android.widget.VideoView
import android.widget.MediaController
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.*
import androidx.media3.transformer.*
import androidx.media3.transformer.Composition
import java.io.File
import kotlinx.coroutines.*
import kotlin.math.roundToInt

class VideoSession{
    var mode by mutableStateOf("photos")
    var photos by mutableStateOf<List<Uri>>(emptyList())
    var video by mutableStateOf<Uri?>(null)
    var audio by mutableStateOf<Uri?>(null)
    var caption by mutableStateOf("")
    var seconds by mutableFloatStateOf(3f)
    var mute by mutableStateOf(false)
    var hd by mutableStateOf(false)
    var rotate by mutableStateOf(false)
    var duration by mutableLongStateOf(0)
    var start by mutableFloatStateOf(0f)
    var end by mutableFloatStateOf(100f)
    var output by mutableStateOf<Uri?>(null)
    var progress by mutableIntStateOf(0)
    var error by mutableStateOf("")
}

@androidx.annotation.OptIn(UnstableApi::class)
object VideoEngine{
    fun duration(c:Context,uri:Uri):Long{
        val r=MediaMetadataRetriever()
        try{r.setDataSource(c,uri);return r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?:0L}finally{r.release()}
    }
    fun composition(s:VideoSession):Composition{
        val fx=mutableListOf<Effect>()
        if(s.rotate&&s.mode=="video")fx.add(ScaleAndRotateTransformation.Builder().setRotationDegrees(90f).build())
        val h=if(s.hd)1080 else 720
        fx.add(Presentation.createForWidthAndHeight(h*16/9,h,Presentation.LAYOUT_SCALE_TO_FIT))
        if(s.caption.isNotBlank()){
            val text=SpannableString(s.caption)
            text.setSpan(ForegroundColorSpan(Color.WHITE),0,text.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text.setSpan(BackgroundColorSpan(0x99000000.toInt()),0,text.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            fx.add(OverlayEffect(listOf(TextOverlay.createStaticTextOverlay(text))))
        }
        val items=if(s.mode=="photos")s.photos.map{u->
            EditedMediaItem.Builder(MediaItem.Builder().setUri(u).setImageDurationMs(s.seconds.roundToInt()*1000L).build()).setFrameRate(30).setRemoveAudio(true).setEffects(Effects(emptyList(),fx)).build()
        }else{
            val b=MediaItem.Builder().setUri(requireNotNull(s.video))
            if(s.duration>0&&(s.start>0||s.end<100)){
                val start=(s.duration*s.start/100).toLong();val end=(s.duration*s.end/100).toLong()
                require(end-start>=250)
                b.setClippingConfiguration(MediaItem.ClippingConfiguration.Builder().setStartPositionMs(start).setEndPositionMs(end).build())
            }
            listOf(EditedMediaItem.Builder(b.build()).setRemoveAudio(s.mute||s.audio!=null).setEffects(Effects(emptyList(),fx)).build())
        }
        require(items.isNotEmpty())
        val seq=mutableListOf(EditedMediaItemSequence(items))
        s.audio?.let{seq.add(EditedMediaItemSequence(listOf(EditedMediaItem.Builder(MediaItem.fromUri(it)).setRemoveVideo(true).build()),true))}
        return Composition.Builder(seq).build()
    }
    fun publish(c:Context,file:File):Uri{
        val r=c.contentResolver
        val uri=r.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,ContentValues().apply{
            put(MediaStore.MediaColumns.DISPLAY_NAME,"PSAI_VIDEO_"+System.currentTimeMillis()+".mp4")
            put(MediaStore.MediaColumns.MIME_TYPE,"video/mp4")
            put(MediaStore.MediaColumns.RELATIVE_PATH,"Movies/PhotoStudioAI")
            put(MediaStore.MediaColumns.IS_PENDING,1)
        })?:error("Create failed")
        try{r.openOutputStream(uri)?.use{out->file.inputStream().use{it.copyTo(out)}}?:error("Write failed")
            r.update(uri,ContentValues().apply{put(MediaStore.MediaColumns.IS_PENDING,0)},null,null);return uri
        }catch(e:Exception){r.delete(uri,null,null);throw e}
    }
}
@androidx.annotation.OptIn(UnstableApi::class)
@Composable fun VideoStudio(c:Context,s:VideoSession,ar:Boolean,premium:Boolean,busy:Boolean,setBusy:(Boolean)->Unit,onPremium:()->Unit){
    fun t(e:String,a:String)=if(ar)a else e
    val scope=rememberCoroutineScope()
    var tr by remember{mutableStateOf<Transformer?>(null)}
    var temp by remember{mutableStateOf<File?>(null)}
    val images=rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(9)){if(it.isNotEmpty()){s.photos=it;s.output=null}}
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){u->if(u!=null){s.video=u;s.output=null;s.start=0f;s.end=100f;s.duration=0;scope.launch{try{s.duration=withContext(Dispatchers.IO){VideoEngine.duration(c,u)}}catch(e:Exception){s.error=t("Duration unavailable","تعذر تحديد المدة")}}}}
    val audio=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){u->if(u!=null){s.audio=u;s.mute=false;s.output=null}}
    LaunchedEffect(tr){val engine=tr?:return@LaunchedEffect;val p=ProgressHolder();while(isActive){if(engine.getProgress(p)==Transformer.PROGRESS_STATE_AVAILABLE)s.progress=p.progress;delay(250)}}
    DisposableEffect(Unit){onDispose{tr?.cancel();temp?.delete();if(tr!=null)setBusy(false)}}
    Text(t("Video Studio","استوديو الفيديو"),style=MaterialTheme.typography.headlineSmall)
    Text(t("Create local MP4 videos. Originals stay untouched.","أنشئ فيديو MP4 محلياً مع الاحتفاظ بالأصول."))
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        FilterChip(selected=s.mode=="photos",onClick={s.mode="photos";s.output=null},enabled=!busy,label={Text(t("Photos → video","صور إلى فيديو"))},modifier=Modifier.weight(1f))
        FilterChip(selected=s.mode=="video",onClick={s.mode="video";s.output=null},enabled=!busy,label={Text(t("Edit video","تعديل فيديو"))},modifier=Modifier.weight(1f))
    }
    Card(Modifier.fillMaxWidth()){
        Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            if(s.mode=="photos"){
                StudioPrimary(onClick={images.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Select photos","اختيار الصور")+" ("+s.photos.size+")")}
                for(i in s.photos.indices)Row(verticalAlignment=Alignment.CenterVertically){
                    Text(t("Photo ","صورة ")+(i+1),Modifier.weight(1f))
                    StudioText(onClick={s.photos=s.photos.toMutableList().apply{add(i-1,removeAt(i))};s.output=null},enabled=!busy&&i>0){Text("↑")}
                    StudioText(onClick={s.photos=s.photos.filterIndexed{j,_->j!=i};s.output=null},enabled=!busy){Text("×")}
                }
                Text(t("Seconds per photo","مدة كل صورة")+" "+s.seconds.roundToInt())
                Slider(value=s.seconds,onValueChange={s.seconds=it;s.output=null},valueRange=1f..8f,steps=6,enabled=!busy)
                if(s.photos.size>5&&!premium)Text(t("6–9 photos require PRO","6–9 صور تتطلب PRO"),color=MaterialTheme.colorScheme.primary)
            }else{
                StudioPrimary(onClick={picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Select video","اختيار فيديو"))}
                s.video?.let{if(!busy)VideoPreview(it)}
                if(s.duration>0){
                    Text(t("Start","البداية")+" "+(s.duration*s.start/100/1000).roundToInt()+" s")
                    Slider(value=s.start,onValueChange={s.start=it.coerceAtMost(s.end-1);s.output=null},valueRange=0f..99f,enabled=!busy)
                    Text(t("End","النهاية")+" "+(s.duration*s.end/100/1000).roundToInt()+" s")
                    Slider(value=s.end,onValueChange={s.end=it.coerceAtLeast(s.start+1);s.output=null},valueRange=1f..100f,enabled=!busy)
                }
                Row(verticalAlignment=Alignment.CenterVertically){Text(t("Rotate 90°","تدوير 90°"),Modifier.weight(1f));Switch(checked=s.rotate,onCheckedChange={s.rotate=it;s.output=null},enabled=!busy)}
            }
        }
    }
    Card(Modifier.fillMaxWidth()){Column(Modifier.padding(14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Text(t("Text & audio","الكتابة والصوت"),style=MaterialTheme.typography.titleMedium)
        OutlinedTextField(value=s.caption,onValueChange={s.caption=it.take(140);s.output=null},label={Text(t("Text on video","كتابة على الفيديو"))},modifier=Modifier.fillMaxWidth(),enabled=!busy,maxLines=3)
        if(s.mode=="video")Row(verticalAlignment=Alignment.CenterVertically){Text(t("Remove original sound","إزالة الصوت الأصلي"),Modifier.weight(1f));Switch(checked=s.mute,onCheckedChange={s.mute=it;if(it)s.audio=null;s.output=null},enabled=!busy)}
        StudioSecondary(onClick={if(premium)audio.launch(arrayOf("audio/*"))else onPremium()},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(if(s.audio==null)t("Add / replace audio • PRO","إضافة / استبدال الصوت • PRO")else t("Change selected audio • PRO","تغيير الصوت المختار • PRO"))}
        if(s.audio!=null)StudioText(onClick={s.audio=null;s.output=null},enabled=!busy){Text(t("Remove selected audio","إزالة الصوت المختار"))}
        Row(verticalAlignment=Alignment.CenterVertically){Text(t("1080p • PRO","1080p • PRO"),Modifier.weight(1f));Switch(checked=s.hd,onCheckedChange={if(!it||premium){s.hd=it;s.output=null}else onPremium()},enabled=!busy)}
    }}
    val valid=if(s.mode=="photos")s.photos.isNotEmpty()else s.video!=null
    StudioPrimary(onClick={
        if(!premium&&(s.audio!=null||s.hd||(s.mode=="photos"&&s.photos.size>5))){onPremium();return@StudioPrimary}
        s.error="";s.progress=0;s.output=null
        val file=File(c.cacheDir,"video_"+System.nanoTime()+".mp4");temp=file
        try{
            val comp=VideoEngine.composition(s)
            val engine=Transformer.Builder(c).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC).addListener(object:Transformer.Listener{
                override fun onCompleted(composition:Composition,exportResult:ExportResult){tr=null;scope.launch{
                    try{s.output=withContext(Dispatchers.IO){VideoEngine.publish(c,file)};s.progress=100}
                    catch(e:CancellationException){throw e}catch(e:Exception){s.error=t("Save failed","فشل الحفظ")}finally{file.delete();temp=null;setBusy(false)}
                }}
                override fun onError(composition:Composition,exportResult:ExportResult,exportException:ExportException){tr=null;file.delete();temp=null;s.error=t("Video processing failed","فشلت معالجة الفيديو");setBusy(false)}
            }).build()
            tr=engine;setBusy(true);engine.start(comp,file.absolutePath)
        }catch(e:Exception){tr?.cancel();tr=null;file.delete();temp=null;setBusy(false);s.error=t("Export failed","فشل التصدير")}
    },enabled=valid&&!busy,modifier=Modifier.fillMaxWidth()){Text(t("Export MP4","تصدير MP4"))}
    if(busy){LinearProgressIndicator(progress={s.progress/100f},modifier=Modifier.fillMaxWidth());Text(s.progress.toString()+"%")
        StudioSecondary(onClick={tr?.cancel();tr=null;temp?.delete();temp=null;setBusy(false)},enabled=tr!=null){Text(t("Cancel export","إلغاء التصدير"))}}
    if(s.error.isNotBlank())Text(s.error,color=MaterialTheme.colorScheme.error)
    s.output?.let{u->
        Text(t("Saved in Movies/PhotoStudioAI","تم الحفظ في Movies/PhotoStudioAI"))
        if(!busy)VideoPreview(u)
        StudioSecondary(onClick={c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="video/mp4";putExtra(Intent.EXTRA_STREAM,u);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)},null))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Share video","مشاركة الفيديو"))}
    }
}
@Composable private fun VideoPreview(u:Uri){
    key(u){AndroidView(factory={ctx->VideoView(ctx).apply{setVideoURI(u);setMediaController(MediaController(ctx).also{it.setAnchorView(this)});setOnPreparedListener{seekTo(1)}}},modifier=Modifier.fillMaxWidth().height(180.dp))}
}
