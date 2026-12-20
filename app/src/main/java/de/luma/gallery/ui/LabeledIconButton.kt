package de.luma.gallery.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LabeledIconButton(icon:ImageVector,label:String,onClick:()->Unit,enabled:Boolean=true,active:Boolean=false,dot:Color?=null) {
    TooltipBox(positionProvider=TooltipDefaults.rememberPlainTooltipPositionProvider(),tooltip={PlainTooltip {Text(label)}},state=rememberTooltipState()) {
        FilledTonalIconButton(onClick=onClick,enabled=enabled,colors=IconButtonDefaults.filledTonalIconButtonColors(containerColor=if(active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,contentColor=if(active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)) {
            if(dot==null) Icon(icon,label,Modifier.size(22.dp))
            else Box(Modifier.size(24.dp)) {
                Icon(icon,label,Modifier.size(22.dp).align(Alignment.Center))
                AttentionDot(dot,Modifier.align(Alignment.TopEnd).offset(x=2.dp,y=(-2).dp),MaterialTheme.colorScheme.surfaceContainerLow,10.dp)
            }
        }
    }
}

/** Kleiner Punkt mit Rand: Akzentfarbe für ein Update, Fehlerfarbe für ein Problem. */
@Composable
internal fun AttentionDot(color:Color,modifier:Modifier,ring:Color,size:Dp=12.dp) {
    Box(modifier.size(size).background(ring,CircleShape).padding(2.dp).background(color,CircleShape))
}
