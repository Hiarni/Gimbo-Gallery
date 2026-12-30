package de.luma.gallery.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import de.luma.gallery.model.AppSettings
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],qualifiers="de-w360dp-h740dp")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FastScrollerUiTest {
    @get:Rule val compose=activityRule()
    private fun list(heights:List<Int>) = compose.setContent {LumaTheme(AppSettings()) {
        val list=rememberLazyListState()
        Box(Modifier.fillMaxWidth().height(600.dp)) {
            LazyColumn(Modifier.fillMaxSize().testTag("list"),list) {items(heights) {Spacer(Modifier.fillMaxWidth().height(it.dp))}}
            FastScroller(list,Modifier.align(Alignment.TopEnd),always=true)
        }
    }}
    // Oben sind 3 von 10 Einträgen zu sehen, unten 4: der Griff darf beim Ziehen nicht verschwinden
    @Test fun theHandleStaysWhileTheNumberOfVisibleRowsChanges() {
        list(List(5) {200}+List(5) {150})
        for(index in 0..9) {compose.onNodeWithTag("list").performScrollToIndex(index);compose.onNodeWithTag("fast_scroller").assertExists()}
    }
    @Test fun aShortListHasNoHandle() {list(List(8) {200});compose.onNodeWithTag("fast_scroller").assertDoesNotExist()}
}
