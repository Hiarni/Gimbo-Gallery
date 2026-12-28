package de.luma.gallery.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import de.luma.gallery.R
import de.luma.gallery.localization.messageError
import java.io.IOException
import java.io.InputStream

internal object OriginalStreams {
    fun eligible(uri:Uri)=uri.authority==MediaStore.AUTHORITY && uri.pathSegments.getOrNull(1) in setOf("images","video")
    fun located(context:Context)=ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_MEDIA_LOCATION)==PackageManager.PERMISSION_GRANTED
    fun open(context:Context,uri:Uri,strict:Boolean=false,@androidx.annotation.StringRes denied:Int=R.string.move_location_required):InputStream {
        val resolver=context.contentResolver
        val granted=located(context)
        // Ohne Freigabe liefert MediaStore die Datei ohne Standort; wo das Original danach verschwindet, wäre er verloren
        if(strict && eligible(uri) && !granted) messageError(denied)
        if(eligible(uri) && granted) {
            try {resolver.openInputStream(MediaStore.setRequireOriginal(uri))?.let {return it}} catch(_:SecurityException) {} catch(_:UnsupportedOperationException) {}
            // Freigabe erteilt, aber das Original nicht lesbar: kein Hinweis auf die Freigabe, sondern ein normaler Lesefehler
            if(strict) throw IOException()
        }
        return resolver.openInputStream(uri) ?: throw IOException()
    }
}
