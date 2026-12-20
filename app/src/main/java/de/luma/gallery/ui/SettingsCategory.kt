package de.luma.gallery.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.luma.gallery.R

// Inhalt wird erst beim Aufklappen aufgebaut
@Composable
fun SettingsCategory(title:String,open:Boolean,onToggle:()->Unit,icon:ImageVector?=null,summary:String?=null,badge:String?=null,
    attention:androidx.compose.ui.graphics.Color?=null,problem:String?=null,content:@Composable ()->Unit) {
    val strings=appStrings()
    val rotation by animateFloatAsState(if(open) 180f else 0f,label="settingsSection")
    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.animateContentSize()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).semantics(mergeDescendants=true) {stateDescription=strings.getString(if(open) R.string.section_expanded else R.string.section_collapsed)}
                .clickable(role=Role.Button,onClick=onToggle).padding(horizontal=16.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(16.dp)) {
                if(icon!=null) Box(Modifier.size(40.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest,RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
                    Icon(icon,null,Modifier.size(22.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                    if(attention!=null) AttentionDot(attention,Modifier.align(Alignment.TopEnd).offset(x=3.dp,y=(-3).dp),MaterialTheme.colorScheme.surfaceContainer)
                }
                Column(Modifier.weight(1f)) {
                    Text(title,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                    (problem ?: summary)?.let {Text(it,style=MaterialTheme.typography.bodySmall,color=if(problem!=null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)}
                }
                if(badge!=null) Text(badge,Modifier.background(MaterialTheme.colorScheme.tertiary.copy(alpha=.15f),RoundedCornerShape(99.dp)).padding(horizontal=10.dp,vertical=4.dp),
                    style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.tertiary,maxLines=1)
                Icon(LumaIcons.ChevronDown,null,Modifier.size(18.dp).graphicsLayer {rotationZ=rotation},tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(open) Column(Modifier.fillMaxWidth().padding(start=18.dp,end=18.dp,bottom=18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
                content()
            }
        }
    }
}

/** Zwischenüberschrift in einer Einstellungsgruppe, in Großbuchstaben wie im Gimbo Kalender. */
@Composable
internal fun SettingsLabel(text:String) {
    val locale=androidx.compose.ui.platform.LocalConfiguration.current.locales[0]
    Text(text.uppercase(locale),Modifier.padding(top=4.dp),fontSize=11.sp,letterSpacing=2.sp,color=MaterialTheme.colorScheme.onSurfaceVariant)
}
