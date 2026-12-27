package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.R
import de.luma.gallery.model.*

// Eingebaute Kacheln: Text, Icon und eigene Farbe, damit man sie auf einen Blick unterscheidet
internal val shortcutInfo:Map<String,Triple<Int,ImageVector,Long>> get()=mapOf(
    "favorites" to Triple(R.string.favorites,LumaIcons.Favorite,0xFFE85D8A),
    "review" to Triple(R.string.review_tab,LumaIcons.Review,0xFF7C6CF0),
    "vault" to Triple(R.string.vault_title,LumaIcons.Lock,0xFF4F86D9),
    "trash" to Triple(R.string.trash,LumaIcons.DeleteOutline,0xFFE0625A),
    "archive" to Triple(R.string.library_archive,LumaIcons.Archive,0xFFCF9A2E),
    "screenshots" to Triple(R.string.screenshots,LumaIcons.Screenshot,0xFF2FA39B),
    "creative" to Triple(R.string.creative_short,LumaIcons.Collage,0xFF9B6BD8),
    "duplicates" to Triple(R.string.duplicates_short,LumaIcons.Duplicates,0xFFE0853A),
)

// Der Tresor zeigt bewusst keine Anzahl: gesperrt soll er nicht verraten, ob und wie viel darin liegt
internal fun shortcutCounts(media:List<GalleryMedia>,archived:Set<String>,favorites:Set<String>,trashed:Int,duplicates:DuplicateReport?):Map<String,Int> {
    val present=if(duplicates==null) emptySet() else media.mapTo(HashSet()) {it.id}
    return mapOf("favorites" to media.count {it.id in favorites && it.id !in archived},"archive" to media.count {it.id in archived},"trash" to trashed,
        // Überzählige Dateien: je Gruppe bleibt eine, inzwischen Gelöschtes zählt nicht mit
        "duplicates" to (duplicates?.groups?.sumOf {group->(group.files.count {it.media.id in present}-1).coerceAtLeast(0)} ?: 0))
}

@Composable
internal fun CountBadge(count:Int) = Badge(containerColor=MaterialTheme.colorScheme.surfaceContainerHighest,contentColor=MaterialTheme.colorScheme.onSurface) {Text(if(count>999) "999+" else count.toString())}

@Composable
internal fun ShortcutTile(label:String,icon:ImageVector?,hue:Long?,cover:GalleryMedia?,count:Int?,modifier:Modifier=Modifier,progress:Float?=null,revision:Long=0) {
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)) {
        BadgedBox(badge={if(count!=null && count>0) CountBadge(count)}) {
            val tint=hue?.let {Color(readableAccent(it.toInt(),MaterialTheme.colorScheme.surface.toArgb()))} ?: MaterialTheme.colorScheme.primary
            // Laufende Hintergrundaufgabe (z. B. Duplikatsuche) als Ring um die Kachel
            Box(contentAlignment=Alignment.Center) {
            if(progress!=null) CircularProgressIndicator(progress={progress},Modifier.size(68.dp),color=tint,strokeWidth=3.dp,trackColor=tint.copy(alpha=.15f))
            Surface(shape=RoundedCornerShape(20.dp),color=hue?.let {Color(it).copy(alpha=.16f)} ?: MaterialTheme.colorScheme.surfaceContainerHigh) {
                Box(Modifier.size(58.dp),contentAlignment=Alignment.Center) {
                    if(cover!=null) AsyncImage(albumThumbnailRequest(cover,revision),null,Modifier.fillMaxSize().clip(RoundedCornerShape(20.dp)),contentScale=ContentScale.Crop)
                    else if(icon!=null) Icon(icon,null,Modifier.size(26.dp),tint=tint)
                }
            }
            }
        }
        // Ein Wort bricht nie mitten durch, es wird kleiner; Albumnamen mit mehreren Wörtern dürfen zwei Zeilen nehmen
        if(' ' !in label.trim()) FitText(label,MaterialTheme.typography.labelMedium,Modifier.padding(horizontal=4.dp),textAlign=androidx.compose.ui.text.style.TextAlign.Center)
        else Text(label,style=MaterialTheme.typography.labelMedium,maxLines=2,overflow=TextOverflow.Ellipsis,textAlign=androidx.compose.ui.text.style.TextAlign.Center)
    }
}


// Ein- und Ausblenden sowie Reihenfolge; eigene Alben lassen sich wie die eingebauten Kacheln anheften
@Composable
fun ShortcutEditor(keys:List<String>,albums:List<VirtualAlbum>,onChange:(List<String>)->Unit) {
    val strings=appStrings()
    // Kacheln gelöschter Alben fallen weg, sonst tauschten Hoch/Runter mit unsichtbaren Einträgen
    val shown=keys.filter {it in shortcutInfo || albums.isEmpty() || albums.any {a->"album:${a.id}"==it}}
    val all=shown+shortcutInfo.keys.filter {it !in shown}+albums.map {"album:${it.id}"}.filter {it !in shown}
    // Solange die Alben laden, bleiben ihre Kacheln gespeichert, aber unsichtbar: Hoch/Runter tauscht nur mit sichtbaren Nachbarn
    val rendered=shown.filter {it in shortcutInfo || albums.any {a->"album:${a.id}"==it}}
    fun move(key:String,by:Int) {val other=rendered[rendered.indexOf(key)+by]
        onChange(shown.toMutableList().apply {val i=indexOf(key);val j=indexOf(other);this[i]=other;this[j]=key})}
    Column(verticalArrangement=Arrangement.spacedBy(2.dp)) {
        all.forEach {key->
            val info=shortcutInfo[key]
            val album=if(key.startsWith("album:")) albums.find {it.id==key.removePrefix("album:")} else null
            if(info==null && album==null) return@forEach
            val visible=key in shown;val index=rendered.indexOf(key)
            Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically) {
                Surface(shape=RoundedCornerShape(12.dp),color=info?.let {Color(it.third).copy(alpha=.16f)} ?: MaterialTheme.colorScheme.secondaryContainer) {
                    Icon(info?.second ?: LumaIcons.FolderOpen,null,Modifier.padding(8.dp).size(20.dp),tint=info?.let {Color(it.third)} ?: MaterialTheme.colorScheme.onSecondaryContainer)
                }
                val name=info?.let {strings.getString(it.first)} ?: album!!.name
                Text(name,Modifier.weight(1f).padding(horizontal=12.dp),maxLines=1,overflow=TextOverflow.Ellipsis)
                if(visible) {
                    IconButton(onClick={move(key,-1)},enabled=index>0) {Icon(LumaIcons.ArrowUpward,strings.getString(R.string.move_up)+": "+name)}
                    IconButton(onClick={move(key,1)},enabled=index<rendered.lastIndex) {Icon(LumaIcons.ArrowDownward,strings.getString(R.string.move_down)+": "+name)}
                }
                Switch(visible,{onChange(if(it) shown+key else shown-key)},modifier=Modifier.padding(start=4.dp).semantics {contentDescription=name})
            }
        }
        TextButton(onClick={onChange(DEFAULT_SHORTCUTS)},enabled=keys!=DEFAULT_SHORTCUTS) {Text(strings.getString(R.string.shortcuts_reset))}
    }
}

