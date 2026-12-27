package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.luma.gallery.R

// Seiten: Fotos 0 (Videos als Filter auf 1), Alben 3, Aussortieren 5, Suche 4
private val navDestinations get()=listOf(Triple(0,R.string.photos,LumaIcons.PhotoLibrary),Triple(3,R.string.albums,LumaIcons.FolderOpen),Triple(5,R.string.review_tab,LumaIcons.Review),Triple(4,R.string.search,LumaIcons.Search))

@Composable
internal fun GalleryNavigation(page:Int,labels:Boolean=true,onNavigate:(Int)->Unit) {
    val strings=appStrings()
    val enlarged=LocalDensity.current.fontScale>1.35f
    Surface(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal=12.dp,vertical=6.dp),shape=RoundedCornerShape(26.dp),color=MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().selectableGroup(),verticalAlignment=Alignment.CenterVertically) {
            navDestinations.forEach {(index,resource,icon)->
                val label=strings.getString(resource)
                val selected=page==index || index==0 && page==1
                Column(Modifier.weight(1f).heightIn(min=if(labels) 60.dp else 52.dp).clip(RoundedCornerShape(24.dp)).selectable(selected=selected,role=Role.Tab,onClick={onNavigate(index)}).semantics {contentDescription=label}.padding(horizontal=2.dp,vertical=if(labels) 7.dp else 10.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(2.dp,Alignment.CenterVertically)) {
                    Surface(shape=RoundedCornerShape(50),color=if(selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent) {
                        Box(Modifier.size(width=56.dp,height=30.dp),contentAlignment=Alignment.Center) {Icon(icon,null,Modifier.size(23.dp),tint=if(selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)}
                    }
                    if(labels && (!enlarged || selected)) FitText(label,MaterialTheme.typography.labelMedium.copy(color=if(selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant),
                        Modifier.fillMaxWidth(),textAlign=TextAlign.Center)
                }
            }
        }
    }
}

@Composable
internal fun GalleryRail(page:Int,bottom:Dp,onNavigate:(Int)->Unit) {
    val strings=appStrings()
    NavigationRail(Modifier.fillMaxHeight(),containerColor=MaterialTheme.colorScheme.surfaceContainer,windowInsets=WindowInsets.safeDrawing.only(WindowInsetsSides.Top+WindowInsetsSides.Start).add(WindowInsets(bottom=bottom))) {
        Spacer(Modifier.weight(1f))
        navDestinations.forEach {(index,resource,icon)->
            NavigationRailItem(selected=page==index || index==0 && page==1,onClick={onNavigate(index)},icon={Icon(icon,null)},label={Text(strings.getString(resource))},
                // Seitlicher Abstand: die Leiste ist so breit wie ihr längstes Wort, das sonst am Rand klebt
                modifier=Modifier.padding(vertical=6.dp,horizontal=8.dp))
        }
        Spacer(Modifier.weight(1f))
    }
}
