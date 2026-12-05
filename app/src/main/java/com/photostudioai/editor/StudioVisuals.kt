package com.photostudioai.editor

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

object StudioVisuals {
    fun icon(key:String):String=when(key){
        "home"->"⌂";"video"->"▶";"premium"->"✦";"adjust"->"☀";"crop"->"⌗";"background"->"◩";"retouch"->"◇";"resize"->"↔";"design"->"▱";"ocr"->"≡";"ai"->"✦";"export"->"⇩";"documents"->"▤";"batch"->"▦";"projects"->"▣";"settings"->"⚙";else->"·"
    }
}

@Composable
fun StudioPrimary(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,contentPadding:PaddingValues=PaddingValues(horizontal=14.dp,vertical=10.dp),content:@Composable RowScope.()->Unit){
    Button(onClick=onClick,modifier=modifier.heightIn(min=48.dp),enabled=enabled,shape=RoundedCornerShape(14.dp),contentPadding=contentPadding,colors=ButtonDefaults.buttonColors(containerColor=MaterialTheme.colorScheme.primary,contentColor=MaterialTheme.colorScheme.onPrimary),content=content)
}
@Composable
fun StudioSecondary(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,contentPadding:PaddingValues=PaddingValues(horizontal=12.dp,vertical=10.dp),content:@Composable RowScope.()->Unit){
    OutlinedButton(onClick=onClick,modifier=modifier.heightIn(min=48.dp),enabled=enabled,shape=RoundedCornerShape(12.dp),contentPadding=contentPadding,border=BorderStroke(1.dp,if(enabled)MaterialTheme.colorScheme.outlineVariant else MaterialTheme.colorScheme.outlineVariant.copy(alpha=.45f)),colors=ButtonDefaults.outlinedButtonColors(containerColor=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.45f),contentColor=MaterialTheme.colorScheme.onSurface,disabledContainerColor=MaterialTheme.colorScheme.surfaceVariant.copy(alpha=.16f)),content=content)
}
@Composable
fun StudioText(onClick:()->Unit,modifier:Modifier=Modifier,enabled:Boolean=true,contentPadding:PaddingValues=PaddingValues(horizontal=10.dp,vertical=8.dp),content:@Composable RowScope.()->Unit){
    TextButton(onClick=onClick,modifier=modifier.heightIn(min=48.dp),enabled=enabled,shape=RoundedCornerShape(12.dp),contentPadding=contentPadding,content=content)
}
