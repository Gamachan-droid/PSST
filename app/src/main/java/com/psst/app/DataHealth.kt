package com.psst.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import java.io.File

// ---------- Santé des données ----------
//
// But : si les notes ou les rappels ne peuvent plus être lus
// (fichier abîmé, ou clé de chiffrement disparue), PSST le dit
// clairement au lieu d'afficher une appli vide.
// Règle d'or : on n'écrase JAMAIS un fichier illisible.
// Il n'est déplacé (jamais effacé) que si l'utilisateur choisit
// de restaurer une sauvegarde ou de repartir de zéro.

// Lancée quand un fichier existe mais qu'on n'arrive pas à le lire.
class UnreadableDataException(val fileName: String) :
    Exception("Fichier $fileName illisible")

enum class DataProblemKind {
    // La clé du Keystore a disparu : les fichiers chiffrés ne peuvent plus être ouverts.
    KEY_LOST,
    // Le fichier et sa copie de secours sont abîmés.
    DAMAGED,
    // Une ancienne version de PSST avait mis des fichiers abîmés de côté.
    SET_ASIDE
}

// notes / reminders : vrai si ce fichier-là est concerné.
data class DataProblem(
    val kind: DataProblemKind,
    val notes: Boolean,
    val reminders: Boolean
)

// Déplace un fichier de données (et sa copie de secours) sous un autre nom,
// pour qu'il ne soit plus utilisé mais reste sur le téléphone.
// Exemple : psst_notes.json -> psst_notes.json.corrupt-1765459200000
fun setAsideDataFile(context: Context, fileName: String) {
    val dir = context.filesDir
    val stamp = System.currentTimeMillis()
    val target = File(dir, fileName)
    val backup = File(dir, "$fileName.bak")
    if (target.exists()) target.renameTo(File(dir, "$fileName.corrupt-$stamp"))
    if (backup.exists()) backup.renameTo(File(dir, "$fileName.bak.corrupt-$stamp"))
}

// Vrai s'il reste des fichiers mis de côté par une ancienne version de PSST.
fun hasSetAsideFiles(context: Context, fileName: String): Boolean {
    val names = context.filesDir.list() ?: return false
    return names.any {
        it.startsWith("$fileName.corrupt-") || it.startsWith("$fileName.bak.corrupt-")
    }
}

private const val ALERT_CHANNEL = "psst_alerts"
private const val ALERT_NOTIFICATION_ID = 0x5EA1

// Notification affichée (par exemple au redémarrage du téléphone)
// quand PSST n'arrive plus à lire ses données : sans elle, les rappels
// cesseraient de sonner sans que personne ne le sache.
fun notifyDataProblem(context: Context) {
    if (
        Build.VERSION.SDK_INT >= 33 &&
        context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
        android.content.pm.PackageManager.PERMISSION_GRANTED
    ) return

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        val channel = NotificationChannel(
            ALERT_CHANNEL,
            context.getString(R.string.notif_channel_alerts),
            NotificationManager.IMPORTANCE_DEFAULT
        )
        context.getSystemService(NotificationManager::class.java)
            .createNotificationChannel(channel)
    }

    val openApp = PendingIntent.getActivity(
        context,
        ALERT_NOTIFICATION_ID,
        Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val notification = NotificationCompat.Builder(context, ALERT_CHANNEL)
        .setSmallIcon(android.R.drawable.stat_notify_error)
        .setContentTitle(context.getString(R.string.problem_title))
        .setContentText(context.getString(R.string.notif_data_unreadable_text))
        .setStyle(
            NotificationCompat.BigTextStyle().bigText(
                context.getString(R.string.notif_data_unreadable_text)
            )
        )
        .setContentIntent(openApp)
        .setAutoCancel(true)
        .build()

    NotificationManagerCompat.from(context).notify(ALERT_NOTIFICATION_ID, notification)
}
