package com.photostudioai.editor

import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.ads.*
import com.google.android.ump.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    private var adsReady by mutableStateOf(false)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { Studio() }
        if (BuildConfig.DEBUG) {
            val info = UserMessagingPlatform.getConsentInformation(this)
            info.requestConsentInfoUpdate(this,ConsentRequestParameters.Builder().build(),{
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(this) {
                    if(info.canRequestAds()) MobileAds.initialize(this) { runOnUiThread { adsReady=true } }
                }
            },{})
        }
    }

    @Composable private fun Studio() {
        val prefs = remember { getSharedPreferences("studio",MODE_PRIVATE) }
        var ar by remember { mutableStateOf(prefs.getBoolean("arabic",false)) }
        var dark by remember { mutableStateOf(prefs.getBoolean("dark",true)) }
        var intro by remember { mutableStateOf(true) }
        var original by remember { mutableStateOf<Bitmap?>(null) }
        var current by remember { mutableStateOf<Bitmap?>(null) }
        val history = remember { mutableStateListOf<Bitmap>() }
        var compare by remember { mutableStateOf(false) }
        var busy by remember { mutableStateOf(false) }
        var message by remember { mutableStateOf("") }
        var saved by remember { mutableStateOf<Uri?>(null) }
        var format by remember { mutableStateOf("PNG") }
        var redo by remember { mutableStateOf<Bitmap?>(null) }
        var retouch by remember { mutableStateOf(false) }
        var brush by remember { mutableFloatStateOf(.04f) }
        var tx by remember { mutableStateOf("") }
        var ocr by remember { mutableStateOf<String?>(null) }
        var brightness by remember { mutableFloatStateOf(0f) }
        var contrast by remember { mutableFloatStateOf(1f) }
        var saturation by remember { mutableFloatStateOf(1f) }
        var quality by remember { mutableFloatStateOf(90f) }
        val scope = rememberCoroutineScope()
        fun t(en:String, arabic:String) = if(ar) arabic else en
        fun apply(operation: suspend (Bitmap)->Bitmap) {
            val input = current ?: return
            if(busy) return
            busy=true; message=""; compare=false
            scope.launch {
                try {
                    val result=withContext(Dispatchers.Default){ operation(input) }
                    if(history.size>=3) history.removeAt(0)
                    history.add(input); current=result; saved=null; redo=null; ocr=null
                } catch(e: kotlinx.coroutines.CancellationException){ throw e }
                catch(e:Exception){ message=t("Processing failed. Try another photo.","فشلت المعالجة، جرب صورة أخرى.") }
                finally { busy=false }
            }
        }
        val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if(uri!=null && !busy) {
                busy=true; message=""
                scope.launch {
                    try {
                        val b=withContext(Dispatchers.IO){ImageEngine.decode(this@MainActivity,uri)}
                        original=b;current=b;history.clear();saved=null;compare=false;redo=null;ocr=null;retouch=false
                    } catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(e:Exception){message=t("Unable to open image.","تعذر فتح الصورة.")}
                    finally{busy=false}
                }
            }
        }
        MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=Color(0xFFB4A2FF),secondary=Color(0xFF69E2D3),background=Color(0xFF131124),surface=Color(0xFF211E35)) else lightColorScheme(primary=Color(0xFF6244C3))) {
            CompositionLocalProvider(LocalLayoutDirection provides if(ar) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Surface(Modifier.fillMaxSize()) {
                    if(intro) {
                        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                            IntroCards()
                            Text("Photo Studio AI",style=MaterialTheme.typography.headlineLarge)
                            Text(t("Enhance. Edit. Create.","حسّن. عدّل. أبدع."),Modifier.padding(12.dp))
                            Button(onClick={intro=false},modifier=Modifier.fillMaxWidth()){Text(t("Enter studio","دخول الاستوديو"))}
                            TextButton(onClick={ar=!ar;prefs.edit().putBoolean("arabic",ar).apply()}){Text(if(ar)"English" else "العربية")}
                        }
                    } else {
                        Column(Modifier.fillMaxSize().systemBarsPadding().padding(16.dp)) {
                            Row(verticalAlignment=Alignment.CenterVertically){
                                Text("Photo Studio AI",style=MaterialTheme.typography.headlineSmall,modifier=Modifier.weight(1f))
                                TextButton(onClick={ar=!ar;prefs.edit().putBoolean("arabic",ar).apply()}){Text(if(ar)"EN" else "عربي")}
                                TextButton(onClick={dark=!dark;prefs.edit().putBoolean("dark",dark).apply()}){Text(if(dark)"☀" else "☾")}
                            }
                            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
                                if(current==null){
                                    Text(t("Your creative studio","استوديو الإبداع"),style=MaterialTheme.typography.headlineMedium)
                                    Text(t("Choose a photo to edit privately on your phone.","اختر صورة لتعديلها محلياً على هاتفك."))
                                    Card(Modifier.fillMaxWidth()){Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
                                        Text("✦  "+t("AI portrait cutout","عزل الأشخاص بالذكاء الاصطناعي"))
                                        Text("◩  "+t("Color & light","الألوان والإضاءة"))
                                        Text("⌗  "+t("Crop & rotate","قص وتدوير"))
                                        Text("⇩  "+t("Export & share","حفظ ومشاركة"))
                                    }}
                                } else {
                                    val preview=if(compare) original else current
                                    preview?.let { photo ->
                                        BoxWithConstraints(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
                                            val ratio=photo.width.toFloat()/photo.height
                                            val imageWidth=minOf(maxWidth,340.dp*ratio)
                                            Image(photo.asImageBitmap(),t("Image preview","معاينة الصورة"),Modifier.width(imageWidth).aspectRatio(ratio).clip(RoundedCornerShape(12.dp)).background(Color(0xFF555555))
                                                .pointerInput(retouch,busy,compare,brush,photo){
                                                    if(retouch && !busy && !compare)detectTapGestures{ point->
                                                        val x=point.x/size.width
                                                        val y=point.y/size.height
                                                        apply{AdvancedEngine.retouch(it,x,y,brush)}
                                                    }
                                                },contentScale=ContentScale.FillBounds)
                                        }
                                    }
                                    Text(t("Working image","الصورة الحالية")+"  "+current?.width+" × "+current?.height)
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        OutlinedButton(onClick={compare=!compare},enabled=!busy){Text(t("Before / after","قبل / بعد"))}
                                        OutlinedButton(onClick={if(history.isNotEmpty()){redo=current;current=history.removeAt(history.lastIndex);saved=null;compare=false;ocr=null}},enabled=!busy&&history.isNotEmpty()){Text(t("Undo","تراجع"))}
                                    }
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        OutlinedButton(onClick={redo?.let{r->current?.let{history.add(it)};current=r;redo=null;saved=null;compare=false}},enabled=!busy&&redo!=null){Text(t("Redo","إعادة"))}
                                        OutlinedButton(onClick={original?.let{b->apply{b}}},enabled=!busy){Text(t("Reset","استعادة الأصل"))}
                                    }
                                    Text(t("Edit tools","أدوات التعديل"),style=MaterialTheme.typography.titleLarge)
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        OutlinedButton(onClick={apply{ImageEngine.rotate(it)}},enabled=!busy){Text(t("Rotate","تدوير"))}
                                        OutlinedButton(onClick={apply{ImageEngine.flip(it)}},enabled=!busy){Text(t("Flip","عكس"))}
                                        OutlinedButton(onClick={apply{ImageEngine.crop(it,1f)}},enabled=!busy){Text("1:1")}
                                    }
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        OutlinedButton(onClick={apply{ImageEngine.crop(it,9f/16f)}},enabled=!busy){Text("9:16")}
                                        OutlinedButton(onClick={apply{ImageEngine.crop(it,16f/9f)}},enabled=!busy){Text("16:9")}
                                        OutlinedButton(onClick={apply{ImageEngine.adjust(it,0f,1f,0f)}},enabled=!busy){Text(t("B&W","رمادي"))}
                                    }
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        OutlinedButton(onClick={apply{ImageEngine.adjust(it,18f,1f,1f)}},enabled=!busy){Text(t("Brighten","تفتيح"))}
                                        OutlinedButton(onClick={apply{ImageEngine.adjust(it,0f,1.12f,1.15f)}},enabled=!busy){Text(t("Color boost","تحسين الألوان"))}
                                    }
                                    Button(onClick={apply{ImageEngine.cutout(it)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("✦ "+t("Remove portrait background","إزالة خلفية الأشخاص"))}
                                    Text(t("AI & enhancement","الذكاء الاصطناعي والتحسين"),style=MaterialTheme.typography.titleLarge)
                                    Button(onClick={apply{AdvancedEngine.subject(it)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("AI remove background: objects & pets","إزالة خلفية الأشياء والحيوانات AI"))}
                                    Text(t("General AI model may need a first-time download. Processing stays on device.","قد يحتاج النموذج إلى تنزيل أول مرة؛ المعالجة داخل الهاتف."),style=MaterialTheme.typography.bodySmall)
                                    OutlinedButton(onClick={apply{AdvancedEngine.enhance(it)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Auto enhance (local)","تحسين تلقائي محلي"))}
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        OutlinedButton(onClick={apply{AdvancedEngine.detail(it,true)}},enabled=!busy){Text(t("Sharpen","حدة"))}
                                        OutlinedButton(onClick={apply{AdvancedEngine.detail(it,false)}},enabled=!busy){Text(t("Smooth noise","تقليل التشويش"))}
                                    }
                                    Text(t("Light and color","الإضاءة والألوان"),style=MaterialTheme.typography.titleLarge)
                                    Text(t("Brightness","السطوع")+" "+brightness.toInt())
                                    Slider(value=brightness,onValueChange={brightness=it},valueRange=-80f..80f,enabled=!busy)
                                    Text(t("Contrast","التباين"))
                                    Slider(value=contrast,onValueChange={contrast=it},valueRange=.5f..1.8f,enabled=!busy)
                                    Text(t("Saturation","التشبع"))
                                    Slider(value=saturation,onValueChange={saturation=it},valueRange=0f..2f,enabled=!busy)
                                    OutlinedButton(onClick={val b=brightness;val c=contrast;val s=saturation;apply{ImageEngine.adjust(it,b,c,s)};brightness=0f;contrast=1f;saturation=1f},enabled=!busy){Text(t("Apply adjustments","تطبيق التعديلات"))}
                                    Text(t("Filters","الفلاتر"),style=MaterialTheme.typography.titleLarge)
                                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                        OutlinedButton(onClick={apply{AdvancedEngine.filter(it,"sepia")}},enabled=!busy){Text(t("Sepia","قديم"))}
                                        OutlinedButton(onClick={apply{AdvancedEngine.filter(it,"warm")}},enabled=!busy){Text(t("Warm","دافئ"))}
                                        OutlinedButton(onClick={apply{AdvancedEngine.filter(it,"cool")}},enabled=!busy){Text(t("Cool","بارد"))}
                                    }
                                    OutlinedButton(onClick={apply{AdvancedEngine.vignette(it)}},enabled=!busy){Text(t("Vignette","تظليل الحواف"))}
                                    Text(t("Background fill","لون الخلفية"),style=MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        OutlinedButton(onClick={apply{AdvancedEngine.background(it,android.graphics.Color.WHITE)}},enabled=!busy){Text(t("White","أبيض"))}
                                        OutlinedButton(onClick={apply{AdvancedEngine.background(it,android.graphics.Color.BLACK)}},enabled=!busy){Text(t("Black","أسود"))}
                                        OutlinedButton(onClick={apply{AdvancedEngine.background(it,0xFFB4A2FF.toInt())}},enabled=!busy){Text(t("Purple","بنفسجي"))}
                                    }
                                    Text(t("Local spot retouch (not AI)","إصلاح بقع محلي (بدون AI)"),style=MaterialTheme.typography.titleLarge)
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=retouch,onCheckedChange={retouch=it;compare=false},enabled=!busy);Text(t("Tap the image to retouch a small spot","اضغط على الصورة لإصلاح منطقة صغيرة"))}
                                    if(retouch){Slider(value=brush,onValueChange={brush=it},valueRange=0.015f..0.18f,enabled=!busy)}
                                    Text(t("Resize (standard interpolation)","تغيير المقاس (تكبير تقليدي)"),style=MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                        for(edge in listOf(720,1080,2048)){OutlinedButton(onClick={apply{AdvancedEngine.resize(it,edge)}},enabled=!busy){Text(edge.toString())}}
                                    }
                                    OutlinedButton(onClick={apply{AdvancedEngine.resize(it,minOf(4096,maxOf(it.width,it.height)*2))}},enabled=!busy){Text(t("2× resize (not AI)","تكبير 2× تقليدي"))}
                                    OutlinedTextField(value=tx,onValueChange={tx=it.take(120)},label={Text(t("Caption / signature","نص / توقيع"))},modifier=Modifier.fillMaxWidth(),enabled=!busy,singleLine=true)
                                    OutlinedButton(onClick={val text=tx;apply{AdvancedEngine.addText(it,text)}},enabled=!busy&&tx.isNotBlank()){Text(t("Add text","إضافة النص"))}
                                    OutlinedButton(onClick={
                                        val b=current?:return@OutlinedButton
                                        busy=true;message=""
                                        scope.launch{
                                            try{ocr=withContext(Dispatchers.Default){AdvancedEngine.text(b)}}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}
                                            catch(e:Exception){message=t("OCR failed","فشل استخراج النص")}
                                            finally{busy=false}
                                        }
                                    },enabled=!busy){Text(t("Extract Latin text (OCR)","استخراج النص اللاتيني OCR"))}
                                    ocr?.let{result->
                                        Text(if(result.isBlank())t("No supported text found","لم يتم العثور على نص مدعوم") else result)
                                        OutlinedButton(onClick={val clipboard=getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;clipboard.setPrimaryClip(android.content.ClipData.newPlainText("OCR",result))},enabled=result.isNotBlank()){Text(t("Copy text","نسخ النص"))}
                                    }
                                    Text(t("Export format","صيغة الحفظ"))
                                    Column {
                                        for(f in listOf("PNG","JPEG","WEBP","PDF")){
                                            Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=format==f,onClick={format=f;saved=null},enabled=!busy);Text(f)}
                                        }
                                    }
                                    if(format=="JPEG"||format=="WEBP"){Text(t("Quality","الجودة")+" "+quality.toInt()+"%");Slider(value=quality,onValueChange={quality=it;saved=null},valueRange=10f..100f,enabled=!busy)}
                                    Button(enabled=!busy && saved==null,onClick={
                                        val b=current?:return@Button
                                        busy=true;message=""
                                        scope.launch{
                                            try{saved=withContext(Dispatchers.IO){AdvancedEngine.export(this@MainActivity,b,format,quality.toInt())};message=t("Saved successfully","تم الحفظ بنجاح")}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}
                                            catch(e:Exception){message=t("Save failed.","فشل الحفظ.")}
                                            finally{busy=false}
                                        }
                                    },modifier=Modifier.fillMaxWidth()){Text(t("Save image","حفظ الصورة"))}
                                    saved?.let{ uri -> TextButton(onClick={saved=null},enabled=!busy){Text(t("Save another copy","حفظ نسخة أخرى"))}; OutlinedButton(onClick={
                                        val send=Intent(Intent.ACTION_SEND).apply{type=contentResolver.getType(uri)?:"image/*";putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)}
                                        startActivity(Intent.createChooser(send,null))
                                    },enabled=!busy){Text(t("Share","مشاركة"))} }
                                }
                                Button(onClick={picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Choose photo","اختيار صورة"))}
                                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if(message.isNotEmpty()) Text(message)
                                if(BuildConfig.DEBUG && current==null && adsReady) TestBanner()
                                Text("V1.1 • Build 2",style=MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
    }
    @Composable private fun IntroCards() {
        var started by remember { mutableStateOf(false) }
        LaunchedEffect(Unit){started=true}
        val progress by animateFloatAsState(if(started)1f else 0f,tween(1800,easing=FastOutSlowInEasing),label="intro")
        val symbols=listOf("▧","✂","✦","◉","◩")
        val colors=listOf(Color(0xFF6250C9),Color(0xFF237A91),Color(0xFF8550A8),Color(0xFF415DAD),Color(0xFF288F82))
        Box(Modifier.size(244.dp),contentAlignment=Alignment.Center){
            symbols.forEachIndexed { i,s ->
                val x=(i-2)*26f
                val y=kotlin.math.abs(i-2)*15f
                Box(Modifier.offset((x*(2.2f-progress)).dp,(y*(2.2f-progress)).dp)
                    .size(76.dp).graphicsLayer{rotationZ=(i-2)*12f*(2f-progress);alpha=0.25f+0.75f*progress}
                    .clip(RoundedCornerShape(20.dp)).background(colors[i]),contentAlignment=Alignment.Center){Text(s,color=Color.White,fontSize=32.sp)}
            }
            Box(Modifier.offset(y=(-22).dp).size(90.dp).graphicsLayer{scaleX=progress;scaleY=progress}.clip(RoundedCornerShape(24.dp)).background(Color(0xFF9D83FF)),contentAlignment=Alignment.Center){Text("✦",fontSize=42.sp,color=Color.White)}
        }
    }
    @Composable private fun TestBanner(){
        val ad=remember{AdView(this).apply{setAdSize(AdSize.BANNER);adUnitId="ca-app-pub-3940256099942544/6300978111";loadAd(AdRequest.Builder().build())}}
        DisposableEffect(ad){onDispose{ad.destroy()}}
        AndroidView(factory={ad},modifier=Modifier.fillMaxWidth().height(50.dp))
    }
}
