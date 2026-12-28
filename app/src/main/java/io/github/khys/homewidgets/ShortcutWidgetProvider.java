package io.github.khys.homewidgets;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/**
 * App-shortcut widget provider. Rendering and click
 * handling live in ShortcutWidgetSupport; this class
 * only forwards the system callbacks. Taps go to the
 * separate non-exported ShortcutWidgetClickReceiver, so
 * this exported receiver never acts on broadcasts from
 * other apps.
 */
public class ShortcutWidgetProvider
        extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context,
            AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            ShortcutWidgetSupport.updateWidget(context,
                    manager, id);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context,
            AppWidgetManager manager, int appWidgetId,
            Bundle newOptions) {
        // Tile counts follow the cell size.
        ShortcutWidgetSupport.updateWidget(context,
                manager, appWidgetId);
    }

    @Override
    public void onDeleted(Context context,
            int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            ShortcutWidgetSupport.deleteConfig(context, id);
        }
    }
}
