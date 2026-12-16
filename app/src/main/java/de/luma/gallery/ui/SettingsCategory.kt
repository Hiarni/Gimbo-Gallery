package de.luma.gallery.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import de.luma.gallery.R

// Aufklappbare Gruppe: farbiges Symbol, Titel und eine Zeile Beschreibung, Inhalt erst beim Öffnen
@Composable
fun SettingsCategory(title:String,initiallyOpen:Boolean=false,icon:ImageVector?=null,hue:Long?=null,summary:String?=null,content:@Composable ()->Unit) {
    var open by rememberSaveable(title) {mutableStateOf(initiallyOpen)}
    val strings=appStrings()
    val rotation by animateFloatAsState(if(open) 180f else 0f,label="settingsSection")
    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.fillMaxWidth()) {
        Column(Modifier.animateContentSize().padding(horizontal=16.dp,vertical=12.dp)) {
            Row(Modifier.fillMaxWidth().heightIn(min=52.dp).semantics(mergeDescendants=true) {stateDescription=strings.getString(if(open) R.string.section_expanded else R.string.section_collapsed)}
                .clickable(role=Role.Button) {open=!open},verticalAlignment=Alignment.CenterVertically) {
                if(icon!=null) {
                    val tint=hue?.let {Color(readableAccent(it.toInt(),MaterialTheme.colorScheme.surfaceContainer.toArgb()))} ?: MaterialTheme.colorScheme.primary
                    Surface(shape=RoundedCornerShape(14.dp),color=hue?.let {Color(it).copy(alpha=.18f)} ?: MaterialTheme.colorScheme.secondaryContainer) {
                        Icon(icon,null,Modifier.padding(9.dp).size(22.dp),tint=tint)
                    }
                    Spacer(Modifier.width(14.dp))
                }
                Column(Modifier.weight(1f)) {
                    Text(title,style=MaterialTheme.typography.titleMedium)
                    if(summary!=null) Text(summary,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis)
                }
                Icon(LumaIcons.ChevronDown,null,Modifier.size(22.dp).graphicsLayer {rotationZ=rotation},tint=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(open) Column(Modifier.padding(top=12.dp,bottom=4.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {content()}
        }
    }
}
