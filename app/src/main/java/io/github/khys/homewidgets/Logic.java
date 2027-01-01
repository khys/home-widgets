package io.github.khys.homewidgets;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Pure-JVM logic for ホームウィジェット (unit-tested by
 * tests/LogicTest.java): the calendar month-grid maths and
 * the app-shortcut widget config model. No Android types
 * here, so every decision that does not need the platform
 * is testable on the JVM.
 */
public final class Logic {
    private Logic() {}

    public static final String APP_VERSION = "0.11";

    /** Top-bar height shared by every screen. */
    public static final int BAR_HEIGHT_DP = 48;

    // ---- tiny JSON field readers ----
    /**
     * Read a string field from flat JSON. Implemented as a plain
     * indexOf scan, NOT a regular expression: the previous regex
     * ({@code (?:\\.|[^"\\])*}) recursed per character and threw
     * StackOverflowError on long values such as an embedded icon's
     * ~41KB Base64 (v1.10 test finding). This scanner is linear and
     * safe for values of any length (iconData, indexHtml, ...).
     * Semantics match the regex form: the first "field" key followed
     * by a colon and a quoted string wins; escapes are honoured.
     */
    public static String jsonString(String json, String field) {
        if (json == null || field == null) return null;
        String key = "\"" + field + "\"";
        int from = 0;
        while (from < json.length()) {
            int k = json.indexOf(key, from);
            if (k < 0) return null;
            int i = skipJsonWs(json, k + key.length());
            if (i < json.length() && json.charAt(i) == ':') {
                i = skipJsonWs(json, i + 1);
                if (i < json.length() && json.charAt(i) == '"') {
                    StringBuilder raw = new StringBuilder();
                    int j = i + 1;
                    boolean closed = false;
                    while (j < json.length()) {
                        char c = json.charAt(j);
                        if (c == '\\' && j + 1 < json.length()) {
                            raw.append(c).append(json.charAt(j + 1));
                            j += 2;
                        } else if (c == '"') {
                            closed = true;
                            break;
                        } else {
                            raw.append(c);
                            j++;
                        }
                    }
                    if (closed) return unescapeJson(raw.toString());
                }
            }
            from = k + 1;
        }
        return null;
    }

