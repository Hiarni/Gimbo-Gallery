package de.luma.gallery.ui

import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.*
import de.luma.gallery.data.DocumentToolsTest
import de.luma.gallery.model.AppSettings
import org.junit.*
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[29],qualifiers="de-w360dp-h740dp")
class FileToolsUiTest {
    @get:Rule val compose=activityRule()
    private fun waitFor(text:String)=compose.waitUntil(10_000) {shadowOf(android.os.Looper.getMainLooper()).idle();compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()}
    // Der geöffnete Ordner ließ sich nicht lesen: „Neuer Ordner“ darf nicht unter dem Namen des vorigen Ordners im neuen anlegen
    @Test fun anUnreadableFolderOffersNoCreationUnderThePreviousName() {
        val app=RuntimeEnvironment.getApplication();val provider=DocumentToolsTest.TestProvider()
        provider.attachInfo(app,android.content.pm.ProviderInfo().apply {authority="luma.test.docs";exported=true;grantUriPermissions=true;readPermission=android.Manifest.permission.MANAGE_DOCUMENTS;writePermission=android.Manifest.permission.MANAGE_DOCUMENTS})
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("luma.test.docs",provider)
        provider.addFolder("locked","root","Gesperrt")
        val registry=object:androidx.activity.result.ActivityResultRegistry() {
            override fun <I,O> onLaunch(requestCode:Int,contract:androidx.activity.result.contract.ActivityResultContract<I,O>,input:I,options:androidx.core.app.ActivityOptionsCompat?) {
                dispatchResult(requestCode,android.app.Activity.RESULT_OK,android.content.Intent().setData(android.provider.DocumentsContract.buildTreeDocumentUri("luma.test.docs","root"))
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
            }
        }
        val owner=object:androidx.activity.result.ActivityResultRegistryOwner {override val activityResultRegistry=registry}
        try {
            compose.setContent {CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {LumaTheme(AppSettings()) {FileToolsScreen({},{})}}}
            compose.onNodeWithText("Ordner wählen").performClick();waitFor("Gesperrt")
            compose.onNodeWithText("Root").assertExists();compose.onNodeWithText("Neuer Ordner").assertIsEnabled()
            provider.unreadable+="locked"
            compose.onNodeWithText("Gesperrt",useUnmergedTree=true).performClick()
            compose.waitUntil(10_000) {shadowOf(android.os.Looper.getMainLooper()).idle();compose.onAllNodesWithText("Gesperrt").fetchSemanticsNodes().isEmpty() && compose.onAllNodes(isEnabled() and hasText("Ordner wählen")).fetchSemanticsNodes().isNotEmpty()}
            compose.onNodeWithText("Neuer Ordner").assertIsNotEnabled();compose.onNodeWithText("Root").assertDoesNotExist()
        } finally {provider.folder.deleteRecursively()}
    }
    // Cloud-Ordner lädt noch: keine Meldung „leer“, und was nachkommt, erscheint von selbst
    @Test fun aFolderStillLoadingCompletesByItself() {
        val app=RuntimeEnvironment.getApplication();val provider=DocumentToolsTest.TestProvider()
        provider.attachInfo(app,android.content.pm.ProviderInfo().apply {authority="luma.test.docs";exported=true;grantUriPermissions=true;readPermission=android.Manifest.permission.MANAGE_DOCUMENTS;writePermission=android.Manifest.permission.MANAGE_DOCUMENTS})
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("luma.test.docs",provider)
        provider.records.remove("source");provider.records.remove("target");provider.loading=1000
        val registry=object:androidx.activity.result.ActivityResultRegistry() {
            override fun <I,O> onLaunch(requestCode:Int,contract:androidx.activity.result.contract.ActivityResultContract<I,O>,input:I,options:androidx.core.app.ActivityOptionsCompat?) {
                dispatchResult(requestCode,android.app.Activity.RESULT_OK,android.content.Intent().setData(android.provider.DocumentsContract.buildTreeDocumentUri("luma.test.docs","root"))
                    .addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION))
            }
        }
        val owner=object:androidx.activity.result.ActivityResultRegistryOwner {override val activityResultRegistry=registry}
        try {
            compose.setContent {CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {LumaTheme(AppSettings()) {FileToolsScreen({},{})}}}
            compose.onNodeWithText("Ordner wählen").performClick();waitFor("Root")
            compose.onNodeWithText("Dieser Ordner ist leer").assertDoesNotExist()
            provider.addFolder("late","root","Nachzügler");provider.loading=0
            waitFor("Nachzügler")
        } finally {provider.folder.deleteRecursively()}
    }
    // Drehen in der Zielauswahl: das Ergebnis kommt vor dem ersten Einlesen, die Liste ist nach dem Abbrechen trotzdem da
    @Test fun theFolderIsStillListedAfterRotatingInTheTargetPicker() {
        val app=RuntimeEnvironment.getApplication();val provider=DocumentToolsTest.TestProvider()
        provider.attachInfo(app,android.content.pm.ProviderInfo().apply {authority="luma.test.docs";exported=true;grantUriPermissions=true;readPermission=android.Manifest.permission.MANAGE_DOCUMENTS;writePermission=android.Manifest.permission.MANAGE_DOCUMENTS})
        org.robolectric.shadows.ShadowContentResolver.registerProviderInternal("luma.test.docs",provider)
        provider.addFolder("inner","root","Unterordner")
        val result=android.content.Intent().setData(android.provider.DocumentsContract.buildTreeDocumentUri("luma.test.docs","root")).addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
        var hold=false;var held:Int?=null
        val registry=object:androidx.activity.result.ActivityResultRegistry() {
            override fun <I,O> onLaunch(requestCode:Int,contract:androidx.activity.result.contract.ActivityResultContract<I,O>,input:I,options:androidx.core.app.ActivityOptionsCompat?) {
                if(hold) held=requestCode else dispatchResult(requestCode,android.app.Activity.RESULT_OK,result)
            }
        }
        val owner=object:androidx.activity.result.ActivityResultRegistryOwner {override val activityResultRegistry=registry}
        val restore=androidx.compose.ui.test.junit4.StateRestorationTester(compose)
        try {
            restore.setContent {
                androidx.compose.runtime.remember {held?.let {registry.dispatchResult(it,android.app.Activity.RESULT_OK,result)}}
                CompositionLocalProvider(LocalActivityResultRegistryOwner provides owner) {LumaTheme(AppSettings()) {FileToolsScreen({},{})}}
            }
            compose.onNodeWithText("Ordner wählen").performClick();waitFor("Unterordner")
            compose.runOnIdle {hold=true}
            compose.onNode(hasContentDescription("Unterordner",substring=true) and hasClickAction()).performClick()
            compose.onNodeWithText("Kopieren",substring=true).performClick();compose.runOnIdle {Assert.assertNotNull(held)}
            restore.emulateSavedInstanceStateRestore();waitFor("Abbrechen")
            compose.onNodeWithText("Abbrechen").performClick();waitFor("Unterordner")
        } finally {provider.folder.deleteRecursively()}
    }
}
