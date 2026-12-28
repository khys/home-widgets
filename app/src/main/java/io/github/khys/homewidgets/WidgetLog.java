package io.github.khys.homewidgets;

import android.content.Context;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Widget event log (files/widget.log), included in the
 * diagnostic report. Lines carry states and error classes
 * only: never event titles, never the names or packages of
 * the apps a shortcut tile launches, never account data.
 * E-mail-like strings are masked before writing.
 */
final class WidgetLog {
    private WidgetLog() {}

    private static final String FILE = "widget.log";
    private static final int MAX_CHARS = 20000;

    static synchronized void log(Context ctx, String tag,
            String message) {
        try {
            File file = new File(ctx.getFilesDir(), FILE);
            String stamp = new SimpleDateFormat(
                    "yyyy-MM-dd HH:mm:ss", Locale.JAPAN)
                    .format(new Date());
            String line = stamp + " [" + tag + "] "
                    + Logic.maskSensitive(message) + "\n";
            String next = Logic.trimLog(read(file) + line,
                    MAX_CHARS);
            try (FileOutputStream out =
                    new FileOutputStream(file)) {
                out.write(next.getBytes(
                        StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // Logging must never break a widget update.
        }
    }

    static String readAll(Context ctx) {
        return read(new File(ctx.getFilesDir(), FILE));
    }

    private static String read(File file) {
        try (FileInputStream in = new FileInputStream(file)) {
            byte[] buf = new byte[(int) Math.min(
                    file.length(), 200000)];
            int n = in.read(buf);
            return n <= 0 ? "" : new String(buf, 0, n,
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }
}
