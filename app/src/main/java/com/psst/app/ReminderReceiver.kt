package com.psst.app

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.util.Calendar
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// Nom de la préférence « Rappels persistants » (réglable dans Réglages).
const val PREF_PERSISTENT_REMINDERS = "persistent_reminders"

// Nom de la préférence « Masquer sur l'écran verrouillé » (activée par défaut).
const val PREF_HIDE_ON_LOCKSCREEN = "hide_on_lockscreen"

// Sur l'écran verrouillé du téléphone, affiche une version neutre
// de la notification (« Tu as un rappel ») au lieu de son contenu,
// si l'utilisateur l'a choisi dans les Réglages.
fun applyLockScreenPrivacy(
    context: Context,
    builder: NotificationCompat.Builder,
    channelId: String
) {
    val hide = context
        .getSharedPreferences("psst_prefs", Context.MODE_PRIVATE)
        .getBoolean(PREF_HIDE_ON_LOCKSCREEN, true)

    if (hide) {
        val publicVersion = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setContentTitle("PSST")
            .setContentText(context.getString(R.string.notif_you_have_reminder))
            .build()
        builder
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(publicVersion)
    } else {
        builder.setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
    }
}

class ReminderReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_COMPLETE = "com.psst.app.ACTION_COMPLETE"
    }

    override fun onReceive(context: Context, intent: Intent) {

        // Action « Terminé »
        if (intent.action == ACTION_COMPLETE) {
            val reminderId = intent.getStringExtra("reminder_id")
                ?: return

            completeReminder(context, reminderId)
            return
        }

        val title = intent.getStringExtra("reminder_title")
            ?: context.getString(R.string.notif_reminder_waiting)

        val reminderId = intent.getStringExtra("reminder_id")

        val isSnooze = intent.getBooleanExtra("is_snooze", false)

        // Vrai quand la notification a été balayée et qu'on la réaffiche.
        val isRepost = intent.getBooleanExtra("is_repost", false)

        // Réglage de l'utilisateur : la notification reste-t-elle affichée ?
        val persistent = context
            .getSharedPreferences("psst_prefs", Context.MODE_PRIVATE)
            .getBoolean(PREF_PERSISTENT_REMINDERS, true)

        // On ne réaffiche que si le réglage est actif.
        if (isRepost && !persistent) return

        // Si le rappel a été supprimé ou terminé entre-temps, on ne réaffiche rien.
        if (isRepost && reminderId != null) {
            val stillActive = loadReminders(context).any {
                it.id == reminderId && !it.isCompleted
            }
            if (!stillActive) return
        }

        val channelId = "psst_reminders"

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                context.getString(R.string.notif_channel_reminders),
                NotificationManager.IMPORTANCE_HIGH
            )

            val manager = context.getSystemService(
                Context.NOTIFICATION_SERVICE
            ) as NotificationManager

            manager.createNotificationChannel(channel)
        }

        val notificationBuilder =
            NotificationCompat.Builder(context, channelId)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(context.getString(R.string.notif_reminder_title))
                .setContentText(title)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(!persistent)
                .setOngoing(persistent)
                .setSilent(isRepost)

        applyLockScreenPrivacy(context, notificationBuilder, channelId)

        if (reminderId != null) {

            // Terminé en premier pour qu'il soit visible
            // parmi les premières actions de la notification.
            notificationBuilder.addAction(
                createCompleteAction(context, reminderId)
            )

            notificationBuilder.addAction(
                createSnoozeAction(
                    context, reminderId, 15, context.getString(R.string.snooze_15)
                )
            )

            notificationBuilder.addAction(
                createSnoozeAction(
                    context, reminderId, 60, context.getString(R.string.snooze_60)
                )
            )

            // Si la notification est balayée, on la réaffiche
            // (uniquement quand les rappels persistants sont activés).
            if (persistent) {
                notificationBuilder.setDeleteIntent(
                    createRepostIntent(context, reminderId, title)
                )
            }
        }

        val openAppIntent = Intent(
            context,
            MainActivity::class.java
        ).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
        }

        val openAppPendingIntent = PendingIntent.getActivity(
            context,
            reminderId?.hashCode() ?: 0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        notificationBuilder.setContentIntent(openAppPendingIntent)

        val notification = notificationBuilder.build()

        if (
            Build.VERSION.SDK_INT < 33 ||
            context.checkSelfPermission(
                android.Manifest.permission.POST_NOTIFICATIONS
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            NotificationManagerCompat.from(context).notify(
                reminderId?.hashCode()
                    ?: System.currentTimeMillis().toInt(),
                notification
            )
        }

        // Une notification reportée ou réaffichée ne recalcule pas
        // la prochaine répétition.
        if (isSnooze) return

        // Préparation de la prochaine répétition.
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                if (reminderId != null) {
                    val reminders = loadReminders(context)

                    val currentReminder = reminders.firstOrNull {
                        it.id == reminderId
                    }

                    if (currentReminder != null) {
                        val nextDate = calculateNextReminderDate(
                            currentReminder
                        )

                        if (nextDate != null) {
                            val updatedReminder = currentReminder.copy(
                                dueAt = nextDate
                            )

                            val updatedReminders = reminders.map {
                                if (it.id == reminderId) {
                                    updatedReminder
                                } else {
                                    it
                                }
                            }

                            saveReminders(context, updatedReminders)

                            scheduleReminder(
                                context,
                                updatedReminder
                            )
                        }
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }

    // Enregistre le rappel comme terminé.
    // Pour un rappel récurrent, conserve la prochaine échéance.
    private fun completeReminder(
        context: Context,
        reminderId: String
    ) {
        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reminders = loadReminders(context)

                val reminder = reminders.firstOrNull {
                    it.id == reminderId
                }

                if (reminder != null) {

                    if (reminder.repeat == ReminderRepeat.NEVER) {

                        val completedReminder = reminder.copy(
                            isCompleted = true,
                            completedAt = System.currentTimeMillis()
                        )

                        val updatedReminders = reminders.map {
                            if (it.id == reminderId) {
                                completedReminder
                            } else {
                                it
                            }
                        }

                        saveReminders(context, updatedReminders)

                        cancelReminder(context, reminder)

                    } else {

                        // Si la prochaine échéance n'a pas encore
                        // été programmée par le premier traitement,
                        // on la programme ici.
                        if (reminder.dueAt <= System.currentTimeMillis()) {

                            val nextDate = calculateNextReminderDate(
                                reminder
                            )

                            if (nextDate != null) {
                                val updatedReminder = reminder.copy(
                                    dueAt = nextDate
                                )

                                val updatedReminders = reminders.map {
                                    if (it.id == reminderId) {
                                        updatedReminder
                                    } else {
                                        it
                                    }
                                }

                                saveReminders(context, updatedReminders)

                                scheduleReminder(
                                    context,
                                    updatedReminder
                                )
                            }
                        }
                    }
                }

                // Ferme la notification actuelle.
                NotificationManagerCompat.from(context).cancel(
                    reminderId.hashCode()
                )

            } finally {
                pendingResult.finish()
            }
        }
    }

    // Intention envoyée quand la notification est balayée :
    // elle relance ce même récepteur pour réafficher la notification.
    private fun createRepostIntent(
        context: Context,
        reminderId: String,
        title: String
    ): PendingIntent {

        val repostIntent = Intent(
            context,
            ReminderReceiver::class.java
        ).apply {
            putExtra("reminder_id", reminderId)
            putExtra("reminder_title", title)
            putExtra("is_snooze", true)   // évite de recalculer la prochaine date
            putExtra("is_repost", true)
        }

        return PendingIntent.getBroadcast(
            context,
            reminderId.hashCode() xor 0xDE1E,
            repostIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createCompleteAction(
        context: Context,
        reminderId: String
    ): NotificationCompat.Action {

        val completeIntent = Intent(
            context,
            ReminderReceiver::class.java
        ).apply {
            action = ACTION_COMPLETE
            putExtra("reminder_id", reminderId)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminderId.hashCode() xor 0xC0DE,
            completeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Action.Builder(
            android.R.drawable.checkbox_on_background,
            context.getString(R.string.notif_done),
            pendingIntent
        ).build()
    }

    private fun createSnoozeAction(
        context: Context,
        reminderId: String,
        minutes: Int,
        label: String
    ): NotificationCompat.Action {

        val snoozeIntent = Intent(
            context,
            SnoozeReceiver::class.java
        ).apply {
            putExtra("reminder_id", reminderId)
            putExtra("snooze_minutes", minutes)
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            reminderId.hashCode() xor minutes,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Action.Builder(
            android.R.drawable.ic_popup_reminder,
            label,
            pendingIntent
        ).build()
    }
}

fun scheduleReminder(context: Context, reminder: ReminderItem) {

    if (reminder.dueAt <= System.currentTimeMillis()) return

    val intent = Intent(
        context,
        ReminderReceiver::class.java
    ).apply {
        putExtra("reminder_title", reminder.title)
        putExtra("reminder_id", reminder.id)
    }

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        reminder.id.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
    )

    val alarmManager = context.getSystemService(
        Context.ALARM_SERVICE
    ) as AlarmManager

    try {
        alarmManager.setExactAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            reminder.dueAt,
            pendingIntent
        )
    } catch (e: SecurityException) {
        alarmManager.setAndAllowWhileIdle(
            AlarmManager.RTC_WAKEUP,
            reminder.dueAt,
            pendingIntent
        )
    }
}

fun cancelReminder(context: Context, reminder: ReminderItem) {

    val intent = Intent(
        context,
        ReminderReceiver::class.java
    )

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        reminder.id.hashCode(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or
                PendingIntent.FLAG_IMMUTABLE
    )

    val alarmManager = context.getSystemService(
        Context.ALARM_SERVICE
    ) as AlarmManager

    alarmManager.cancel(pendingIntent)
}

fun calculateNextReminderDate(reminder: ReminderItem): Long? {

    val calendar = Calendar.getInstance()
    calendar.timeInMillis = reminder.dueAt

    when (reminder.repeat) {

        ReminderRepeat.NEVER -> return null

        ReminderRepeat.DAILY -> {
            calendar.add(Calendar.DAY_OF_MONTH, 1)
        }

        ReminderRepeat.WEEKLY -> {
            calendar.add(Calendar.WEEK_OF_YEAR, 1)
        }

        ReminderRepeat.MONTHLY -> {
            calendar.add(Calendar.MONTH, 1)
        }

        ReminderRepeat.CUSTOM_DAYS -> {
            if (reminder.repeatDays.isEmpty()) return null

            val currentDay = calendar.get(Calendar.DAY_OF_WEEK)

            val nextDay = (1..7)
                .map { ((currentDay - 1 + it) % 7) + 1 }
                .firstOrNull { it in reminder.repeatDays }
                ?: return null

            val daysToAdd = (nextDay - currentDay + 7) % 7
                .let { if (it == 0) 7 else it }

            calendar.add(Calendar.DAY_OF_MONTH, daysToAdd)
        }
    }

    return calendar.timeInMillis
}