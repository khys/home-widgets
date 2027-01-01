package io.github.khys.homewidgets;

import android.Manifest;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.net.Uri;
import android.provider.CalendarContract;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/**
 * Calendar month widget engine: the grid starts at the
 * current week (Monday-first, ISO week numbers down the
 * left edge) and runs forward for a per-instance number
 * of weeks chosen in the configure screen (2-6, default
 * 4). There is no header row: the compact month label at
 * the left end of the weekday bar returns to the current
 * week when tapped, the arrows at its right end page by
 * one week (never before the current week), and a day
 * tap opens that day in the app chosen per instance in
 * the configure screen: auto (the device's default
 * calendar app via the generic dated intent) or one
 * chosen calendar app (dated intent addressed to it,
 * plain launch as fallback). Instances configured
 * before v0.11 keep the old Lifebear-preferring auto
 * until reconfigured.
 *
 * Events come from CalendarContract.Instances over the
 * visible range (recurrences expanded by the provider),
 * visible calendars only. Chips per day follow the
 * widget height (Logic.calendarLaneCount: 2 at normal
 * height, up to 5 when stretched or showing fewer
 * weeks) plus an overflow mark; multi-day all-day
 * events render as a continuous bar
 * (Logic.calendarAssign). Chips are bitmaps so the
 * calendar colour, rounded corners, and bar continuity
 * are exact in RemoteViews. Event titles are only ever
 * drawn on the widget; they never enter the log or the
 * diagnostic report.
 *
 * State per instance in the "homewidgets" prefs: chosen
 * week count and the grid's first Monday (epoch day). A
 * stored start in the past resolves to the current week
 * (Logic.calendarResolveStart), so the widget follows
 * the week rollover by itself; the 30-minute update
 * period carries the date change.
 *
 * Clicks arrive via the non-exported
 * CalendarWidgetClickReceiver. Until READ_CALENDAR is
 * granted the widget shows a prompt whose tap opens the
 * app to request it.
 */
final class CalendarWidgetSupport {
    private CalendarWidgetSupport() {}

    static final String ACTION_CLICK =
            "io.github.khys.homewidgets.action.CALENDAR_WIDGET_CLICK";
    static final String EXTRA_KIND = "calKind";
    static final String EXTRA_DAY = "calDay";

    static final String KIND_PREV = "prev";
    static final String KIND_NEXT = "next";
    static final String KIND_TODAY = "today";
    static final String KIND_DAY = "day";
    static final String KIND_PERMISSION = "permission";

    /** Lifebear: listed explicitly as a day-tap
     *  candidate when installed (it does not handle the
     *  generic dated intent, so it never shows in the
     *  app chooser), and the legacy pre-v0.11 "auto"
     *  value still prefers it. Declared in the
     *  manifest's <queries> for package visibility. */
    private static final String LIFEBEAR_PACKAGE =
            Logic.LIFEBEAR_PACKAGE;

