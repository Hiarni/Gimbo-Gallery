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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.luma.gallery.R

// Aufklappbare Gruppe: farbiges Symbol, Titel, eine Zeile Beschreibung und optional ein Hinweis-Abzeichen; Inhalt erst beim Öffnen
@Composable
fun SettingsCategory(title:String,open:Boolean,onToggle:()->Unit,icon:ImageVector?=null,summary:String?=null,badge:String?=null,content:@Composable ()->Unit) {
    val strings=appStrings()
    val rotation by animateFloatAsState(if(open) 180f else 0f,label="settingsSection")
    Surface(shape=RoundedCornerShape(20.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.animateContentSize()) {
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).semantics(mergeDescendants=true) {stateDescription=strings.getString(if(open) R.string.section_expanded else R.string.section_collapsed)}
                .clickable(role=Role.Button,onClick=onToggle).heightIn(min=56.dp).padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
                if(icon!=null) {
                    val tint=MaterialTheme.colorScheme.onSecondaryContainer
                    Surface(shape=RoundedCornerShape(12.dp),color=MaterialTheme.colorScheme.secondaryContainer) {
                        Icon(icon,null,Modifier.padding(8.dp).size(20.dp),tint=tint)
                    }
                    Spacer(Modifier.width(12.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
                    if(summary!=null) Text(summary,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                if(badge!=null) Text(badge,Modifier.padding(start=8.dp).background(MaterialTheme.colorScheme.primary,RoundedCornerShape(99.dp)).padding(horizontal=10.dp,vertical=3.dp),
                    style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onPrimary,maxLines=1)
                Icon(LumaIcons.ChevronDown,null,Modifier.padding(start=6.dp).size(22.dp).graphicsLayer {rotationZ=rotation},tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(open) Column(Modifier.padding(start=16.dp,end=16.dp,top=2.dp,bottom=14.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {content()}
        }
    }
}
