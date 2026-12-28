@file:OptIn(ExperimentalTestApi::class, ExperimentalCoroutinesApi::class)
package de.luma.gallery.ui

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher

// Alle Oberflächentests nehmen diese Regeln: ohne eigenen Dispatcher geht es nach withContext(IO) auf dem Hintergrund-Thread weiter,
// Ergebnisse kämen mitten ins Layout („performMeasureAndLayout called during measure layout“). Auf solche Ergebnisse mit waitUntil warten
fun composeRule() = createComposeRule(mainThreadDispatcher())
fun activityRule() = createAndroidComposeRule<ComponentActivity>(mainThreadDispatcher())

// Eingereihte Arbeit (etwa Scrollen) liefe sonst erst mit dem nächsten Bild, und performScrollToNode wartet endlos: bei jedem Leerlauf abarbeiten
private fun mainThreadDispatcher() = StandardTestDispatcher().also { Looper.getMainLooper().queue.addIdleHandler { it.scheduler.runCurrent(); true } }

/** Klickbare Zeile, deren Aktion so heißt (Ansage der Bedienungshilfen). */
fun hasClickLabel(label: String) = androidx.compose.ui.test.SemanticsMatcher("Aktion $label") { it.config.getOrElseNullable(androidx.compose.ui.semantics.SemanticsActions.OnClick) { null }?.label == label }
