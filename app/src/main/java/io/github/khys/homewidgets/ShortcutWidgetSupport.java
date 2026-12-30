package io.github.khys.homewidgets;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.view.View;
import android.widget.RemoteViews;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.List;

/**
 * App-shortcut widget engine: a dark grid of app tiles
 * (icon + label), each tap launching that app. This is
 * the tile half of the former combined card widget, on
 * its own: no settings pills, no debugging toggles.
 *
 * Each placed instance stores its chosen tile packages
 * and tile count per appWidgetId (Logic.ShortcutConfig);
 * the cell size caps how many render
 * (Logic.shortcutLayout). A fresh instance with no stored
 * config shows the default tiles — the device's own
 * calendar / browser / maps / mail / messaging / gallery
 * apps, resolved by role at render time, all shown — so
 * the widget is complete before any configuration. The
 * configure screen can replace them with any installed
 * launcher app.
 *
 * Tiles whose app has been uninstalled are skipped at
 * render time. Clicks come back as broadcasts to the
 * non-exported ShortcutWidgetClickReceiver. The log
 * records outcomes only, never which app a tile launches.
 */
final class ShortcutWidgetSupport {
    private ShortcutWidgetSupport() {}

    static final String ACTION_CLICK =
            "io.github.khys.homewidgets.action.SHORTCUT_CLICK";
    static final String EXTRA_PACKAGE = "tilePackage";

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("homewidgets",
                Context.MODE_PRIVATE);
    }

    // ---- config storage ----

    static boolean hasConfig(Context ctx, int appWidgetId) {
        return prefs(ctx).contains(
                Logic.shortcutConfigPrefKey(appWidgetId));
    }

    /** Stored config, or the default tiles for a fresh
     *  instance that has never been configured. */
    static Logic.ShortcutConfig loadConfig(Context ctx,
            int appWidgetId) {
        if (!hasConfig(ctx, appWidgetId)) {
            return new Logic.ShortcutConfig(
                    defaultTilePackages(ctx),
                    Logic.TILE_COUNT_DEFAULT);
        }
        return Logic.shortcutConfigFromJson(prefs(ctx)
                .getString(Logic.shortcutConfigPrefKey(
                        appWidgetId), null));
    }

    static void saveConfig(Context ctx, int appWidgetId,
            Logic.ShortcutConfig config) {
        prefs(ctx).edit().putString(
                Logic.shortcutConfigPrefKey(appWidgetId),
                Logic.shortcutConfigToJson(config)).apply();
    }

    static void deleteConfig(Context ctx, int appWidgetId) {
        prefs(ctx).edit().remove(
                Logic.shortcutConfigPrefKey(appWidgetId))
                .apply();
    }

    /** Default tiles: the device's default app for each
     *  role in Logic.DEFAULT_TILE_CATEGORIES, resolved by
     *  intent category so no package name is baked in.
     *  Roles with no handler, and duplicates, are skipped.
     *  Falls back to this app itself so a fresh widget is
     *  never empty. */
    static String[] defaultTilePackages(Context ctx) {
        List<String> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        for (String kind : Logic.DEFAULT_TILE_CATEGORIES) {
            String category = categoryFor(kind);
            if (category == null) continue;
            Intent intent = new Intent(Intent.ACTION_MAIN)
                    .addCategory(category);
            ResolveInfo info = pm.resolveActivity(intent,
                    PackageManager.MATCH_DEFAULT_ONLY);
            if (info != null && info.activityInfo != null) {
                String pkg = info.activityInfo.packageName;
                if (Logic.isValidPackageName(pkg)
                        && !out.contains(pkg)
                        && !ctx.getPackageName().equals(pkg)) {
                    out.add(pkg);
                }
            }
        }
        if (out.isEmpty()) out.add(ctx.getPackageName());
        return out.toArray(new String[0]);
    }

    private static String categoryFor(String kind) {
        switch (kind) {
            case "calendar":
                return Intent.CATEGORY_APP_CALENDAR;
            case "browser":
                return Intent.CATEGORY_APP_BROWSER;
            case "maps":
                return Intent.CATEGORY_APP_MAPS;
            case "mail":
                return Intent.CATEGORY_APP_EMAIL;
            case "messaging":
                return Intent.CATEGORY_APP_MESSAGING;
            case "gallery":
                return Intent.CATEGORY_APP_GALLERY;
            default:
                return null;
        }
    }

    /** Installed launcher apps as {package, label} rows,
     *  label-sorted, this app excluded (a tile launching
     *  the widget app itself is not useful). Used by the
     *  configure screen. */
    static List<String[]> launcherApps(Context ctx) {
        List<String[]> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        Intent intent = new Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(
                intent, 0);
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
        out.sort((a, b) -> a[1].compareToIgnoreCase(b[1]));
        return out;
    }

    // ---- rendering ----

    static void updateAll(Context ctx) {
        try {
            AppWidgetManager manager =
                    AppWidgetManager.getInstance(ctx);
            int[] ids = manager.getAppWidgetIds(
                    new ComponentName(ctx,
                            ShortcutWidgetProvider.class));
            for (int id : ids) updateWidget(ctx, manager, id);
        } catch (RuntimeException e) {
            WidgetLog.log(ctx, "widget",
                    "shortcut updateAll failed "
                            + e.getClass().getSimpleName());
        }
    }

    static void updateWidget(Context ctx,
            AppWidgetManager manager, int appWidgetId) {
        try {
            manager.updateAppWidget(appWidgetId,
                    buildRemoteViews(ctx, manager,
                            appWidgetId));
        } catch (RuntimeException e) {
            WidgetLog.log(ctx, "widget",
                    "shortcut update id=" + appWidgetId
                            + " failed "
                            + e.getClass().getSimpleName());
            // Render-failure fallback: a simple tappable
            // label instead of a launcher load error.
            try {
                manager.updateAppWidget(appWidgetId,
                        fallbackRemoteViews(ctx, appWidgetId));
            } catch (RuntimeException ignored) {
            }
        }
    }

    /** One resolved tile: package, label, icon bitmap. */
    private static final class Tile {
        final String pkg;
        final String label;
        Tile(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    /** Configured tiles resolved against installed apps:
     *  a tile whose app is gone (or has no launcher entry)
     *  is skipped, the rest keep config order. */
    private static List<Tile> resolveTiles(Context ctx,
            Logic.ShortcutConfig config) {
        List<Tile> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        for (String pkg : config.tiles) {
            try {
                if (pm.getLaunchIntentForPackage(pkg)
                        == null) {
                    continue;
                }
                CharSequence label = pm.getApplicationLabel(
                        pm.getApplicationInfo(pkg, 0));
                out.add(new Tile(pkg, label == null
                        ? pkg : label.toString()));
            } catch (Exception e) {
                // Uninstalled since it was chosen: skip.
            }
        }
        return out;
    }

    static RemoteViews buildRemoteViews(Context ctx,
            AppWidgetManager manager, int appWidgetId) {
        Logic.ShortcutConfig config =
                loadConfig(ctx, appWidgetId);
        List<Tile> tiles = resolveTiles(ctx, config);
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
        int[] layout = Logic.shortcutLayout(widthDp,
                heightDp, config.tileCount, tiles.size());
        int columns = layout[0];
        int shown = layout[1];
        if (shown == 0) {
            RemoteViews root = new RemoteViews(
                    ctx.getPackageName(),
                    R.layout.widget_shortcut);
            root.setViewVisibility(R.id.widget_empty,
                    View.VISIBLE);
            root.setViewVisibility(R.id.widget_tiles,
                    View.GONE);
            root.setOnClickPendingIntent(R.id.widget_empty,
                    openAppPendingIntent(ctx, appWidgetId));
            return root;
        }
        int rows = (shown + columns - 1) / columns;
        int rowHeight = Logic.shortcutRowHeightDp(widthDp,
                heightDp, columns, rows);
        boolean capped = rowHeight > 0;
        int rowLayout = capped
                ? R.layout.widget_row_wrap
                : R.layout.widget_row;
        RemoteViews root = new RemoteViews(
                ctx.getPackageName(),
                capped ? R.layout.widget_shortcut_capped
                        : R.layout.widget_shortcut);
        if (!capped) {
            root.setViewVisibility(R.id.widget_empty,
                    View.GONE);
        }
        root.setViewVisibility(R.id.widget_tiles,
                View.VISIBLE);
        root.removeAllViews(R.id.widget_tiles);
        float density = ctx.getResources()
                .getDisplayMetrics().density;
        int iconPx = Math.round(30 * density);
        int clickIndex = 0;
        for (int rowStart = 0; rowStart < shown;
                rowStart += columns) {
            RemoteViews row = new RemoteViews(
                    ctx.getPackageName(), rowLayout);
            for (int cell = 0; cell < columns; cell++) {
                int i = rowStart + cell;
                if (i < shown) {
                    row.addView(R.id.widget_row,
                            tileViews(ctx, appWidgetId,
                                    clickIndex++,
                                    tiles.get(i), iconPx,
                                    capped ? rowHeight : 0));
                } else {
                    row.addView(R.id.widget_row,
                            new RemoteViews(
                                    ctx.getPackageName(),
                                    R.layout
                                            .widget_spacer));
                }
            }
            root.addView(R.id.widget_tiles, row);
        }
        return root;
    }

    /** Simple tappable label shown when rendering fails. */
    static RemoteViews fallbackRemoteViews(Context ctx,
            int appWidgetId) {
        RemoteViews root = new RemoteViews(
                ctx.getPackageName(),
                R.layout.widget_shortcut);
        root.setViewVisibility(R.id.widget_empty,
                View.VISIBLE);
        root.setTextViewText(R.id.widget_empty,
                "ホームウィジェット（タップで開く）");
        root.setViewVisibility(R.id.widget_tiles, View.GONE);
        root.setOnClickPendingIntent(R.id.widget_empty,
                openAppPendingIntent(ctx, appWidgetId));
        return root;
    }

    private static PendingIntent openAppPendingIntent(
            Context ctx, int appWidgetId) {
        Intent intent = new Intent(ctx, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                        | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        return PendingIntent.getActivity(ctx,
                appWidgetId * 100 + 99, intent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /** rowHeightDp > 0 caps the tile at that row height
     *  (tall layout; 3dp margins top and bottom are part
     *  of the row). setViewLayoutHeight needs API 31;
     *  below that the capped layout still wraps the tile
     *  at its content height instead of stretching. */
    private static RemoteViews tileViews(Context ctx,
            int appWidgetId, int index, Tile tile,
            int iconPx, int rowHeightDp) {
        RemoteViews view = new RemoteViews(
                ctx.getPackageName(),
                R.layout.widget_shortcut_tile);
        if (rowHeightDp > 0
                && android.os.Build.VERSION.SDK_INT >= 31) {
            view.setViewLayoutHeight(R.id.widget_tile_root,
                    rowHeightDp - 6,
                    android.util.TypedValue.COMPLEX_UNIT_DIP);
        }
        view.setTextViewText(R.id.widget_tile_label,
                tile.label);
        view.setContentDescription(R.id.widget_tile_root,
                tile.label);
        // Only @RemotableViewMethod methods may be called
        // through RemoteViews.setInt: ImageView.setMaxWidth
        // / setMaxHeight qualify, View.setMinimumWidth /
        // setMinimumHeight do not (the launcher then fails
        // the whole widget with "can't use method with
        // RemoteViews"). The icon's minimum size lives in
        // the tile layout as android:minWidth/minHeight.
        // tests/check-remoteviews-methods.py guards this.
        view.setInt(R.id.widget_tile_icon, "setMaxWidth",
                iconPx);
        view.setInt(R.id.widget_tile_icon, "setMaxHeight",
                iconPx);
        Bitmap icon = tileIconBitmap(ctx, tile.pkg,
                Logic.widgetAppIconBitmapEdgePx(30,
                        ctx.getResources().getDisplayMetrics()
                                .density));
        if (icon != null) {
            view.setImageViewBitmap(R.id.widget_tile_icon,
                    icon);
        } else {
            view.setImageViewResource(R.id.widget_tile_icon,
                    R.mipmap.ic_launcher);
        }
        view.setOnClickPendingIntent(R.id.widget_tile_root,
                clickPendingIntent(ctx, appWidgetId, index,
                        tile.pkg));
        return view;
    }

    /** Icon bitmap for a tile app: its own launcher icon
     *  from PackageManager, rounded like a launcher mask.
     *  Null when the icon cannot be read (the tile then
     *  shows this app's icon; the tap still launches). */
    static Bitmap tileIconBitmap(Context ctx, String pkg,
            int edgePx) {
        try {
            Drawable drawable = ctx.getPackageManager()
                    .getApplicationIcon(pkg);
            if (drawable == null) return null;
            Bitmap bitmap = Bitmap.createBitmap(edgePx,
                    edgePx, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(bitmap);
            drawable.setBounds(0, 0, edgePx, edgePx);
            drawable.draw(canvas);
            return roundedIcon(bitmap);
        } catch (Exception e) {
            return null;
        }
    }

    /** Round the corners like a launcher mask (~22%
     *  radius), so a square icon reads as an app icon. */
    private static Bitmap roundedIcon(Bitmap source) {
        Bitmap out = Bitmap.createBitmap(source.getWidth(),
                source.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(out);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        float radius = Math.min(source.getWidth(),
                source.getHeight()) * 0.22f;
        canvas.drawRoundRect(new RectF(0, 0,
                source.getWidth(), source.getHeight()),
                radius, radius, paint);
        paint.setXfermode(new PorterDuffXfermode(
                PorterDuff.Mode.SRC_IN));
        canvas.drawBitmap(source, 0, 0, paint);
        if (out != source) source.recycle();
        return out;
    }

    // ---- click handling ----

    static void handleClick(Context ctx, int appWidgetId,
            String pkg) {
        if (!Logic.isValidPackageName(pkg)) {
            WidgetLog.log(ctx, "widget",
                    "shortcut click unknown tile");
            return;
        }
        Intent intent = ctx.getPackageManager()
                .getLaunchIntentForPackage(pkg);
        if (intent == null) {
            WidgetLog.log(ctx, "widget",
                    "shortcut launch fail not-installed"
                            + " via=widget");
            Toast.makeText(ctx,
                    "このアプリはインストールされていません",
                    Toast.LENGTH_LONG).show();
            updateAll(ctx);
            return;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String error = launch(ctx, intent);
        WidgetLog.log(ctx, "widget",
                "shortcut launch "
                        + (error == null ? "ok"
                                : "fail " + error)
                        + " via=widget");
        if (error != null) {
            Toast.makeText(ctx, "アプリを開けませんでした",
                    Toast.LENGTH_LONG).show();
        }
    }

    private static String launch(Context ctx, Intent intent) {
        try {
            ctx.startActivity(intent);
            return null;
        } catch (RuntimeException e) {
            return e.getClass().getSimpleName();
        }
    }

    /** Tap PendingIntent for one tile. Distinct data per
     *  cell: PendingIntent equality ignores extras, so
     *  without this every tile would share the first
     *  tile's intent. */
    private static PendingIntent clickPendingIntent(
            Context ctx, int appWidgetId, int index,
            String pkg) {
        Intent click = new Intent(ctx,
                ShortcutWidgetClickReceiver.class);
        click.setAction(ACTION_CLICK);
        click.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                appWidgetId);
        click.putExtra(EXTRA_PACKAGE, pkg);
        click.setData(Uri.parse(
                "homewidgets-widget://shortcut/"
                        + appWidgetId + "/" + index));
        return PendingIntent.getBroadcast(ctx,
                appWidgetId * 100 + index, click,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    private static int widgetOptionDp(
            AppWidgetManager manager, int appWidgetId,
            String key) {
        try {
            android.os.Bundle options =
                    manager.getAppWidgetOptions(appWidgetId);
            return options != null ? options.getInt(key, 0)
                    : 0;
        } catch (RuntimeException e) {
            return 0;
        }
    }
}
