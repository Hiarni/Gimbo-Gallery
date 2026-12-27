package de.luma.gallery.ui

import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp

/** Kurze Beschriftung in einer Zeile: bei großer Schrift kleiner statt mitten im Wort umbrechen oder abschneiden. */
@Composable
internal fun FitText(text: String, style: TextStyle, modifier: Modifier = Modifier, textAlign: TextAlign = TextAlign.Start) {
    val sized = style.copy(color = style.color.takeOrElse { LocalContentColor.current }, textAlign = textAlign, letterSpacing = if (style.letterSpacing.value > 0) 0.sp else style.letterSpacing)
    BasicText(text, modifier, sized, maxLines = 1,
        autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = style.fontSize, stepSize = .5.sp))
}
