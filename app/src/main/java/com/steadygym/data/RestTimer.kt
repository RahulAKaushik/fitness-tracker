package com.steadygym.data

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.steadygym.MainActivity
import com.steadygym.R
import org.json.JSONObject
import java.util.UUID

data class RestState(val token: String, val sessionId: String, val setId: String, val label: String, val until: Long,
    val alerts: Boolean, val delivered: Boolean = false) {
    fun seconds(now: Long = System.currentTimeMillis()) = ((until - now + 999) / 1000).coerceAtLeast(0).toInt()
}

/** One persisted timer. Tokens prevent replaced or cancelled alarms from notifying. */
class RestTimer(private val context: Context) {
    private val prefs = context.getSharedPreferences("rest_timer", Context.MODE_PRIVATE)
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)
    fun read(): RestState? = prefs.getString("state", null)?.let { raw -> runCatching {
        val j = JSONObject(raw)
        RestState(j.getString("token"), j.getString("sessionId"), j.getString("setId"), j.getString("label"), j.getLong("until"), j.getBoolean("alerts"), j.optBoolean("delivered"))
    }.getOrNull() }
    private fun write(s: RestState) { check(prefs.edit().putString("state", JSONObject().put("token", s.token).put("sessionId", s.sessionId)
        .put("setId", s.setId).put("label", s.label).put("until", s.until).put("alerts", s.alerts).put("delivered", s.delivered).toString()).commit()) }
    fun exactAllowed() = Build.VERSION.SDK_INT < 31 || alarms.canScheduleExactAlarms()
    fun notificationsAllowed() = notifications.areNotificationsEnabled() && (Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    private fun intent(token: String = "") = PendingIntent.getBroadcast(context, 21, Intent(context, RestAlarmReceiver::class.java).setAction("com.steadygym.REST").putExtra("token", token), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    fun start(sessionId: String, setId: String, label: String, seconds: Int, alerts: Boolean) = synchronized(lock) {
        cancel()
        if (seconds <= 0) return@synchronized
        val state = RestState(UUID.randomUUID().toString(), sessionId, setId, label, System.currentTimeMillis() + seconds.coerceAtMost(1800) * 1000L, alerts)
        write(state); schedule(state)
    }
    fun adjust(seconds: Int) = synchronized(lock) {
        val s = read() ?: return@synchronized
        alarms.cancel(intent()); notifications.cancel(21)
        val now = System.currentTimeMillis()
        val next = s.copy(token = UUID.randomUUID().toString(), until = (maxOf(s.until, now) + seconds * 1000L).coerceIn(now, now + 1800000), delivered = false)
        write(next); schedule(next)
    }
    fun setAlerts(enabled: Boolean) = synchronized(lock) {
        val s = read() ?: return@synchronized
        alarms.cancel(intent()); notifications.cancel(21)
        val next = s.copy(alerts = enabled); write(next)
        if (next.seconds() > 0) schedule(next)
    }
    fun reschedule() = synchronized(lock) { read()?.takeIf { !it.delivered && it.seconds() > 0 }?.let(::schedule) }
    private fun schedule(s: RestState) {
        if (!s.alerts) return
        try {
            if (exactAllowed()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.until, intent(s.token))
            else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.until, intent(s.token))
        } catch (_: SecurityException) { alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, s.until, intent(s.token)) }
    }
    fun complete(token: String) = synchronized(lock) {
        val s = read() ?: return@synchronized
        if (s.token != token || s.delivered || s.seconds() > 0) return@synchronized
        write(s.copy(delivered = true))
        if (!s.alerts || !notificationsAllowed()) return@synchronized
        val channel = NotificationChannel("rest_complete", context.getString(R.string.rest_notification_channel), NotificationManager.IMPORTANCE_DEFAULT).apply { enableVibration(true) }
        notifications.createNotificationChannel(channel)
        val open = PendingIntent.getActivity(context, 22, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        try {
            notifications.notify(21, NotificationCompat.Builder(context, "rest_complete").setSmallIcon(R.drawable.ic_rest)
                .setContentTitle(context.getString(R.string.rest_notification_title)).setContentText(s.label).setContentIntent(open).setAutoCancel(true).build())
        } catch (_: SecurityException) { /* Permission may change after checking. */ }
    }
    fun cancel() = synchronized(lock) { alarms.cancel(intent()); notifications.cancel(21); prefs.edit().remove("state").commit(); Unit }
    companion object { private val lock = Any() }
}

class RestAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val timer = RestTimer(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED) timer.reschedule()
        else timer.complete(intent.getStringExtra("token") ?: "")
    }
}