    private static int skipJsonWs(String s, int i) {
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') i++;
            else break;
        }
        return i;
    }

    /**
     * Read a JSON array-of-strings field (e.g. a manifest's
     * "domains"). Returns null when the field is absent or not an
     * array; an empty array when it is present but empty. Uses the
     * same linear indexOf scan as {@link #jsonString}, so long
     * neighbouring values are safe. Non-string elements are skipped.
     */
    public static String[] jsonStringArray(String json, String field) {
        if (json == null || field == null) return null;
        String key = "\"" + field + "\"";
        int from = 0;
        while (from < json.length()) {
            int k = json.indexOf(key, from);
            if (k < 0) return null;
            int i = skipJsonWs(json, k + key.length());
            if (i < json.length() && json.charAt(i) == ':') {
                i = skipJsonWs(json, i + 1);
                if (i < json.length() && json.charAt(i) == '[') {
                    java.util.List<String> out = new java.util.ArrayList<>();
                    i++;
                    while (i < json.length()) {
                        i = skipJsonWs(json, i);
                        if (i >= json.length()) return null;
                        char c = json.charAt(i);
                        if (c == ']') return out.toArray(new String[0]);
                        if (c == ',') { i++; continue; }
                        if (c != '"') return null;
                        StringBuilder raw = new StringBuilder();
                        int j = i + 1;
                        boolean closed = false;
                        while (j < json.length()) {
                            char ch = json.charAt(j);
                            if (ch == '\\' && j + 1 < json.length()) {
                                raw.append(ch).append(json.charAt(j + 1));
                                j += 2;
                            } else if (ch == '"') {
                                closed = true;
                                break;
                            } else {
                                raw.append(ch);
                                j++;
                            }
                        }
                        if (!closed) return null;
                        out.add(unescapeJson(raw.toString()));
                        i = j + 1;
                    }
                    return null;
                }
            }
            from = k + 1;
        }
        return null;
    }

    public static long jsonLong(String json, String field) {
        if (json == null) return -1;
        Matcher m = Pattern.compile(
                "\"" + Pattern.quote(field) + "\"\\s*:\\s*(-?[0-9]+)").matcher(json);
        if (!m.find()) return -1;
        try { return Long.parseLong(m.group(1)); }
        catch (NumberFormatException e) { return -1; }
    }

    static String unescapeJson(String s) {
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '\\' && i + 1 < s.length()) {
                char n = s.charAt(++i);
                switch (n) {
                    case 'n': b.append('\n'); break;
                    case 't': b.append('\t'); break;
                    case 'r': b.append('\r'); break;
                    case 'u':
                        if (i + 4 < s.length()) {
                            try {
                                b.append((char) Integer.parseInt(
                                        s.substring(i + 1, i + 5), 16));
                                i += 4;
                            } catch (NumberFormatException e) { b.append('u'); }
                        } else b.append('u');
                        break;
                    default: b.append(n);
                }
            } else b.append(c);
        }
        return b.toString();
    }

    public static String jsonEscape(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (c < 0x20) b.append(String.format("\\u%04x", (int) c));
                    else b.append(c);
            }
        }
        return b.toString();
    }


    /** Ring-buffer log trim: keep the newest maxChars, cut at a newline. */
    public static String trimLog(String log, int maxChars) {
        if (log == null) return "";
        if (log.length() <= maxChars) return log;
        String tail = log.substring(log.length() - maxChars);
        int nl = tail.indexOf('\n');
        return nl >= 0 ? tail.substring(nl + 1) : tail;
    }


    /** Mask e-mail-like strings before anything enters the log/package. */
    public static String maskSensitive(String text) {
        if (text == null) return "";
        return text.replaceAll(
                "[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}", "[email]");
    }


    // ---- app-shortcut widget ----
    // One tile per chosen app, identified by package name.
    // Each placed instance stores its own tile list (display
    // order = chosen order) and how many tiles to show at
    // most; the widget's cell size caps how many actually
    // render (shortcutLayout), so shrinking a placement
    // hides the tail and growing it reveals it again.
    // A fresh placement starts from the default tiles the
    // support layer resolves from DEFAULT_TILE_CATEGORIES
    // (the device's own calendar / browser / maps / mail /
    // messaging / gallery apps), all of them shown; the
    // configure screen then lets the user replace them with
    // any installed launcher app.

    /** Fewest / most tiles one instance may show. */
    public static final int TILE_COUNT_MIN = 1;
    public static final int TILE_COUNT_MAX = 12;
    /** Tiles shown by a fresh widget: every default tile. */
    public static final int TILE_COUNT_DEFAULT = 6;

    /** Default tile kinds, in display order. The support
     *  layer resolves each to the package of the device's
     *  default app for that role; kinds with no handler on
     *  the device are skipped. */
    public static final String[] DEFAULT_TILE_CATEGORIES = {
            "calendar", "browser", "maps",
            "mail", "messaging", "gallery"};

    /** Prefs key prefix for one shortcut widget instance. */
    public static final String PREF_SHORTCUT_CONFIG_PREFIX =
            "shortcut-config-";

    /** Longest short name (省略名) one tile may carry.
     *  The tile label is one line at 11sp, so anything
     *  much beyond this only ellipsises on the widget;
     *  20 still leaves room for a name longer than the
     *  cell, e.g. to tell two similar apps apart. */
    public static final int SHORT_NAME_MAX = 20;

    /** Short name cleaned for storage: trimmed, line
     *  breaks removed, capped at SHORT_NAME_MAX.
     *  Empty means "use the original name". The short
     *  name is user text: it stays on the device and
     *  never enters logs or diagnostic reports. */
    public static String normalizeShortName(String name) {
        if (name == null) return "";
        String cleaned = name.replace('\n', ' ')
                .replace('\r', ' ').trim();
        if (cleaned.length() > SHORT_NAME_MAX) {
            cleaned = cleaned.substring(0, SHORT_NAME_MAX)
                    .trim();
        }
        return cleaned;
    }

    /** One tile in the grid: an app launch or a website.
     *  App tiles carry a package name; web tiles carry a
     *  display label and an https URL. Both kinds share
     *  one ordered list, so apps and websites mix in the
     *  same grid in the order the user chose. Either kind
     *  may carry a short name (省略名) the user set in
     *  the configure screen; empty keeps the original
     *  name (app label / web display label). */
    public static final class TileEntry {
        public static final String KIND_APP = "app";
        public static final String KIND_WEB = "web";
        public final String kind;
        public final String pkg;
        public final String label;
        public final String url;
        public final String shortName;
        private TileEntry(String kind, String pkg,
                String label, String url, String shortName) {
            this.kind = kind;
            this.pkg = pkg == null ? "" : pkg;
            this.label = label == null ? "" : label.trim();
            this.url = url == null ? "" : url.trim();
            this.shortName = normalizeShortName(shortName);
        }
        public static TileEntry app(String pkg) {
            return new TileEntry(KIND_APP, pkg, "", "", "");
        }
        public static TileEntry app(String pkg,
                String shortName) {
            return new TileEntry(KIND_APP, pkg, "", "",
                    shortName);
        }
        public static TileEntry web(String label, String url) {
            return new TileEntry(KIND_WEB, "", label,
                    normalizeWebUrl(url), "");
        }
        public static TileEntry web(String label, String url,
                String shortName) {
            return new TileEntry(KIND_WEB, "", label,
                    normalizeWebUrl(url), shortName);
        }
        /** Copy with a different short name (empty clears
         *  it back to the original name). */
        public TileEntry withShortName(String name) {
            return new TileEntry(kind, pkg, label, url, name);
        }
        /** Name the widget shows: the short name when set,
         *  else the original name the caller resolved. */
        public String displayLabel(String originalLabel) {
            return shortName.isEmpty()
                    ? (originalLabel == null ? ""
                            : originalLabel)
                    : shortName;
        }
        public boolean isWeb() {
            return KIND_WEB.equals(kind);
        }
        /** Stable identity for de-duplication and clicks.
         *  Never logged for web tiles (it holds the URL). */
        public String key() {
            return isWeb() ? "web:" + url : "app:" + pkg;
        }
    }

    /** One shortcut widget instance's configuration.
     *  entries is the ordered tile list (apps and websites
     *  mixed); tiles keeps the app packages only, for the
     *  stored-format fallback older versions can read.
     *  showNames is this placement's name-display switch:
     *  off renders icon-only tiles. It defaults on, so
     *  configs stored before the switch existed keep
     *  showing names. */
    public static final class ShortcutConfig {
        public final TileEntry[] entries;
        public final String[] tiles;
        public final int tileCount;
        public final boolean showNames;
        public ShortcutConfig(String[] tiles, int tileCount) {
            this(entriesFromPackages(tiles), tileCount, true);
        }
        public ShortcutConfig(TileEntry[] entries,
                int tileCount) {
            this(entries, tileCount, true);
        }
        public ShortcutConfig(TileEntry[] entries,
                int tileCount, boolean showNames) {
            this.entries = normalizeEntries(entries);
            java.util.List<String> pkgs =
                    new java.util.ArrayList<>();
            for (TileEntry e : this.entries) {
                if (!e.isWeb()) pkgs.add(e.pkg);
            }
            this.tiles = pkgs.toArray(new String[0]);
            this.tileCount = normalizeTileCount(tileCount);
            this.showNames = showNames;
        }
        public int webTileCount() {
            int n = 0;
            for (TileEntry e : entries) {
                if (e.isWeb()) n++;
            }
            return n;
        }
        /** Tiles carrying a short name (aggregate only;
         *  the names themselves are never logged). */
        public int shortNameCount() {
            int n = 0;
            for (TileEntry e : entries) {
                if (!e.shortName.isEmpty()) n++;
            }
            return n;
        }
    }

    private static TileEntry[] entriesFromPackages(
            String[] tiles) {
        java.util.List<TileEntry> out =
                new java.util.ArrayList<>();
        for (String pkg : normalizeTiles(tiles)) {
            out.add(TileEntry.app(pkg));
        }
        return out.toArray(new TileEntry[0]);
    }

    /** Entries cleaned for storage/rendering: invalid app
     *  packages and invalid web tiles dropped, duplicates
     *  removed keeping first occurrence (the config order
     *  is the display order). */
    public static TileEntry[] normalizeEntries(
            TileEntry[] entries) {
        java.util.List<TileEntry> out =
                new java.util.ArrayList<>();
        java.util.List<String> seen =
                new java.util.ArrayList<>();
        if (entries != null) {
            for (TileEntry e : entries) {
                if (e == null) continue;
                boolean valid = e.isWeb()
                        ? validateWebTile(e.label, e.url)
                                == null
                        : isValidPackageName(e.pkg);
                if (valid && !seen.contains(e.key())) {
                    seen.add(e.key());
                    out.add(e);
                }
            }
        }
        return out.toArray(new TileEntry[0]);
    }

    /** Move one entry to a new position (drag reorder in
     *  the configure screen). Out-of-range indexes are
     *  clamped; the input array is not modified. */
    public static TileEntry[] moveEntry(TileEntry[] entries,
            int from, int to) {
        java.util.List<TileEntry> list =
                new java.util.ArrayList<>();
        if (entries != null) {
            for (TileEntry e : entries) list.add(e);
        }
        if (list.isEmpty()) return new TileEntry[0];
        int f = Math.max(0, Math.min(from, list.size() - 1));
        int t = Math.max(0, Math.min(to, list.size() - 1));
        TileEntry moved = list.remove(f);
        list.add(t, moved);
        return list.toArray(new TileEntry[0]);
    }

    // ---- app search (configure screen) ----
    // The app list in the shortcut configure screen is
    // filtered by display label only (never package name).
    // Matching is a substring test after normalising both
    // sides the same way: case folded, full-width ASCII
    // folded to half-width, katakana folded to hiragana
    // (so a katakana app name is found by typing hiragana
    // and vice versa), and whitespace dropped (so spacing
    // differences in labels do not matter). An empty query
    // matches everything. Filtering is display-only: it
    // never changes which tiles are selected or their
    // order, including selected apps hidden by the query.

    /** Normalise a label or query for app search. */
    public static String normalizeAppSearchText(String s) {
        if (s == null) return "";
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == ' ' || c == '\t' || c == '\n'
                    || c == '\r' || c == '　') {
                continue;
            }
            // Full-width ASCII (！-～) to half-width.
            if (c >= '！' && c <= '～') {
                c = (char) (c - '！' + '!');
            }
            // Katakana (ァ-ヶ) to hiragana. The long-vowel
            // mark ー and ・ stay as they are on both sides.
            if (c >= 'ァ' && c <= 'ヶ') {
                c = (char) (c - 0x60);
            }
            b.append(c);
        }
        return b.toString().toLowerCase(java.util.Locale.ROOT);
    }

    /** Whether one app label matches a search query. */
    public static boolean appSearchMatches(String label,
            String query) {
        String q = normalizeAppSearchText(query);
        if (q.isEmpty()) return true;
        return normalizeAppSearchText(label).contains(q);
    }

    /** Indexes of the labels matching a query, in list
     *  order. Empty query returns every index. */
    public static int[] filterAppIndexes(String[] labels,
            String query) {
        if (labels == null) return new int[0];
        java.util.List<Integer> out =
                new java.util.ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            if (appSearchMatches(labels[i], query)) {
                out.add(i);
            }
        }
        int[] result = new int[out.size()];
        for (int i = 0; i < out.size(); i++) {
            result[i] = out.get(i);
        }
        return result;
    }

    // ---- web tiles ----
    // A web tile opens an https URL in the default
    // browser. Only https is accepted; a bare host typed
    // without a scheme is completed to https:// (the way
    // browsers treat address-bar input), while an explicit
    // non-https scheme is rejected with a reason the
    // configure screen shows. Labels and URLs are user
    // data: they stay on the device and never enter logs
    // or diagnostic reports.

    public static final int WEB_LABEL_MAX = 40;
    public static final int WEB_URL_MAX = 2048;

    /** Complete a bare host to an https URL; anything
     *  with an explicit scheme is returned trimmed as-is
     *  (validation then judges it). */
    public static String normalizeWebUrl(String url) {
        if (url == null) return "";
        String u = url.trim();
        if (u.isEmpty()) return u;
        if (!u.contains("://")) return "https://" + u;
        return u;
    }

    /** Host part of an https URL (with port when present),
     *  or null when the URL has no usable host. */
    public static String webHost(String url) {
        String u = normalizeWebUrl(url);
        if (!u.startsWith("https://")) return null;
        String rest = u.substring("https://".length());
        int end = rest.length();
        for (char c : new char[] {'/', '?', '#'}) {
            int i = rest.indexOf(c);
            if (i >= 0 && i < end) end = i;
        }
        String authority = rest.substring(0, end);
        if (authority.isEmpty() || authority.contains("@")) {
            return null;
        }
        return authority;
    }

    /** Validate a web tile. Returns null when valid, else
     *  a Japanese reason for the configure screen. */
    public static String validateWebTile(String label,
            String url) {
        String name = label == null ? "" : label.trim();
        if (name.isEmpty()) {
            return "表示名を入力してください";
        }
        if (name.length() > WEB_LABEL_MAX) {
            return "表示名は" + WEB_LABEL_MAX
                    + "文字以内にしてください";
        }
        if (name.contains("\n") || name.contains("\r")) {
            return "表示名に改行は使えません";
        }
        String raw = url == null ? "" : url.trim();
        if (raw.isEmpty()) {
            return "URLを入力してください";
        }
        if (raw.length() > WEB_URL_MAX) {
            return "URLが長すぎます";
        }
        if (raw.contains(" ") || raw.contains("\t")
                || raw.contains("\n")) {
            return "URLに空白は使えません";
        }
        int schemeEnd = raw.indexOf("://");
        if (schemeEnd > 0
                && !"https".equalsIgnoreCase(
                        raw.substring(0, schemeEnd))) {
            return "httpsのURLだけ登録できます";
        }
        String host = webHost(raw);
        if (host == null) {
            return "URLのホストが読み取れません";
        }
        String hostOnly = host;
        int colon = host.lastIndexOf(':');
        if (colon > 0) {
            String port = host.substring(colon + 1);
            hostOnly = host.substring(0, colon);
            if (!port.matches("[0-9]{1,5}")) {
                return "URLのポートが不正です";
            }
        }
        if (!hostOnly.matches(
                "[A-Za-z0-9]([A-Za-z0-9-]*[A-Za-z0-9])?"
                + "(\\.[A-Za-z0-9]([A-Za-z0-9-]*"
                + "[A-Za-z0-9])?)+")) {
            return "URLのホストが不正です";
        }
        return null;
    }

    /** Default favicon location for a site, fetched from
     *  the site itself (never a third-party service). */
    public static String faviconIcoUrl(String pageUrl) {
        String host = webHost(pageUrl);
        return host == null ? null
                : "https://" + host + "/favicon.ico";
    }

    /** Resolve a possibly-relative href against a page URL.
     *  Only https results are returned; anything else
     *  (http, data:, javascript:) yields null. */
    public static String resolveHttpsUrl(String baseUrl,
            String href) {
        if (href == null) return null;
        String h = href.trim();
        if (h.isEmpty()) return null;
        String host = webHost(baseUrl);
        if (host == null) return null;
        String out;
        if (h.startsWith("https://")) {
            out = h;
        } else if (h.startsWith("//")) {
            out = "https:" + h;
        } else if (h.startsWith("/")) {
            out = "https://" + host + h;
        } else if (h.contains("://")
                || h.matches("^[A-Za-z][A-Za-z0-9+.-]*:.*")) {
            return null;
        } else {
            String base = normalizeWebUrl(baseUrl);
            int slash = base.lastIndexOf('/');
            String dir = slash > "https://".length()
                    ? base.substring(0, slash + 1)
                    : "https://" + host + "/";
            out = dir + h;
        }
        return webHost(out) == null ? null : out;
    }

    /** Favicon URL declared by a page's HTML
     *  (<link rel="icon" href="...">, shortcut icon and
     *  apple-touch-icon as fallbacks), resolved to an
     *  https URL on whatever host the page names. Null
     *  when the page declares none we can use. */
    public static String parseFaviconHref(String html,
            String pageUrl) {
        if (html == null) return null;
        String[] relPriority = {"icon", "shortcut icon",
                "apple-touch-icon", "apple-touch-icon-precomposed"};
        Matcher links = Pattern.compile(
                "<link\\b[^>]*>", Pattern.CASE_INSENSITIVE)
                .matcher(html);
        java.util.Map<String, String> byRel =
                new java.util.HashMap<>();
        while (links.find()) {
            String tag = links.group();
            String rel = htmlAttr(tag, "rel");
            String href = htmlAttr(tag, "href");
            if (rel == null || href == null) continue;
            String key = rel.trim().toLowerCase(
                    java.util.Locale.ROOT);
            if (!byRel.containsKey(key)) {
                byRel.put(key, href);
            }
        }
        for (String rel : relPriority) {
            String resolved = resolveHttpsUrl(
                    pageUrl, byRel.get(rel));
            if (resolved != null) return resolved;
        }
        return null;
    }

    private static String htmlAttr(String tag, String name) {
        Matcher m = Pattern.compile(
                "\\b" + name + "\\s*=\\s*(?:\"([^\"]*)\""
                + "|'([^']*)'|([^\\s>]+))",
                Pattern.CASE_INSENSITIVE).matcher(tag);
        if (!m.find()) return null;
        for (int g = 1; g <= 3; g++) {
            if (m.group(g) != null) {
                return m.group(g).replace("&amp;", "&");
            }
        }
        return null;
    }

    /** Best image inside an .ico file: returns
     *  {offset, length, isPng(1/0), widthPx} for the
     *  largest entry up to 128px (or the smallest above
     *  that), or null when the bytes are not an icon.
     *  Android's BitmapFactory cannot decode .ico, so the
     *  support layer extracts the embedded PNG/BMP. */
    public static int[] icoBestEntry(byte[] ico) {
        if (ico == null || ico.length < 6) return null;
        int reserved = u16le(ico, 0);
        int type = u16le(ico, 2);
        int count = u16le(ico, 4);
        if (reserved != 0 || (type != 1 && type != 2)
                || count <= 0 || count > 64) {
            return null;
        }
        int[] best = null;
        for (int i = 0; i < count; i++) {
            int dir = 6 + i * 16;
            if (dir + 16 > ico.length) break;
            int width = ico[dir] & 0xFF;
            if (width == 0) width = 256;
            long length = u32le(ico, dir + 8);
            long offset = u32le(ico, dir + 12);
            if (length <= 0 || offset < 0
                    || offset + length > ico.length) {
                continue;
            }
            int isPng = length >= 8
                    && (ico[(int) offset] & 0xFF) == 0x89
                    && ico[(int) offset + 1] == 'P'
                    && ico[(int) offset + 2] == 'N'
                    && ico[(int) offset + 3] == 'G' ? 1 : 0;
            int[] entry = {(int) offset, (int) length,
                    isPng, width};
            if (best == null
                    || (width <= 128 && width > best[3])
                    || (best[3] > 128 && width < best[3])) {
                best = entry;
            }
        }
        return best;
    }

    private static int u16le(byte[] b, int off) {
        return (b[off] & 0xFF) | ((b[off + 1] & 0xFF) << 8);
    }

    private static long u32le(byte[] b, int off) {
        return (b[off] & 0xFFL)
                | ((b[off + 1] & 0xFFL) << 8)
                | ((b[off + 2] & 0xFFL) << 16)
                | ((b[off + 3] & 0xFFL) << 24);
    }

    /** Well-formed Android package name (dot-separated
     *  identifiers, at least one dot). */
    public static boolean isValidPackageName(String pkg) {
        return pkg != null && pkg.length() <= 200
                && pkg.matches("[a-zA-Z][a-zA-Z0-9_]*"
                        + "(\\.[a-zA-Z][a-zA-Z0-9_]*)+");
    }

    /** Tile package names cleaned for storage/rendering:
     *  invalid names dropped, duplicates removed keeping
     *  first occurrence (the config order is the display
     *  order). */
    public static String[] normalizeTiles(String[] tiles) {
        java.util.List<String> out = new java.util.ArrayList<>();
        if (tiles != null) {
            for (String pkg : tiles) {
                if (isValidPackageName(pkg)
                        && !out.contains(pkg)) {
                    out.add(pkg);
                }
            }
        }
        return out.toArray(new String[0]);
    }

    /** Tile count clamped to the offered range; out of
     *  range falls back to the default. */
    public static int normalizeTileCount(int count) {
        if (count < TILE_COUNT_MIN || count > TILE_COUNT_MAX) {
            return TILE_COUNT_DEFAULT;
        }
        return count;
    }

    /** Prefs key holding one instance's config JSON. */
    public static String shortcutConfigPrefKey(
            int appWidgetId) {
        return PREF_SHORTCUT_CONFIG_PREFIX + appWidgetId;
    }

    /** Serialise one shortcut config for prefs. The
     *  entries array (apps and websites in display order)
     *  is authoritative; tiles repeats the app packages so
     *  an older version reading this config still shows
     *  the app tiles instead of an empty grid. The short
     *  name ("short", only when set) and showNames are
     *  fields older versions simply ignore: they keep
     *  showing the original names. */
    public static String shortcutConfigToJson(
            ShortcutConfig config) {
        ShortcutConfig c = config == null
                ? new ShortcutConfig(new String[0],
                        TILE_COUNT_DEFAULT)
                : config;
        StringBuilder b = new StringBuilder();
        b.append("{\"tileCount\":").append(c.tileCount)
                .append(",\"showNames\":")
                .append(c.showNames)
                .append(",\"tiles\":[");
        for (int i = 0; i < c.tiles.length; i++) {
            if (i > 0) b.append(',');
            b.append('"').append(jsonEscape(c.tiles[i]))
                    .append('"');
        }
        b.append("],\"entries\":[");
        for (int i = 0; i < c.entries.length; i++) {
            TileEntry e = c.entries[i];
            if (i > 0) b.append(',');
            if (e.isWeb()) {
                b.append("{\"kind\":\"web\",\"label\":\"")
                        .append(jsonEscape(e.label))
                        .append("\",\"url\":\"")
                        .append(jsonEscape(e.url))
                        .append('"');
            } else {
                b.append("{\"kind\":\"app\",\"pkg\":\"")
                        .append(jsonEscape(e.pkg))
                        .append('"');
            }
            if (!e.shortName.isEmpty()) {
                b.append(",\"short\":\"")
                        .append(jsonEscape(e.shortName))
                        .append('"');
            }
            b.append('}');
        }
        return b.append("]}").toString();
    }

    /** Read a boolean field from flat JSON. Returns null
     *  when absent or not a boolean, so callers can apply
     *  their own default (showNames defaults on). */
    public static Boolean jsonBoolean(String json,
            String field) {
        if (json == null || field == null) return null;
        Matcher m = Pattern.compile(
                "\"" + Pattern.quote(field)
                        + "\"\\s*:\\s*(true|false)")
                .matcher(json);
        if (!m.find()) return null;
        return Boolean.valueOf(m.group(1));
    }

    /** Parse a stored shortcut config. Tolerant: null /
     *  empty / garbage yields no tiles (the support layer
     *  substitutes the default tiles for a fresh instance)
     *  and the default count. An explicitly empty tile list
     *  stays empty — the user unchecked everything.
     *  Configs stored before web tiles existed have only
     *  the tiles array; those packages become app entries
     *  in their stored order (migration). Configs stored
     *  before short names / the name switch have neither
     *  field: short names read as empty (original name)
     *  and showNames defaults on. */
    public static ShortcutConfig shortcutConfigFromJson(
            String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ShortcutConfig(new String[0],
                    TILE_COUNT_DEFAULT);
        }
        long tileCount = jsonLong(json, "tileCount");
        int count = tileCount < 0 ? TILE_COUNT_DEFAULT
                : (int) tileCount;
        Boolean showNames = jsonBoolean(json, "showNames");
        boolean names = showNames == null || showNames;
        TileEntry[] entries = parseEntries(json);
        if (entries != null) {
            return new ShortcutConfig(entries, count, names);
        }
        String[] tiles = jsonStringArray(json, "tiles");
        return new ShortcutConfig(
                entriesFromPackages(
                        tiles == null ? new String[0] : tiles),
                count, names);
    }

    /** The entries array of a stored config, or null when
     *  absent (a pre-web-tile config). Invalid entries are
     *  dropped by normalisation, not here. */
    private static TileEntry[] parseEntries(String json) {
        int key = json.indexOf("\"entries\"");
        if (key < 0) return null;
        int i = skipJsonWs(json, key + "\"entries\"".length());
        if (i >= json.length() || json.charAt(i) != ':') {
            return null;
        }
        i = skipJsonWs(json, i + 1);
        if (i >= json.length() || json.charAt(i) != '[') {
            return null;
        }
        java.util.List<TileEntry> out =
                new java.util.ArrayList<>();
        i++;
        while (i < json.length()) {
            i = skipJsonWs(json, i);
            if (i >= json.length()) return null;
            char c = json.charAt(i);
            if (c == ']') {
                return out.toArray(new TileEntry[0]);
            }
            if (c == ',') { i++; continue; }
            if (c != '{') return null;
            int end = jsonObjectEnd(json, i);
            if (end < 0) return null;
            String obj = json.substring(i, end + 1);
            String kind = jsonString(obj, "kind");
            String shortName = jsonString(obj, "short");
            if (TileEntry.KIND_WEB.equals(kind)) {
                out.add(TileEntry.web(
                        jsonString(obj, "label"),
                        jsonString(obj, "url"),
                        shortName));
            } else {
                out.add(TileEntry.app(
                        jsonString(obj, "pkg"),
                        shortName));
            }
            i = end + 1;
        }
        return null;
    }

    /** Index of the closing brace of the JSON object
     *  starting at start, honouring quoted strings. */
    private static int jsonObjectEnd(String json, int start) {
        int depth = 0;
        boolean inString = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (inString) {
                if (c == '\\') i++;
                else if (c == '"') inString = false;
            } else if (c == '"') {
                inString = true;
            } else if (c == '{') {
                depth++;
            } else if (c == '}') {
                if (--depth == 0) return i;
            }
        }
        return -1;
    }

    /** Widget size in the current orientation from the
     *  AppWidgetOptions bounds: the bundle reports both
     *  orientations at once — portrait is narrow and tall,
     *  so MIN_WIDTH pairs with MAX_HEIGHT, and landscape
     *  pairs MAX_WIDTH with MIN_HEIGHT. Returns
     *  {widthDp, heightDp}. */
    public static int[] widgetSizeDp(boolean landscape,
            int minWidthDp, int maxWidthDp,
            int minHeightDp, int maxHeightDp) {
        return landscape
                ? new int[] {maxWidthDp, minHeightDp}
                : new int[] {minWidthDp, maxHeightDp};
    }

    /** Cell pitch (dp) when names are hidden: a 30dp icon
     *  plus the 3dp cell margins and 4dp tile padding on
     *  each side. Without the label row and the name-width
     *  constraint, tiles pack at this pitch, so the same
     *  placement shows more tiles and a smaller placement
     *  keeps its count. Columns/rows cap at 6: the tile
     *  count itself caps at 12, so 6 across (two rows of
     *  six in a wide strip) or 6 down (two columns of six
     *  in a tall strip) covers every chosen count. */
    public static final int SHORTCUT_CELL_PITCH_NONAMES_DP = 44;
    public static final int SHORTCUT_CELLS_MAX_NONAMES = 6;

    /** Shortcut grid for a cell size: returns
     *  {columns, tilesShown}. With names shown, columns
     *  follow the width (1-4 cells) and rows the height
     *  (1-3), exactly as before v0.9. With names hidden,
     *  both follow the tighter icon-only pitch (1-6
     *  each). The chosen tile count and the resolved tile
     *  count cap what renders. Unknown size (options not
     *  reported yet) assumes the default 2x2 placement. */
    public static int[] shortcutLayout(int widthDp,
            int heightDp, int tileCount, int tilesAvailable) {
        return shortcutLayout(widthDp, heightDp, tileCount,
                tilesAvailable, true);
    }

    public static int[] shortcutLayout(int widthDp,
            int heightDp, int tileCount, int tilesAvailable,
            boolean showNames) {
        int widthCells;
        int heightCells;
        if (showNames) {
            widthCells = widthDp <= 0 ? 2
                    : widthDp < 110 ? 1
                    : widthDp < 180 ? 2
                    : widthDp < 250 ? 3 : 4;
            heightCells = heightDp <= 0 ? 2
                    : heightDp < 110 ? 1
                    : heightDp < 180 ? 2 : 3;
        } else {
            widthCells = nonamesCells(widthDp);
            heightCells = nonamesCells(heightDp);
        }
        int columns = widthCells;
        int wanted = Math.min(normalizeTileCount(tileCount),
                Math.max(0, tilesAvailable));
        int shown = Math.min(wanted, columns * heightCells);
        return new int[] {columns, shown};
    }

    /** Icon-only cells that fit one axis: root padding is
     *  8dp on each side, then one cell per pitch. */
    private static int nonamesCells(int sizeDp) {
        if (sizeDp <= 0) return 2;
        int cells = (sizeDp - 16)
                / SHORTCUT_CELL_PITCH_NONAMES_DP;
        return Math.max(1,
                Math.min(SHORTCUT_CELLS_MAX_NONAMES, cells));
    }

    /** Tile icon size (dp) for a cell: named tiles keep
     *  the 30dp icon; icon-only tiles grow to 40dp when
     *  the cell allows and shrink to fit the tighter
     *  packed cells (cell minus margins and padding),
     *  never below 24dp. Unknown cell size assumes the
     *  roomy default. */
    public static int shortcutIconSizeDp(boolean showNames,
            int cellWidthDp, int cellHeightDp) {
        if (showNames) return 30;
        if (cellWidthDp <= 0 || cellHeightDp <= 0) return 40;
        int fit = Math.min(cellWidthDp, cellHeightDp) - 14;
        return Math.max(24, Math.min(40, fit));
    }

    /** Tallest a tile row may grow (margins included):
     *  roughly square for the tile width, clamped so a
     *  narrow placement still fits icon and label. */
    public static final int TILE_ROW_MAX_DP = 84;
    public static final int TILE_ROW_MIN_DP = 56;

    /** Capped tile-row height for a tall placement, or -1
     *  when the height is unknown or the rows already fit
     *  snugly (the fill layout then stretches them, which
     *  looks right at small sizes). Root padding is 8dp
     *  top and bottom, cell margins 3dp. */
    public static int shortcutRowHeightDp(int widthDp,
            int heightDp, int columns, int rows) {
        return shortcutRowHeightDp(widthDp, heightDp,
                columns, rows, true);
    }

    public static int shortcutRowHeightDp(int widthDp,
            int heightDp, int columns, int rows,
            boolean showNames) {
        if (heightDp <= 0 || rows <= 0) return -1;
        int tileRow;
        if (showNames) {
            tileRow = TILE_ROW_MAX_DP;
            if (widthDp > 0 && columns > 0) {
                int cell = (widthDp - 16) / columns - 6;
                tileRow = Math.max(TILE_ROW_MIN_DP,
                        Math.min(TILE_ROW_MAX_DP, cell));
            }
        } else {
            // Icon-only rows stay roughly square with the
            // packed cell width, clamped to the pitch at
            // the tight end so tall placements do not
            // stretch the block back out.
            tileRow = 52;
            if (widthDp > 0 && columns > 0) {
                int cell = (widthDp - 16) / columns;
                tileRow = Math.max(
                        SHORTCUT_CELL_PITCH_NONAMES_DP,
                        Math.min(64, cell));
            }
        }
        if (heightDp - 16 <= rows * tileRow) return -1;
        return tileRow;
    }

    /** Bitmap edge (px) to ship in RemoteViews for a tile
     *  icon: the display size, capped so the RemoteViews
     *  parcel stays small. */
    public static int widgetAppIconBitmapEdgePx(
            int iconSizeDp, float density) {
        int px = Math.round(iconSizeDp
                * (density > 0 ? density : 1f));
        if (px < 48) return 48;
        if (px > 144) return 144;
        return px;
    }

    /** {width, height} for an icon bitmap scaled to fit
     *  within maxEdge, aspect kept, never upscaled. */
    public static int[] widgetScaledIconDims(int width,
            int height, int maxEdge) {
        if (width <= 0 || height <= 0 || maxEdge <= 0) {
            return new int[] {0, 0};
        }
        int longest = Math.max(width, height);
        if (longest <= maxEdge) return new int[] {width, height};
        float scale = (float) maxEdge / longest;
        return new int[] {
                Math.max(1, Math.round(width * scale)),
                Math.max(1, Math.round(height * scale))};
    }

    // ---- calendar day-tap target ----
    // Per-instance choice, stored as one string. The
    // stored values predate the current labels and are
    // kept so older versions read them the same way:
    //   "default"  the "auto" choice shown in the
    //              configure screen: the generic dated
    //              intent, i.e. the device's default
    //              calendar app.
    //   "auto"     legacy value from before v0.11, when
    //              "auto" meant Lifebear-preferring.
    //              Existing instances keep that
    //              behaviour; the configure screen
    //              shows it as the Lifebear app chosen
    //              (or as auto when Lifebear is not
    //              installed, which opens the same
    //              generic intent). New placements
    //              never store it.
    //   otherwise  the package name of one chosen
    //              calendar app.
    // A missing value (settings written before the
    // choice existed, v0.10 and earlier) resolves to
    // the legacy "auto", so existing instances keep
    // opening what they opened before. A brand-new
    // placement has no stored state at all and starts
    // on "default" (see initialCalendarOpenChoice).
    //
    // Lifebear does not handle the generic dated
    // calendar intent, so it never appears in the app
    // chooser; the configure screen lists it explicitly
    // when installed, and choosing it (or the legacy
    // value) addresses the dated intent to it directly.
    // A chosen package gets the dated intent addressed
    // to it; when that app is gone the generic intent
    // takes over. The chosen package name is user data:
    // it stays on the device and never enters logs or
    // diagnostic reports (only the choice kind does).

    /** Lifebear's package; listed explicitly as a
     *  day-tap candidate when installed. */
    public static final String LIFEBEAR_PACKAGE =
            "jp.co.lifebear";
    /** Legacy stored choice (pre-v0.11 "auto"):
     *  Lifebear if installed, else generic. */
    public static final String CALENDAR_OPEN_AUTO = "auto";
    /** Stored choice for the configure screen's "auto":
     *  always the generic dated intent (the device's
     *  default calendar app). */
    public static final String CALENDAR_OPEN_DEFAULT =
            "default";
    /** Choice kind: one chosen app (package stored). */
    public static final String CALENDAR_OPEN_APP = "app";
    /** Day tap opens Lifebear at the tapped day. */
    public static final String CALENDAR_OPEN_LIFEBEAR =
            "lifebear";
    /** Day tap uses the generic dated calendar intent. */
    public static final String CALENDAR_OPEN_GENERIC =
            "generic";
    /** Day tap opens the chosen app at the tapped day. */
    public static final String CALENDAR_OPEN_CHOSEN =
            "chosen";

    /** Stored choice cleaned for use: "auto" / "default"
     *  pass through, a valid package name is a chosen
     *  app, and anything else (missing, corrupt, written
     *  by a newer version) falls back to the legacy
     *  "auto" so old settings keep their previous
     *  behaviour. */
    public static String normalizeCalendarOpenChoice(
            String stored) {
        if (CALENDAR_OPEN_DEFAULT.equals(stored)) {
            return CALENDAR_OPEN_DEFAULT;
        }
        if (isValidPackageName(stored)) return stored;
        return CALENDAR_OPEN_AUTO;
    }

    /** Choice a configure screen starts from. A stored
     *  value wins. With none, an instance that already
     *  has stored widget state predates the choice (or
     *  never reconfigured) and keeps the legacy
     *  Lifebear-preferring behaviour, while a brand-new
     *  placement (no state yet) starts on auto, the
     *  device's default calendar app. */
    public static String initialCalendarOpenChoice(
            String stored, boolean hasStoredState) {
        if (stored != null) {
            return normalizeCalendarOpenChoice(stored);
        }
        return hasStoredState ? CALENDAR_OPEN_AUTO
                : CALENDAR_OPEN_DEFAULT;
    }

    /** "auto" / "default" / "app" for a stored choice;
     *  the only part of the choice that may be logged.
     *  ("auto" here is the legacy Lifebear-preferring
     *  value; the screen's auto logs as "default".) */
    public static String calendarOpenKind(String choice) {
        String normalized =
                normalizeCalendarOpenChoice(choice);
        if (CALENDAR_OPEN_AUTO.equals(normalized)
                || CALENDAR_OPEN_DEFAULT.equals(normalized)) {
            return normalized;
        }
        return CALENDAR_OPEN_APP;
    }

    /** The chosen package, or null for auto/default.
     *  The legacy value counts as Lifebear chosen for
     *  display when Lifebear is installed, so the
     *  configure screen can show that row selected;
     *  without Lifebear it displays as auto, which
     *  opens the same generic intent. */
    public static String calendarOpenDisplayPackage(
            String choice, boolean lifebearInstalled) {
        String pkg = calendarOpenPackage(choice);
        if (pkg != null) return pkg;
        if (lifebearInstalled && CALENDAR_OPEN_AUTO.equals(
                normalizeCalendarOpenChoice(choice))) {
            return LIFEBEAR_PACKAGE;
        }
        return null;
    }

    /** The chosen package, or null for auto/default. */
    public static String calendarOpenPackage(
            String choice) {
        return CALENDAR_OPEN_APP.equals(
                calendarOpenKind(choice))
                ? normalizeCalendarOpenChoice(choice) : null;
    }

    /** Which app a calendar day tap opens, given the
     *  stored choice and what is installed. A chosen
     *  app that is no longer installed falls back to
     *  the generic dated intent. */
    public static String calendarOpenTarget(String choice,
            boolean lifebearInstalled,
            boolean chosenInstalled) {
        String kind = calendarOpenKind(choice);
        if (CALENDAR_OPEN_DEFAULT.equals(kind)) {
            return CALENDAR_OPEN_GENERIC;
        }
        if (CALENDAR_OPEN_APP.equals(kind)) {
            return chosenInstalled
                    ? CALENDAR_OPEN_CHOSEN
                    : CALENDAR_OPEN_GENERIC;
        }
        return lifebearInstalled ? CALENDAR_OPEN_LIFEBEAR
                : CALENDAR_OPEN_GENERIC;
    }

    // ---- calendar month widget ----
    // Pure date maths for the month-grid widget replacing
    // the Google Calendar month widget: Monday-first grid,
    // ISO week numbers down the left edge, up to two event
    // chips per day plus an overflow mark, multi-day
    // all-day events as a continuous bar. Epoch days are
    // days since 1970-01-01 (a Thursday). No java.time:
    // minSdk 24 predates it (API 26), so civil-date
    // conversion is the standard days-from-civil algorithm.

    /** Days from civil date (proleptic Gregorian). */
    public static long calendarEpochDay(int year, int month,
            int day) {
        int y = month <= 2 ? year - 1 : year;
        int era = (y >= 0 ? y : y - 399) / 400;
        int yoe = y - era * 400;
        int mp = (month + 9) % 12;
        int doy = (153 * mp + 2) / 5 + day - 1;
        int doe = yoe * 365 + yoe / 4 - yoe / 100 + doy;
        return era * 146097L + doe - 719468L;
    }

    /** {year, month, day} for an epoch day. */
    public static int[] calendarCivil(long epochDay) {
        long z = epochDay + 719468L;
        long era = (z >= 0 ? z : z - 146096) / 146097;
        long doe = z - era * 146097;
        long yoe = (doe - doe / 1460 + doe / 36524
                - doe / 146096) / 365;
        long y = yoe + era * 400;
        long doy = doe - (365 * yoe + yoe / 4 - yoe / 100);
        long mp = (5 * doy + 2) / 153;
        long d = doy - (153 * mp + 2) / 5 + 1;
        long m = mp < 10 ? mp + 3 : mp - 9;
        return new int[] {(int) (m <= 2 ? y + 1 : y),
                (int) m, (int) d};
    }

    /** Day of week for an epoch day: 0 = Monday .. 6 =
     *  Sunday (1970-01-01 was a Thursday). */
    public static int calendarDayOfWeek(long epochDay) {
        return (int) Math.floorMod(epochDay + 3, 7);
    }

    /** ISO-8601 week number of the week containing an epoch
     *  day (weeks start Monday; week 1 holds the year's
     *  first Thursday). */
    public static int calendarWeekNumber(long epochDay) {
        long thursday = epochDay
                + (3 - calendarDayOfWeek(epochDay));
        int year = calendarCivil(thursday)[0];
        long jan1 = calendarEpochDay(year, 1, 1);
        long firstThursday = jan1
                + Math.floorMod(3 - calendarDayOfWeek(jan1), 7);
        return (int) ((thursday - firstThursday) / 7) + 1;
    }

    /** Epoch day of the Monday of the week containing an
     *  epoch day — the grid's top-left cell when the
     *  widget starts at the current week . */
    public static long calendarWeekStart(long epochDay) {
        return epochDay - calendarDayOfWeek(epochDay);
    }

    /** Week-count choices for the widget config. */
    public static final int CALENDAR_WEEKS_MIN = 2;
    public static final int CALENDAR_WEEKS_MAX = 6;
    public static final int CALENDAR_WEEKS_DEFAULT = 4;

    public static int calendarClampWeeks(int weeks) {
        if (weeks < CALENDAR_WEEKS_MIN) {
            return CALENDAR_WEEKS_DEFAULT;
        }
        return Math.min(weeks, CALENDAR_WEEKS_MAX);
    }

    /** Resolve the grid's first Monday from the stored
     *  start: never before the current week (a stored
     *  start in the past — the week rolled over while the
     *  user was looking at the current week, or they
     *  navigated back — snaps to this week), and snapped
     *  to a Monday. A stored start ahead of this week
     *  (user paged forward) stays until time catches up. */
    public static long calendarResolveStart(long storedStart,
            long todayEpochDay) {
        long current = calendarWeekStart(todayEpochDay);
        if (storedStart <= 0) return current;
        return Math.max(calendarWeekStart(storedStart),
                current);
    }

    /** Compact month label for the weekday bar : 「12月」, or
     *  「12-1月」 when the range crosses a month. The
     *  year shows only when the range starts outside the
     *  current year (「2027年1月」 / 「27年12-1月」). */
    public static String calendarRangeTitle(long startDay,
            int weeks, int todayYear) {
        int[] first = calendarCivil(startDay);
        int[] last = calendarCivil(startDay + weeks * 7L - 1);
        if (first[0] == last[0] && first[1] == last[1]) {
            return first[0] == todayYear
                    ? first[1] + "月"
                    : first[0] + "年" + first[1] + "月";
        }
        // The range spans at most 6 weeks, so the tail
        // month needs no year even across New Year.
        String head = first[0] == todayYear
                ? String.valueOf(first[1])
                : (first[0] % 100) + "年" + first[1];
        return head + "-" + last[1] + "月";
    }

    /** Date-cell label: the day number, with the month
     *  prefixed on the grid's first cell and on each 1st,
     *  so a range crossing months stays readable. */
    public static String calendarDateLabel(long epochDay,
            boolean firstCell) {
        int[] c = calendarCivil(epochDay);
        return (firstCell || c[2] == 1)
                ? c[1] + "/" + c[2] : String.valueOf(c[2]);
    }

    /** One calendar event reduced to what the grid needs.
     *  Days are epoch days, endDay inclusive. A multi-day
     *  all-day event renders as a bar; anything else as a
     *  chip on each day it covers. beginMillis orders
     *  same-day chips (all-day first, then start time). */
    public static final class CalendarEvent {
        public final String title;
        public final int color;
        public final long startDay;
        public final long endDay;
        public final boolean allDay;
        public final long beginMillis;
        public CalendarEvent(String title, int color,
                long startDay, long endDay, boolean allDay,
                long beginMillis) {
            this.title = title == null ? "" : title;
            this.color = color;
            this.startDay = startDay;
            this.endDay = Math.max(startDay, endDay);
            this.allDay = allDay;
            this.beginMillis = beginMillis;
        }
        public boolean isBar() {
            return allDay && endDay > startDay;
        }
    }

    /** One rendered chip/bar segment inside a day cell.
     *  barStart/barEnd mark the rounded ends of a bar
     *  segment (a continuation day is square on that side
     *  so the bar reads continuous). */
    public static final class CalendarChip {
        public final CalendarEvent event;
        public final boolean bar;
        public final boolean barStart;
        public final boolean barEnd;
        public final boolean showTitle;
        /** Days from this week row's bar-segment start;
         *  the renderer offsets the title by this many
         *  cells so it reads across the whole bar instead
         *  of truncating in the first cell. */
        public final int barIndex;
        CalendarChip(CalendarEvent event, boolean bar,
                boolean barStart, boolean barEnd,
                boolean showTitle, int barIndex) {
            this.event = event;
            this.bar = bar;
            this.barStart = barStart;
            this.barEnd = barEnd;
            this.showTitle = showTitle;
            this.barIndex = barIndex;
        }
    }

    /** Chips shown per day cell before the overflow mark
     *  at the widget's normal height; taller widgets get
     *  more lanes (calendarLaneCount), up to the max. */
    public static final int CALENDAR_CHIPS_PER_DAY = 2;
    public static final int CALENDAR_CHIPS_MAX = 5;

    public static int calendarClampLanes(int lanes) {
        if (lanes < CALENDAR_CHIPS_PER_DAY) {
            return CALENDAR_CHIPS_PER_DAY;
        }
        return Math.min(lanes, CALENDAR_CHIPS_MAX);
    }

    /** Chip lanes that fit one week row at this widget
     *  height: root padding and the weekday bar take
     *  ~40dp ,
     *  each row then spends ~28dp on the date line and
     *  overflow mark, and each chip lane is 12dp (11dp
     *  chip + 1dp margin). Clamped to
     *  [CALENDAR_CHIPS_PER_DAY, CALENDAR_CHIPS_MAX], so a
     *  normal 4-week widget keeps 2 lanes and stretching
     *  the widget (or choosing fewer weeks) shows more
     *  events instead of just taller empty rows .
     *  Unknown height (options not set yet) keeps the
     *  default. */
    public static int calendarLaneCount(int heightDp,
            int weeks) {
        if (heightDp <= 0) return CALENDAR_CHIPS_PER_DAY;
        int rowDp = (heightDp - 40) / Math.max(1, weeks);
        return calendarClampLanes((rowDp - 28) / 12);
    }

    /** Assign events to grid cells at the default lane
     *  count. See the lanes overload. */
    public static CalendarChip[][][] calendarAssign(
            java.util.List<CalendarEvent> events,
            long gridStart, int weeks, int[][] overflow) {
        return calendarAssign(events, gridStart, weeks,
                CALENDAR_CHIPS_PER_DAY, overflow);
    }

    /** Assign events to grid cells. Returns
     *  [weeks][7] cells; each cell is a
     *  CalendarChip[lanes] (null slots empty, lanes
     *  clamped to [CALENDAR_CHIPS_PER_DAY,
     *  CALENDAR_CHIPS_MAX]) and overflow[weeks][7] counts
     *  the events that did not fit (the 「…」 mark).
     *  Bars take a consistent lane across their week row
     *  first (like the Google widget), then single-day
     *  chips fill the remaining slots in start order. */
    public static CalendarChip[][][] calendarAssign(
            java.util.List<CalendarEvent> events,
            long gridStart, int weeks, int lanes,
            int[][] overflow) {
        lanes = calendarClampLanes(lanes);
        CalendarChip[][][] cells =
                new CalendarChip[weeks][7][lanes];
        java.util.List<CalendarEvent> sorted =
                new java.util.ArrayList<>(events);
        java.util.Collections.sort(sorted,
                new java.util.Comparator<CalendarEvent>() {
                    @Override public int compare(
                            CalendarEvent a, CalendarEvent b) {
                        if (a.allDay != b.allDay) {
                            return a.allDay ? -1 : 1;
                        }
                        if (a.beginMillis != b.beginMillis) {
                            return a.beginMillis < b.beginMillis
                                    ? -1 : 1;
                        }
                        return a.title.compareTo(b.title);
                    }
                });
        // Bars first, lane-consistent within each week row.
        for (CalendarEvent e : sorted) {
            if (!e.isBar()) continue;
            for (int w = 0; w < weeks; w++) {
                long rowStart = gridStart + w * 7L;
                long from = Math.max(e.startDay, rowStart);
                long to = Math.min(e.endDay, rowStart + 6);
                if (from > to) continue;
                int lane = -1;
                for (int l = 0; l < lanes; l++) {
                    boolean free = true;
                    for (long d = from; d <= to; d++) {
                        if (cells[w][(int) (d - rowStart)][l]
                                != null) {
                            free = false;
                            break;
                        }
                    }
                    if (free) { lane = l; break; }
                }
                if (lane < 0) {
                    for (long d = from; d <= to; d++) {
                        overflow[w][(int) (d - rowStart)]++;
                    }
                    continue;
                }
                for (long d = from; d <= to; d++) {
                    cells[w][(int) (d - rowStart)][lane] =
                            new CalendarChip(e, true,
                                    d == e.startDay,
                                    d == e.endDay,
                                    true,
                                    (int) (d - from));
                }
            }
        }
        // Single-day (and timed multi-day) chips per day.
        for (CalendarEvent e : sorted) {
            if (e.isBar()) continue;
            for (long d = e.startDay; d <= e.endDay; d++) {
                long idx = d - gridStart;
                if (idx < 0 || idx >= weeks * 7L) continue;
                int w = (int) (idx / 7);
                int c = (int) (idx % 7);
                boolean placed = false;
                for (int l = 0; l < lanes; l++) {
                    if (cells[w][c][l] == null) {
                        cells[w][c][l] = new CalendarChip(e,
                                false, true, true, true, 0);
                        placed = true;
                        break;
                    }
                }
                if (!placed) overflow[w][c]++;
            }
        }
        return cells;
    }

}
