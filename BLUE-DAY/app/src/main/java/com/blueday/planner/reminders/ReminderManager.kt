package com.blueday.planner.reminders

import android.app.*
import android.content.*
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.blueday.planner.data.*
import kotlinx.coroutines.runBlocking
import java.time.*

object ReminderManager {
    const val CHANNEL = "task_reminders"
    fun channels(context: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = context.getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL, "Task reminders", NotificationManager.IMPORTANCE_HIGH).apply { description = "Reminders for your planned tasks" })
        }
    }
    fun schedule(context: Context, task: Task) {
        if (!task.reminder || task.isDone) { cancel(context, task.id); return }
        val time = runCatching { LocalDate.parse(task.date).atTime(LocalTime.parse(task.startTime)).minusMinutes(task.reminderOffsetMinutes.toLong()).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }.getOrNull() ?: return
        if (time <= System.currentTimeMillis()) return
        val alarm = context.getSystemService(AlarmManager::class.java)
        val intent = Intent(context, TaskAlarmReceiver::class.java).putExtra("task_id", task.id).putExtra("title", task.title)
        val pi = PendingIntent.getBroadcast(context, task.id.hashCode(), intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (Build.VERSION.SDK_INT >= 31 && !alarm.canScheduleExactAlarms()) alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        else if (Build.VERSION.SDK_INT >= 23) alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, time, pi)
        else alarm.setExact(AlarmManager.RTC_WAKEUP, time, pi)
    }
    fun cancel(context: Context, id: String) {
        val pi = PendingIntent.getBroadcast(context, id.hashCode(), Intent(context, TaskAlarmReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
        if (pi != null) context.getSystemService(AlarmManager::class.java).cancel(pi)
    }
    fun reschedule(context: Context) = runBlocking {
        val tasks = PlannerDatabase.get(context).dao().upcoming(LocalDate.now().toString())
        tasks.forEach { schedule(context, it) }
    }
}

class TaskAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        ReminderManager.channels(context)
        val id = intent.getStringExtra("task_id") ?: return
        val title = intent.getStringExtra("title") ?: "Your planned task"
        val done = PendingIntent.getBroadcast(context, id.hashCode() + 1, Intent(context, TaskActionReceiver::class.java).setAction("DONE").putExtra("task_id", id), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val snooze = PendingIntent.getBroadcast(context, id.hashCode() + 2, Intent(context, TaskActionReceiver::class.java).setAction("SNOOZE").putExtra("task_id", id).putExtra("title", title), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, ReminderManager.CHANNEL).setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentTitle("Time for your plan ✦").setContentText(title).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).addAction(0, "Done", done).addAction(0, "Snooze 10m", snooze).build()
        if (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) == android.content.pm.PackageManager.PERMISSION_GRANTED) NotificationManagerCompat.from(context).notify(id.hashCode(), notification)
    }
}

class TaskActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra("task_id") ?: return
        if (intent.action == "DONE") runBlocking { PlannerDatabase.get(context).dao().setDone(id, true) }
        if (intent.action == "SNOOZE") {
            val pi = PendingIntent.getBroadcast(context, id.hashCode() + 10, Intent(context, TaskAlarmReceiver::class.java).putExtra("task_id", id).putExtra("title", intent.getStringExtra("title")), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            context.getSystemService(AlarmManager::class.java).set(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + 10 * 60 * 1000L, pi)
        }
    }
}

class RescheduleReceiver : BroadcastReceiver() { override fun onReceive(context: Context, intent: Intent) { ReminderManager.reschedule(context) } }
