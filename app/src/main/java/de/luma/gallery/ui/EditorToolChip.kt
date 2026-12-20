package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*

internal fun photoToolIcon(page:PhotoToolPage):ImageVector=when(page) {
    PhotoToolPage.LIGHT->LumaIcons.Sun;PhotoToolPage.COLOR,PhotoToolPage.HSL->LumaIcons.Palette
    PhotoToolPage.CURVES->LumaIcons.Curve;PhotoToolPage.CROP->LumaIcons.Crop;PhotoToolPage.TEXT->LumaIcons.Text
    PhotoToolPage.MARKUP->LumaIcons.Brush;PhotoToolPage.FILTERS->LumaIcons.AutoAwesome
    PhotoToolPage.LAYERS->LumaIcons.Layers;PhotoToolPage.MASKS->LumaIcons.Mask;else->LumaIcons.Tune
}

@Composable
fun EditorToolChip(page:PhotoToolPage,selected:Boolean,onClick:()->Unit) =
    EditorToolChip(photoToolIcon(page),appStrings().getString(page.labelRes),selected,onClick)

@Composable
fun EditorToolChip(icon:ImageVector,label:String,selected:Boolean,onClick:()->Unit) {
    Surface(shape=RoundedCornerShape(16.dp),color=if(selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        contentColor=if(selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant) {
        Column(horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(4.dp,Alignment.CenterVertically),modifier=Modifier.widthIn(min=64.dp).heightIn(min=56.dp).semantics(mergeDescendants=true) {}.selectable(selected=selected,role=Role.Tab,onClick=onClick).padding(horizontal=10.dp,vertical=6.dp)) {
            Icon(icon,null,Modifier.size(22.dp))
            Text(label,style=MaterialTheme.typography.labelMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
}

// Werkzeugleiste unten im Bedienfeld: dort, wo der Daumen ohnehin liegt
@Composable
internal fun <T> EditorToolStrip(items:List<T>,selected:T,description:String,icon:(T)->ImageVector,label:@Composable (T)->String,onSelect:(T)->Unit) {
    val state=rememberLazyListState()
    LaunchedEffect(Unit) {items.indexOf(selected).takeIf {it>0}?.let {state.scrollToItem(it)}}
    Column(Modifier.fillMaxWidth()) {
        HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.5f))
        LazyRow(Modifier.fillMaxWidth().fadingEdges(state.canScrollBackward,state.canScrollForward).selectableGroup().semantics {contentDescription=description},
            state=state,contentPadding=PaddingValues(horizontal=8.dp,vertical=6.dp),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            itemsIndexed(items) {_,item->EditorToolChip(icon(item),label(item),item==selected) {onSelect(item)}}
        }
    }
}
