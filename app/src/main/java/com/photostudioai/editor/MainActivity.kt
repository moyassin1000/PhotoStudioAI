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
        var png by remember { mutableStateOf(true) }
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
                    history.add(input); current=result; saved=null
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
                        original=b;current=b;history.clear();saved=null;compare=false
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
                                    preview?.let { Image(it.asImageBitmap(),null,Modifier.fillMaxWidth().heightIn(min=180.dp,max=340.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xFF555555))) }
                                    Text(t("Working image","الصورة الحالية")+"  "+current?.width+" × "+current?.height)
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        OutlinedButton(onClick={compare=!compare},enabled=!busy){Text(t("Before / after","قبل / بعد"))}
                                        OutlinedButton(onClick={if(history.isNotEmpty()){current=history.removeAt(history.lastIndex);saved=null;compare=false}},enabled=!busy&&history.isNotEmpty()){Text(t("Undo","تراجع"))}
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
                                    Text(t("Export format","صيغة الحفظ"))
                                    Row(verticalAlignment=Alignment.CenterVertically){
                                        RadioButton(selected=png,onClick={png=true},enabled=!busy);Text("PNG")
                                        RadioButton(selected=!png,onClick={png=false},enabled=!busy);Text("JPEG")
                                    }
                                    if(!png){Text(t("Quality","الجودة")+" "+quality.toInt()+"%");Slider(value=quality,onValueChange={quality=it},valueRange=10f..100f,enabled=!busy)}
                                    Button(enabled=!busy,onClick={
                                        val b=current?:return@Button
                                        busy=true;message=""
                                        scope.launch{
                                            try{saved=withContext(Dispatchers.IO){ImageEngine.export(this@MainActivity,b,png,quality.toInt())};message=t("Saved to Pictures/PhotoStudioAI","تم الحفظ في مجلد PhotoStudioAI")}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}
                                            catch(e:Exception){message=t("Save failed.","فشل الحفظ.")}
                                            finally{busy=false}
                                        }
                                    },modifier=Modifier.fillMaxWidth()){Text(t("Save image","حفظ الصورة"))}
                                    saved?.let{ uri -> OutlinedButton(onClick={
                                        val send=Intent(Intent.ACTION_SEND).apply{type=contentResolver.getType(uri)?:"image/*";putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)}
                                        startActivity(Intent.createChooser(send,null))
                                    },enabled=!busy){Text(t("Share","مشاركة"))} }
                                }
                                Button(onClick={picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Choose photo","اختيار صورة"))}
                                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if(message.isNotEmpty()) Text(message)
                                if(BuildConfig.DEBUG && current==null && adsReady) TestBanner()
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
        val progress by animateFloatAsState(if(started)1f else 0f,tween(1000,easing=FastOutSlowInEasing),label="intro")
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
