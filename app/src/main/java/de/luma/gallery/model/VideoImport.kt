package de.luma.gallery.model

/** Ein Einlesevorgang des Videoeditors: läuft noch, oder fertig mit dem Schritt fürs Rezept, einem Ersatzclip zur Rückfrage oder einem Fehler. */
internal data class VideoImport(val token: String, val running: Boolean = true, val apply: ((VideoRecipe) -> VideoRecipe)? = null,
    val replacement: VideoClip? = null, val error: String? = null, val uris: List<android.net.Uri> = emptyList())
