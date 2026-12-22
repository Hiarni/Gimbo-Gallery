package de.luma.gallery.model

import android.net.Uri
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29])
class ReviewSeriesTest {
    private var next=1
    private fun media(time:Long,folder:String="Camera",video:Boolean=false,name:String="IMG_$time.jpg")=GalleryMedia("id${next++}",
        Uri.parse("content://media/external/${if(video) "video" else "images"}/media/$next"),name,folder,time,isVideo=video,size=1000,folder=folder)
    private val base=1_700_000_000_000L

    @Test fun threeSecondsExactlyStillBelongToTheSeriesOneMoreSplits() {
        val a=media(base);val b=media(base+3_000);val c=media(base+6_001);val d=media(base+7_000)
        assertEquals(listOf(listOf(c,d),listOf(a,b)),photoSeries(listOf(d,c,b,a)))
    }
    @Test fun otherFoldersVideosSinglePhotosAndScreenshotsDoNotFormSeries() {
        val a=media(base);val other=media(base+1_000,"WhatsApp");val b=media(base+2_000)
        assertEquals(listOf(listOf(a,b)),photoSeries(listOf(a,other,b)))
        val video=media(base+1_000,video=true)
        assertTrue(photoSeries(listOf(a,video,b)).isEmpty())
        assertTrue(photoSeries(listOf(media(base+50_000))).isEmpty())
        assertTrue(photoSeries(listOf(media(base,"Screenshots",name="Screenshot_1.png"),media(base+500,"Screenshots",name="Screenshot_2.png"))).isEmpty())
        assertTrue(photoSeries(listOf(media(0),media(0))).isEmpty())
    }
    @Test fun aSwipeDecidesTheWholeSeriesAndKeepsTheChosenPhoto() {
        assertEquals(listOf(ReviewAction.REMOVE,ReviewAction.KEEP,ReviewAction.REMOVE),seriesDecisions(ReviewAction.REMOVE,3,1))
        assertEquals(List(3) {ReviewAction.KEEP},seriesDecisions(ReviewAction.KEEP,3,2))
        assertEquals(listOf(ReviewAction.FAVORITE,ReviewAction.REMOVE),seriesDecisions(ReviewAction.FAVORITE,2,0))
        assertEquals(listOf(ReviewAction.ARCHIVE,ReviewAction.KEEP),seriesDecisions(ReviewAction.ARCHIVE,2,1))
        assertEquals(List(2) {ReviewAction.SKIP},seriesDecisions(ReviewAction.SKIP,2,0))
        assertEquals(listOf(ReviewAction.REMOVE),seriesDecisions(ReviewAction.REMOVE,1,0))
    }
    @Test fun undoAndProgressWorkPerCard() {
        var session=seriesSession(listOf(listOf("a","b","c"),listOf("d","e")))
        assertEquals(2,session.steps);assertEquals(0,session.step);assertEquals(listOf("a","b","c"),session.currentCard);assertEquals("d",session.nextId)
        session=session.choose(ReviewAction.REMOVE,2)
        assertEquals(1,session.step);assertEquals("d",session.currentId);assertEquals(setOf("a","b"),session.selected(ReviewAction.REMOVE));assertEquals(setOf("c"),session.selected(ReviewAction.KEEP))
        session=session.choose(ReviewAction.KEEP)
        assertTrue(session.finished);assertEquals(2,session.step)
        session=session.undo();assertEquals(listOf("d","e"),session.currentCard);assertEquals(3,session.decisions.size)
        session=session.undo();assertEquals(0,session.decisions.size);assertEquals(session,session.undo())
        assertTrue(runCatching {ReviewSession(listOf("a","b"),listOf(ReviewAction.KEEP),listOf(2))}.isFailure)
    }
    @Test fun sessionsTakeWholeSeriesUpToTheLimitAndDropMissingFiles() {
        val session=seriesSession(listOf(listOf("a","b","c"),listOf("d","e"),listOf("f","g")),limit=5)
        assertEquals(listOf(3,2),session.groups);assertEquals(listOf("a","b","c","d","e"),session.ids)
        assertEquals(listOf("a","b"),seriesSession(listOf(listOf("a","b","c")),limit=2).ids)
        val kept=session.retain(setOf("a","d","e"))
        assertEquals(listOf("a","d","e"),kept.ids);assertEquals(listOf(1,2),kept.groups)
        assertEquals(listOf("a"),ReviewSession(listOf("a","b")).retain(setOf("a")).ids)
    }

    // Android 10, Abbruch mitten im Löschen: Gelöschtes verschwindet aus dem Entwurf, die übrigen Entscheidungen bleiben
    @Test fun deletedFilesLeaveTheDraftButOtherDecisionsStay() {
        val R=ReviewAction.REMOVE;val K=ReviewAction.KEEP
        val single=ReviewSession(listOf("a","b","c","d"),listOf(R,K,R))
        val rest=single.without(setOf("a"))
        assertEquals(listOf("b","c","d"),rest.ids);assertEquals(listOf(K,R),rest.decisions);assertEquals(setOf("c"),rest.selected(R))
        val series=ReviewSession(listOf("a","b","c","d","e"),listOf(K,R,R,R),listOf(2,2,1))
        val left=series.without(setOf("b","c","d"))
        assertEquals(listOf("a","e"),left.ids);assertEquals(listOf(K),left.decisions);assertEquals(listOf(1,1),left.groups);assertEquals(1,left.step)
    }

    @Test fun photosWithoutCaptureTimeNeverFormASeries() {
        // Ohne DATE_TAKEN vergibt Android date_added im Sekundentakt beim Einlesen: das ist keine Serienaufnahme
        val copied=(0 until 50).map {media(base+it*1000L).copy(takenKnown=false)}
        assertTrue(photoSeries(copied).isEmpty())
    }

    @Test fun longChainsAreSplitIntoSeriesOfAtMostThirty() {
        val chain=(0 until 70).map {media(base+it*1000L)}
        val series=photoSeries(chain)
        assertEquals(listOf(30,30,10),series.map {it.size}.sortedDescending())
        assertTrue(series.all {it.size<=SERIES_MAX})
    }
}
