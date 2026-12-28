package io.github.khys.homewidgets;

import android.appwidget.AppWidgetManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * App-shortcut widget taps. Declared not exported: the
 * only sender that can reach it is this app's own
 * PendingIntent attached to each tile.
 */
public class ShortcutWidgetClickReceiver
        extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null
                || !ShortcutWidgetSupport.ACTION_CLICK
                        .equals(intent.getAction())) {
            return;
        }
        int appWidgetId = intent.getIntExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID,
                AppWidgetManager.INVALID_APPWIDGET_ID);
        String pkg = intent.getStringExtra(
                ShortcutWidgetSupport.EXTRA_PACKAGE);
        ShortcutWidgetSupport.handleClick(context,
                appWidgetId, pkg);
    }
}
