package com.dhruvaxtechnologies.xcosmo.alerts

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.dhruvaxtechnologies.xcosmo.R
import com.dhruvaxtechnologies.xcosmo.ui.MainActivity

object Notifier {
    const val CH_PASS = "passes"
    const val CH_LAUNCH = "launches"
    const val CH_COLLISION = "collisions"
    const val CH_EVENT = "sky_events"

    fun createChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_PASS, "Passes overhead", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "ISS and pinned satellites about to pass over your location"
        })
        nm.createNotificationChannel(NotificationChannel(CH_LAUNCH, "Launches", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Rocket launches about to lift off"
        })
        nm.createNotificationChannel(NotificationChannel(CH_COLLISION, "Collision watch", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Close approaches, orbit changes and re-entries of pinned satellites"
        })
        nm.createNotificationChannel(NotificationChannel(CH_EVENT, "Sky events", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "Meteor shower peaks and eclipses"
        })
    }

    fun canPost(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun show(ctx: Context, id: Int, channel: String, title: String, text: String, open: String? = null) {
        if (!canPost(ctx)) return
        val intent = Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            if (open != null) putExtra("open", open)
        }
        val pi = PendingIntent.getActivity(ctx, id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val n = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_stat_xcosmo)
            .setColor(0xFF3DF5FF.toInt())
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(if (channel == CH_EVENT) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .build()
        try { NotificationManagerCompat.from(ctx).notify(id, n) } catch (_: SecurityException) { }
    }
}
