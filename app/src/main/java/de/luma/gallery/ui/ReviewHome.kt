package de.luma.gallery.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import de.luma.gallery.localization.appLocale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import de.luma.gallery.R
import de.luma.gallery.model.*
import java.util.Calendar
import kotlinx.coroutines.launch
import kotlin.math.abs

private class ReviewSource(val title:Int,val icon:ImageVector,val items:List<GalleryMedia>,val storage:Boolean=false) {
    // Speicherbedarf nur bei Quellen, die zum Platzschaffen gedacht sind
    val bytes=if(storage) items.sumOf {it.size.coerceAtLeast(0)} else 0L
}
private class ReviewMonth(val year:Int,val month:Int,val items:List<GalleryMedia>)
private class ReviewPools(val pool:List<GalleryMedia>,val sources:List<ReviewSource>,val albums:List<List<GalleryMedia>>,val series:List<List<GalleryMedia>>,val months:List<ReviewMonth>) {
    val seriesBytes=series.sumOf {card->card.sumOf {it.size.coerceAtLeast(0)}}
}
private sealed interface HomeCell {
    data object Blurry:HomeCell
    data object Series:HomeCell
    data object Months:HomeCell
    class Source(val source:ReviewSource):HomeCell
}

// Pool ist neueste zuerst sortiert, daher reicht ein Durchlauf ohne erneutes Sortieren
private fun reviewMonths(pool:List<GalleryMedia>):List<ReviewMonth> {
    val months=ArrayList<ReviewMonth>();val calendar=Calendar.getInstance()
    var year=-1;var month=-1;var current=ArrayList<GalleryMedia>()
    for(item in pool) {
        if(item.timestamp<=0) continue
        calendar.timeInMillis=item.timestamp
        val y=calendar.get(Calendar.YEAR);val m=calendar.get(Calendar.MONTH)
        if(y!=year || m!=month) {
            if(current.isNotEmpty()) months+=ReviewMonth(year,month,current)
            year=y;month=m;current=ArrayList()
        }
        current+=item
    }
    if(current.isNotEmpty()) months+=ReviewMonth(year,month,current)
    return months
}

private fun reviewPools(media:List<GalleryMedia>):ReviewPools {
    val pool=media.filter(::canManageMedia).sortedByDescending {it.timestamp}
    val today=Calendar.getInstance()
    val day=Calendar.getInstance()
    // ±3 Tage über Monats- und Jahresgrenzen hinweg, nur aus früheren Jahren
    fun sameDay(item:GalleryMedia):Boolean {
        if(item.timestamp<=0 || today.timeInMillis-item.timestamp<=300L*86_400_000) return false
        day.timeInMillis=item.timestamp
        val gap=abs(day.get(Calendar.DAY_OF_YEAR)-today.get(Calendar.DAY_OF_YEAR))
        return day.get(Calendar.YEAR)<today.get(Calendar.YEAR) && minOf(gap,365-gap)<=3
    }
    val sources=listOf(
        ReviewSource(R.string.review_source_newest,LumaIcons.PhotoLibrary,pool),
        ReviewSource(R.string.review_source_screenshots,LumaIcons.Screenshot,pool.filter {it.isScreenshot},true),
        // Screenshots älter als 30 Tage sind meist erledigt
        ReviewSource(R.string.review_source_old_screenshots,LumaIcons.Screenshot,pool.filter {it.isScreenshot && it.timestamp>0 && it.timestamp<System.currentTimeMillis()-30L*86_400_000}.sortedByDescending {it.size},true),
        ReviewSource(R.string.review_source_videos,LumaIcons.PlayArrow,pool.filter {it.isVideo}.sortedByDescending {it.size},true),
        ReviewSource(R.string.review_source_large,LumaIcons.Storage,pool.sortedByDescending {it.size}.take(200),true),
        ReviewSource(R.string.review_source_on_this_day,LumaIcons.History,pool.filter(::sameDay)),
        ReviewSource(R.string.review_source_oldest,LumaIcons.Schedule,pool.reversed()),
        ReviewSource(R.string.review_source_random,LumaIcons.Shuffle,pool.shuffled()),
    ).filter {it.items.isNotEmpty()}
    return ReviewPools(pool,sources,pool.groupBy {it.folder}.values.sortedByDescending {it.size}.take(12),photoSeries(pool),reviewMonths(pool))
}

