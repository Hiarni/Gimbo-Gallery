package de.luma.gallery.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaActionDecisionTest {
    @Test fun cancelledSystemDialogNeverCountsAsSuccess() {
        assertFalse(mediaActionSucceeded(confirmed = false, lastSucceeded = true, pendingKnown = true, running = true))
        assertFalse(mediaActionSucceeded(confirmed = false, lastSucceeded = false, pendingKnown = false, running = true))
    }

    @Test fun confirmedCountsOnlyWhenTheActionSucceeded() {
        assertTrue(mediaActionSucceeded(confirmed = true, lastSucceeded = true, pendingKnown = true, running = true))
        assertFalse(mediaActionSucceeded(confirmed = true, lastSucceeded = false, pendingKnown = true, running = true))
    }

    @Test fun afterProcessDeathTheConfirmedRunningActionCounts() {
        assertTrue(mediaActionSucceeded(confirmed = true, lastSucceeded = false, pendingKnown = false, running = true))
        assertFalse(mediaActionSucceeded(confirmed = true, lastSucceeded = false, pendingKnown = false, running = false))
    }
}