    private static final String[] WEEKDAY_LABELS =
            {"月", "火", "水", "木", "金", "土", "日"};

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("homewidgets",
                Context.MODE_PRIVATE);
    }

    private static String prefKey(int appWidgetId) {
        return "cal-widget-" + appWidgetId;
    }

    // ---- per-instance state ----

    /** Stored state: {weeks, startEpochDay}. */
    static long[] loadState(Context ctx, int appWidgetId) {
        String raw = prefs(ctx).getString(
                prefKey(appWidgetId), null);
        long weeks = Logic.CALENDAR_WEEKS_DEFAULT;
        long start = 0;
        if (raw != null) {
            String[] parts = raw.split(":");
            try {
                if (parts.length > 0) {
                    weeks = Long.parseLong(parts[0]);
                }
                if (parts.length > 1) {
                    start = Long.parseLong(parts[1]);
                }
            } catch (NumberFormatException ignored) {
                // Corrupt state falls back to defaults.
            }
        }
        return new long[] {Logic.calendarClampWeeks((int) weeks),
                start};
    }

    static void saveState(Context ctx, int appWidgetId,
            int weeks, long startEpochDay) {
        prefs(ctx).edit().putString(prefKey(appWidgetId),
                Logic.calendarClampWeeks(weeks) + ":"
                        + startEpochDay).apply();
    }

    static void deleteState(Context ctx, int appWidgetId) {
        prefs(ctx).edit().remove(prefKey(appWidgetId))
                .remove(openPrefKey(appWidgetId)).apply();
    }

    // ---- day-tap app choice (per instance) ----
    // Stored beside the weeks/start state, under its own
    // key, so settings written before the choice existed
    // simply have no value and resolve to the legacy
    // "auto" (Lifebear-preferring, the previous
    // behaviour), and an older version reading the state
    // ignores the extra key. The value is "default"
    // (the configure screen's auto), legacy "auto", or a
    // package name; older versions interpret all three
    // the same way, so downgrading keeps the behaviour.
    // The package name never enters logs or diagnostic
    // reports.

    private static String openPrefKey(int appWidgetId) {
        return prefKey(appWidgetId) + "-open";
    }

    static String loadOpenChoice(Context ctx,
            int appWidgetId) {
        return Logic.normalizeCalendarOpenChoice(
                prefs(ctx).getString(
                        openPrefKey(appWidgetId), null));
    }

    /** Choice the configure screen starts from: a
     *  brand-new placement (no stored state yet) starts
     *  on auto, an existing instance without a stored
     *  choice keeps the legacy Lifebear-preferring
     *  behaviour. */
    static String loadOpenChoiceForConfigure(Context ctx,
            int appWidgetId) {
        SharedPreferences p = prefs(ctx);
        return Logic.initialCalendarOpenChoice(
                p.getString(openPrefKey(appWidgetId), null),
                p.contains(prefKey(appWidgetId)));
    }

    /** Whether Lifebear is installed (launchable). */
    static boolean lifebearInstalled(Context ctx) {
        return ctx.getPackageManager()
                .getLaunchIntentForPackage(
                        LIFEBEAR_PACKAGE) != null;
    }

    static void saveOpenChoice(Context ctx, int appWidgetId,
            String choice) {
        prefs(ctx).edit().putString(openPrefKey(appWidgetId),
                Logic.normalizeCalendarOpenChoice(choice))
                .apply();
    }

    /** Calendar apps the day tap can be pointed at, as
     *  {package, label} rows sorted by label: everything
     *  answering MAIN + CATEGORY_APP_CALENDAR, plus
     *  Lifebear explicitly when installed (it does not
     *  answer that category, so the query alone would
     *  miss it). This app itself
     *  is excluded. Package visibility comes from the
     *  manifest <queries> entries; no broad package
     *  permission is used. */
    static List<String[]> calendarApps(Context ctx) {
        List<String[]> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_APP_CALENDAR);
        List<ResolveInfo> infos =
                pm.queryIntentActivities(intent, 0);
        List<String> seen = new ArrayList<>();
        for (ResolveInfo info : infos) {
            if (info.activityInfo == null) continue;
            String pkg = info.activityInfo.packageName;
            if (pkg == null || seen.contains(pkg)
                    || ctx.getPackageName().equals(pkg)
                    || !Logic.isValidPackageName(pkg)) {
                continue;
            }
            seen.add(pkg);
            CharSequence label = info.loadLabel(pm);
            out.add(new String[] {pkg,
                    label == null ? pkg : label.toString()});
        }
        if (!seen.contains(LIFEBEAR_PACKAGE)
                && pm.getLaunchIntentForPackage(
                        LIFEBEAR_PACKAGE) != null) {
            out.add(new String[] {LIFEBEAR_PACKAGE,
                    ShortcutWidgetSupport.appLabel(
                            ctx, LIFEBEAR_PACKAGE)});
        }
        out.sort((a, b) -> a[1].compareToIgnoreCase(b[1]));
        return out;
    }

    static boolean hasPermission(Context ctx) {
        return ctx.checkSelfPermission(
                Manifest.permission.READ_CALENDAR)
                == PackageManager.PERMISSION_GRANTED;
    }

    // ---- rendering ----

    static void updateAll(Context ctx) {
        try {
            AppWidgetManager manager =
                    AppWidgetManager.getInstance(ctx);
            int[] ids = manager.getAppWidgetIds(
                    new ComponentName(ctx,
                            CalendarWidgetProvider.class));
            for (int id : ids) updateWidget(ctx, manager, id);
        } catch (RuntimeException e) {
            WidgetLog.log(ctx, "widget",
                    "calendar updateAll failed "
                            + e.getClass().getSimpleName());
        }
    }

    static void updateWidget(Context ctx,
            AppWidgetManager manager, int appWidgetId) {
        try {
            manager.updateAppWidget(appWidgetId,
                    buildRemoteViews(ctx, manager, appWidgetId));
        } catch (RuntimeException e) {
            WidgetLog.log(ctx, "widget",
                    "calendar update id=" + appWidgetId
                            + " failed "
                            + e.getClass().getSimpleName());
            // Render-failure fallback: the permission
            // prompt layout as a simple tappable label
            // instead of a launcher load error.
            try {
                RemoteViews root = new RemoteViews(
                        ctx.getPackageName(),
                        R.layout.widget_calendar);
                root.setViewVisibility(
                        R.id.widget_cal_permission,
                        View.VISIBLE);
                root.setTextViewText(
                        R.id.widget_cal_permission,
                        "カレンダー（タップで開く）");
                root.setViewVisibility(
                        R.id.widget_cal_weekdays, View.GONE);
                root.setViewVisibility(
                        R.id.widget_cal_weeks, View.GONE);
                root.setOnClickPendingIntent(
                        R.id.widget_cal_permission,
                        clickPendingIntent(ctx, appWidgetId,
                                4, KIND_PERMISSION, 0));
                manager.updateAppWidget(appWidgetId, root);
            } catch (RuntimeException ignored) {
            }
        }
    }

    static RemoteViews buildRemoteViews(Context ctx,
            AppWidgetManager manager, int appWidgetId) {
        String pkg = ctx.getPackageName();
        RemoteViews root = new RemoteViews(pkg,
                R.layout.widget_calendar);
        long[] state = loadState(ctx, appWidgetId);
        int weeks = (int) state[0];
        long today = todayEpochDay();
        long start = Logic.calendarResolveStart(state[1],
                today);
        int todayYear = Logic.calendarCivil(today)[0];
        root.setTextViewText(R.id.widget_cal_title,
                Logic.calendarRangeTitle(start, weeks,
                        todayYear));
        root.setOnClickPendingIntent(R.id.widget_cal_title,
                clickPendingIntent(ctx, appWidgetId, 0,
                        KIND_TODAY, 0));
        root.setOnClickPendingIntent(R.id.widget_cal_prev,
                clickPendingIntent(ctx, appWidgetId, 1,
                        KIND_PREV, 0));
        root.setOnClickPendingIntent(R.id.widget_cal_next,
                clickPendingIntent(ctx, appWidgetId, 2,
                        KIND_NEXT, 0));
        // Prev is inert at the current week (never page
        // into past weeks); dim it so it reads that way.
        root.setTextColor(R.id.widget_cal_prev,
                start <= Logic.calendarWeekStart(today)
                        ? Color.rgb(95, 104, 117)
                        : Color.rgb(248, 250, 252));

        if (!hasPermission(ctx)) {
            root.setViewVisibility(R.id.widget_cal_permission,
                    View.VISIBLE);
            root.setViewVisibility(R.id.widget_cal_weekdays,
                    View.GONE);
            root.setViewVisibility(R.id.widget_cal_weeks,
                    View.GONE);
            root.setOnClickPendingIntent(
                    R.id.widget_cal_permission,
                    clickPendingIntent(ctx, appWidgetId, 4,
                            KIND_PERMISSION, 0));
            return root;
        }
        root.setViewVisibility(R.id.widget_cal_permission,
                View.GONE);
        root.setViewVisibility(R.id.widget_cal_weekdays,
                View.VISIBLE);
        root.setViewVisibility(R.id.widget_cal_weeks,
                View.VISIBLE);

        // AppWidgetOptions reports both orientations at
        // once: portrait is MIN_WIDTH x MAX_HEIGHT,
        // landscape is MAX_WIDTH x MIN_HEIGHT
        // (Logic.widgetSizeDp).
        boolean landscape = ctx.getResources()
                .getConfiguration().orientation
                == android.content.res.Configuration
                        .ORIENTATION_LANDSCAPE;
        int[] sizeDp = Logic.widgetSizeDp(landscape,
                widgetOptionDp(manager, appWidgetId,
                        AppWidgetManager
                                .OPTION_APPWIDGET_MIN_WIDTH),
                widgetOptionDp(manager, appWidgetId,
                        AppWidgetManager
                                .OPTION_APPWIDGET_MAX_WIDTH),
                widgetOptionDp(manager, appWidgetId,
                        AppWidgetManager
                                .OPTION_APPWIDGET_MIN_HEIGHT),
                widgetOptionDp(manager, appWidgetId,
                        AppWidgetManager
                                .OPTION_APPWIDGET_MAX_HEIGHT));
        int widthDp = sizeDp[0];
        int heightDp = sizeDp[1];

        // Weekday header row.
        root.removeAllViews(R.id.widget_cal_weekdays);
        RemoteViews corner = new RemoteViews(pkg,
                R.layout.widget_calendar_weeknum);
        corner.setTextViewText(R.id.widget_cal_weeknum, "");
        root.addView(R.id.widget_cal_weekdays, corner);
        for (int i = 0; i < WEEKDAY_LABELS.length; i++) {
            // Monday hugs the inner side of its cell so
            // the overlaid month label does not collide
            // with it. Sunday does the same on narrow
            // widgets, where a centred label would sit
            // under the next arrow; on wide ones the
            // centred label clears both arrows and the
            // left-aligned one would hit the prev arrow.
            int layout = i == 0
                    ? R.layout.widget_calendar_weekday_first
                    : i == WEEKDAY_LABELS.length - 1
                            && widthDp > 0 && widthDp < 360
                            ? R.layout
                                    .widget_calendar_weekday_last
                            : R.layout.widget_calendar_weekday;
            RemoteViews cell = new RemoteViews(pkg, layout);
            cell.setTextViewText(R.id.widget_cal_weekday,
                    WEEKDAY_LABELS[i]);
            root.addView(R.id.widget_cal_weekdays, cell);
        }
        // Taller widget (or fewer weeks) = more chip
        // lanes per day instead of taller empty rows.
        int lanes = Logic.calendarLaneCount(heightDp, weeks);

        List<Logic.CalendarEvent> events =
                queryEvents(ctx, start, weeks);
        int[][] overflow = new int[weeks][7];
        Logic.CalendarChip[][][] cells =
                Logic.calendarAssign(events, start, weeks,
                        lanes, overflow);

        float density = ctx.getResources()
                .getDisplayMetrics().density;
        if (widthDp <= 0) widthDp = 360;
        // Cell width estimate: root padding 16dp and the
        // 16dp week-number column come off the top.
        int cellPx = Math.max(24, Math.round(
                (widthDp - 32) / 7f * density));
        int chipPx = Math.max(10, Math.round(11 * density));

        root.removeAllViews(R.id.widget_cal_weeks);
        int clickIndex = 10;
        for (int w = 0; w < weeks; w++) {
            RemoteViews row = new RemoteViews(pkg,
                    R.layout.widget_row);
            RemoteViews weekNum = new RemoteViews(pkg,
                    R.layout.widget_calendar_weeknum);
            weekNum.setTextViewText(R.id.widget_cal_weeknum,
                    String.valueOf(Logic.calendarWeekNumber(
                            start + w * 7L)));
            row.addView(R.id.widget_row, weekNum);
            for (int c = 0; c < 7; c++) {
                long day = start + w * 7L + c;
                row.addView(R.id.widget_row, dayCell(ctx,
                        appWidgetId, clickIndex++, day, today,
                        w == 0 && c == 0, cells[w][c],
                        overflow[w][c], lanes, cellPx, chipPx,
                        density));
            }
            root.addView(R.id.widget_cal_weeks, row);
        }
        return root;
    }

    private static RemoteViews dayCell(Context ctx,
            int appWidgetId, int clickIndex, long day,
            long today, boolean firstCell,
            Logic.CalendarChip[] chips, int overflow,
            int lanes, int cellPx, int chipPx,
            float density) {
        RemoteViews cell = new RemoteViews(
                ctx.getPackageName(),
                R.layout.widget_calendar_cell);
        int[] civil = Logic.calendarCivil(day);
        cell.setTextViewText(R.id.widget_cal_date,
                Logic.calendarDateLabel(day, firstCell));
        // Wider month-prefixed labels (12/21, 1/1) need a
        // smaller size and wider field than a plain day.
        boolean prefixed = firstCell || civil[2] == 1;
        cell.setTextViewTextSize(R.id.widget_cal_date,
                android.util.TypedValue.COMPLEX_UNIT_SP,
                prefixed ? 9f : 11f);
        if (day == today) {
            cell.setInt(R.id.widget_cal_date,
                    "setBackgroundResource",
                    R.drawable.widget_cal_today_bg);
            cell.setTextColor(R.id.widget_cal_date,
                    Color.rgb(25, 28, 34));
        } else {
            cell.setInt(R.id.widget_cal_date,
                    "setBackgroundResource", 0);
            // Days before today (earlier this week) dim.
            cell.setTextColor(R.id.widget_cal_date,
                    day < today
                            ? Color.rgb(95, 104, 117)
                            : Color.rgb(248, 250, 252));
        }
        int[] chipIds = {R.id.widget_cal_chip1,
                R.id.widget_cal_chip2, R.id.widget_cal_chip3,
                R.id.widget_cal_chip4, R.id.widget_cal_chip5};
        for (int i = 0; i < chipIds.length; i++) {
            Logic.CalendarChip chip =
                    i < chips.length ? chips[i] : null;
            if (i >= lanes) {
                // Beyond this height's lane count: gone,
                // so no dead space under the chips.
                cell.setViewVisibility(chipIds[i],
                        View.GONE);
            } else if (chip == null) {
                // Empty lane within the count: invisible
                // keeps every cell (and row) one height.
                cell.setViewVisibility(chipIds[i],
                        View.INVISIBLE);
            } else {
                cell.setViewVisibility(chipIds[i],
                        View.VISIBLE);
                cell.setImageViewBitmap(chipIds[i],
                        chipBitmap(chip, cellPx, chipPx,
                                density));
            }
        }
        cell.setViewVisibility(R.id.widget_cal_overflow,
                overflow > 0 ? View.VISIBLE : View.INVISIBLE);
        cell.setOnClickPendingIntent(
                R.id.widget_cal_cell_root,
                clickPendingIntent(ctx, appWidgetId,
                        clickIndex, KIND_DAY, day));
        return cell;
    }

    /** One chip/bar segment as a bitmap: calendar-colour
     *  rounded rect (square on bar continuation sides so
     *  segments join), white title truncated to fit. */
    private static Bitmap chipBitmap(Logic.CalendarChip chip,
            int widthPx, int heightPx, float density) {
        Bitmap bmp = Bitmap.createBitmap(widthPx, heightPx,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bmp);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        int color = chip.event.color;
        if (color == 0) color = Color.rgb(94, 110, 130);
        paint.setColor(color);
        float inset = chip.bar ? 0f : 0.5f * density;
        float radius = 3f * density;
        RectF rect = new RectF(inset, 0, widthPx - inset,
                heightPx);
        float left = chip.bar && !chip.barStart ? 0 : radius;
        float right = chip.bar && !chip.barEnd ? 0 : radius;
        float[] radii = {left, left, right, right,
                right, right, left, left};
        android.graphics.Path path =
                new android.graphics.Path();
        path.addRoundRect(rect, radii,
                android.graphics.Path.Direction.CW);
        canvas.drawPath(path, paint);
        if (chip.showTitle && !chip.event.title.isEmpty()) {
            Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
            text.setColor(Color.WHITE);
            // 7dp text + 2dp padding fits ~6 full-width
            // characters in a ~45dp cell (Google-widget
            // density); 9dp truncated at ~4.
            text.setTextSize(7f * density);
            float pad = 2f * density;
            String title = chip.event.title;
            if (!chip.bar) {
                float avail = widthPx - inset * 2 - pad * 2;
                if (text.measureText(title) > avail) {
                    int cut = text.breakText(title, true,
                            avail, null);
                    title = title.substring(0,
                            Math.max(0, cut - 1)) + "…";
                }
            }
            Paint.FontMetrics fm = text.getFontMetrics();
            float y = heightPx / 2f
                    - (fm.ascent + fm.descent) / 2f;
            // Bar titles draw at a negative offset on
            // continuation cells, so the text reads across
            // the whole bar (clipped per cell bitmap).
            canvas.drawText(title,
                    inset + pad - chip.barIndex * widthPx,
                    y, text);
        }
        return bmp;
    }

    // ---- event query ----

    /** Events overlapping [start, start + weeks*7) from
     *  visible calendars, recurrences expanded. All-day
     *  instances carry UTC-midnight begin/end; timed ones
     *  local instants — both reduce to epoch days here. */
    private static List<Logic.CalendarEvent> queryEvents(
            Context ctx, long start, int weeks) {
        List<Logic.CalendarEvent> out = new ArrayList<>();
        long rangeStart = localMidnightMillis(start);
        long rangeEnd = localMidnightMillis(start + weeks * 7L);
        Uri uri = CalendarContract.Instances.CONTENT_URI
                .buildUpon()
                .appendPath(String.valueOf(rangeStart))
                .appendPath(String.valueOf(rangeEnd))
                .build();
        String[] projection = {
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.ALL_DAY,
                CalendarContract.Instances.DISPLAY_COLOR};
        Cursor cursor = null;
        try {
            try {
                cursor = ctx.getContentResolver().query(uri,
                        projection,
                        CalendarContract.Calendars.VISIBLE
                                + " = 1",
                        null, null);
            } catch (RuntimeException e) {
                // Provider without the visible column in
                // Instances: fall back to unfiltered.
                cursor = ctx.getContentResolver().query(uri,
                        projection, null, null, null);
            }
            if (cursor == null) return out;
            while (cursor.moveToNext()) {
                String title = cursor.getString(0);
                long begin = cursor.getLong(1);
                long end = cursor.getLong(2);
                boolean allDay = cursor.getInt(3) != 0;
                int color = cursor.getInt(4);
                long startDay;
                long endDay;
                if (allDay) {
                    startDay = Math.floorDiv(begin, 86400000L);
                    endDay = Math.floorDiv(
                            Math.max(begin, end - 1), 86400000L);
                } else {
                    startDay = localEpochDay(begin);
                    endDay = localEpochDay(
                            Math.max(begin, end - 1));
                }
                out.add(new Logic.CalendarEvent(title, color,
                        startDay, endDay, allDay, begin));
            }
        } catch (RuntimeException e) {
            WidgetLog.log(ctx, "widget",
                    "calendar query failed "
                            + e.getClass().getSimpleName());
        } finally {
            if (cursor != null) cursor.close();
        }
        return out;
    }

    // ---- clicks ----

    static void handleClick(Context ctx, int appWidgetId,
            String kind, long day) {
        if (kind == null) return;
        long[] state = loadState(ctx, appWidgetId);
        int weeks = (int) state[0];
        long today = todayEpochDay();
        long start = Logic.calendarResolveStart(state[1],
                today);
        if (KIND_PREV.equals(kind)) {
            long current = Logic.calendarWeekStart(today);
            saveState(ctx, appWidgetId, weeks,
                    Math.max(current, start - 7));
            updateWidget(ctx,
                    AppWidgetManager.getInstance(ctx),
                    appWidgetId);
        } else if (KIND_NEXT.equals(kind)) {
            saveState(ctx, appWidgetId, weeks, start + 7);
            updateWidget(ctx,
                    AppWidgetManager.getInstance(ctx),
                    appWidgetId);
        } else if (KIND_TODAY.equals(kind)) {
            saveState(ctx, appWidgetId, weeks,
                    Logic.calendarWeekStart(today));
            updateWidget(ctx,
                    AppWidgetManager.getInstance(ctx),
                    appWidgetId);
        } else if (KIND_DAY.equals(kind)) {
            openDay(ctx, appWidgetId, day);
        } else if (KIND_PERMISSION.equals(kind)) {
            Intent intent = new Intent(ctx, MainActivity.class)
                    .setAction(Intent.ACTION_VIEW)
                    .putExtra("requestCalendarPermission", true)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                            | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            launch(ctx, intent, "アプリを開けませんでした");
        }
    }

    /** Open the tapped day in the app this instance is
     *  configured for (Logic.calendarOpenTarget decides):
     *  auto ("default") is the generic dated intent, a
     *  chosen app gets the dated intent addressed to
     *  it, and the legacy "auto" value still prefers
     *  Lifebear. Addressed attempts fall back to
     *  that app's plain launch, then to the generic
     *  dated intent and a plain calendar-category launch,
     *  with a toast when no calendar app exists. Only
     *  the choice kind is logged, never the package. */
    private static void openDay(Context ctx, int appWidgetId,
            long epochDay) {
        long millis = localMidnightMillis(epochDay)
                + 12L * 3600000L;
        String choice = loadOpenChoice(ctx, appWidgetId);
        String kind = Logic.calendarOpenKind(choice);
        String chosenPkg = Logic.calendarOpenPackage(choice);
        PackageManager pm = ctx.getPackageManager();
        Intent lifebearLaunch =
                pm.getLaunchIntentForPackage(LIFEBEAR_PACKAGE);
        Intent chosenLaunch = chosenPkg == null ? null
                : pm.getLaunchIntentForPackage(chosenPkg);
        // A chosen app counts as present when it can be
        // launched plainly or answers the dated intent,
        // even if it has no launcher entry.
        boolean chosenPresent = chosenLaunch != null
                || (chosenPkg != null
                        && datedIntent(millis, chosenPkg)
                                .resolveActivity(pm) != null);
        String target = Logic.calendarOpenTarget(choice,
                lifebearLaunch != null, chosenPresent);
        String addressedPkg = null;
        Intent addressedLaunch = null;
        if (Logic.CALENDAR_OPEN_LIFEBEAR.equals(target)) {
            addressedPkg = LIFEBEAR_PACKAGE;
            addressedLaunch = lifebearLaunch;
        } else if (Logic.CALENDAR_OPEN_CHOSEN.equals(
                target)) {
            addressedPkg = chosenPkg;
            addressedLaunch = chosenLaunch;
        }
        if (addressedPkg != null) {
            if (launchQuiet(ctx,
                    datedIntent(millis, addressedPkg))) {
                WidgetLog.log(ctx, "widget",
                        "calendar open day ok via=widget"
                                + " open=" + kind);
                return;
            }
            if (addressedLaunch != null) {
                addressedLaunch.addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK);
                if (launchQuiet(ctx, addressedLaunch)) {
                    WidgetLog.log(ctx, "widget",
                            "calendar open day fallback"
                                    + " via=widget open="
                                    + kind);
                    return;
                }
            }
        }
        if (launchQuiet(ctx, datedIntent(millis, null))) {
            WidgetLog.log(ctx, "widget",
                    "calendar open day ok via=widget"
                            + " open=" + kind);
            return;
        }
        Intent launch = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_APP_CALENDAR)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (launchQuiet(ctx, launch)) {
            WidgetLog.log(ctx, "widget",
                    "calendar open day fallback via=widget"
                            + " open=" + kind);
            return;
        }
        Toast.makeText(ctx,
                "カレンダーアプリが見つかりませんでした",
                Toast.LENGTH_LONG).show();
        WidgetLog.log(ctx, "widget",
                "calendar app missing via=widget"
                        + " open=" + kind);
    }

    /** Dated calendar intent for one day; addressed to
     *  one package when pkg is non-null. */
    private static Intent datedIntent(long millis,
            String pkg) {
        Intent dated = new Intent(Intent.ACTION_VIEW,
                Uri.parse("content://com.android.calendar"
                        + "/time/" + millis));
        if (pkg != null) dated.setPackage(pkg);
        dated.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        return dated;
    }

    private static boolean launchQuiet(Context ctx,
            Intent intent) {
        try {
            if (intent.resolveActivity(
                    ctx.getPackageManager()) == null) {
                return false;
            }
            ctx.startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private static boolean launch(Context ctx, Intent intent,
            String failToast) {
        try {
            ctx.startActivity(intent);
            return true;
        } catch (RuntimeException e) {
            WidgetLog.log(ctx, "widget",
                    "calendar launch failed "
                            + e.getClass().getSimpleName()
                            + " via=widget");
            Toast.makeText(ctx, failToast,
                    Toast.LENGTH_LONG).show();
            return false;
        }
    }

    private static PendingIntent clickPendingIntent(
            Context ctx, int appWidgetId, int index,
            String kind, long day) {
        Intent click = new Intent(ctx,
                CalendarWidgetClickReceiver.class);
        click.setAction(ACTION_CLICK);
        click.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                appWidgetId);
        click.putExtra(EXTRA_KIND, kind);
        click.putExtra(EXTRA_DAY, day);
        click.setData(Uri.parse(
                "homewidgets-widget://calendar/" + appWidgetId
                        + "/" + index));
        return PendingIntent.getBroadcast(ctx,
                appWidgetId * 100 + index, click,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    // ---- date helpers ----

    static long todayEpochDay() {
        Calendar cal = Calendar.getInstance();
        return Logic.calendarEpochDay(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH));
    }

    private static long localMidnightMillis(long epochDay) {
        int[] c = Logic.calendarCivil(epochDay);
        Calendar cal = Calendar.getInstance();
        cal.clear();
        cal.set(c[0], c[1] - 1, c[2]);
        return cal.getTimeInMillis();
    }

    private static long localEpochDay(long millis) {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(millis);
        return Logic.calendarEpochDay(
                cal.get(Calendar.YEAR),
                cal.get(Calendar.MONTH) + 1,
                cal.get(Calendar.DAY_OF_MONTH));
    }

    private static int widgetOptionDp(AppWidgetManager manager,
            int appWidgetId, String key) {
        try {
            android.os.Bundle options =
                    manager.getAppWidgetOptions(appWidgetId);
            return options != null ? options.getInt(key, 0) : 0;
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
