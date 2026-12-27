package de.luma.gallery.data

import android.app.Application
import android.util.AtomicFile
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],application=Application::class)
class ReviewStatsTest {
    @get:Rule val folder=TemporaryFolder()
    private val utc=TimeZone.getTimeZone("UTC")
    private fun stats(file:File=File(folder.root,"stats.json"))=ReviewStats(AtomicFile(file),utc)
    // 30.11.2026 23:59:59 und 1.12.2026 00:00:00 UTC
    private val lastOfNovember=1_796_083_199_000L
    private val firstOfDecember=1_796_083_200_000L

    @Test fun nothingIsShownBeforeTheFirstConfirmedRound() {
        assertNull(stats().summary(firstOfDecember))
        stats().record(firstOfDecember,500,0)
        assertNull(stats().summary(firstOfDecember))
    }
    @Test fun roundsAddUpPerMonthAndInTotalAcrossAMonthChange() {
        assertEquals("2026-11",ReviewStats.monthKey(lastOfNovember,utc));assertEquals("2026-12",ReviewStats.monthKey(firstOfDecember,utc))
        stats().record(lastOfNovember,1_000,2)
        stats().record(firstOfDecember,300,1)
        stats().record(firstOfDecember+60_000,700,4)
        val reopened=stats()
        assertEquals(ReviewTally(1_000,2),reopened.months()["2026-11"])
        assertEquals(ReviewStatsSummary(ReviewTally(1_000,5),ReviewTally(2_000,7)),reopened.summary(firstOfDecember))
        // Neuer Monat ohne Aussortieren: Monat leer, Gesamtsumme bleibt
        assertEquals(ReviewStatsSummary(ReviewTally(),ReviewTally(2_000,7)),reopened.summary(firstOfDecember+40L*86_400_000))
    }
    @Test fun undoTakesTheRoundBackAndNeverGoesBelowZero() {
        stats().record(firstOfDecember,300,1);stats().record(firstOfDecember,700,4)
        stats().record(firstOfDecember,-700,-4)
        assertEquals(ReviewTally(300,1),stats().months()["2026-12"])
        stats().record(firstOfDecember,-900,-9)
        assertNull(stats().summary(firstOfDecember))
    }
    @Test fun aDamagedFileCountsAsEmptyAndIsReplacedOnTheNextRound() {
        val file=File(folder.root,"broken.json").apply {writeText("{nope")}
        assertTrue(stats(file).months().isEmpty())
        stats(file).record(firstOfDecember,100,1)
        assertEquals(ReviewTally(100,1),stats(file).months()["2026-12"])
    }
}
