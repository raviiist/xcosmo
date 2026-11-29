package com.dhruvaxtechnologies.xcosmo.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import android.widget.Toast

/** Opens the phone's calendar app with a pre-filled event (no calendar permission needed). */
object CalendarAdd {
    fun open(ctx: Context, title: String, startMs: Long, endMs: Long, description: String, location: String? = null) {
        val i = Intent(Intent.ACTION_INSERT).setData(CalendarContract.Events.CONTENT_URI)
            .putExtra(CalendarContract.Events.TITLE, title)
            .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
            .putExtra(CalendarContract.EXTRA_EVENT_END_TIME, maxOf(endMs, startMs + 60_000))
            .putExtra(CalendarContract.Events.DESCRIPTION, description)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        location?.let { i.putExtra(CalendarContract.Events.EVENT_LOCATION, it) }
        try { ctx.startActivity(i) } catch (e: ActivityNotFoundException) { Toast.makeText(ctx, "No calendar app", Toast.LENGTH_SHORT).show() }
    }
}
