package io.github.khys.homewidgets;

import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.Context;
import android.os.Bundle;

/**
 * Calendar month widget provider. Rendering and click
 * handling live in CalendarWidgetSupport; this class
 * only forwards the system callbacks. Taps go to the
 * separate non-exported CalendarWidgetClickReceiver, so
 * this exported receiver never acts on broadcasts from
 * other apps.
 */
public class CalendarWidgetProvider
        extends AppWidgetProvider {

    @Override
    public void onUpdate(Context context,
            AppWidgetManager manager, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            CalendarWidgetSupport.updateWidget(context,
                    manager, id);
        }
    }

    @Override
    public void onAppWidgetOptionsChanged(Context context,
            AppWidgetManager manager, int appWidgetId,
            Bundle newOptions) {
        // Chip bitmaps are sized to the cell width.
        CalendarWidgetSupport.updateWidget(context,
                manager, appWidgetId);
    }

    @Override
    public void onDeleted(Context context, int[] appWidgetIds) {
        for (int id : appWidgetIds) {
            CalendarWidgetSupport.deleteState(context,
                    id);
        }
    }
}
