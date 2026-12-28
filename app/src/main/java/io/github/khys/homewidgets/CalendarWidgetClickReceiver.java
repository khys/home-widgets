package io.github.khys.homewidgets;

import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Calendar widget taps. Declared not exported: the only
 * sender that can reach it is this app's own
 * PendingIntent attached to each header button and day
 * cell.
 */
public class CalendarWidgetClickReceiver
        extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null
                || !CalendarWidgetSupport.ACTION_CLICK
                        .equals(intent.getAction())) {
            return;
        }
        int appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID);
        String kind = intent.getStringExtra(
                CalendarWidgetSupport.EXTRA_KIND);
        long day = intent.getLongExtra(
                CalendarWidgetSupport.EXTRA_DAY, 0);
        CalendarWidgetSupport.handleClick(context,
                appWidgetId, kind, day);
    }
}
