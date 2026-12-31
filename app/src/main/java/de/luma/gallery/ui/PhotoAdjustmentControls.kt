package de.luma.gallery.ui

import de.luma.gallery.R
import de.luma.gallery.localization.appLocale
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import de.luma.gallery.model.PhotoCurves
import de.luma.gallery.model.PhotoHsl
import de.luma.gallery.model.PhotoRecipe
import kotlin.math.roundToInt

enum class PhotoToolPage(val labelRes: Int) {
    LIGHT(R.string.light), COLOR(R.string.color), CURVES(R.string.curves), HSL(R.string.hsl), MASKS(R.string.masks), DETAILS(R.string.details), CROP(R.string.crop), TEXT(R.string.text), MARKUP(R.string.markup), LAYERS(R.string.layers), FILTERS(R.string.filters)
}

/** Werkzeuge unter „Anpassen“: entweder ein einzelner Regler oder ([limits] ist null) eine eigene Seite. */
internal enum class AdjustTool(val page: PhotoToolPage, val label: Int, val title: Int, val icon: ImageVector, val limits: ClosedFloatingPointRange<Float>? = null,
    val get: (PhotoRecipe) -> Float = { 0f }, val set: (PhotoRecipe, Float) -> PhotoRecipe = { recipe, _ -> recipe }) {
    EXPOSURE(PhotoToolPage.LIGHT, R.string.tool_exposure, R.string.exposure, LumaIcons.Exposure, -2f..2f, { it.exposure }, { r, v -> r.copy(exposure = v) }),
    BRIGHTNESS(PhotoToolPage.LIGHT, R.string.brightness, R.string.brightness, LumaIcons.Sun, -.5f.. .5f, { it.brightness }, { r, v -> r.copy(brightness = v) }),
    CONTRAST(PhotoToolPage.LIGHT, R.string.contrast, R.string.contrast, LumaIcons.Contrast, .5f..1.8f, { it.contrast }, { r, v -> r.copy(contrast = v) }),
    HIGHLIGHTS(PhotoToolPage.LIGHT, R.string.highlights, R.string.highlights, LumaIcons.Highlights, -1f..1f, { it.highlights }, { r, v -> r.copy(highlights = v) }),
    SHADOWS(PhotoToolPage.LIGHT, R.string.shadows, R.string.shadows, LumaIcons.Shadows, -1f..1f, { it.shadows }, { r, v -> r.copy(shadows = v) }),
    SATURATION(PhotoToolPage.COLOR, R.string.saturation, R.string.saturation, LumaIcons.Saturation, 0f..2f, { it.saturation }, { r, v -> r.copy(saturation = v) }),
    WARMTH(PhotoToolPage.COLOR, R.string.tool_warmth, R.string.temperature, LumaIcons.Warmth, -1f..1f, { it.temperature }, { r, v -> r.copy(temperature = v) }),
    TINT(PhotoToolPage.COLOR, R.string.tool_tint, R.string.tint, LumaIcons.Tint, -1f..1f, { it.tint }, { r, v -> r.copy(tint = v) }),
    SHARPNESS(PhotoToolPage.DETAILS, R.string.sharpness, R.string.sharpness, LumaIcons.Sharpness, 0f..1f, { it.sharpness }, { r, v -> r.copy(sharpness = v) }),
    CURVES(PhotoToolPage.CURVES, R.string.curves, R.string.curves, LumaIcons.Curve),
    HSL(PhotoToolPage.HSL, R.string.tool_hsl, R.string.hsl, LumaIcons.Palette),
    MASKS(PhotoToolPage.MASKS, R.string.tool_masks, R.string.masks, LumaIcons.Mask);

    fun changed(recipe: PhotoRecipe) = when (this) {
        CURVES -> recipe.curves != PhotoCurves()
        HSL -> recipe.hsl != PhotoHsl()
        MASKS -> recipe.masks.isNotEmpty()
        else -> get(recipe) != sliderNeutral(limits!!)
    }
}

