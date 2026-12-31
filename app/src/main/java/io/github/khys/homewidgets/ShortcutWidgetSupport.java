package io.github.khys.homewidgets;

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
 * render time. Rendering itself is Glance
 * (ShortcutGlanceWidget.kt); this class keeps
 * config storage, tile resolution, icons and click
 * handling. The log records outcomes only, never which
 * app a tile launches.
 */
final class ShortcutWidgetSupport {
    private ShortcutWidgetSupport() {}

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
        // Web tiles: fetch favicons in the background;
        // the widget redraws when they land.
        FaviconSupport.ensureFaviconsAsync(ctx, config);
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
    /** Label of one app, for the selected tiles shown
     *  before the full launcher list has loaded. Falls
     *  back to the package name when it cannot be read. */
    static String appLabel(Context ctx, String pkg) {
        try {
            PackageManager pm = ctx.getPackageManager();
            CharSequence label = pm.getApplicationLabel(
                    pm.getApplicationInfo(pkg, 0));
            return label == null ? pkg : label.toString();
        } catch (RuntimeException
                | PackageManager.NameNotFoundException e) {
            return pkg;
        }
    }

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
        // Glance: 再描画は ShortcutGlanceWidget 側。
        ShortcutGlanceWidgetKt.updateShortcutWidgetsAsync(ctx);
    }

    /** One resolved tile: an app (package + its label)
     *  or a website (URL + the user's display label).
     *  key() is the click identity; for web tiles it
     *  holds the URL and is never logged. */
    static final class Tile {
        public final Logic.TileEntry entry;
        public final String label;
        Tile(Logic.TileEntry entry, String label) {
            this.entry = entry;
            this.label = label;
        }
        public boolean isWeb() {
            return entry.isWeb();
        }
        public String key() {
            return entry.key();
        }
    }

    /** Configured tiles resolved for rendering, in config
     *  order with apps and websites mixed: an app tile
     *  whose app is gone (or has no launcher entry) is
     *  skipped; web tiles always resolve. Missing
     *  favicons are fetched in the background. */
    static List<Tile> resolveTiles(Context ctx,
            Logic.ShortcutConfig config) {
        List<Tile> out = new ArrayList<>();
        PackageManager pm = ctx.getPackageManager();
        for (Logic.TileEntry entry : config.entries) {
            if (entry.isWeb()) {
                out.add(new Tile(entry,
                        entry.displayLabel(entry.label)));
                continue;
            }
            try {
                if (pm.getLaunchIntentForPackage(entry.pkg)
                        == null) {
                    continue;
                }
                CharSequence label = pm.getApplicationLabel(
                        pm.getApplicationInfo(entry.pkg, 0));
                out.add(new Tile(entry, entry.displayLabel(
                        label == null ? entry.pkg
                                : label.toString())));
            } catch (Exception e) {
                // Uninstalled since it was chosen: skip.
            }
        }
        FaviconSupport.ensureFaviconsAsync(ctx, config);
        return out;
    }

    /** Icon bitmap for one tile: the app's launcher icon,
     *  or the cached favicon for a web tile (globe
     *  fallback until/unless the fetch lands). */
    static Bitmap tileIconBitmap(Context ctx, Tile tile,
            int edgePx) {
        if (tile.isWeb()) {
            Bitmap favicon = FaviconSupport.cachedIcon(
                    ctx, tile.entry.url, edgePx);
            return favicon != null ? roundedIcon(favicon)
                    : FaviconSupport.globeIcon(edgePx);
        }
        return tileIconBitmap(ctx, tile.entry.pkg, edgePx);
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

    /** Tile tap by click key ("app:<pkg>" or
     *  "web:<url>"). The log records the outcome and
     *  tile kind only — never the package, URL or
     *  label. */
    static void handleClick(Context ctx, int appWidgetId,
            String key) {
        if (key != null && key.startsWith("web:")) {
            openWebTile(ctx, key.substring(4));
            return;
        }
        String pkg = key != null && key.startsWith("app:")
                ? key.substring(4) : key;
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

    /** Open a web tile in the default browser. The URL
     *  was validated https-only at save time; re-check
     *  here so a stale or edited config cannot open
     *  anything else. */
    private static void openWebTile(Context ctx, String url) {
        if (Logic.validateWebTile("web", url) != null) {
            WidgetLog.log(ctx, "widget",
                    "shortcut web open fail invalid"
                            + " via=widget");
            Toast.makeText(ctx,
                    "このURLは開けません",
                    Toast.LENGTH_LONG).show();
            return;
        }
        Intent intent = new Intent(Intent.ACTION_VIEW,
                android.net.Uri.parse(
                        Logic.normalizeWebUrl(url)))
                .addCategory(Intent.CATEGORY_BROWSABLE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        String error = launch(ctx, intent);
        WidgetLog.log(ctx, "widget",
                "shortcut web open "
                        + (error == null ? "ok"
                                : "fail " + error)
                        + " via=widget");
        if (error != null) {
            Toast.makeText(ctx,
                    "ブラウザを開けませんでした",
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

}
