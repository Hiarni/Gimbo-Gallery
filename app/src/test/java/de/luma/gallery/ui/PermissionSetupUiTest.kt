package de.luma.gallery.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import de.luma.gallery.model.AppSettings
import org.junit.*
import org.junit.Assert.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "de")
class PermissionSetupUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun listsMissingPermissionsAndLaterMarksSetupAsDone() {
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        assertFalse(PermissionSetup.done(context))
        var closed = false
        compose.setContent { LumaTheme(AppSettings()) { PermissionSetupDialog(onChanged = {}, onClose = { closed = true }) } }
        compose.onNodeWithText("Fotos und Videos").assertExists()
        compose.onNodeWithText("Medien ohne Rückfrage verwalten").assertExists()
        compose.onNodeWithText("Alle erlauben").assertIsEnabled()
        compose.onNodeWithText("Später").performClick()
        assertTrue(closed)
        assertTrue(PermissionSetup.done(context))
        assertTrue(PermissionSetup.missingRuntime(context).isNotEmpty())
    }

    // Erster Start über „Öffnen mit“, Bearbeiten oder Teilen: die Abfrage darf die Anfrage der anderen App nicht verdecken
    @Test fun onlyANormalStartShowsTheSetup() {
        assertTrue(PermissionSetup.showOnStart(false, false, android.content.Intent.ACTION_MAIN))
        assertTrue(PermissionSetup.showOnStart(false, false, null))
        listOf(android.content.Intent.ACTION_VIEW, android.content.Intent.ACTION_EDIT, android.content.Intent.ACTION_SEND).forEach {
            assertFalse(it, PermissionSetup.showOnStart(false, false, it))
        }
        assertFalse(PermissionSetup.showOnStart(true, false, null))
        assertFalse(PermissionSetup.showOnStart(false, true, null))
    }
}
