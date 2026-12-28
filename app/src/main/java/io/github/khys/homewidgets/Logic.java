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

    public static final String APP_VERSION = "0.2";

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

    /** One shortcut widget instance's configuration. */
    public static final class ShortcutConfig {
        public final String[] tiles;
        public final int tileCount;
        public ShortcutConfig(String[] tiles, int tileCount) {
            this.tiles = normalizeTiles(tiles);
            this.tileCount = normalizeTileCount(tileCount);
        }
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

    /** Serialise one shortcut config for prefs. */
    public static String shortcutConfigToJson(
            ShortcutConfig config) {
        ShortcutConfig c = config == null
                ? new ShortcutConfig(new String[0],
                        TILE_COUNT_DEFAULT)
                : config;
        StringBuilder b = new StringBuilder();
        b.append("{\"tileCount\":").append(c.tileCount)
                .append(",\"tiles\":[");
        for (int i = 0; i < c.tiles.length; i++) {
            if (i > 0) b.append(',');
            b.append('"').append(jsonEscape(c.tiles[i]))
                    .append('"');
        }
        return b.append("]}").toString();
    }

    /** Parse a stored shortcut config. Tolerant: null /
     *  empty / garbage yields no tiles (the support layer
     *  substitutes the default tiles for a fresh instance)
     *  and the default count. An explicitly empty tile list
     *  stays empty — the user unchecked everything. */
    public static ShortcutConfig shortcutConfigFromJson(
            String json) {
        if (json == null || json.trim().isEmpty()) {
            return new ShortcutConfig(new String[0],
                    TILE_COUNT_DEFAULT);
        }
        String[] tiles = jsonStringArray(json, "tiles");
        long tileCount = jsonLong(json, "tileCount");
        return new ShortcutConfig(
                tiles == null ? new String[0] : tiles,
                tileCount < 0 ? TILE_COUNT_DEFAULT
                        : (int) tileCount);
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

    /** Shortcut grid for a cell size: returns
     *  {columns, tilesShown}. Columns follow the width
     *  (1-4 cells), rows follow the height (1-3); the
     *  chosen tile count and the resolved tile count cap
     *  what renders. Unknown size (options not reported
     *  yet) assumes the default 2x2 placement. */
    public static int[] shortcutLayout(int widthDp,
            int heightDp, int tileCount, int tilesAvailable) {
        int widthCells = widthDp <= 0 ? 2
                : widthDp < 110 ? 1
                : widthDp < 180 ? 2
                : widthDp < 250 ? 3 : 4;
        int heightCells = heightDp <= 0 ? 2
                : heightDp < 110 ? 1
                : heightDp < 180 ? 2 : 3;
        int columns = widthCells;
        int wanted = Math.min(normalizeTileCount(tileCount),
                Math.max(0, tilesAvailable));
        int shown = Math.min(wanted, columns * heightCells);
        return new int[] {columns, shown};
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
        if (heightDp <= 0 || rows <= 0) return -1;
        int tileRow = TILE_ROW_MAX_DP;
        if (widthDp > 0 && columns > 0) {
            int cell = (widthDp - 16) / columns - 6;
            tileRow = Math.max(TILE_ROW_MIN_DP,
                    Math.min(TILE_ROW_MAX_DP, cell));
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
    // Lifebear does not handle the generic dated calendar
    // intent, so it never appears in the app chooser; when
    // it is installed the day tap addresses the dated
    // intent to it directly. Without it, the generic dated
    // intent (then a plain calendar-category launch) is
    // used, so devices without Lifebear keep working.

    /** Day tap opens Lifebear at the tapped day. */
    public static final String CALENDAR_OPEN_LIFEBEAR =
            "lifebear";
    /** Day tap uses the generic dated calendar intent. */
    public static final String CALENDAR_OPEN_GENERIC =
            "generic";

    /** Which app a calendar day tap opens, given whether
     *  Lifebear is installed on the device. */
    public static String calendarOpenTarget(
            boolean lifebearInstalled) {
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
