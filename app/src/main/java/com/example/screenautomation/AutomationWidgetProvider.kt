package com.example.screenautomation

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews

class AutomationWidgetProvider : AppWidgetProvider() {

    companion object {
        private const val ACTION_TOGGLE = "com.example.screenautomation.ACTION_TOGGLE_AUTOMATION"

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, AutomationWidgetProvider::class.java)
            updateWidgets(context, manager, manager.getAppWidgetIds(component))
        }

        private fun updateWidgets(
            context: Context,
            manager: AppWidgetManager,
            widgetIds: IntArray
        ) {
            val enabled = AutomationPreferences.isEnabled(context)
            widgetIds.forEach { widgetId ->
                val views = RemoteViews(context.packageName, R.layout.widget_automation).apply {
                    setTextViewText(R.id.widget_title, context.getString(R.string.app_name))
                    setTextViewText(
                        R.id.widget_status,
                        if (enabled) context.getString(R.string.automation_on)
                        else context.getString(R.string.automation_off)
                    )
                    setTextViewText(
                        R.id.widget_toggle,
                        if (enabled) context.getString(R.string.turn_off)
                        else context.getString(R.string.turn_on)
                    )
                    setOnClickPendingIntent(R.id.widget_toggle, togglePendingIntent(context))
                }
                manager.updateAppWidget(widgetId, views)
            }
        }

        private fun togglePendingIntent(context: Context): PendingIntent {
            val intent = Intent(context, AutomationWidgetProvider::class.java).apply {
                action = ACTION_TOGGLE
            }
            return PendingIntent.getBroadcast(
                context,
                1001,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, widgetIds: IntArray) {
        updateWidgets(context, manager, widgetIds)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_TOGGLE) {
            AutomationPreferences.setEnabled(context, !AutomationPreferences.isEnabled(context))
            refresh(context)
        }
    }
}
