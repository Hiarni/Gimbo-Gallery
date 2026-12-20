package de.luma.gallery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test fun comparesVersions() {
        assertTrue(Updater.newer("0.97 Beta", "1.0.0"))
        assertTrue(Updater.newer("1.0.0", "1.0.1"))
        assertTrue(Updater.newer("1.9.0", "1.10.0"))
        assertFalse(Updater.newer("1.0.0", "1.0.0"))
        assertFalse(Updater.newer("1.2.0", "1.1.9"))
        assertFalse(Updater.newer("1.0.0", "v1.0"))
    }

    @Test fun readsHiddenNotes() {
        val body = "* Sichtbar\n<!--\n- Neue Leiste · New bar\n- Update-Funktion · Update check\n-->"
        assertEquals(listOf("Neue Leiste", "Update-Funktion"), Updater.notes(body, german = true))
        assertEquals(listOf("New bar", "Update check"), Updater.notes(body, german = false))
    }

    @Test fun readsChangelogPointsAndFixes() {
        val md = "# Changelog\n\n## 2.25.0\n- **Neu**: Titelbild\n\n| Bereich | Was |\n|:--|:--|\n| <picture><img src=\"x\"></picture> | Fehler eins |\n\n## 2.1.1\n- Alt\n"
        val log = Changelog.parse(md)
        assertEquals(listOf("2.25.0", "2.1.1"), log.map { it.version })
        assertEquals(listOf("Neu: Titelbild"), log[0].points)
        assertEquals(listOf("Fehler eins"), log[0].fixes)
        assertTrue(log[1].fixes.isEmpty())
    }

    @Test fun linksChangelogInAppLanguage() {
        assertEquals("https://github.com/Hiarni/Gimbo-Gallery/blob/main/CHANGELOG.md", de.luma.gallery.ui.changelogUrl(german = true))
        assertEquals("https://github.com/Hiarni/Gimbo-Gallery/blob/main/CHANGELOG.en.md", de.luma.gallery.ui.changelogUrl(german = false))
    }

    @Test fun acceptsOnlySameAppWithHigherVersionCode() {
        val own = "dev.hiarni.gimbo.gallery"
        assertFalse("fremdes Paket", Updater.acceptable("com.example.other", 9999, own, 2310))
        assertFalse("keine lesbare APK", Updater.acceptable(null, 9999, own, 2310))
        assertFalse("gleiche Version", Updater.acceptable(own, 2310, own, 2310))
        assertFalse("ältere Version", Updater.acceptable(own, 2300, own, 2310))
        assertTrue(Updater.acceptable(own, 2320, own, 2310))
    }
}
