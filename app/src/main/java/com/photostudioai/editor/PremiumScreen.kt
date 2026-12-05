package com.photostudioai.editor
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable fun PremiumScreen(b:PremiumBilling,ar:Boolean){
    fun t(e:String,a:String)=if(ar)a else e
    Card(Modifier.fillMaxWidth(),colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.tertiaryContainer)){
        Column(Modifier.padding(20.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Text("✦ Photo Studio PRO",style=MaterialTheme.typography.headlineSmall)
            Text(if(b.premium)t("Subscription active","الاشتراك نشط")else t("Unlock advanced tools","افتح الأدوات المتقدمة"))
            for(item in listOf(t("No ads","بدون إعلانات"),t("1080p video","فيديو 1080p"),t("Replace audio","استبدال الصوت"),t("More than 5 photos in videos","أكثر من 5 صور في الفيديو")))Text("✓ "+item)
        }
    }
    if(!b.premium){
        if(b.plans.isEmpty())Text(t("Plans not available yet. Activate products in Play Console and install from a Play test track.","الخطط غير متاحة بعد. يلزم تفعيل المنتجات وتثبيت إصدار اختبار من Google Play."))
        for(plan in b.plans)Card(Modifier.fillMaxWidth()){
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                Text(if(plan.period=="P1Y")t("Annual","سنوي")else if(plan.period=="P1M")t("Monthly","شهري")else plan.period,style=MaterialTheme.typography.titleLarge)
                Text(plan.price,style=MaterialTheme.typography.titleMedium)
                Text(t("Auto-renews unless canceled in Google Play. Review final checkout terms.","يتجدد تلقائياً ما لم تلغه من Google Play. راجع شروط الدفع النهائية."),style=MaterialTheme.typography.bodySmall)
                StudioPrimary(onClick={b.buy(plan)},enabled=b.ready,modifier=Modifier.fillMaxWidth()){Text(t("Subscribe with Google Play","اشترك عبر Google Play"))}
            }
        }
    }
    StudioSecondary(onClick={b.connect()},modifier=Modifier.fillMaxWidth()){Text(t("Restore / refresh purchases","استعادة / تحديث المشتريات"))}
    if(b.status=="pending")Text(t("Payment pending","الدفع قيد الانتظار"))
    Text(t("Basic tools remain free.","الأدوات الأساسية تظل مجانية."),style=MaterialTheme.typography.bodySmall)
}