@Composable
fun ReviewHome(media:List<GalleryMedia>,settings:AppSettings,resume:ReviewSession?,onResume:()->Unit,onStart:(List<GalleryMedia>)->Unit,onSettings:()->Unit,onStartSeries:(List<List<GalleryMedia>>)->Unit) {
    val strings=appStrings()
    // Sortieren und Gruppieren der ganzen Bibliothek läuft im Hintergrund, nicht beim Zeichnen
    val pools by produceState<ReviewPools?>(null,media) {value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {reviewPools(media)}}
    val pool=pools?.pool.orEmpty()
    val sources=pools?.sources.orEmpty()
    val albums=pools?.albums.orEmpty()
    val series=pools?.series.orEmpty()
    val months=pools?.months.orEmpty()
    val cells=remember(pools) {buildList {
        add(HomeCell.Blurry)
        if(series.isNotEmpty()) add(HomeCell.Series)
        if(months.isNotEmpty()) add(HomeCell.Months)
        sources.forEach {add(HomeCell.Source(it))}
    }}
    val context=androidx.compose.ui.platform.LocalContext.current
    val statsVersion by de.luma.gallery.data.ReviewStats.changes.collectAsState()
    val stats by produceState<de.luma.gallery.data.ReviewStatsSummary?>(null,statsVersion) {
        value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {runCatching {de.luma.gallery.data.ReviewStats(context).summary(System.currentTimeMillis())}.getOrNull()}
    }
    var monthsOpen by androidx.compose.runtime.saveable.rememberSaveable {mutableStateOf(false)}
    androidx.activity.compose.BackHandler(monthsOpen) {monthsOpen=false}
    val scope=rememberCoroutineScope()
    // shortcut: Schärfe wird nur für die neuesten 500 Fotos und nur solange diese Seite offen ist gemessen; bei Bedarf als Hintergrundaufgabe wie die Duplikatsuche
    var blurProgress by remember {mutableStateOf<Pair<Int,Int>?>(null)}
    var blurNone by remember {mutableStateOf(false)}
    fun findBlurry() {blurProgress=0 to 0;scope.launch {
        val photos=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {pool.asSequence().filter {!it.isVideo && !it.isScreenshot}.take(500).toList()};blurNone=false
        val blurry=photos.mapIndexedNotNull {index,item->blurProgress=index to photos.size
            de.luma.gallery.data.Sharpness.cachedScore(context,item)?.takeIf {it<de.luma.gallery.data.Sharpness.BLURRY}?.let {item to it}}
        blurProgress=null
        if(blurry.isEmpty()) blurNone=true else onStart(blurry.sortedBy {it.second}.map {it.first})
    }}
    Box(Modifier.fillMaxSize(),contentAlignment=Alignment.TopCenter) {
    if(monthsOpen && months.isNotEmpty()) ReviewMonthList(months,{monthsOpen=false},onStart)
    else LazyVerticalGrid(GridCells.Adaptive(160.dp),Modifier.widthIn(max=1480.dp).fillMaxSize().testTag("review_home"),contentPadding=PaddingValues(16.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        stats?.let {summary->item(key="stats",span={GridItemSpan(maxLineSpan)}) {ReviewStatsCard(summary)}}
        item(span={GridItemSpan(maxLineSpan)}) {ReviewHero(settings,resume,pool.firstOrNull(),onResume) {if(pool.isNotEmpty()) onStart(pool)}}
        item(span={GridItemSpan(maxLineSpan)}) {
            Column(Modifier.padding(top=8.dp,start=4.dp)) {
                Text(strings.getString(R.string.review_home_sources),style=MaterialTheme.typography.titleMedium)
                Text(strings.getString(R.string.review_home_batch,de.luma.gallery.model.MEDIA_ACTION_LIMIT),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        // Zwei Spalten wie Mauerwerk: jede Kachel kommt in die kürzere Spalte, so bleibt neben umbrechenden Texten keine Lücke
        item(key="sources",span={GridItemSpan(maxLineSpan)}) {MasonryCells(cells.size) {index,cell->
            when(val kind=cells[index]) {
                HomeCell.Blurry->SourceTile(LumaIcons.BlurOn,strings.getString(R.string.review_source_blurry),
                    blurProgress?.let {(done,total)->strings.getString(R.string.review_progress,done,total)} ?: strings.getString(if(blurNone) R.string.review_blurry_none else R.string.review_blurry_hint),
                    cell.testTag("review_source_blurry"),blurProgress) {if(blurProgress==null) findBlurry()}
                HomeCell.Series->SourceTile(LumaIcons.Burst,strings.getString(R.string.review_source_series),
                    strings.getQuantityString(R.plurals.review_series_count,series.size,series.size)+" · "+android.text.format.Formatter.formatShortFileSize(context,pools?.seriesBytes ?: 0L),
                    cell.testTag("review_source_series")) {onStartSeries(series)}
                HomeCell.Months->SourceTile(LumaIcons.CalendarMonth,strings.getString(R.string.review_source_months),
                    strings.getQuantityString(R.plurals.review_months_count,months.size,months.size),cell.testTag("review_source_months")) {monthsOpen=true}
                is HomeCell.Source->{val source=kind.source
                    SourceTile(source.icon,strings.getString(source.title),
                        strings.getQuantityString(R.plurals.media_count,source.items.size,source.items.size)+(if(source.bytes>0) " · "+android.text.format.Formatter.formatShortFileSize(context,source.bytes) else ""),
                        cell.testTag("review_source")) {onStart(source.items)}}
            }
        }}
        if(albums.size>1) {
            item(span={GridItemSpan(maxLineSpan)}) {
                Text(strings.getString(R.string.review_home_albums),Modifier.padding(top=8.dp,start=4.dp),style=MaterialTheme.typography.titleMedium)
            }
            items(albums,key={"album:"+it.first().folder}) {items->
                Surface(onClick={onStart(items)},shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer) {
                    Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        AsyncImage(items.first().uri,null,Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)),contentScale=ContentScale.Crop)
                        Column(Modifier.weight(1f)) {
                            Text(items.first().album,style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(strings.getQuantityString(R.plurals.media_count,items.size,items.size),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        item(span={GridItemSpan(maxLineSpan)}) {
            TextButton(onClick=onSettings,Modifier.fillMaxWidth()) {Icon(LumaIcons.Tune,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(strings.getString(R.string.review_home_directions))}
        }
    }
    }
}

@Composable
private fun ReviewHero(settings:AppSettings,resume:ReviewSession?,cover:GalleryMedia?,onResume:()->Unit,onStart:()->Unit) {
    val strings=appStrings()
    val scheme=MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp)).background(Brush.linearGradient(listOf(scheme.primaryContainer,scheme.tertiaryContainer)))) {
        if(cover!=null) AsyncImage(cover.uri,null,Modifier.matchParentSize().clearAndSetSemantics {},contentScale=ContentScale.Crop,alpha=.18f)
        Column(Modifier.padding(24.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(strings.getString(R.string.review_home_title),style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold,color=scheme.onPrimaryContainer)
            Text(strings.getString(R.string.review_home_hint),style=MaterialTheme.typography.bodyMedium,color=scheme.onSurface.copy(alpha=.86f))
            @OptIn(ExperimentalLayoutApi::class)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(6.dp),modifier=Modifier.padding(vertical=4.dp)) {
                listOf(LumaIcons.ArrowBack to settings.reviewLeft,LumaIcons.ArrowUpward to settings.reviewUp,LumaIcons.ArrowForward to settings.reviewRight).forEach {(arrow,action)->
                    Surface(shape=RoundedCornerShape(50),color=scheme.surface.copy(alpha=.7f)) {
                        Row(Modifier.padding(horizontal=10.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                            Icon(arrow,null,Modifier.size(16.dp));Text(strings.getString(action.labelRes),style=MaterialTheme.typography.labelMedium,maxLines=1)
                        }
                    }
                }
            }
            if(resume!=null && !resume.finished) {
                Button(onClick=onResume,modifier=Modifier.fillMaxWidth().testTag("review_resume")) {Text(strings.getString(R.string.review_home_resume,resume.step,resume.steps))}
                OutlinedButton(onClick=onStart,modifier=Modifier.fillMaxWidth()) {Text(strings.getString(R.string.review_home_restart))}
            } else Button(onClick=onStart,modifier=Modifier.fillMaxWidth().testTag("review_start")) {Text(strings.getString(R.string.review_home_start))}
        }
    }
}

@Composable
private fun SourceTile(icon:ImageVector,title:String,subtitle:String,modifier:Modifier,progress:Pair<Int,Int>?=null,onClick:()->Unit) {
    Surface(onClick=onClick,shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=modifier) {
        Row(Modifier.padding(14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Surface(shape=CircleShape,color=MaterialTheme.colorScheme.secondaryContainer) {
                Box(contentAlignment=Alignment.Center) {
                    progress?.let {(done,total)->CircularProgressIndicator(progress={if(total==0) 0f else done.toFloat()/total},modifier=Modifier.size(42.dp),strokeWidth=3.dp)}
                    Icon(icon,null,Modifier.padding(10.dp).size(22.dp),tint=MaterialTheme.colorScheme.onSecondaryContainer)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(title,style=MaterialTheme.typography.titleSmall,maxLines=2,overflow=TextOverflow.Ellipsis)
                Text(subtitle,style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// Dezente Bilanz oben; erscheint erst nach dem ersten bestätigten Aussortieren
@Composable
private fun ReviewStatsCard(stats:de.luma.gallery.data.ReviewStatsSummary) {
    val strings=appStrings()
    val context=androidx.compose.ui.platform.LocalContext.current
    fun size(bytes:Long)=android.text.format.Formatter.formatShortFileSize(context,bytes)
    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainerLow,modifier=Modifier.fillMaxWidth().testTag("review_stats")) {
        Row(Modifier.padding(horizontal=16.dp,vertical=12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Icon(LumaIcons.CleanUp,null,Modifier.size(22.dp),tint=MaterialTheme.colorScheme.primary)
            Column(Modifier.weight(1f).semantics(mergeDescendants=true) {}) {
                Text(strings.getQuantityString(R.plurals.review_stats_month,stats.month.count,size(stats.month.bytes),stats.month.count),style=MaterialTheme.typography.titleSmall)
                if(stats.total!=stats.month) Text(strings.getQuantityString(R.plurals.review_stats_total,stats.total.count,size(stats.total.bytes),stats.total.count),
                    style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// Monate neueste zuerst, nach Jahr gruppiert; Antippen startet einen Stapel nur mit diesem Monat
@Composable
private fun ReviewMonthList(months:List<ReviewMonth>,onBack:()->Unit,onStart:(List<GalleryMedia>)->Unit) {
    val strings=appStrings()
    val locale=strings.appLocale
    val names=remember(locale) {
        val format=java.text.SimpleDateFormat("LLLL",locale);val calendar=Calendar.getInstance()
        Array(12) {month->calendar.clear();calendar.set(2000,month,1);format.format(calendar.time).replaceFirstChar {it.titlecase(locale)}}
    }
    val years=remember(months) {months.groupBy {it.year}.toList()}
    LazyVerticalGrid(GridCells.Adaptive(160.dp),Modifier.widthIn(max=1480.dp).fillMaxSize().testTag("review_months"),contentPadding=PaddingValues(16.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item(key="header",span={GridItemSpan(maxLineSpan)}) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                LabeledIconButton(LumaIcons.ArrowBack,strings.getString(R.string.back),onBack)
                Text(strings.getString(R.string.review_source_months),style=MaterialTheme.typography.titleLarge,modifier=Modifier.semantics {heading()})
            }
        }
        years.forEach {(year,entries)->
            item(key="year:$year",span={GridItemSpan(maxLineSpan)}) {
                Text(year.toString(),Modifier.padding(top=8.dp,start=4.dp).semantics {heading()},style=MaterialTheme.typography.titleMedium)
            }
            items(entries,key={"month:${it.year}-${it.month}"}) {entry->
                Surface(onClick={onStart(entry.items)},shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer,modifier=Modifier.testTag("review_month")) {
                    Row(Modifier.padding(8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        AsyncImage(entry.items.first().uri,null,Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)),contentScale=ContentScale.Crop)
                        Column(Modifier.weight(1f)) {
                            Text(names[entry.month],style=MaterialTheme.typography.titleSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                            Text(strings.getQuantityString(R.plurals.media_count,entry.items.size,entry.items.size),style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

// Mauerwerk: Spaltenzahl wie im Raster (mindestens 160 dp je Spalte), jede Kachel in die gerade kürzeste Spalte
@Composable
private fun MasonryCells(count:Int,minWidth:androidx.compose.ui.unit.Dp=160.dp,gap:androidx.compose.ui.unit.Dp=12.dp,cell:@Composable (Int,Modifier)->Unit) {
    androidx.compose.ui.layout.Layout({repeat(count) {cell(it,Modifier)}}) {measurables,constraints->
        val space=gap.roundToPx()
        val columns=((constraints.maxWidth+space)/(minWidth.roundToPx()+space)).coerceAtLeast(1)
        val width=(constraints.maxWidth-space*(columns-1))/columns
        val heights=IntArray(columns)
        val placed=measurables.map {m->
            val p=m.measure(androidx.compose.ui.unit.Constraints.fixedWidth(width))
            val column=heights.indices.minBy {heights[it]}
            val y=heights[column];heights[column]+=p.height+space
            Triple(p,column*(width+space),y)
        }
        layout(constraints.maxWidth,(heights.max()-space).coerceAtLeast(0)) {placed.forEach {(p,x,y)->p.place(x,y)}}
    }
}
