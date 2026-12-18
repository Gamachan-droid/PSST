package com.psst.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

// Actions envoyées à MainActivity quand on touche un widget
const val ACTION_NEW_NOTE = "com.psst.app.NEW_NOTE"
const val ACTION_NEW_REMINDER = "com.psst.app.NEW_REMINDER"

// Dessine les widgets raccourcis et branche l'appui vers MainActivity
private fun updateShortcutWidgets(
    context: Context,
    appWidgetManager: AppWidgetManager,
    appWidgetIds: IntArray,
    action: String,
    iconRes: Int,
    label: String,
    requestCode: Int
) {
    val intent = Intent(context, MainActivity::class.java).apply {
        this.action = action
        flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
    }

    val pendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    for (appWidgetId in appWidgetIds) {
        val views = RemoteViews(context.packageName, R.layout.widget_shortcut)
        views.setImageViewResource(R.id.widget_icon, iconRes)
        views.setTextViewText(R.id.widget_label, label)
        views.setOnClickPendingIntent(R.id.widget_root, pendingIntent)
        appWidgetManager.updateAppWidget(appWidgetId, views)
    }
}

// Widget « Note » : ouvre directement une nouvelle note
class NoteWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateShortcutWidgets(
            context, appWidgetManager, appWidgetIds,
            ACTION_NEW_NOTE, R.drawable.ic_widget_note, context.getString(R.string.widget_note), 9101
        )
    }
}

// Widget « Rappel » : ouvre directement le formulaire Nouveau rappel
class ReminderWidget : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        updateShortcutWidgets(
            context, appWidgetManager, appWidgetIds,
            ACTION_NEW_REMINDER, R.drawable.ic_widget_reminder, context.getString(R.string.widget_reminder), 9102
        )
    }
}
