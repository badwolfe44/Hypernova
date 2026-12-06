package com.supernova.launcher.ui

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.provider.AlarmClock
import android.provider.CalendarContract
import android.text.format.DateUtils
import android.widget.Toast
import androidx.core.content.ContextCompat
import com.supernova.launcher.R
import com.supernova.launcher.data.LauncherPrefs
import com.supernova.launcher.data.Pref
import com.supernova.launcher.feed.CalendarCardSource
import com.supernova.launcher.feed.CalendarDays
import com.supernova.launcher.feed.MediaCardSource
import com.supernova.launcher.runLogged
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// Fills the At a glance header (#128, GlanceHeader) while the home screen
// is in view and the header is on; nothing listens otherwise. The date, the
// alarm and the battery are read again on the minute's tick and on their
// own broadcasts (the next alarm changed, the battery changed: a sticky
// broadcast, which needs no permission). The event comes from the calendar
// card's source, only when READ_CALENDAR is already granted: the header
// never asks for it, and only ever reads the calendar. The song comes from
// the media card's source, only with its notification access.
class GlanceHeaderController(
    private val context: Context,
    private val view: GlanceHeaderView,
    private val scope: CoroutineScope
) {

    private val app = context.applicationContext

    // Two days ahead: the furthest the header looks is a day, and the
    // window is read again as the day turns. Invitations the user declined
    // are left out as the calendar card's setting says.
    private val calendar = CalendarCardSource(app, scope) {
        CalendarCardSource.Options(days = 2, events = Pref.FEED_CALENDAR_EVENTS_MAX, hideDeclined = hideDeclined)
    }

    // The header shows the song's title and artist only: no artwork, app
    // icons or player names are loaded for it.
    private val media = MediaCardSource(app, textOnly = true)

    private var enabled = false
    private var started = false
    private var listening = false
    private var hours = GlanceHeader.HOURS_MAX
    private var hideDeclined = false
    private var styled: List<Any?>? = null
    private var jobs: List<Job> = emptyList()

    private var events: List<CalendarCardSource.Event> = emptyList()
    private var shownEvent: CalendarCardSource.Event? = null
    private var song: MediaCardSource.MediaState? = null
    private var batteryPercent: Int? = null

    // The next alarm, read when listening starts and when it changes (its
    // own broadcast), not on every minute's tick and battery change.
    private var alarm: AlarmManager.AlarmClockInfo? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> readBattery(intent)
                AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED -> readAlarm()
                Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_TIME_CHANGED ->
                    calendar.refresh()
            }
            render()
        }
    }

    init {
        view.date.setOnClickListener { SearchBarButtons.run(view.date, SearchBarChip.DATE, null) }
        view.event.setOnClickListener { shownEvent?.let(::openEvent) }
        view.alarm.setOnClickListener { openAlarms() }
        view.battery.setOnClickListener { openBattery() }
        view.song.setOnClickListener { song?.let { MediaCardViews.open(view.song, it) } }
    }

    // The settings: on or off, the hours, and the label style it wears.
    fun onPrefs(prefs: LauncherPrefs) {
        enabled = GlanceHeader.enabled(prefs)
        hours = GlanceHeader.hours(prefs)
        if (prefs.feedCalendarHideDeclined != hideDeclined) {
            hideDeclined = prefs.feedCalendarHideDeclined
            if (listening) calendar.refresh()
        }
        val style = listOf(prefs.labelColor, prefs.labelFont, prefs.labelShadow, prefs.labelConfig)
        if (enabled && style != styled) {
            styled = style
            view.applyStyle(prefs)
        }
        sync()
        render()
    }

    // The home screen came into view, or left it.
    fun start() {
        started = true
        // Access granted while away (calendar, notifications): read again.
        if (listening) {
            calendar.refresh()
            media.refresh()
            readAlarm()
        }
        sync()
        render()
    }

    fun stop() {
        started = false
        sync()
    }

    // Calendar access granted from the feed's card while home stayed
    // started: the header reads the calendar now rather than at the next
    // return home.
    fun refresh() {
        if (listening) calendar.refresh()
    }

    private fun sync() {
        val wanted = started && enabled
        if (wanted == listening) return
        listening = wanted
        if (wanted) listen() else unlisten()
    }

    private fun listen() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(AlarmManager.ACTION_NEXT_ALARM_CLOCK_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        // The battery's broadcast is sticky: its last state comes back at once.
        ContextCompat.registerReceiver(app, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            ?.let(::readBattery)
        readAlarm()
        calendar.onShown()
        media.onShown()
        jobs = listOf(
            scope.launch {
                calendar.state.collect { state ->
                    events = (state as? CalendarCardSource.CalendarState.Events)?.events.orEmpty()
                    render()
                }
            },
            scope.launch {
                media.state.collect {
                    song = it
                    render()
                }
            }
        )
    }

    private fun unlisten() {
        runCatching { app.unregisterReceiver(receiver) }
        jobs.forEach { it.cancel() }
        jobs = emptyList()
        calendar.onHidden()
        media.onHidden()
        events = emptyList()
        song = null
        batteryPercent = null
        alarm = null
    }

    private fun readAlarm() {
        alarm = runCatching { context.getSystemService(AlarmManager::class.java)?.nextAlarmClock }.getOrNull()
    }

    private fun readBattery(intent: Intent) {
        batteryPercent = GlanceHeader.chargingPercent(
            intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
            intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1),
            intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        )
    }

    private fun render() {
        if (!listening) return
        val now = System.currentTimeMillis()
        view.show(view.date, DateUtils.formatDateTime(context, now, GlanceHeader.DATE_FLAGS))

        val event = GlanceHeader.nextEvent(events, now, hours)
        shownEvent = event
        view.show(view.event, event?.let { eventText(it, now) })

        // One that went off since it was read is no longer next.
        val alarmText = alarm?.takeIf { it.triggerTime > now }?.let { whenText(it.triggerTime, now) }
        view.show(view.alarm, alarmText)
        view.alarm.contentDescription = alarmText?.let { context.getString(R.string.glance_alarm_description, it) }

        val percent = batteryPercent
        view.show(view.battery, percent?.let { context.getString(R.string.glance_charging, it) })
        view.battery.contentDescription = percent?.let { context.getString(R.string.glance_charging_description, it) }

        val playing = song?.let { GlanceHeader.songText(it.title, it.artist, it.isPlaying) }
        view.show(view.song, playing)
        view.song.contentDescription = playing?.let { context.getString(R.string.glance_song_description, it) }
    }

    private fun eventText(event: CalendarCardSource.Event, now: Long): String {
        val title = event.title.trim().ifEmpty { context.getString(R.string.glance_event_untitled) }
        return if (event.beginMs <= now) {
            context.getString(R.string.glance_event_now, title)
        } else {
            context.getString(R.string.glance_event_at, whenText(event.beginMs, now), title)
        }
    }

    // The time, with its weekday when it is not today.
    private fun whenText(time: Long, now: Long): String {
        val today = java.time.Instant.ofEpochMilli(now).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        val flags = if (CalendarDays.dayOf(time, today) == CalendarDays.Day.TODAY) {
            DateUtils.FORMAT_SHOW_TIME
        } else {
            DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_WEEKDAY or DateUtils.FORMAT_ABBREV_WEEKDAY
        }
        return DateUtils.formatDateTime(context, time, flags)
    }

    // The occurrence shown, as the calendar card opens it. Opening only:
    // nothing is written to any calendar.
    private fun openEvent(event: CalendarCardSource.Event) {
        val intent = Intent(
            Intent.ACTION_VIEW,
            ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, event.eventId)
        ).apply {
            if (event.instanceEnd > 0L) {
                putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, event.instanceBegin)
                putExtra(CalendarContract.EXTRA_EVENT_END_TIME, event.instanceEnd)
                putExtra(CalendarContract.EXTRA_EVENT_ALL_DAY, event.allDay)
            }
        }
        runLogged("open calendar event") { context.startActivity(intent) }.onFailure { launchFailed() }
    }

    // The clock app's alarms; else what the alarm itself says opens it.
    // What the alarm says opens it (its clock app's screen for it) comes
    // first: some clock apps keep their Show alarms screen behind a
    // permission the launcher doesn't hold.
    private fun openAlarms() {
        val show = runCatching {
            context.getSystemService(AlarmManager::class.java)?.nextAlarmClock?.showIntent
        }.getOrNull()
        if (show != null && runLogged("open alarm") { PendingStarts.send(show) }.isSuccess) return
        runLogged("open alarms") {
            context.startActivity(Intent(AlarmClock.ACTION_SHOW_ALARMS))
        }.onFailure { launchFailed() }
    }

    private fun openBattery() {
        runLogged("open battery") {
            context.startActivity(Intent(Intent.ACTION_POWER_USAGE_SUMMARY))
        }.onFailure { launchFailed() }
    }

    private fun launchFailed() {
        Toast.makeText(context, R.string.launch_failed, Toast.LENGTH_SHORT).show()
    }
}
