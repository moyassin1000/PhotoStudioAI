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
    private lateinit var testAds: TestAds
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        testAds=TestAds(this)
        setContent { Studio() }
        if (BuildConfig.DEBUG) {
            val info = UserMessagingPlatform.getConsentInformation(this)
            info.requestConsentInfoUpdate(this,ConsentRequestParameters.Builder().build(),{
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(this) {
                    if(info.canRequestAds()) MobileAds.initialize(this) { runOnUiThread { adsReady=true;testAds.load() } }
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
        var projects by remember { mutableStateOf(emptyList<ProjectStore.Entry>()) }
        var projectName by remember { mutableStateOf("") }
        var deleteProject by remember { mutableStateOf<ProjectStore.Entry?>(null) }
        var batchMode by remember { mutableStateOf("collage") }
        var batchProgress by remember { mutableStateOf("") }
        var sessionExports by remember { mutableIntStateOf(0) }
        var testRewards by remember { mutableIntStateOf(0) }
        var aiSettings by remember { mutableStateOf(false) }
        var endpoint by remember { mutableStateOf(prefs.getString("ai_endpoint","")?:"") }
        var token by remember { mutableStateOf("") }
        var aiPrompt by remember { mutableStateOf("") }
        var pendingTask by remember { mutableStateOf<String?>(null) }
        var mark by remember { mutableStateOf(false) }
        var target by remember { mutableStateOf<Offset?>(null) }
        var autosave by remember { mutableStateOf(prefs.getBoolean("autosave",true)) }
        var draftExists by remember { mutableStateOf(false) }
        var draftError by remember { mutableStateOf(false) }
        var discard by remember { mutableStateOf(false) }
        var docPages by remember { mutableStateOf(emptyList<Uri>()) }
        var pdfUri by remember { mutableStateOf<Uri?>(null) }
        var cleanDoc by remember { mutableStateOf(true) }
        var customCrop by remember { mutableStateOf(false) }
        var margins by remember { mutableStateOf(listOf(0f,0f,0f,0f)) }
        var angle by remember { mutableFloatStateOf(0f) }
        var layer by remember { mutableStateOf<Bitmap?>(null) }
        var opacity by remember { mutableFloatStateOf(.75f) }
        var layerScale by remember { mutableFloatStateOf(.65f) }
        var layerX by remember { mutableFloatStateOf(.5f) }
        var layerY by remember { mutableFloatStateOf(.5f) }
        var palette by remember { mutableStateOf(emptyList<Int>()) }
        var templateText by remember { mutableStateOf("") }
        var templateDark by remember { mutableStateOf(false) }
        LaunchedEffect(Unit){draftExists=withContext(Dispatchers.IO){DraftStore.exists(this@MainActivity)}}
        LaunchedEffect(current,original,autosave,busy){
            val o=original;val e=current
            if(autosave&&!busy&&o!=null&&e!=null){
                delay(650);val snapshots=history.toList()
                try{withContext(Dispatchers.IO){DraftStore.save(this@MainActivity,o,e,snapshots)};draftExists=true;draftError=false}
                catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){draftError=true}
            }
        }
        LaunchedEffect(Unit){projects=withContext(Dispatchers.IO){ProjectStore.list(this@MainActivity)}}
        fun t(en:String, arabic:String) = if(ar) arabic else en
        fun apply(operation: suspend (Bitmap)->Bitmap) {
            val input = current ?: return
            if(busy) return
            busy=true; message=""; compare=false
            scope.launch {
                try {
                    val result=withContext(Dispatchers.Default){ operation(input) }
                    if(history.size>=3) history.removeAt(0)
                    history.add(input); current=result; saved=null; redo=null; ocr=null; target=null; palette=emptyList()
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
                        original=b;current=b;history.clear();saved=null;compare=false;redo=null;ocr=null;retouch=false;target=null;mark=false;layer=null;palette=emptyList()
                    } catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(e:Exception){message=t("Unable to open image.","تعذر فتح الصورة.")}
                    finally{busy=false}
                }
            }
        }
        val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()){photo->
            if(photo!=null&&!busy){original=photo;current=photo;history.clear();redo=null;saved=null;compare=false;ocr=null;target=null;mark=false;retouch=false;layer=null;palette=emptyList()}
        }
        val layerPicker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()){uri->
            if(uri!=null&&!busy){busy=true;scope.launch{
                try{layer=withContext(Dispatchers.IO){ImageEngine.decode(this@MainActivity,uri)}}
                catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Cannot load layer","تعذر تحميل الطبقة")}finally{busy=false}
            }}
        }
        val multi=rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(9)){uris->
            if(uris.isNotEmpty()&&!busy){
                val mode=batchMode
                busy=true;message=""
                scope.launch{
                    try{
                        if(mode=="documents"){docPages=uris;pdfUri=null}else if(mode=="collage"){
                            val b=withContext(Dispatchers.IO){ProjectStore.collage(this@MainActivity,uris)}
                            original=b;current=b;history.clear();redo=null;saved=null;compare=false;target=null
                        }else{
                            var ok=0
                            for((index,uri) in uris.withIndex()){
                                batchProgress=(index+1).toString()+"/"+uris.size
                                try{
                                    withContext(Dispatchers.IO){
                                        val src=ImageEngine.decode(this@MainActivity,uri)
                                        val out=when(mode){
                                            "enhance"->AdvancedEngine.enhance(src)
                                            "cutout"->ImageEngine.cutout(src)
                                            "resize"->AdvancedEngine.resize(src,1080)
                                            else->src
                                        }
                                        AdvancedEngine.export(this@MainActivity,out,if(mode=="cutout")"PNG" else "JPEG",80)
                                    }
                                    ok++
                                }catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){}
                            }
                            message=t("Batch saved: ","تم حفظ الدفعة: ")+ok+"/"+uris.size
                        }
                    }catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(e:Exception){message=t("Choose at least two valid photos for collage.","اختر صورتين صالحتين على الأقل للتجميع.")}
                    finally{busy=false;batchProgress=""}
                }
            }
        }
        MaterialTheme(colorScheme=if(dark) darkColorScheme(primary=Color(0xFFB4A2FF),secondary=Color(0xFF69E2D3),background=Color(0xFF131124),surface=Color(0xFF211E35)) else lightColorScheme(primary=Color(0xFF6244C3))) {
            CompositionLocalProvider(LocalLayoutDirection provides if(ar) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                Surface(Modifier.fillMaxSize()) {
                    if(discard)AlertDialog(onDismissRequest={discard=false},title={Text(t("Delete recovery draft?","حذف مسودة الاسترداد؟"))},confirmButton={TextButton(onClick={discard=false;scope.launch{withContext(Dispatchers.IO){DraftStore.clear(this@MainActivity)};draftExists=false}}){Text(t("Delete","حذف"))}},dismissButton={TextButton(onClick={discard=false}){Text(t("Cancel","إلغاء"))}})
                    if(customCrop)AlertDialog(onDismissRequest={customCrop=false},title={Text(t("Custom crop margins","قص بهوامش مخصصة"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
                        for((i,label) in listOf(t("Left","يسار"),t("Top","أعلى"),t("Right","يمين"),t("Bottom","أسفل")).withIndex()){
                            Text(label+" "+(margins[i]*100).toInt()+"%")
                            Slider(value=margins[i],onValueChange={v->margins=margins.toMutableList().apply{set(i,v)}},valueRange=0f..0.45f)
                        }
                    }},confirmButton={TextButton(onClick={val a=margins;customCrop=false;apply{CreativeEngine.crop(it,a[0],a[1],a[2],a[3])}}){Text(t("Apply","تطبيق"))}},dismissButton={TextButton(onClick={customCrop=false}){Text(t("Cancel","إلغاء"))}})

                    if(aiSettings) AlertDialog(onDismissRequest={aiSettings=false},title={Text(t("Optional AI server","خادم AI اختياري"))},text={
                        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Text(t("Use your own HTTPS server. Photos are sent only after confirmation. No server is included or enabled by default.","استخدم خادم HTTPS خاصاً بك. لا تُرسل الصور إلا بعد الموافقة. لا يوجد خادم مفعّل افتراضياً."))
                            OutlinedTextField(value=endpoint,onValueChange={endpoint=it},label={Text("HTTPS URL")},singleLine=true)
                            OutlinedTextField(value=token,onValueChange={token=it},label={Text("Access token")},singleLine=true,visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation())
                        }
                    },confirmButton={TextButton(onClick={prefs.edit().putString("ai_endpoint",endpoint).apply();aiSettings=false}){Text(t("Save","حفظ"))}})
                    pendingTask?.let{task->
                        AlertDialog(onDismissRequest={pendingTask=null},title={Text(t("Send to your AI server?","إرسال إلى خادم AI الخاص بك؟"))},text={Text(t("This operation sends the selected photo (if needed), prompt and selection to your configured server. Generated results may change details.","ستُرسل الصورة عند الحاجة والأمر والتحديد للخادم الذي اخترته. قد تتغير التفاصيل في النتائج التوليدية."))},confirmButton={TextButton(onClick={
                            pendingTask=null
                            val src=if(task=="generate")null else current
                            val point=target?:Offset(.5f,.5f)
                            val host=endpoint;val key=token;val prompt=aiPrompt;val r=brush
                            busy=true;message=""
                            scope.launch{
                                try{
                                    val result=withContext(Dispatchers.IO){AiGateway.request(host,key,task,src,prompt,point.x,point.y,r)}
                                    result.image?.let{b->
                                        current?.let{old->if(history.size>=3)history.removeAt(0);history.add(old)}
                                        if(original==null||task=="generate"){original=b;history.clear()}
                                        current=b;saved=null;redo=null;compare=false;target=null;mark=false
                                    }
                                    ocr=result.text
                                }catch(e:kotlinx.coroutines.CancellationException){throw e}
                                catch(e:Exception){message=t("AI server unavailable or model not configured.","خادم AI غير متاح أو النموذج غير مُعد.")}
                                finally{busy=false}
                            }
                        }){Text(t("Send","إرسال"))}},dismissButton={TextButton(onClick={pendingTask=null}){Text(t("Cancel","إلغاء"))}})
                    }
                    deleteProject?.let{entry->AlertDialog(onDismissRequest={deleteProject=null},title={Text(t("Delete saved project?","حذف المشروع المحفوظ؟"))},text={Text(entry.name)},confirmButton={TextButton(onClick={deleteProject=null;scope.launch{withContext(Dispatchers.IO){ProjectStore.delete(this@MainActivity,entry.id)};projects=withContext(Dispatchers.IO){ProjectStore.list(this@MainActivity)}}}){Text(t("Delete","حذف"))}},dismissButton={TextButton(onClick={deleteProject=null}){Text(t("Cancel","إلغاء"))}})}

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
                                TextButton(onClick={aiSettings=true}){Text("AI")}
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
                                    Button(onClick={try{camera.launch(null)}catch(e:Exception){message=t("Camera unavailable","الكاميرا غير متاحة")}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Quick camera (preview quality)","تصوير سريع (جودة معاينة)"))}
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=autosave,onCheckedChange={autosave=it;prefs.edit().putBoolean("autosave",it).apply()},enabled=!busy);Text(t("Automatic local recovery","حفظ مسودة محلية تلقائياً"))}
                                    if(draftExists)Row{
                                        OutlinedButton(onClick={busy=true;scope.launch{
                                            try{val d=withContext(Dispatchers.IO){DraftStore.open(this@MainActivity)};original=d.original;current=d.edited;history.clear();history.addAll(d.history);redo=null;saved=null;compare=false;target=null;layer=null;palette=emptyList()}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Recovery failed","تعذر استرداد المسودة")}finally{busy=false}
                                        }},enabled=!busy){Text(t("Resume draft","استكمال المسودة"))}
                                        TextButton(onClick={discard=true},enabled=!busy){Text(t("Delete draft","حذف المسودة"))}
                                    }
                                    Text(t("Document studio","استوديو المستندات"),style=MaterialTheme.typography.titleLarge)
                                    OutlinedButton(onClick={batchMode="documents";multi.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Select pages (up to 9)","اختيار صفحات (حتى 9)"))}
                                    if(docPages.isNotEmpty()){
                                        for((i,uri) in docPages.withIndex())Row(verticalAlignment=Alignment.CenterVertically){
                                            Text(t("Page ","صفحة ")+(i+1),Modifier.weight(1f))
                                            TextButton(onClick={docPages=docPages.toMutableList().apply{add(i-1,removeAt(i))};pdfUri=null},enabled=!busy&&i>0){Text("↑")}
                                            TextButton(onClick={docPages=docPages.toMutableList().apply{add(i+1,removeAt(i))};pdfUri=null},enabled=!busy&&i<docPages.lastIndex){Text("↓")}
                                            TextButton(onClick={docPages=docPages.filterIndexed{j,_->j!=i};pdfUri=null},enabled=!busy){Text(t("Remove","حذف"))}
                                        }
                                        Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=cleanDoc,onCheckedChange={cleanDoc=it;pdfUri=null},enabled=!busy);Text(t("Grayscale cleanup","تحسين المستند بالرمادي"))}
                                        Button(onClick={val pages=docPages;val clean=cleanDoc;busy=true;scope.launch{
                                            try{pdfUri=withContext(Dispatchers.IO){CreativeEngine.pdf(this@MainActivity,pages,clean)};message=t("PDF saved in Downloads","تم حفظ PDF في التنزيلات")}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("PDF failed","فشل حفظ PDF")}finally{busy=false}
                                        }},enabled=!busy&&pdfUri==null){Text(t("Export multi-page PDF","تصدير PDF متعدد الصفحات"))}
                                        pdfUri?.let{uri->TextButton(onClick={startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="application/pdf";putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)},null))},enabled=!busy){Text(t("Share PDF","مشاركة PDF"))}}
                                    }
                                    Text(t("Create & batch","التجميع والمعالجة الجماعية"),style=MaterialTheme.typography.titleLarge)
                                    for((mode,label) in listOf("collage" to t("Collage (2–9 photos)","تجميع 2–9 صور"),"enhance" to t("Batch enhance","تحسين جماعي"),"cutout" to t("Batch portrait cutout","عزل أشخاص جماعي"),"resize" to t("Batch resize 1080","تغيير المقاسات جماعياً"),"compress" to t("Batch compress JPEG","ضغط الصور جماعياً"))){
                                        OutlinedButton(onClick={batchMode=mode;multi.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(label)}
                                    }
                                    Text(t("Saved projects","المشاريع المحفوظة"),style=MaterialTheme.typography.titleLarge)
                                    if(projects.isEmpty())Text(t("No saved projects","لا توجد مشاريع محفوظة"))
                                    for(entry in projects){
                                        Row(verticalAlignment=Alignment.CenterVertically){
                                            Text(entry.name,modifier=Modifier.weight(1f))
                                            TextButton(enabled=!busy,onClick={busy=true;scope.launch{
                                                try{val pair=withContext(Dispatchers.IO){ProjectStore.open(this@MainActivity,entry.id)};original=pair.first;current=pair.second;history.clear();redo=null;saved=null;compare=false;target=null}
                                                catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Cannot open project","تعذر فتح المشروع")}finally{busy=false}
                                            }}){Text(t("Open","فتح"))}
                                            TextButton(onClick={deleteProject=entry},enabled=!busy){Text(t("Delete","حذف"))}
                                        }
                                    }
                                    if(BuildConfig.DEBUG&&adsReady){
                                        Text(t("Optional test rewards: ","مكافآت تجريبية اختيارية: ")+testRewards)
                                        OutlinedButton(onClick={testAds.reward({testRewards++},{message=t("Test ad not available","الإعلان التجريبي غير متاح")})},enabled=!busy){Text(t("Watch test ad for one demo credit","شاهد إعلاناً تجريبياً للحصول على رصيد تجريبي"))}
                                    }
                                } else {
                                    val preview=if(compare) original else current
                                    preview?.let { photo ->
                                        BoxWithConstraints(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
                                            val ratio=photo.width.toFloat()/photo.height
                                            val imageWidth=minOf(maxWidth,340.dp*ratio)
                                            Image(photo.asImageBitmap(),t("Image preview","معاينة الصورة"),Modifier.width(imageWidth).aspectRatio(ratio).clip(RoundedCornerShape(12.dp)).background(Color(0xFF555555))
                                                .pointerInput(retouch,mark,busy,compare,brush,photo){
                                                    if((retouch||mark) && !busy && !compare)detectTapGestures{ point->
                                                        val x=point.x/size.width
                                                        val y=point.y/size.height
                                                        if(mark){target=Offset(x,y)}else apply{AdvancedEngine.retouch(it,x,y,brush)}
                                                    }
                                                },contentScale=ContentScale.FillBounds)
                                        }
                                    }
                                    if(target!=null)Text(t("Removal center selected","تم تحديد مركز الإزالة"))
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
                                    OutlinedButton(onClick={margins=listOf(0f,0f,0f,0f);customCrop=true},enabled=!busy){Text(t("Custom crop","قص مخصص"))}
                                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                        OutlinedButton(onClick={apply{CreativeEngine.circle(it)}},enabled=!busy){Text(t("Circle crop","قص دائري"))}
                                        OutlinedButton(onClick={apply{ImageEngine.crop(it,4f/5f)}},enabled=!busy){Text("4:5")}
                                        OutlinedButton(onClick={apply{ImageEngine.crop(it,3f/4f)}},enabled=!busy){Text("3:4")}
                                    }
                                    Text(t("Fine rotation","ضبط الميل")+" "+angle.toInt()+"°")
                                    Slider(value=angle,onValueChange={angle=it},valueRange=-45f..45f,enabled=!busy)
                                    OutlinedButton(onClick={val a=angle;apply{CreativeEngine.rotate(it,a)};angle=0f},enabled=!busy&&angle!=0f){Text(t("Apply rotation","تطبيق الميل"))}
                                    OutlinedButton(onClick={apply{CreativeEngine.document(it)}},enabled=!busy){Text(t("Document cleanup","تحسين المستند"))}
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
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=retouch,onCheckedChange={retouch=it;mark=false;compare=false},enabled=!busy);Text(t("Tap the image to retouch a small spot","اضغط على الصورة لإصلاح منطقة صغيرة"))}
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
                                    Text(t("Image overlay","طبقة صورة إضافية"),style=MaterialTheme.typography.titleLarge)
                                    OutlinedButton(onClick={layerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy){Text(t("Select overlay","اختيار الطبقة"))}
                                    layer?.let{overlay->
                                        Image(overlay.asImageBitmap(),t("Layer preview","معاينة الطبقة"),Modifier.fillMaxWidth().height(100.dp))
                                        Text(t("Opacity","الشفافية"));Slider(value=opacity,onValueChange={opacity=it},valueRange=.05f..1f,enabled=!busy)
                                        Text(t("Size","الحجم"));Slider(value=layerScale,onValueChange={layerScale=it},valueRange=.1f..1f,enabled=!busy)
                                        Text(t("Horizontal position","الموضع الأفقي"));Slider(value=layerX,onValueChange={layerX=it},enabled=!busy)
                                        Text(t("Vertical position","الموضع الرأسي"));Slider(value=layerY,onValueChange={layerY=it},enabled=!busy)
                                        Row{
                                            OutlinedButton(onClick={val o=opacity;val s=layerScale;val x=layerX;val y=layerY;apply{CreativeEngine.overlay(it,overlay,o,s,x,y)};layer=null},enabled=!busy){Text(t("Merge layer","دمج الطبقة"))}
                                            TextButton(onClick={layer=null},enabled=!busy){Text(t("Cancel","إلغاء"))}
                                        }
                                    }
                                    Text(t("Social & product templates","قوالب التواصل والمنتجات"),style=MaterialTheme.typography.titleLarge)
                                    OutlinedTextField(value=templateText,onValueChange={templateText=it.take(90)},label={Text(t("Optional caption","نص اختياري"))},singleLine=true,enabled=!busy)
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=templateDark,onCheckedChange={templateDark=it},enabled=!busy);Text(t("Dark background","خلفية داكنة"))}
                                    for((r,label) in listOf(1f to t("Square product","منتج مربع"),4f/5f to t("Portrait post","منشور طولي"),9f/16f to t("Story","ستوري"),16f/9f to t("Video thumbnail","صورة فيديو مصغرة"))){
                                        OutlinedButton(onClick={val d=templateDark;val caption=templateText;apply{CreativeEngine.template(it,r,d,caption)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(label)}
                                    }
                                    OutlinedButton(onClick={val b=current?:return@OutlinedButton;busy=true;scope.launch{
                                        try{palette=withContext(Dispatchers.Default){CreativeEngine.palette(b)}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Palette failed","فشل استخراج الألوان")}finally{busy=false}
                                    }},enabled=!busy){Text(t("Extract color palette","استخراج لوحة الألوان"))}
                                    for(c in palette){
                                        val hex=String.format("#%06X",c and 0xffffff)
                                        Row(verticalAlignment=Alignment.CenterVertically){
                                            Box(Modifier.size(30.dp).background(Color(c)));Text(hex,Modifier.padding(8.dp))
                                            TextButton(onClick={val cb=getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;cb.setPrimaryClip(android.content.ClipData.newPlainText("HEX",hex))}){Text(t("Copy","نسخ"))}
                                        }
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
                                            try{saved=withContext(Dispatchers.IO){AdvancedEngine.export(this@MainActivity,b,format,quality.toInt())};message=t("Saved successfully","تم الحفظ بنجاح");sessionExports++}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}
                                            catch(e:Exception){message=t("Save failed.","فشل الحفظ.")}
                                            finally{busy=false}
                                        }
                                    },modifier=Modifier.fillMaxWidth()){Text(t("Save image","حفظ الصورة"))}
                                    saved?.let{ uri -> TextButton(onClick={saved=null},enabled=!busy){Text(t("Save another copy","حفظ نسخة أخرى"))}; OutlinedButton(onClick={
                                        val send=Intent(Intent.ACTION_SEND).apply{type=contentResolver.getType(uri)?:"image/*";putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)}
                                        startActivity(Intent.createChooser(send,null))
                                    },enabled=!busy){Text(t("Share","مشاركة"))} }
                                    OutlinedTextField(value=projectName,onValueChange={projectName=it.take(80)},label={Text(t("Project name","اسم المشروع"))},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
                                    OutlinedButton(onClick={
                                        val o=original?:return@OutlinedButton;val e=current?:return@OutlinedButton;val name=projectName
                                        busy=true;scope.launch{
                                            try{withContext(Dispatchers.IO){ProjectStore.save(this@MainActivity,name,o,e)};projects=withContext(Dispatchers.IO){ProjectStore.list(this@MainActivity)};message=t("Project saved","تم حفظ المشروع")}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Project save failed","فشل حفظ المشروع")}finally{busy=false}
                                        }
                                    },enabled=!busy){Text(t("Save editable project","حفظ مشروع قابل للاستكمال"))}
                                    OutlinedButton(onClick={current=null;original=null;history.clear();saved=null;redo=null;ocr=null;target=null;compare=false;mark=false;retouch=false;layer=null;palette=emptyList();if(adsReady&&sessionExports>=3){testAds.transition();sessionExports=0}},enabled=!busy){Text(t("Close editor / home","إغلاق المحرر / الرئيسية"))}
                                }
                                Text(t("Advanced AI (optional self-hosted server)","ذكاء اصطناعي متقدم (خادم ذاتي اختياري)"),style=MaterialTheme.typography.titleLarge)
                                OutlinedButton(onClick={aiSettings=true},enabled=!busy){Text(t("Configure AI server","إعداد خادم AI"))}
                                OutlinedTextField(value=aiPrompt,onValueChange={aiPrompt=it.take(500)},label={Text(t("AI prompt","الأمر النصي"))},enabled=!busy,modifier=Modifier.fillMaxWidth())
                                val configured=endpoint.startsWith("https://")&&token.isNotBlank()
                                if(current!=null){
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=mark,onCheckedChange={mark=it;retouch=false;compare=false},enabled=!busy);Text(t("Select removal center in preview","حدد مركز العنصر بالضغط على المعاينة"))}
                                    if(mark)Slider(value=brush,onValueChange={brush=it},valueRange=0.015f..0.18f,enabled=!busy)
                                }
                                for((task,label) in listOf("upscale" to t("Neural upscale","تكبير عصبي AI"),"remove" to t("AI inpainting (selected circle)","إزالة AI للمنطقة الدائرية"),"restore" to t("Generative restoration","ترميم توليدي"),"colorize" to t("Generative colorization","تلوين توليدي"),"edit" to t("Prompt editing","تعديل بالأوامر"),"arabic_ocr" to t("Arabic OCR","استخراج النص العربي"),"generate" to t("Text to image","توليد صورة من نص"))){
                                    OutlinedButton(onClick={pendingTask=task},enabled=!busy&&configured&&(task=="generate"||current!=null)&&(task!="remove"||target!=null)&&(task !in listOf("generate","edit")||aiPrompt.isNotBlank()),modifier=Modifier.fillMaxWidth()){Text(label)}
                                }
                                if(!configured)Text(t("Advanced tools disabled until a compatible server and token are configured.","الأدوات المتقدمة معطلة لحين إعداد خادم متوافق ومفتاح."))
                                if(batchProgress.isNotEmpty())Text(batchProgress)
                                Button(onClick={picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Choose photo","اختيار صورة"))}
                                if(busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                                if(message.isNotEmpty()) Text(message)
                                if(draftError)Text(t("Draft autosave failed","فشل حفظ المسودة تلقائياً"))
                                if(BuildConfig.DEBUG && current==null && adsReady) TestBanner()
                                Text("V1.3 • Build 4",style=MaterialTheme.typography.labelSmall)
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
