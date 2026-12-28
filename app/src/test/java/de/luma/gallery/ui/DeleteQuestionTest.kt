package de.luma.gallery.ui

import de.luma.gallery.model.MediaAction
import de.luma.gallery.model.PendingMediaAction
import org.junit.Assert.*
import org.junit.Test

class DeleteQuestionTest {
    private fun silent(action: MediaAction, origin: ActionOrigin, systemAsks: Boolean, asked: Boolean = false) =
        startsWithoutQuestion(MediaRequest(PendingMediaAction(action, emptyList()), origin, asked = asked), systemAsks)

    // Mit „Medien verwalten“ schweigt Android: ohne eigene Frage landete jeder Fehltipp sofort im Papierkorb
    @Test fun nothingIsDeletedWithoutAnyQuestion() {
        ActionOrigin.entries.filter { it != ActionOrigin.FOLDER }.forEach { origin ->
            assertFalse("$origin", silent(MediaAction.TRASH, origin, systemAsks = false))
        }
        ActionOrigin.entries.forEach { origin -> listOf(true, false).forEach { assertFalse("$origin", silent(MediaAction.DELETE, origin, it, asked = true)) } }
    }

    @Test fun nobodyIsAskedTwice() {
        assertTrue("Android fragt selbst", silent(MediaAction.TRASH, ActionOrigin.PLAIN, systemAsks = true))
        assertTrue("eigenes Blatt kam schon", silent(MediaAction.TRASH, ActionOrigin.PLAIN, systemAsks = false, asked = true))
        assertTrue("Ordnerblatt kam schon", silent(MediaAction.TRASH, ActionOrigin.FOLDER, systemAsks = false))
        listOf(true, false).forEach { assertTrue("Rückgängig", silent(MediaAction.RESTORE, ActionOrigin.UNDO_REVIEW, it)); assertTrue(silent(MediaAction.RESTORE, ActionOrigin.PLAIN, it)) }
    }
}
