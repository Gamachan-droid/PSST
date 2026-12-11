package com.psst.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

// Reprogramme les rappels après un redémarrage du téléphone
// (Android efface les alarmes à ce moment-là).
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (
            intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) return

        val pendingResult = goAsync()

        CoroutineScope(Dispatchers.IO).launch {
            try {
                // Données illisibles : impossible de reprogrammer les rappels.
                // On prévient avec une notification au lieu de rester muet.
                if (checkDataHealth(context) != null) {
                    notifyDataProblem(context)
                    return@launch
                }

                val now = System.currentTimeMillis()
                var changed = false

                val updated = loadReminders(context).map { reminder ->
                    if (reminder.isCompleted) return@map reminder

                    var current = reminder

                    // Rappel récurrent dont l'heure est passée pendant que
                    // le téléphone était éteint : on avance à la prochaine date.
                    var guard = 0
                    while (
                        current.dueAt <= now &&
                        current.repeat != ReminderRepeat.NEVER &&
                        guard < 1000
                    ) {
                        val next = calculateNextReminderDate(current) ?: break
                        current = current.copy(dueAt = next)
                        changed = true
                        guard++
                    }

                    if (current.dueAt > now) {
                        scheduleReminder(context, current)
                    }

                    current
                }

                if (changed) {
                    saveReminders(context, updated)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}