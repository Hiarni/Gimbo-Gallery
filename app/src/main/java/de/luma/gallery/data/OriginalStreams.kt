package de.luma.gallery.data

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import java.io.IOException
import java.io.InputStream

internal object OriginalStreams {
    fun eligible(uri:Uri)=uri.authority==MediaStore.AUTHORITY && uri.pathSegments.getOrNull(1) in setOf("images","video")
    fun open(context:Context,uri:Uri):InputStream {
        val resolver=context.contentResolver
        if(eligible(uri) && ContextCompat.checkSelfPermission(context,Manifest.permission.ACCESS_MEDIA_LOCATION)==PackageManager.PERMISSION_GRANTED)
            try {resolver.openInputStream(MediaStore.setRequireOriginal(uri))?.let {return it}} catch(_:SecurityException) {} catch(_:UnsupportedOperationException) {}
        return resolver.openInputStream(uri) ?: throw IOException()
    }
}