/** Der eine Regler des gewählten Werkzeugs. */
@Composable
internal fun PhotoAdjustmentControls(tool: AdjustTool, recipe: PhotoRecipe, onChange: (PhotoRecipe) -> Unit, onFinish: () -> Unit, onReset: (PhotoRecipe) -> Unit) {
    val limits = tool.limits ?: return
    SingleSlider(appStrings().getString(tool.title), tool.get(recipe), limits, { onChange(tool.set(recipe, it)) }, onFinish, percent = tool != AdjustTool.EXPOSURE,
        onReset = { onReset(tool.set(recipe, sliderNeutral(limits))) })
    if (tool == AdjustTool.SHARPNESS) Text(appStrings().getString(R.string.sharpness_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
@OptIn(ExperimentalMaterial3Api::class)
internal fun EditorSlider(label: String, value: Float, limits: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onFinish: () -> Unit, neutral: Float = sliderNeutral(limits), whole: Boolean = false) =
    SliderBody(label, value, limits, onChange, onFinish, neutral, whole, false, null)

/** Allein stehender Regler: Wert in der Mitte darüber, rastet am Nullpunkt ein, Pfeil zum Zurücksetzen. [percent] zählt vom Nullpunkt aus in Hundertsteln. */
@Composable
internal fun SingleSlider(label: String, value: Float, limits: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onFinish: () -> Unit,
    percent: Boolean = true, neutral: Float = sliderNeutral(limits), onReset: () -> Unit) = SliderBody(label, value, limits, onChange, onFinish, neutral, false, percent, onReset)

@Composable
@OptIn(ExperimentalMaterial3Api::class)
private fun SliderBody(label: String, value: Float, limits: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit, onFinish: () -> Unit, neutral: Float, whole: Boolean, percent: Boolean, onReset: (() -> Unit)?) {
    val strings = appStrings()
    val tick = rememberTick()
    // Nach einem Zuschnitt dürfen Ebenen über den üblichen Bereich hinausgehen: der Regler wächst mit, statt den Wert beim ersten Antippen abzuschneiden.
    // Nur wachsen, nie schrumpfen, damit der Daumen beim Ziehen nicht springt
    val reach = remember(limits) { arrayOf(limits) }
    if (value.isFinite() && value !in reach[0]) reach[0] = minOf(reach[0].start, value)..maxOf(reach[0].endInclusive, value)
    val range = reach[0]
    // Ganze Zahlen (Tage, Stunden) ohne Nachkommastellen
    fun shown(raw:Float)=if(percent) (raw-neutral)*100 else raw
    fun exact()=if(whole) "${value.toInt()}" else if(percent) "${shown(value).roundToInt()}" else "%.3f".format(java.util.Locale.ROOT,value)
    var editing by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(false) }
    var number by androidx.compose.runtime.saveable.rememberSaveable(value) { mutableStateOf(exact()) }
    val parsed=number.replace(',', '.').toFloatOrNull()?.takeIf {it.isFinite()}?.let {if(percent) it/100+neutral else it}?.takeIf {it in range}
    Surface(shape=RoundedCornerShape(16.dp),color=androidx.compose.ui.graphics.Color.Transparent,modifier=Modifier.fillMaxWidth().padding(vertical=4.dp)) {
        Column(Modifier.padding(horizontal=12.dp,vertical=4.dp)) {
            val pill:@Composable ()->Unit={
                Surface(onClick={number=exact();editing=true},shape=RoundedCornerShape(50),color=MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier=Modifier.heightIn(min=48.dp).semantics {contentDescription=strings.getString(R.string.slider_precision,label)}) {
                    Box(Modifier.padding(horizontal=12.dp,vertical=8.dp),contentAlignment=androidx.compose.ui.Alignment.Center) {
                        Text(if(whole) "${value.toInt()}" else if(percent) shown(value).roundToInt().let {if(it>0 && range.start<neutral) "+$it" else "$it"} else "%.2f".format(strings.appLocale,value),
                            style=if(onReset!=null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if(onReset==null) Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                Text(label,Modifier.weight(1f),style=MaterialTheme.typography.labelLarge)
                pill()
            } else Box(Modifier.fillMaxWidth(),contentAlignment=androidx.compose.ui.Alignment.Center) {
                pill()
                if(value!=neutral) IconButton(onReset,Modifier.align(androidx.compose.ui.Alignment.CenterEnd)) {Icon(LumaIcons.Refresh,strings.getString(R.string.reset_tool,label),tint=MaterialTheme.colorScheme.onSurfaceVariant)}
            }
            val active=MaterialTheme.colorScheme.primary
            val inactive=MaterialTheme.colorScheme.surfaceContainerHighest
            val mark=MaterialTheme.colorScheme.onSurfaceVariant
            val finish by rememberUpdatedState(onFinish);val change by rememberUpdatedState(onChange)
            Slider(value,{
                // Nahe am Nullpunkt einrasten: sonst trifft man „unverändert“ mit dem Finger kaum
                val target=if(onReset!=null && kotlin.math.abs(it-neutral)<(range.endInclusive-range.start)*.015f) neutral else it
                if(onReset!=null && target==neutral && value!=neutral) tick()
                change(target)
            },valueRange=range,onValueChangeFinished={finish()},
                modifier=Modifier.heightIn(min=48.dp).semantics {contentDescription=label},
                track={
                    // Füllung vom Nullpunkt aus, damit „0“ nicht wie „halb voll“ aussieht
                    val span=range.endInclusive-range.start
                    val from=((neutral-range.start)/span).coerceIn(0f,1f);val to=((value-range.start)/span).coerceIn(0f,1f)
                    androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(6.dp)) {
                        val corner=androidx.compose.ui.geometry.CornerRadius(size.height/2)
                        drawRoundRect(inactive,cornerRadius=corner)
                        drawRoundRect(active,topLeft=androidx.compose.ui.geometry.Offset(minOf(from,to)*size.width,0f),size=androidx.compose.ui.geometry.Size(kotlin.math.abs(to-from)*size.width,size.height),cornerRadius=corner)
                        if(from>0f) drawCircle(mark,radius=size.height*.45f,center=androidx.compose.ui.geometry.Offset(from*size.width,size.height/2))
                    }
                })
        }
    }
    if(editing) CompactDialog(label,{editing=false},actions={
        TextButton(onClick={editing=false}) {Text(strings.getString(R.string.cancel))}
        TextButton(onClick={parsed?.let {onChange(it);onFinish()};editing=false},enabled=parsed!=null) {Text(strings.getString(R.string.apply))}
    }) {
        OutlinedTextField(number,{number=it},singleLine=true,isError=parsed==null,
            keyboardOptions=androidx.compose.foundation.text.KeyboardOptions(keyboardType=androidx.compose.ui.text.input.KeyboardType.Decimal),
            supportingText={Text(if(whole || percent) "${shown(range.start).roundToInt()} … ${shown(range.endInclusive).roundToInt()}" else "${range.start} … ${range.endInclusive}")},
            trailingIcon={if(shown(range.start)<0) TextButton(onClick={number=if(number.startsWith("-")) number.drop(1) else "-$number"}) {Text("±")}})
    }
}

// Neutraler Wert eines Reglers: 0 bei Bereichen um null, 1 bei Faktoren wie Kontrast oder Sättigung, sonst der Anfang
internal fun sliderNeutral(range: ClosedFloatingPointRange<Float>): Float = when {
    range.start < 0f && range.endInclusive > 0f -> 0f
    range.start >= 0f && range.start < 1f && range.endInclusive > 1f && range.endInclusive <= 2f -> 1f
    else -> range.start
}
