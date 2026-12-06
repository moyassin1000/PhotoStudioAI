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
import androidx.activity.compose.BackHandler
import androidx.compose.ui.text.style.TextOverflow
import kotlin.math.roundToInt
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
    private lateinit var billing: PremiumBilling
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CrashReport.install(applicationContext)
        billing=PremiumBilling(this)
        testAds=TestAds(this){adsReady&&!billing.premium}
        billing.connect()
        setContent { Studio() }
        if (BuildConfig.ADS_ENABLED) {
            val info = UserMessagingPlatform.getConsentInformation(this)
            info.requestConsentInfoUpdate(this,ConsentRequestParameters.Builder().build(),{
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(this) {
                    if(info.canRequestAds()) MobileAds.initialize(this) { runOnUiThread { adsReady=true;testAds.load() } }
                }
            },{})
        }
    }

    override fun onResume(){super.onResume();if(::billing.isInitialized)billing.refresh()}
    override fun onDestroy(){if(::billing.isInitialized)billing.close();super.onDestroy()}
    @OptIn(ExperimentalMaterial3Api::class)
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
                delay(1600);val snapshots=history.toList()
                try{withContext(Dispatchers.IO){DraftStore.save(this@MainActivity,o,e,snapshots)};draftExists=true;draftError=false}
                catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:OutOfMemoryError){draftError=true;CrashReport.record(this@MainActivity,e)}catch(e:Exception){draftError=true;CrashReport.record(this@MainActivity,e)}
            }
        }
        LaunchedEffect(Unit){projects=withContext(Dispatchers.IO){ProjectStore.list(this@MainActivity)}}
        fun t(en:String, arabic:String) = if(ar) arabic else en
        var homeGroup by remember { mutableStateOf("home") }
        val videoSession=remember{VideoSession()}
        var editorGroup by remember { mutableStateOf("adjust") }
        val drawer=rememberDrawerState(DrawerValue.Closed)
        var adjustTool by remember { mutableStateOf("brighten") }
        var strength by remember { mutableIntStateOf(0) }
        var editorShown by remember { mutableStateOf(true) }
        val editing=current!=null&&editorShown
        val editorTrail=remember{mutableStateListOf<String>()}
        val homeTrail=remember{mutableStateListOf<String>()}
        val homeSections=listOf("home" to t("Home","الرئيسية"),"video" to t("Video Studio","استوديو الفيديو"),"premium" to t("Premium","الاشتراك المميز"),"documents" to t("Documents","المستندات"),"batch" to t("Batch & collage","التجميع والمعالجة الجماعية"),"projects" to t("Projects & drafts","المشاريع والمسودات"),"ai" to t("Advanced AI","ذكاء اصطناعي متقدم"),"settings" to t("Settings","الإعدادات"))
        val editorSections=listOf("adjust" to t("Adjust","التحسين"),"crop" to t("Crop & rotate","القص والتدوير"),"background" to t("Background","الخلفية"),"retouch" to t("Retouch","إصلاح البقع"),"resize" to t("Resize","المقاسات"),"design" to t("Design & layers","التصميم والطبقات"),"ocr" to t("Extract text","استخراج النص"),"ai" to t("Advanced AI","ذكاء اصطناعي متقدم"),"export" to t("Save & export","الحفظ والتصدير"))
        val adjustmentTools=listOf("brighten" to t("Brighten","تفتيح"),"darken" to t("Darken","تعتيم"),"enhance" to t("Auto enhance","تحسين تلقائي"),"contrast" to t("Contrast","تباين"),"softContrast" to t("Soft contrast","تقليل التباين"),"saturate" to t("Saturation","تشبع"),"desaturate" to t("Desaturate","تقليل التشبع"),"sharpen" to t("Sharpen","حدة"),"smooth" to t("Denoise","تقليل التشويش"),"sepia" to t("Sepia","قديم"),"warm" to t("Warm","دافئ"),"cool" to t("Cool","بارد"),"vignette" to t("Vignette","تظليل الحواف"))
        var adjustmentPreview by remember(current,adjustTool,editorGroup){mutableStateOf<Bitmap?>(null)}
        var previewFailed by remember(current,adjustTool,strength){mutableStateOf(false)}
        var thumb by remember(current){mutableStateOf<Bitmap?>(null)}
        LaunchedEffect(current,editorGroup,strength,busy){
            val b=current
            if(b==null||editorGroup!="adjust"||strength==0||busy){thumb=null;return@LaunchedEffect}
            try{thumb=withContext(Dispatchers.Default){if(maxOf(b.width,b.height)<=480)b else AdvancedEngine.resize(b,480)}}
            catch(e:kotlinx.coroutines.CancellationException){throw e}
            catch(e:OutOfMemoryError){thumb=null;previewFailed=true}
            catch(e:Exception){thumb=null;previewFailed=true}
        }
        fun commitPending(after:()->Unit){
            if(busy)return
            val input=current
            if(!editing||editorGroup!="adjust"||strength==0||input==null){after();return}
            val key=adjustTool;val p=strength
            busy=true;message="";compare=false
            scope.launch{
                try{
                    val result=withContext(Dispatchers.Default){AdjustmentEngine.apply(input,key,p)}
                    if(result!==input){
                        if(history.size>=3)history.removeAt(0)
                        history.add(input);current=result;saved=null;redo=null;ocr=null;palette=emptyList()
                    }
                    strength=0;busy=false;after()
                }catch(e:kotlinx.coroutines.CancellationException){throw e}
                catch(e:Exception){busy=false;message=t("Adjustment could not be saved. Your preview is kept.","تعذر تطبيق التعديل. تم الاحتفاظ بإعداد التأثير.")}
                finally{if(strength!=0)busy=false}
            }
        }
        fun activateGroup(key:String){
            editorGroup=key;compare=false;retouch=false;mark=false;target=null
        }
        fun chooseGroup(key:String){
            if(busy)return
            if(editing){
                if(editorGroup==key)return
                commitPending{NavigationTrail.push(editorTrail,editorGroup,key);activateGroup(key)}
            }else if(homeGroup!=key){
                NavigationTrail.push(homeTrail,homeGroup,key);homeGroup=key
            }
        }
        fun returnHome(){
            if(busy)return
            commitPending{
                val o=original;val e=current
                if(o==null||e==null){editorShown=false;homeGroup="home";return@commitPending}
                val snapshots=history.toList()
                busy=true;message=""
                scope.launch{
                    try{
                        withContext(Dispatchers.IO){DraftStore.save(this@MainActivity,o,e,snapshots)}
                        draftExists=true;draftError=false;editorShown=false;compare=false;retouch=false;mark=false
                        homeGroup="home";homeTrail.clear()
                        message=t("Editing session saved. Resume anytime.","تم حفظ جلسة التعديل، يمكنك استكمالها في أي وقت.")
                    }catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(e:Exception){draftError=true;message=t("Could not save draft. Editor stays open.","تعذر حفظ المسودة؛ سيظل المحرر مفتوحاً.")}
                    finally{busy=false}
                }
            }
        }
        fun goBack(){
            when{
                drawer.isOpen->scope.launch{drawer.close()}
                busy->message=t("Processing — your work is safe.","جاري المعالجة؛ تعديلاتك محفوظة داخل الجلسة.")
                editing&&compare->compare=false
                editing&&retouch->retouch=false
                editing&&mark->mark=false
                editing&&editorTrail.isNotEmpty()->commitPending{NavigationTrail.pop(editorTrail)?.let{activateGroup(it)}}
                editing->returnHome()
                homeTrail.isNotEmpty()->homeGroup=NavigationTrail.pop(homeTrail)?:"home"
                homeGroup!="home"->homeGroup="home"
            }
        }
        fun startNewSession(){
            editorShown=true;editorGroup="adjust";editorTrail.clear();strength=0;compare=false;retouch=false;mark=false;target=null;layer=null;palette=emptyList()
        }
        suspend fun archiveSuspended(){
            val o=original;val e=current
            if(!editorShown&&o!=null&&e!=null){
                withContext(Dispatchers.IO){ProjectStore.save(this@MainActivity,t("Recovered session","جلسة محفوظة")+" "+java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",java.util.Locale.ROOT).format(java.util.Date()),o,e)}
                projects=withContext(Dispatchers.IO){ProjectStore.list(this@MainActivity)}
            }
        }
        LaunchedEffect(thumb,adjustTool,strength,editorGroup,busy){
            if(thumb==null||editorGroup!="adjust"||strength==0||busy){adjustmentPreview=null;return@LaunchedEffect}
            val b=thumb;val tool=adjustTool;val value=strength
            delay(45)
            try{adjustmentPreview=withContext(Dispatchers.Default){AdjustmentEngine.apply(b,tool,value)}}
            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:OutOfMemoryError){adjustmentPreview=null;previewFailed=true}
            catch(e:Exception){adjustmentPreview=null;previewFailed=true}
        }
        BackHandler(enabled=!intro&&(drawer.isOpen||busy||editing||homeGroup!="home"||homeTrail.isNotEmpty())){goBack()}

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
                        archiveSuspended();startNewSession();original=b;current=b;history.clear();saved=null;compare=false;redo=null;ocr=null;retouch=false;target=null;mark=false;layer=null;palette=emptyList()
                    } catch(e:kotlinx.coroutines.CancellationException){throw e}
                    catch(e:OutOfMemoryError){CrashReport.record(this@MainActivity,e);message=t("Not enough memory to open this photo. Try a smaller image.","الذاكرة غير كافية لفتح الصورة. جرّب صورة أصغر.")}
                    catch(e:Exception){CrashReport.record(this@MainActivity,e);message=t("Unable to open image. Try JPG or PNG.","تعذر فتح الصورة. جرّب JPG أو PNG.")}
                    finally{busy=false}
                }
            }
        }
        val camera=rememberLauncherForActivityResult(ActivityResultContracts.TakePicturePreview()){photo->
            if(photo!=null&&!busy){busy=true;scope.launch{try{archiveSuspended();startNewSession();original=photo;current=photo;history.clear();redo=null;saved=null;ocr=null}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Could not preserve previous session","تعذر حفظ الجلسة السابقة")}finally{busy=false}}}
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
                            archiveSuspended();startNewSession();original=b;current=b;history.clear();redo=null;saved=null;compare=false;target=null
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
                    if(discard)AlertDialog(onDismissRequest={discard=false},title={Text(t("Delete recovery draft?","حذف مسودة الاسترداد؟"))},confirmButton={StudioText(onClick={discard=false;scope.launch{withContext(Dispatchers.IO){DraftStore.clear(this@MainActivity)};draftExists=false}}){Text(t("Delete","حذف"))}},dismissButton={StudioText(onClick={discard=false}){Text(t("Cancel","إلغاء"))}})
                    if(customCrop)AlertDialog(onDismissRequest={customCrop=false},title={Text(t("Custom crop margins","قص بهوامش مخصصة"))},text={Column(Modifier.verticalScroll(rememberScrollState())){
                        for((i,label) in listOf(t("Left","يسار"),t("Top","أعلى"),t("Right","يمين"),t("Bottom","أسفل")).withIndex()){
                            Text(label+" "+(margins[i]*100).toInt()+"%")
                            Slider(value=margins[i],onValueChange={v->margins=margins.toMutableList().apply{set(i,v)}},valueRange=0f..0.45f)
                        }
                    }},confirmButton={StudioText(onClick={val a=margins;customCrop=false;apply{CreativeEngine.crop(it,a[0],a[1],a[2],a[3])}}){Text(t("Apply","تطبيق"))}},dismissButton={StudioText(onClick={customCrop=false}){Text(t("Cancel","إلغاء"))}})

                    if(aiSettings) AlertDialog(onDismissRequest={aiSettings=false},title={Text(t("Optional AI server","خادم AI اختياري"))},text={
                        Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Text(t("Use your own HTTPS server. Photos are sent only after confirmation. No server is included or enabled by default.","استخدم خادم HTTPS خاصاً بك. لا تُرسل الصور إلا بعد الموافقة. لا يوجد خادم مفعّل افتراضياً."))
                            OutlinedTextField(value=endpoint,onValueChange={endpoint=it},label={Text("HTTPS URL")},singleLine=true)
                            OutlinedTextField(value=token,onValueChange={token=it},label={Text("Access token")},singleLine=true,visualTransformation=androidx.compose.ui.text.input.PasswordVisualTransformation())
                        }
                    },confirmButton={StudioText(onClick={prefs.edit().putString("ai_endpoint",endpoint).apply();aiSettings=false}){Text(t("Save","حفظ"))}})
                    pendingTask?.let{task->
                        AlertDialog(onDismissRequest={pendingTask=null},title={Text(t("Send to your AI server?","إرسال إلى خادم AI الخاص بك؟"))},text={Text(t("This operation sends the selected photo (if needed), prompt and selection to your configured server. Generated results may change details.","ستُرسل الصورة عند الحاجة والأمر والتحديد للخادم الذي اخترته. قد تتغير التفاصيل في النتائج التوليدية."))},confirmButton={StudioText(onClick={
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
                                        if(original==null||task=="generate"){archiveSuspended();startNewSession();original=b;history.clear()}
                                        current=b;saved=null;redo=null;compare=false;target=null;mark=false
                                    }
                                    ocr=result.text
                                }catch(e:kotlinx.coroutines.CancellationException){throw e}
                                catch(e:Exception){message=t("AI server unavailable or model not configured.","خادم AI غير متاح أو النموذج غير مُعد.")}
                                finally{busy=false}
                            }
                        }){Text(t("Send","إرسال"))}},dismissButton={StudioText(onClick={pendingTask=null}){Text(t("Cancel","إلغاء"))}})
                    }
                    deleteProject?.let{entry->AlertDialog(onDismissRequest={deleteProject=null},title={Text(t("Delete saved project?","حذف المشروع المحفوظ؟"))},text={Text(entry.name)},confirmButton={StudioText(onClick={deleteProject=null;scope.launch{withContext(Dispatchers.IO){ProjectStore.delete(this@MainActivity,entry.id)};projects=withContext(Dispatchers.IO){ProjectStore.list(this@MainActivity)}}}){Text(t("Delete","حذف"))}},dismissButton={StudioText(onClick={deleteProject=null}){Text(t("Cancel","إلغاء"))}})}

                    if(intro) {
                        Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                            IntroCards()
                            Text("Photo Studio AI",style=MaterialTheme.typography.headlineLarge)
                            Text(t("Enhance. Edit. Create.","حسّن. عدّل. أبدع."),Modifier.padding(12.dp))
                            StudioPrimary(onClick={intro=false},modifier=Modifier.fillMaxWidth()){Text(t("Enter studio","دخول الاستوديو"))}
                            StudioText(onClick={ar=!ar;prefs.edit().putBoolean("arabic",ar).apply()}){Text(if(ar)"English" else "العربية")}
                        }
                    } else {
                        ModalNavigationDrawer(drawerState=drawer,gesturesEnabled=!busy,drawerContent={
                            ModalDrawerSheet(Modifier.widthIn(max=320.dp)){
                                Column(Modifier.fillMaxWidth().systemBarsPadding().verticalScroll(rememberScrollState()).padding(16.dp),verticalArrangement=Arrangement.spacedBy(4.dp)){
                                    Text("Photo Studio AI",style=MaterialTheme.typography.headlineSmall)
                                    Text(t("Studio menu","قائمة الاستوديو"),style=MaterialTheme.typography.labelMedium)
                                    HorizontalDivider(Modifier.padding(vertical=8.dp))
                                    var expanded by remember { mutableStateOf(true) }
                                    StudioText(onClick={expanded=!expanded},modifier=Modifier.fillMaxWidth()){Text(if(editing)t("Editing tools","أدوات التعديل")else t("Studio sections","أقسام الاستوديو"),Modifier.weight(1f));Text(if(expanded)"▴" else "▾")}
                                    if(expanded){
                                        for((key,label) in (if(editing)editorSections else homeSections)){
                                            NavigationDrawerItem(icon={Text(StudioVisuals.icon(key),style=MaterialTheme.typography.titleLarge)},label={Text(label)},selected=(if(editing)editorGroup else homeGroup)==key,onClick={if(!busy){chooseGroup(key);scope.launch{drawer.close()}}})
                                        }
                                    }
                                    HorizontalDivider(Modifier.padding(vertical=8.dp))
                                    if(editing)StudioText(onClick={scope.launch{drawer.close()};returnHome()},enabled=!busy){Text(t("Return home","العودة للرئيسية"))}
                                    StudioText(onClick={ar=!ar;prefs.edit().putBoolean("arabic",ar).apply()},enabled=!busy){Text(if(ar)"English" else "العربية")}
                                    StudioText(onClick={dark=!dark;prefs.edit().putBoolean("dark",dark).apply()},enabled=!busy){Text(t("Switch theme","تغيير المظهر"))}
                                }
                            }
                        }){
                        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal=12.dp,vertical=6.dp)) {
                            val sectionKey=if(editing)editorGroup else homeGroup
                            val sectionList=if(editing)editorSections else homeSections
                            Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.fillMaxWidth()){
                                StudioText(onClick={scope.launch{drawer.open()}},enabled=!busy,contentPadding=PaddingValues(horizontal=8.dp)){Text("☰",style=MaterialTheme.typography.headlineSmall)}
                                Column(Modifier.weight(1f)){
                                    Text("Photo Studio AI",style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                                    Text(sectionList.firstOrNull{it.first==sectionKey}?.second?:"",style=MaterialTheme.typography.labelSmall)
                                }
                                if(editing){StudioText(onClick={chooseGroup("export")},enabled=!busy){Text(t("Save","حفظ"))};StudioText(onClick={goBack()},enabled=!busy){Text(if(ar)"→" else "←")}}
                                else if(homeGroup!="home")StudioText(onClick={goBack()},enabled=!busy){Text(if(ar)"→" else "←")} else StudioText(onClick={ar=!ar;prefs.edit().putBoolean("arabic",ar).apply()},enabled=!busy){Text(if(ar)"EN" else "عربي")}
                            }
                            HorizontalDivider()
                                                        if(editing){
                                BoxWithConstraints(Modifier.fillMaxWidth().weight(0.43f).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.surfaceVariant),contentAlignment=Alignment.Center){
                                    val photo=if(compare)original else if(editorGroup=="adjust")adjustmentPreview?:current else current
                                    if(photo!=null&&!photo.isRecycled&&maxWidth>0.dp&&maxHeight>0.dp&&maxWidth.value.isFinite()&&maxHeight.value.isFinite()){
                                        val ratio=photo.width.toFloat()/photo.height.coerceAtLeast(1)
                                        val w=minOf(maxWidth,maxHeight*ratio).coerceAtLeast(1.dp).coerceAtMost(maxWidth)
                                        val h=(w/ratio).coerceAtLeast(1.dp).coerceAtMost(maxHeight)
                                        Image(photo.asImageBitmap(),t("Image preview","معاينة الصورة"),Modifier.size(w,h)
                                            .pointerInput(retouch,mark,busy,compare,brush,photo,editorGroup){
                                                if((retouch||mark)&&editorGroup!="adjust"&&!busy&&!compare)detectTapGestures{p->
                                                    if(size.width>0&&size.height>0){
                                                        val x=(p.x/size.width).coerceIn(0f,1f)
                                                        val y=(p.y/size.height).coerceIn(0f,1f)
                                                        if(mark)target=Offset(x,y)else apply{AdvancedEngine.retouch(it,x,y,brush)}
                                                    }
                                                }
                                            },contentScale=ContentScale.FillBounds)
                                    }
                                }
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                    StudioText(onClick={compare=!compare},enabled=!busy){Text(t("Before / after","قبل / بعد"))}
                                    StudioText(onClick={if(history.isNotEmpty()){strength=0;redo=current;current=history.removeAt(history.lastIndex);saved=null;compare=false;ocr=null}},enabled=!busy&&history.isNotEmpty()){Text(t("Undo","تراجع"))}
                                    StudioText(onClick={redo?.let{r->strength=0;current?.let{history.add(it)};current=r;redo=null;saved=null;compare=false}},enabled=!busy&&redo!=null){Text(t("Redo","إعادة"))}
                                    StudioText(onClick={original?.let{b->strength=0;apply{b}}},enabled=!busy){Text(t("Original","الأصل"))}
                                }
                                Text((current?.width?:0).toString()+" × "+(current?.height?:0)+(if(target!=null)" • "+t("Selected","تم التحديد") else ""),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                    for((key,label) in editorSections){FilterChip(selected=editorGroup==key,onClick={chooseGroup(key)},enabled=!busy,label={Text(label)},leadingIcon={Text(StudioVisuals.icon(key))},shape=RoundedCornerShape(12.dp))}
                                }
                            }

                            Column(Modifier.weight(if(editing)0.57f else 1f).fillMaxWidth().padding(top=8.dp).verticalScroll(key(sectionKey){rememberScrollState()}),verticalArrangement=Arrangement.spacedBy(10.dp)){
                                if(editing){
                                    when(editorGroup){
                                        "adjust"->{                                    Text(t("Select an adjustment","اختر نوع التعديل"),style=MaterialTheme.typography.titleMedium)
                                    var toolMenu by remember { mutableStateOf(false) }
                                    Box(Modifier.fillMaxWidth()){
                                        StudioSecondary(onClick={toolMenu=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(adjustmentTools.first{it.first==adjustTool}.second,Modifier.weight(1f));Text("▾")}
                                        DropdownMenu(expanded=toolMenu,onDismissRequest={toolMenu=false}){
                                            adjustmentTools.forEach{(key,label)->DropdownMenuItem(text={Text(label)},onClick={toolMenu=false;if(key!=adjustTool)commitPending{adjustTool=key;compare=false}})}
                                        }
                                    }
                                    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.surfaceVariant)){
                                        Column(Modifier.padding(12.dp)){
                                            Row(verticalAlignment=Alignment.CenterVertically){
                                                Text(t("Intensity","قوة التأثير"),Modifier.weight(1f),style=MaterialTheme.typography.titleMedium)
                                                Text(strength.toString()+"%",style=MaterialTheme.typography.headlineSmall,color=MaterialTheme.colorScheme.primary)
                                            }
                                            Row(verticalAlignment=Alignment.CenterVertically){
                                                StudioSecondary(onClick={strength=(strength-1).coerceAtLeast(0);compare=false},enabled=!busy&&strength>0,contentPadding=PaddingValues(0.dp),modifier=Modifier.width(44.dp)){Text("−")}
                                                Slider(value=strength.toFloat(),onValueChange={strength=it.roundToInt().coerceIn(0,100);compare=false},valueRange=0f..100f,enabled=!busy,modifier=Modifier.weight(1f).padding(horizontal=8.dp))
                                                StudioSecondary(onClick={strength=(strength+1).coerceAtMost(100);compare=false},enabled=!busy&&strength<100,contentPadding=PaddingValues(0.dp),modifier=Modifier.width(44.dp)){Text("+")}
                                            }
                                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){for(p in listOf(0,25,50,75,100))Text(p.toString()+"%",style=MaterialTheme.typography.labelSmall)}
                                            if(previewFailed)Text(t("Preview unavailable; apply to render full image.","المعاينة غير متاحة؛ طبّق لإجراء التعديل على الصورة."),style=MaterialTheme.typography.bodySmall)
                                            Row(Modifier.fillMaxWidth().padding(top=8.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                                StudioSecondary(onClick={strength=0;compare=false},enabled=!busy&&strength>0,modifier=Modifier.weight(1f)){Text(t("Reset","تصفير"))}
                                                StudioPrimary(onClick={commitPending{}},enabled=!busy&&strength>0,modifier=Modifier.weight(1f)){Text(t("Apply","تطبيق"))}
                                            }
                                        }
                                    }
                                    Text(t("Live preview • 0% original • 100% full effect","معاينة مباشرة • 0% بدون تأثير • 100% أقصى تأثير"),style=MaterialTheme.typography.bodySmall)
}
                                        "crop"->{                                    Text(t("Edit tools","أدوات التعديل"),style=MaterialTheme.typography.titleLarge)
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        StudioSecondary(onClick={apply{ImageEngine.rotate(it)}},enabled=!busy,modifier=Modifier.weight(1f)){Text(t("Rotate","تدوير"))}
                                        StudioSecondary(onClick={apply{ImageEngine.flip(it)}},enabled=!busy,modifier=Modifier.weight(1f)){Text(t("Flip","عكس"))}
                                        StudioSecondary(onClick={apply{ImageEngine.crop(it,1f)}},enabled=!busy,modifier=Modifier.weight(1f)){Text("1:1")}
                                    }
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        StudioSecondary(onClick={apply{ImageEngine.crop(it,9f/16f)}},enabled=!busy,modifier=Modifier.weight(1f)){Text("9:16")}
                                        StudioSecondary(onClick={apply{ImageEngine.crop(it,16f/9f)}},enabled=!busy,modifier=Modifier.weight(1f)){Text("16:9")}
                                    }
                                    StudioSecondary(onClick={margins=listOf(0f,0f,0f,0f);customCrop=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Custom crop","قص مخصص"))}
                                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                        StudioSecondary(onClick={apply{CreativeEngine.circle(it)}},enabled=!busy,modifier=Modifier.weight(1f)){Text(t("Circle crop","قص دائري"))}
                                        StudioSecondary(onClick={apply{ImageEngine.crop(it,4f/5f)}},enabled=!busy,modifier=Modifier.weight(1f)){Text("4:5")}
                                        StudioSecondary(onClick={apply{ImageEngine.crop(it,3f/4f)}},enabled=!busy,modifier=Modifier.weight(1f)){Text("3:4")}
                                    }
                                    Text(t("Fine rotation","ضبط الميل")+" "+angle.toInt()+"°")
                                    Slider(value=angle,onValueChange={angle=it},valueRange=-45f..45f,enabled=!busy)
                                    StudioSecondary(onClick={val a=angle;apply{CreativeEngine.rotate(it,a)};angle=0f},enabled=!busy&&angle!=0f,modifier=Modifier.fillMaxWidth()){Text(t("Apply rotation","تطبيق الميل"))}
                                    StudioSecondary(onClick={apply{CreativeEngine.document(it)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Document cleanup","تحسين المستند"))}
}
                                        "background"->{                                    StudioPrimary(onClick={apply{ImageEngine.cutout(it)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text("✦ "+t("Remove portrait background","إزالة خلفية الأشخاص"))}
                                    Text(t("AI & enhancement","الذكاء الاصطناعي والتحسين"),style=MaterialTheme.typography.titleLarge)
                                    StudioPrimary(onClick={apply{AdvancedEngine.subject(it)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("AI remove background: objects & pets","إزالة خلفية الأشياء والحيوانات AI"))}
                                    Text(t("General AI model may need a first-time download. Processing stays on device.","قد يحتاج النموذج إلى تنزيل أول مرة؛ المعالجة داخل الهاتف."),style=MaterialTheme.typography.bodySmall)
                                    Text(t("Background fill","لون الخلفية"),style=MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                        StudioSecondary(onClick={apply{AdvancedEngine.background(it,android.graphics.Color.WHITE)}},enabled=!busy,modifier=Modifier.weight(1f)){Text(t("White","أبيض"))}
                                        StudioSecondary(onClick={apply{AdvancedEngine.background(it,android.graphics.Color.BLACK)}},enabled=!busy,modifier=Modifier.weight(1f)){Text(t("Black","أسود"))}
                                        StudioSecondary(onClick={apply{AdvancedEngine.background(it,0xFFB4A2FF.toInt())}},enabled=!busy,modifier=Modifier.weight(1f)){Text(t("Purple","بنفسجي"))}
                                    }
}
                                        "retouch"->{                                    Text(t("Local spot retouch (not AI)","إصلاح بقع محلي (بدون AI)"),style=MaterialTheme.typography.titleLarge)
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=retouch,onCheckedChange={retouch=it;mark=false;compare=false},enabled=!busy);Text(t("Tap the image to retouch a small spot","اضغط على الصورة لإصلاح منطقة صغيرة"))}
                                    if(retouch){Slider(value=brush,onValueChange={brush=it},valueRange=0.015f..0.18f,enabled=!busy)}
}
                                        "resize"->{                                    Text(t("Resize (standard interpolation)","تغيير المقاس (تكبير تقليدي)"),style=MaterialTheme.typography.titleMedium)
                                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                                        for(edge in listOf(720,1080,2048)){StudioSecondary(onClick={apply{AdvancedEngine.resize(it,edge)}},enabled=!busy,modifier=Modifier.weight(1f)){Text(edge.toString())}}
                                    }
                                    StudioSecondary(onClick={apply{AdvancedEngine.resize(it,minOf(4096,maxOf(it.width,it.height)*2))}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("2× resize (not AI)","تكبير 2× تقليدي"))}
}
                                        "design"->{                                    OutlinedTextField(value=tx,onValueChange={tx=it.take(120)},label={Text(t("Caption / signature","نص / توقيع"))},modifier=Modifier.fillMaxWidth(),enabled=!busy,singleLine=true)
                                    StudioSecondary(onClick={val text=tx;apply{AdvancedEngine.addText(it,text)}},enabled=!busy&&tx.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text(t("Add text","إضافة النص"))}
                                    Text(t("Image overlay","طبقة صورة إضافية"),style=MaterialTheme.typography.titleLarge)
                                    StudioSecondary(onClick={layerPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Select overlay","اختيار الطبقة"))}
                                    layer?.let{overlay->
                                        Image(overlay.asImageBitmap(),t("Layer preview","معاينة الطبقة"),Modifier.fillMaxWidth().height(100.dp))
                                        Text(t("Opacity","الشفافية"));Slider(value=opacity,onValueChange={opacity=it},valueRange=.05f..1f,enabled=!busy)
                                        Text(t("Size","الحجم"));Slider(value=layerScale,onValueChange={layerScale=it},valueRange=.1f..1f,enabled=!busy)
                                        Text(t("Horizontal position","الموضع الأفقي"));Slider(value=layerX,onValueChange={layerX=it},enabled=!busy)
                                        Text(t("Vertical position","الموضع الرأسي"));Slider(value=layerY,onValueChange={layerY=it},enabled=!busy)
                                        Row{
                                            StudioSecondary(onClick={val o=opacity;val s=layerScale;val x=layerX;val y=layerY;apply{CreativeEngine.overlay(it,overlay,o,s,x,y)};layer=null},enabled=!busy){Text(t("Merge layer","دمج الطبقة"))}
                                            StudioText(onClick={layer=null},enabled=!busy){Text(t("Cancel","إلغاء"))}
                                        }
                                    }
                                    Text(t("Social & product templates","قوالب التواصل والمنتجات"),style=MaterialTheme.typography.titleLarge)
                                    OutlinedTextField(value=templateText,onValueChange={templateText=it.take(90)},label={Text(t("Optional caption","نص اختياري"))},singleLine=true,enabled=!busy)
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=templateDark,onCheckedChange={templateDark=it},enabled=!busy);Text(t("Dark background","خلفية داكنة"))}
                                    for((r,label) in listOf(1f to t("Square product","منتج مربع"),4f/5f to t("Portrait post","منشور طولي"),9f/16f to t("Story","ستوري"),16f/9f to t("Video thumbnail","صورة فيديو مصغرة"))){
                                        StudioSecondary(onClick={val d=templateDark;val caption=templateText;apply{CreativeEngine.template(it,r,d,caption)}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(label)}
                                    }
                                    StudioSecondary(onClick={val b=current?:return@StudioSecondary;busy=true;scope.launch{
                                        try{palette=withContext(Dispatchers.Default){CreativeEngine.palette(b)}}catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Palette failed","فشل استخراج الألوان")}finally{busy=false}
                                    }},enabled=!busy){Text(t("Extract color palette","استخراج لوحة الألوان"))}
                                    for(c in palette){
                                        val hex=String.format("#%06X",c and 0xffffff)
                                        Row(verticalAlignment=Alignment.CenterVertically){
                                            Box(Modifier.size(30.dp).background(Color(c)));Text(hex,Modifier.padding(8.dp))
                                            StudioText(onClick={val cb=getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;cb.setPrimaryClip(android.content.ClipData.newPlainText("HEX",hex))}){Text(t("Copy","نسخ"))}
                                        }
                                    }
}
                                        "ocr"->{                                    StudioSecondary(onClick={
                                        val b=current?:return@StudioSecondary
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
                                        StudioSecondary(onClick={val clipboard=getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;clipboard.setPrimaryClip(android.content.ClipData.newPlainText("OCR",result))},enabled=result.isNotBlank(),modifier=Modifier.fillMaxWidth()){Text(t("Copy text","نسخ النص"))}
                                    }
}
                                        "export"->{                                    Text(t("Export format","صيغة الحفظ"))
                                    Column {
                                        for(f in listOf("PNG","JPEG","WEBP","PDF")){
                                            Row(verticalAlignment=Alignment.CenterVertically){RadioButton(selected=format==f,onClick={format=f;saved=null},enabled=!busy);Text(f)}
                                        }
                                    }
                                    if(format=="JPEG"||format=="WEBP"){Text(t("Quality","الجودة")+" "+quality.toInt()+"%");Slider(value=quality,onValueChange={quality=it;saved=null},valueRange=10f..100f,enabled=!busy)}
                                    StudioPrimary(enabled=!busy && saved==null,onClick={
                                        val b=current?:return@StudioPrimary
                                        busy=true;message=""
                                        scope.launch{
                                            try{saved=withContext(Dispatchers.IO){AdvancedEngine.export(this@MainActivity,b,format,quality.toInt())};message=t("Saved successfully","تم الحفظ بنجاح");sessionExports++}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}
                                            catch(e:Exception){message=t("Save failed.","فشل الحفظ.")}
                                            finally{busy=false}
                                        }
                                    },modifier=Modifier.fillMaxWidth()){Text(t("Save image","حفظ الصورة"))}
                                    saved?.let{ uri -> StudioText(onClick={saved=null},enabled=!busy){Text(t("Save another copy","حفظ نسخة أخرى"))}; StudioSecondary(onClick={
                                        val send=Intent(Intent.ACTION_SEND).apply{type=contentResolver.getType(uri)?:"image/*";putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)}
                                        startActivity(Intent.createChooser(send,null))
                                    },enabled=!busy){Text(t("Share","مشاركة"))} }
                                    OutlinedTextField(value=projectName,onValueChange={projectName=it.take(80)},label={Text(t("Project name","اسم المشروع"))},singleLine=true,enabled=!busy,modifier=Modifier.fillMaxWidth())
                                    StudioSecondary(onClick={
                                        val o=original?:return@StudioSecondary;val e=current?:return@StudioSecondary;val name=projectName
                                        busy=true;scope.launch{
                                            try{withContext(Dispatchers.IO){ProjectStore.save(this@MainActivity,name,o,e)};projects=withContext(Dispatchers.IO){ProjectStore.list(this@MainActivity)};message=t("Project saved","تم حفظ المشروع")}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Project save failed","فشل حفظ المشروع")}finally{busy=false}
                                        }
                                    },enabled=!busy){Text(t("Save editable project","حفظ مشروع قابل للاستكمال"))}
}
                                    }
                                }else{
                                    when(homeGroup){
                                        "video"->{VideoStudio(this@MainActivity,videoSession,ar,billing.premium,busy,{busy=it},{chooseGroup("premium")})}
                                        "premium"->{PremiumScreen(billing,ar)}
                                        "home"->{                                    Text(t("Your creative studio","استوديو الإبداع"),style=MaterialTheme.typography.headlineMedium)
                                    Text(t("Choose a photo or create a video.","اختر صورة أو أنشئ فيديو."))
                                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                        Card(onClick={chooseGroup("video")},modifier=Modifier.weight(1f),enabled=!busy,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){
                                            Column(Modifier.padding(14.dp)){Text("▶",style=MaterialTheme.typography.headlineMedium);Text(t("Video Studio","استوديو الفيديو"),style=MaterialTheme.typography.titleMedium);Text(t("Create • Edit","إنشاء • تعديل"),style=MaterialTheme.typography.bodySmall)}
                                        }
                                        Card(onClick={chooseGroup("premium")},modifier=Modifier.weight(1f),enabled=!busy,colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.tertiaryContainer)){
                                            Column(Modifier.padding(14.dp)){Text("✦",style=MaterialTheme.typography.headlineMedium);Text(if(billing.premium)"PRO ACTIVE" else "Premium",style=MaterialTheme.typography.titleMedium);Text(t("More tools","أدوات إضافية"),style=MaterialTheme.typography.bodySmall)}
                                        }
                                    }
                                    if(current!=null)Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){
                                        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                            current?.let{Image(it.asImageBitmap(),null,Modifier.size(64.dp).clip(RoundedCornerShape(12.dp)),contentScale=ContentScale.Crop)}
                                            Column(Modifier.weight(1f)){Text(t("Current editing session","جلسة التعديل الحالية"),style=MaterialTheme.typography.titleSmall);Text(t("Your changes are saved","تم الاحتفاظ بتعديلاتك"),style=MaterialTheme.typography.bodySmall)}
                                            StudioText(onClick={editorShown=true},enabled=!busy){Text(t("Resume","استكمال"))}
                                        }
                                    }else if(draftExists)StudioSecondary(onClick={busy=true;scope.launch{
                                        try{val d=withContext(Dispatchers.IO){DraftStore.open(this@MainActivity)};startNewSession();original=d.original;current=d.edited;history.clear();history.addAll(d.history);redo=null;saved=null}
                                        catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Recovery failed","تعذر استرداد المسودة")}finally{busy=false}
                                    }},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Resume saved draft","استكمال المسودة المحفوظة"))}
                                    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.primaryContainer)){
                                        Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                                            Text("✦ Photo Studio AI",style=MaterialTheme.typography.titleLarge)
                                            Text(t("Enhance • Edit • Create","تحسين • تعديل • إبداع"))
                                            StudioPrimary(onClick={picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Choose photo","اختيار صورة"))}
                                                                                StudioPrimary(onClick={try{camera.launch(null)}catch(e:Exception){message=t("Camera unavailable","الكاميرا غير متاحة")}},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Quick camera (preview quality)","تصوير سريع (جودة معاينة)"))}

                                        }
                                    }
                                    for((key,label) in homeSections.filter{it.first!="home"}){
                                        StudioSecondary(onClick={chooseGroup(key)},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(StudioVisuals.icon(key),Modifier.padding(end=10.dp),style=MaterialTheme.typography.titleLarge);Text(label,Modifier.weight(1f));Text(if(ar)"‹" else "›")}
                                    }
}
                                        "documents"->{                                    Text(t("Document studio","استوديو المستندات"),style=MaterialTheme.typography.titleLarge)
                                    StudioSecondary(onClick={batchMode="documents";multi.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Select pages (up to 9)","اختيار صفحات (حتى 9)"))}
                                    if(docPages.isNotEmpty()){
                                        for((i,uri) in docPages.withIndex())Row(verticalAlignment=Alignment.CenterVertically){
                                            Text(t("Page ","صفحة ")+(i+1),Modifier.weight(1f))
                                            StudioText(onClick={docPages=docPages.toMutableList().apply{add(i-1,removeAt(i))};pdfUri=null},enabled=!busy&&i>0){Text("↑")}
                                            StudioText(onClick={docPages=docPages.toMutableList().apply{add(i+1,removeAt(i))};pdfUri=null},enabled=!busy&&i<docPages.lastIndex){Text("↓")}
                                            StudioText(onClick={docPages=docPages.filterIndexed{j,_->j!=i};pdfUri=null},enabled=!busy){Text(t("Remove","حذف"))}
                                        }
                                        Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=cleanDoc,onCheckedChange={cleanDoc=it;pdfUri=null},enabled=!busy);Text(t("Grayscale cleanup","تحسين المستند بالرمادي"))}
                                        StudioPrimary(onClick={val pages=docPages;val clean=cleanDoc;busy=true;scope.launch{
                                            try{pdfUri=withContext(Dispatchers.IO){CreativeEngine.pdf(this@MainActivity,pages,clean)};message=t("PDF saved in Downloads","تم حفظ PDF في التنزيلات")}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("PDF failed","فشل حفظ PDF")}finally{busy=false}
                                        }},enabled=!busy&&pdfUri==null){Text(t("Export multi-page PDF","تصدير PDF متعدد الصفحات"))}
                                        pdfUri?.let{uri->StudioText(onClick={startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply{type="application/pdf";putExtra(Intent.EXTRA_STREAM,uri);addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)},null))},enabled=!busy){Text(t("Share PDF","مشاركة PDF"))}}
                                    }
}
                                        "batch"->{                                    Text(t("Create & batch","التجميع والمعالجة الجماعية"),style=MaterialTheme.typography.titleLarge)
                                    for((mode,label) in listOf("collage" to t("Collage (2–9 photos)","تجميع 2–9 صور"),"enhance" to t("Batch enhance","تحسين جماعي"),"cutout" to t("Batch portrait cutout","عزل أشخاص جماعي"),"resize" to t("Batch resize 1080","تغيير المقاسات جماعياً"),"compress" to t("Batch compress JPEG","ضغط الصور جماعياً"))){
                                        StudioSecondary(onClick={batchMode=mode;multi.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(label)}
                                    }
}
                                        "projects"->{                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=autosave,onCheckedChange={autosave=it;prefs.edit().putBoolean("autosave",it).apply()},enabled=!busy);Text(t("Automatic local recovery","حفظ مسودة محلية تلقائياً"))}
                                    if(draftExists)Row{
                                        StudioSecondary(onClick={busy=true;scope.launch{
                                            try{val d=withContext(Dispatchers.IO){DraftStore.open(this@MainActivity)};archiveSuspended();startNewSession();original=d.original;current=d.edited;history.clear();history.addAll(d.history);redo=null;saved=null;compare=false;target=null;layer=null;palette=emptyList()}
                                            catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Recovery failed","تعذر استرداد المسودة")}finally{busy=false}
                                        }},enabled=!busy){Text(t("Resume draft","استكمال المسودة"))}
                                        StudioText(onClick={discard=true},enabled=!busy){Text(t("Delete draft","حذف المسودة"))}
                                    }
                                    Text(t("Saved projects","المشاريع المحفوظة"),style=MaterialTheme.typography.titleLarge)
                                    if(projects.isEmpty())Text(t("No saved projects","لا توجد مشاريع محفوظة"))
                                    for(entry in projects){
                                        Row(verticalAlignment=Alignment.CenterVertically){
                                            Text(entry.name,modifier=Modifier.weight(1f))
                                            StudioText(enabled=!busy,onClick={busy=true;scope.launch{
                                                try{val pair=withContext(Dispatchers.IO){ProjectStore.open(this@MainActivity,entry.id)};archiveSuspended();startNewSession();original=pair.first;current=pair.second;history.clear();redo=null;saved=null;compare=false;target=null}
                                                catch(e:kotlinx.coroutines.CancellationException){throw e}catch(e:Exception){message=t("Cannot open project","تعذر فتح المشروع")}finally{busy=false}
                                            }}){Text(t("Open","فتح"))}
                                            StudioText(onClick={deleteProject=entry},enabled=!busy){Text(t("Delete","حذف"))}
                                        }
                                    }
}
                                        "settings"->{                                    Text(t("Appearance & language","المظهر واللغة"),style=MaterialTheme.typography.titleLarge)
                                    val crash=remember{CrashReport.read(this@MainActivity)}
                                    if(crash.isNotBlank()){
                                        Text(t("Last local error report","آخر تقرير خطأ محلي"),style=MaterialTheme.typography.titleSmall)
                                        StudioSecondary(onClick={val cb=getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager;cb.setPrimaryClip(android.content.ClipData.newPlainText("Photo Studio AI diagnostic",crash));message=t("Diagnostic copied","تم نسخ تقرير الخطأ")},modifier=Modifier.fillMaxWidth()){Text(t("Copy diagnostic report","نسخ تقرير الخطأ"))}
                                    }
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=ar,onCheckedChange={ar=it;prefs.edit().putBoolean("arabic",it).apply()});Text(t("Arabic interface","واجهة عربية"))}
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=dark,onCheckedChange={dark=it;prefs.edit().putBoolean("dark",it).apply()});Text(t("Dark theme","الوضع الداكن"))}
                                    StudioSecondary(onClick={aiSettings=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("AI server","خادم الذكاء الاصطناعي"))}
                                                                        if(BuildConfig.DEBUG&&adsReady&&!billing.premium){
                                        Text(t("Optional test rewards: ","مكافآت تجريبية اختيارية: ")+testRewards)
                                        StudioSecondary(onClick={testAds.reward({testRewards++},{message=t("Test ad not available","الإعلان التجريبي غير متاح")})},enabled=!busy){Text(t("Watch test ad for one demo credit","شاهد إعلاناً تجريبياً للحصول على رصيد تجريبي"))}
                                    }

}
                                    }
                                }
                                if(sectionKey=="ai"){                                Text(t("Advanced AI (optional self-hosted server)","ذكاء اصطناعي متقدم (خادم ذاتي اختياري)"),style=MaterialTheme.typography.titleLarge)
                                StudioSecondary(onClick={aiSettings=true},enabled=!busy,modifier=Modifier.fillMaxWidth()){Text(t("Configure AI server","إعداد خادم AI"))}
                                OutlinedTextField(value=aiPrompt,onValueChange={aiPrompt=it.take(500)},label={Text(t("AI prompt","الأمر النصي"))},enabled=!busy,modifier=Modifier.fillMaxWidth())
                                val configured=endpoint.startsWith("https://")&&token.isNotBlank()
                                if(editing){
                                    Row(verticalAlignment=Alignment.CenterVertically){Switch(checked=mark,onCheckedChange={mark=it;retouch=false;compare=false},enabled=!busy);Text(t("Select removal center in preview","حدد مركز العنصر بالضغط على المعاينة"))}
                                    if(mark)Slider(value=brush,onValueChange={brush=it},valueRange=0.015f..0.18f,enabled=!busy)
                                }
                                for((task,label) in listOf("upscale" to t("Neural upscale","تكبير عصبي AI"),"remove" to t("AI inpainting (selected circle)","إزالة AI للمنطقة الدائرية"),"restore" to t("Generative restoration","ترميم توليدي"),"colorize" to t("Generative colorization","تلوين توليدي"),"edit" to t("Prompt editing","تعديل بالأوامر"),"arabic_ocr" to t("Arabic OCR","استخراج النص العربي"),"generate" to t("Text to image","توليد صورة من نص"))){
                                    StudioSecondary(onClick={pendingTask=task},enabled=!busy&&configured&&(task=="generate"||editing)&&(task!="remove"||target!=null)&&(task !in listOf("generate","edit")||aiPrompt.isNotBlank()),modifier=Modifier.fillMaxWidth()){Text(label)}
                                }
                                if(!configured)Text(t("Advanced tools disabled until a compatible server and token are configured.","الأدوات المتقدمة معطلة لحين إعداد خادم متوافق ومفتاح."))
}
                                if(!editing&&sectionKey=="home"&&BuildConfig.ADS_ENABLED&&adsReady&&!billing.premium)TestBanner()
                                Text("V1.8 • Build 9",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if(batchProgress.isNotEmpty())Text(batchProgress)
                            if(busy)LinearProgressIndicator(Modifier.fillMaxWidth())
                            if(message.isNotEmpty())Text(message,style=MaterialTheme.typography.bodySmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                            if(draftError)Text(t("Draft autosave failed","فشل حفظ المسودة تلقائياً"),style=MaterialTheme.typography.bodySmall)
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
        val ad=remember{AdView(this).apply{setAdSize(AdSize.BANNER);adUnitId=BuildConfig.BANNER_ID;loadAd(AdRequest.Builder().build())}}
        DisposableEffect(ad){onDispose{ad.destroy()}}
        AndroidView(factory={ad},modifier=Modifier.fillMaxWidth().height(50.dp))
    }
}
