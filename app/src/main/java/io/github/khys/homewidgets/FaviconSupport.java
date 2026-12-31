package io.github.khys.homewidgets;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * Favicon fetching and on-device caching for web tiles.
 *
 * Icons come from the site itself only: first the
 * page's declared <link rel="icon"> (read from the
 * page HTML), then https://host/favicon.ico. No
 * third-party favicon service is ever contacted, and
 * every request stays on https (redirects to http are
 * refused). Results are cached under filesDir keyed by
 * a hash of the page URL, so widget updates never
 * refetch; a failure marker suppresses retries for a
 * week. Fetching runs on a background thread and the
 * widget redraws afterwards — rendering never blocks
 * on the network, and any failure just leaves the
 * globe fallback in place.
 *
 * URLs and labels are user data: nothing here logs
 * them, only success/failure counts.
 */
final class FaviconSupport {
    private FaviconSupport() {}

    private static final int TIMEOUT_MS = 5000;
    private static final int MAX_ICON_BYTES = 512 * 1024;
    private static final int MAX_HTML_BYTES = 512 * 1024;
    private static final long FAIL_RETRY_MS =
            7L * 24 * 60 * 60 * 1000;
    private static final Set<String> IN_FLIGHT =
            Collections.synchronizedSet(new HashSet<>());

    private static File cacheDir(Context ctx) {
        File dir = new File(ctx.getFilesDir(),
                "favicon-cache");
        //noinspection ResultOfMethodCallIgnored
        dir.mkdirs();
        return dir;
    }

