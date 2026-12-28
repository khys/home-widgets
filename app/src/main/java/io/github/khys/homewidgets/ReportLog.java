package io.github.khys.homewidgets;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.appwidget.AppWidgetManager;
import android.content.ComponentName;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** On-device event/crash log plus the diagnostic report
 *  text. The report carries states and counts only: no
 *  calendar event titles, no shortcut tile app names or
 *  packages, no account data. It is sent when the user
 *  taps the report button; a recorded crash is sent
 *  automatically on the next launch (ReportDispatch). */
public final class ReportLog {
    private ReportLog() {}

    private static final String EVENTS = "events.log";
    private static final String CRASH = "crash.log";
    private static final int MAX_EVENTS_CHARS = 20000;

    private static String stamp() {
        return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.JAPAN)
                .format(new Date());
    }

    public static synchronized void log(Context ctx, String event) {
        try {
            File f = new File(ctx.getFilesDir(), EVENTS);
            String existing = read(f);
            String next = existing + stamp() + " " + event + "\n";
            if (next.length() > MAX_EVENTS_CHARS) {
                next = next.substring(next.length() - MAX_EVENTS_CHARS);
                int nl = next.indexOf('\n');
                if (nl >= 0) next = next.substring(nl + 1);
            }
            write(f, next);
        } catch (Exception ignored) {
            // Logging must never crash the app.
        }
    }

    public static void recordCrash(Context ctx, Thread thread,
                                   Throwable error) {
        try {
            StringWriter sw = new StringWriter();
            error.printStackTrace(new PrintWriter(sw));
            write(new File(ctx.getFilesDir(), CRASH),
                    "---- " + stamp() + " thread=" + thread.getName()
                            + "\n" + sw);
        } catch (Exception ignored) {
        }
    }

    public static boolean hasCrash(Context ctx) {
        File f = new File(ctx.getFilesDir(), CRASH);
        return f.exists() && f.length() > 0;
    }

    public static void clearCrash(Context ctx) {
        try {
            new File(ctx.getFilesDir(), CRASH).delete();
        } catch (Exception ignored) {
        }
    }

    private static int widgetCount(Context ctx,
            Class<?> provider) {
        try {
            return AppWidgetManager.getInstance(ctx)
                    .getAppWidgetIds(new ComponentName(ctx,
                            provider)).length;
        } catch (RuntimeException e) {
            return -1;
        }
    }

    private static String tail(String text, int maxChars) {
        return text.length() <= maxChars ? text
                : text.substring(text.length() - maxChars);
    }

    private static String read(File f) {
        try (FileInputStream in = new FileInputStream(f)) {
            byte[] buf = new byte[(int) Math.min(f.length(), 200000)];
            int n = in.read(buf);
            return n <= 0 ? "" : new String(buf, 0, n,
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static void write(File f, String text) throws Exception {
        try (FileOutputStream out = new FileOutputStream(f)) {
            out.write(text.getBytes(StandardCharsets.UTF_8));
        }
    }

    /** snapshotJson is an optional state snapshot (may be
     *  null); it carries state only, never credentials. */
    public static String buildReport(Context ctx, String snapshotJson) {
        StringBuilder sb = new StringBuilder();
        sb.append("ホームウィジェット レポート\n");
        try {
            PackageInfo info = ctx.getPackageManager()
                    .getPackageInfo(ctx.getPackageName(), 0);
            long code = Build.VERSION.SDK_INT >= 28
                    ? info.getLongVersionCode() : info.versionCode;
            sb.append("version: ").append(info.versionName)
                    .append(" (").append(code).append(")\n");
        } catch (Exception ignored) {
            sb.append("version: unknown\n");
        }
        sb.append("package: ").append(ctx.getPackageName()).append('\n');
        sb.append("device: ").append(Build.MANUFACTURER).append(' ')
                .append(Build.MODEL).append('\n');
        sb.append("android: ").append(Build.VERSION.RELEASE)
                .append(" (SDK ").append(Build.VERSION.SDK_INT)
                .append(")\n");
        sb.append("state: calendarPermission=")
                .append(ctx.checkSelfPermission(
                        Manifest.permission.READ_CALENDAR)
                        == PackageManager.PERMISSION_GRANTED)
                .append(" calendarWidgets=")
                .append(widgetCount(ctx,
                        CalendarWidgetProvider.class))
                .append(" shortcutWidgets=")
                .append(widgetCount(ctx,
                        ShortcutWidgetProvider.class))
                .append('\n');
        if (snapshotJson != null && !snapshotJson.isEmpty()) {
            sb.append("\n[snapshot]\n").append(snapshotJson).append('\n');
        }
        String crash = read(new File(ctx.getFilesDir(), CRASH));
        sb.append("\n[crash]\n").append(crash.isEmpty() ? "(none)\n" : crash);
        String widgetLog = read(new File(ctx.getFilesDir(),
                "widget.log"));
        sb.append("\n[widget]\n")
                .append(widgetLog.isEmpty() ? "(none)\n"
                        : tail(widgetLog, 8000));
        String events = read(new File(ctx.getFilesDir(), EVENTS));
        sb.append("\n[events]\n")
                .append(events.isEmpty() ? "(none)\n" : events);
        return sb.toString();
    }
}
