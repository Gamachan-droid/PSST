
package com.psst.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SnoozeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {

        val reminderId = intent.getStringExtra("reminder_id")
            ?: return

        val minutes = intent.getIntExtra("snooze_minutes", 10)

        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val reminders = loadReminders(context)

                val reminder = reminders.firstOrNull {
                    it.id == reminderId
                } ?: return@launch

                val snoozeDate = System.currentTimeMillis() +
                        minutes * 60_000L

                // Pour un rappel unique, on modifie sa date enregistrée.
                if (reminder.repeat == ReminderRepeat.NEVER) {

                    val updatedReminder = reminder.copy(
                        dueAt = snoozeDate
                    )

                    val updatedReminders = reminders.map {
                        if (it.id == reminderId) {
                            updatedReminder
                        } else {
                            it
                        }
                    }

                    saveReminders(context, updatedReminders)

                    scheduleReminder(context, updatedReminder)

                } else {

                    // Pour un rappel répétitif, on crée
                    // une notification supplémentaire temporaire.
                    val snoozeIntent = Intent(
                        context,
                        ReminderReceiver::class.java
                    ).apply {
                        putExtra("reminder_id", reminder.id)
                        putExtra("reminder_title", reminder.title)
                        putExtra("is_snooze", true)
                    }

                    val snoozePendingIntent =
                        PendingIntent.getBroadcast(
                            context,
                            reminder.id.hashCode() xor 0x5A0E,
                            snoozeIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or
                                    PendingIntent.FLAG_IMMUTABLE
                        )

                    val alarmManager = context.getSystemService(
                        Context.ALARM_SERVICE
                    ) as AlarmManager

                    try {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            snoozeDate,
                            snoozePendingIntent
                        )
                    } catch (e: SecurityException) {
                        alarmManager.setAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            snoozeDate,
                            snoozePendingIntent
                        )
                    }
                }

                // Texte de confirmation du report.
                val snoozeLabel = when (minutes) {
                    15 -> context.getString(R.string.snooze_15)
                    60 -> context.getString(R.string.snooze_60)
                    1440 -> context.getString(R.string.snooze_tomorrow)
                    else -> context.getString(R.string.snooze_minutes, minutes)
                }

// Préparation de l'ouverture de PSST au clic.
                val openAppIntent = Intent(
                    context,
                    MainActivity::class.java
                ).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_CLEAR_TOP
                }

                val openAppPendingIntent = PendingIntent.getActivity(
                    context,
                    reminderId.hashCode(),
                    openAppIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or
                            PendingIntent.FLAG_IMMUTABLE
                )

                val confirmation = NotificationCompat.Builder(
                    context,
                    "psst_reminders"
                )
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(context.getString(R.string.snoozed_until, snoozeLabel))
                    .setContentText(reminder.title)
                    .setContentIntent(openAppPendingIntent)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .setAutoCancel(true)
                    .apply { applyLockScreenPrivacy(context, this, "psst_reminders") }
                    .build()


                // La confirmation remplace la notification précédente.
                if (
                    Build.VERSION.SDK_INT < 33 ||
                    context.checkSelfPermission(
                        android.Manifest.permission.POST_NOTIFICATIONS
                    ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                ) {
                    // On retire l'ancienne notification du rappel.
                    NotificationManagerCompat.from(context).cancel(
                        reminderId.hashCode()
                    )

// La confirmation utilise un identifiant distinct.
                    NotificationManagerCompat.from(context).notify(
                        reminderId.hashCode() xor 0x5A0E1234,
                        confirmation
                    )
                }

            } finally {
                pendingResult.finish()
            }
        }
    }
}