    private static String cacheName(String pageUrl) {
        try {
            byte[] digest = MessageDigest
                    .getInstance("SHA-256")
                    .digest(pageUrl.getBytes(
                            StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 16; i++) {
                b.append(String.format("%02x", digest[i]));
            }
            return b.toString();
        } catch (Exception e) {
            return String.valueOf(pageUrl.hashCode());
        }
    }

    private static File iconFile(Context ctx, String url) {
        return new File(cacheDir(ctx),
                cacheName(url) + ".png");
    }

    private static File failFile(Context ctx, String url) {
        return new File(cacheDir(ctx),
                cacheName(url) + ".fail");
    }

    /** Cached favicon bitmap scaled to edgePx, or null
     *  when not fetched (yet) or the fetch failed. Never
     *  touches the network. */
    static Bitmap cachedIcon(Context ctx, String pageUrl,
            int edgePx) {
        File file = iconFile(ctx, pageUrl);
        if (!file.isFile()) return null;
        try (InputStream in = new FileInputStream(file)) {
            Bitmap bitmap = BitmapFactory.decodeStream(in);
            if (bitmap == null) return null;
            return scaleTo(bitmap, edgePx);
        } catch (Exception e) {
            return null;
        }
    }

    private static Bitmap scaleTo(Bitmap bitmap, int edgePx) {
        int[] dims = Logic.widgetScaledIconDims(
                bitmap.getWidth(), bitmap.getHeight(),
                edgePx);
        if (dims[0] <= 0) return null;
        if (dims[0] == bitmap.getWidth()
                && dims[1] == bitmap.getHeight()) {
            return bitmap;
        }
        Bitmap scaled = Bitmap.createScaledBitmap(
                bitmap, dims[0], dims[1], true);
        if (scaled != bitmap) bitmap.recycle();
        // Centre on a square canvas so the tile layout
        // matches app icons.
        Bitmap square = Bitmap.createBitmap(edgePx, edgePx,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(square);
        canvas.drawBitmap(scaled,
                (edgePx - dims[0]) / 2f,
                (edgePx - dims[1]) / 2f,
                new Paint(Paint.FILTER_BITMAP_FLAG));
        if (scaled != square) scaled.recycle();
        return square;
    }

    /** Globe fallback drawn locally (no asset needed):
     *  accent circle with meridian/parallel lines, in
     *  the widget's dark palette. */
    static Bitmap globeIcon(int edgePx) {
        Bitmap bitmap = Bitmap.createBitmap(edgePx, edgePx,
                Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        float cx = edgePx / 2f;
        float cy = edgePx / 2f;
        float r = edgePx * 0.42f;
        Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        fill.setColor(0xFF2E4A5F);
        canvas.drawCircle(cx, cy, r, fill);
        Paint line = new Paint(Paint.ANTI_ALIAS_FLAG);
        line.setStyle(Paint.Style.STROKE);
        line.setStrokeWidth(Math.max(1f, edgePx * 0.045f));
        line.setColor(0xFF9FD8EF);
        canvas.drawCircle(cx, cy, r, line);
        canvas.drawOval(new RectF(cx - r * 0.45f, cy - r,
                cx + r * 0.45f, cy + r), line);
        canvas.drawLine(cx - r, cy, cx + r, cy, line);
        float dy = r * 0.55f;
        float dx = (float) Math.sqrt(r * r - dy * dy);
        canvas.drawLine(cx - dx, cy - dy, cx + dx, cy - dy,
                line);
        canvas.drawLine(cx - dx, cy + dy, cx + dx, cy + dy,
                line);
        return bitmap;
    }

    /** Fetch favicons for any web tiles missing from the
     *  cache, in the background, then redraw the shortcut
     *  widgets. Safe to call on every render/save: cached
     *  and recently-failed URLs are skipped and duplicate
     *  in-flight fetches are suppressed. */
    static void ensureFaviconsAsync(Context ctx,
            Logic.ShortcutConfig config) {
        if (config == null || config.webTileCount() == 0) {
            return;
        }
        final Context app = ctx.getApplicationContext();
        final java.util.List<String> wanted =
                new java.util.ArrayList<>();
        for (Logic.TileEntry e : config.entries) {
            if (!e.isWeb()) continue;
            if (iconFile(app, e.url).isFile()) continue;
            File fail = failFile(app, e.url);
            if (fail.isFile()
                    && System.currentTimeMillis()
                            - fail.lastModified()
                            < FAIL_RETRY_MS) {
                continue;
            }
            if (IN_FLIGHT.add(e.url)) wanted.add(e.url);
        }
        if (wanted.isEmpty()) return;
        new Thread(() -> {
            int ok = 0;
            try {
                for (String url : wanted) {
                    try {
                        if (fetchAndCache(app, url)) ok++;
                    } catch (Exception ignored) {
                        // Marker written in fetchAndCache
                        // paths that get far enough; a hard
                        // failure just retries next render
                        // after the in-flight entry clears.
                    } finally {
                        IN_FLIGHT.remove(url);
                    }
                }
            } finally {
                WidgetLog.log(app, "widget",
                        "favicon fetch ok=" + ok
                                + " of=" + wanted.size());
                ShortcutWidgetSupport.updateAll(app);
            }
        }, "favicon-fetch").start();
    }

    /** Fetch one site's favicon into the cache. Returns
     *  true when an icon was stored. */
    private static boolean fetchAndCache(Context ctx,
            String pageUrl) {
        Bitmap icon = null;
        // 1) The icon the page declares.
        String declared = null;
        byte[] html = fetchBytes(pageUrl, MAX_HTML_BYTES,
                "text/html");
        if (html != null) {
            declared = Logic.parseFaviconHref(
                    new String(html, StandardCharsets.UTF_8),
                    pageUrl);
        }
        if (declared != null) {
            icon = decodeIcon(fetchBytes(declared,
                    MAX_ICON_BYTES, "image/*"));
        }
        // 2) The conventional /favicon.ico.
        if (icon == null) {
            String ico = Logic.faviconIcoUrl(pageUrl);
            if (ico != null && !ico.equals(declared)) {
                icon = decodeIcon(fetchBytes(ico,
                        MAX_ICON_BYTES, "image/*"));
            }
        }
        if (icon == null) {
            markFailed(ctx, pageUrl);
            return false;
        }
        try (FileOutputStream out = new FileOutputStream(
                iconFile(ctx, pageUrl))) {
            icon.compress(Bitmap.CompressFormat.PNG, 100,
                    out);
        } catch (Exception e) {
            markFailed(ctx, pageUrl);
            return false;
        } finally {
            icon.recycle();
        }
        //noinspection ResultOfMethodCallIgnored
        failFile(ctx, pageUrl).delete();
        return true;
    }

    private static void markFailed(Context ctx, String url) {
        try {
            File fail = failFile(ctx, url);
            if (!fail.exists()) {
                //noinspection ResultOfMethodCallIgnored
                fail.createNewFile();
            } else {
                //noinspection ResultOfMethodCallIgnored
                fail.setLastModified(
                        System.currentTimeMillis());
            }
        } catch (Exception ignored) {
        }
    }

    /** Decode fetched icon bytes: PNG/JPEG/WebP directly,
     *  .ico by extracting its best embedded image. */
    private static Bitmap decodeIcon(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return null;
        Bitmap direct = BitmapFactory.decodeByteArray(
                bytes, 0, bytes.length);
        if (direct != null) return direct;
        int[] entry = Logic.icoBestEntry(bytes);
        if (entry == null) return null;
        if (entry[2] == 1) {
            return BitmapFactory.decodeByteArray(bytes,
                    entry[0], entry[1]);
        }
        // BMP/DIB inside the .ico: wrap it in a BMP file
        // header. The DIB height counts image + mask, so
        // halve it; the AND mask tail is ignored by the
        // decoder once the header sizes are consistent.
        try {
            byte[] dib = new byte[entry[1]];
            System.arraycopy(bytes, entry[0], dib, 0,
                    entry[1]);
            if (dib.length < 40) return null;
            int dibHeader = le32(dib, 0);
            int height = le32(dib, 8);
            putLe32(dib, 8, height / 2);
            int dataOffset = 14 + dibHeader;
            // Colour table sits between header and pixels
            // for <=8bpp; BitmapFactory copes when the
            // offset points past it only if we account for
            // it, so compute from bits-per-pixel.
            int bpp = (dib[14] & 0xFF)
                    | ((dib[15] & 0xFF) << 8);
            int colors = le32(dib, 32);
            if (bpp <= 8) {
                dataOffset += (colors > 0 ? colors
                        : (1 << bpp)) * 4;
            }
            byte[] bmp = new byte[14 + dib.length];
            bmp[0] = 'B';
            bmp[1] = 'M';
            putLe32(bmp, 2, bmp.length);
            putLe32(bmp, 10, dataOffset);
            System.arraycopy(dib, 0, bmp, 14, dib.length);
            return BitmapFactory.decodeByteArray(bmp, 0,
                    bmp.length);
        } catch (Exception e) {
            return null;
        }
    }

    private static int le32(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8)
                | ((b[off + 2] & 0xFF) << 16)
                | ((b[off + 3] & 0xFF) << 24);
    }

    private static void putLe32(byte[] b, int off, int v) {
        b[off] = (byte) v;
        b[off + 1] = (byte) (v >> 8);
        b[off + 2] = (byte) (v >> 16);
        b[off + 3] = (byte) (v >> 24);
    }

    /** GET an https URL (manual redirects, https only,
     *  size-capped). Null on any failure. */
    private static byte[] fetchBytes(String url,
            int maxBytes, String accept) {
        String current = url;
        for (int hop = 0; hop < 4; hop++) {
            if (current == null
                    || !current.startsWith("https://")) {
                return null;
            }
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection)
                        new URL(current).openConnection();
                conn.setConnectTimeout(TIMEOUT_MS);
                conn.setReadTimeout(TIMEOUT_MS);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestProperty("Accept", accept);
                conn.setRequestProperty("User-Agent",
                        "HomeWidgets/" + Logic.APP_VERSION);
                int code = conn.getResponseCode();
                if (code >= 300 && code < 400) {
                    String location =
                            conn.getHeaderField("Location");
                    current = Logic.resolveHttpsUrl(
                            current, location);
                    continue;
                }
                if (code != HttpURLConnection.HTTP_OK) {
                    return null;
                }
                try (InputStream in = conn.getInputStream();
                        ByteArrayOutputStream out =
                                new ByteArrayOutputStream()) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        if (out.size() > maxBytes) {
                            return null;
                        }
                    }
                    return out.toByteArray();
                }
            } catch (Exception e) {
                return null;
            } finally {
                if (conn != null) conn.disconnect();
            }
        }
        return null;
    }
}
