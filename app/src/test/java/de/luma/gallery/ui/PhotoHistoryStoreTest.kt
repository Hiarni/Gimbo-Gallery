package de.luma.gallery.ui

import de.luma.gallery.model.History
import de.luma.gallery.model.PhotoRecipe
import org.junit.Assert.*
import org.junit.Test

class PhotoHistoryStoreTest {
    @Test fun undoStepsSurviveRecreationOnlyForTheSameSessionAndState() {
        val history = History(present = PhotoRecipe()).commit(PhotoRecipe(saturation = .5f)).commit(PhotoRecipe(saturation = .7f))
        PhotoHistoryStore.save("session", history)
        assertEquals(history, PhotoHistoryStore.restore("session", PhotoRecipe(saturation = .7f)))
        assertEquals(History(present = PhotoRecipe(saturation = .7f)), PhotoHistoryStore.restore("other", PhotoRecipe(saturation = .7f)))
        assertEquals(History(present = PhotoRecipe()), PhotoHistoryStore.restore("session", PhotoRecipe()))
    }
}
