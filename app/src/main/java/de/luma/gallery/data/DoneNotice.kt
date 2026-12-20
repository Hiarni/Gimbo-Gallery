package de.luma.gallery.data

import android.app.ActivityManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import de.luma.gallery.MainActivity
import de.luma.gallery.R

// Abschluss einer Hintergrundaufgabe als eigene Meldung; ist die App offen, genügt die Meldung in der App
internal fun showDoneNotice(context:Context,channel:String,id:Int,title:String,text:String?,always:Boolean=false) {
    if(text.isNullOrBlank() || !NotificationManagerCompat.from(context).areNotificationsEnabled()) return
    if(!always) ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState).let {if(it.importance<=ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND) return}
    val open=PendingIntent.getActivity(context,id,Intent(context,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val notification=NotificationCompat.Builder(context,channel).setSmallIcon(R.drawable.ic_notification).setColor(de.luma.gallery.Notices.accent(context)).setContentTitle(title).setContentText(text)
        .setStyle(NotificationCompat.BigTextStyle().bigText(text)).setContentIntent(open).setAutoCancel(true).build()
    try {context.getSystemService(NotificationManager::class.java).notify(id,notification)} catch(_:SecurityException) {}
}
