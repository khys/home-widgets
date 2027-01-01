package io.github.khys.homewidgets;

import java.util.ArrayList;
import java.util.List;

/** JVM tests for Logic's pure helpers: shortcut widget
 *  config/layout and calendar maths (month label, lanes,
 *  chip assignment with multi-day bars and overflow). */
public final class LogicTest {
    private static int failures;

    private static void check(String name, Object actual,
            Object expected) {
        boolean ok = expected == null ? actual == null
                : expected.equals(actual);
        if (!ok) {
            failures++;
            System.out.println("FAIL " + name + ": expected <"
                    + expected + "> but was <" + actual + ">");
        }
    }

    private static void checkTrue(String name,
            boolean actual) {
        check(name, actual, true);
    }

    public static void main(String[] args) {
        // ---- shortcut config ----
        check("default tile count",
                Logic.TILE_COUNT_DEFAULT, 6);
        check("default categories",
                String.join(",", Logic.DEFAULT_TILE_CATEGORIES),
                "calendar,browser,maps,mail,messaging,"
                        + "gallery");
        checkTrue("package valid",
                Logic.isValidPackageName("com.example.app"));
        checkTrue("package no dot invalid",
                !Logic.isValidPackageName("example"));
        checkTrue("package empty invalid",
                !Logic.isValidPackageName(""));
        checkTrue("package null invalid",
                !Logic.isValidPackageName(null));
        checkTrue("package leading digit invalid",
                !Logic.isValidPackageName("1com.example"));
        Logic.ShortcutConfig cfg = new Logic.ShortcutConfig(
                new String[] {"com.example.a", "bad",
                        "com.example.a", "org.sample.b"}, 4);
        check("tiles normalised",
                String.join(",", cfg.tiles),
                "com.example.a,org.sample.b");
        check("tile count kept", cfg.tileCount, 4);
        Logic.ShortcutConfig round =
                Logic.shortcutConfigFromJson(
                        Logic.shortcutConfigToJson(cfg));
        check("config round trip tiles",
                String.join(",", round.tiles),
                String.join(",", cfg.tiles));
        check("config round trip count", round.tileCount, 4);
        Logic.ShortcutConfig empty =
                Logic.shortcutConfigFromJson(
                        "{\"tileCount\":3,\"tiles\":[]}");
        check("explicit empty stays empty",
                empty.tiles.length, 0);
        check("explicit empty count", empty.tileCount, 3);
        Logic.ShortcutConfig garbage =
                Logic.shortcutConfigFromJson("not json");
        check("garbage tiles empty", garbage.tiles.length, 0);
        check("garbage count default", garbage.tileCount,
                Logic.TILE_COUNT_DEFAULT);
        check("count below min defaults",
                Logic.normalizeTileCount(0),
                Logic.TILE_COUNT_DEFAULT);
        check("count above max defaults",
                Logic.normalizeTileCount(99),
                Logic.TILE_COUNT_DEFAULT);

        // ---- web tiles mixed into the same grid ----
        // Migration: a config stored before web tiles
        // existed (tiles only) loads as app entries in
        // stored order.
        Logic.ShortcutConfig migrated =
                Logic.shortcutConfigFromJson(
                        "{\"tileCount\":4,\"tiles\":"
                        + "[\"com.example.a\","
                        + "\"org.sample.b\"]}");
        check("migration entry count",
                migrated.entries.length, 2);
        check("migration keeps order",
                migrated.entries[0].pkg + ","
                        + migrated.entries[1].pkg,
                "com.example.a,org.sample.b");
        check("migration has no web tiles",
                migrated.webTileCount(), 0);
        check("migration count kept", migrated.tileCount, 4);
        // Mixed config round trip: order, kinds, and the
        // app-only tiles fallback all survive.
        Logic.ShortcutConfig mixed =
                new Logic.ShortcutConfig(
                        new Logic.TileEntry[] {
                            Logic.TileEntry.app("com.example.a"),
                            Logic.TileEntry.web("ニュース",
                                    "example.com/news"),
                            Logic.TileEntry.app("org.sample.b"),
                            Logic.TileEntry.web("天気",
                                    "https://weather.example.jp/"),
                        }, 6);
        String mixedJson =
                Logic.shortcutConfigToJson(mixed);
        Logic.ShortcutConfig mixedRound =
                Logic.shortcutConfigFromJson(mixedJson);
        check("mixed entry count",
                mixedRound.entries.length, 4);
        check("mixed order kinds",
                mixedRound.entries[0].kind + ","
                        + mixedRound.entries[1].kind + ","
                        + mixedRound.entries[2].kind + ","
                        + mixedRound.entries[3].kind,
                "app,web,app,web");
        check("bare host completed to https",
                mixedRound.entries[1].url,
                "https://example.com/news");
        check("web label kept",
                mixedRound.entries[1].label, "ニュース");
        check("tiles fallback holds apps only",
                String.join(",", mixedRound.tiles),
                "com.example.a,org.sample.b");
        check("web tile count", mixedRound.webTileCount(), 2);
        // Labels/URLs with JSON-special characters survive.
        Logic.ShortcutConfig quoted =
                Logic.shortcutConfigFromJson(
                        Logic.shortcutConfigToJson(
                                new Logic.ShortcutConfig(
                                        new Logic.TileEntry[] {
                                            Logic.TileEntry.web(
                                                    "a\"b\\c",
                                                    "https://example.com/"
                                                    + "?q=\"x\""),
                                        }, 1)));
        check("quoted label round trip",
                quoted.entries[0].label, "a\"b\\c");
        // Duplicates and invalid entries are dropped.
        Logic.ShortcutConfig dedup =
                new Logic.ShortcutConfig(
                        new Logic.TileEntry[] {
                            Logic.TileEntry.web("a",
                                    "https://example.com/"),
                            Logic.TileEntry.web("b",
                                    "https://example.com/"),
                            Logic.TileEntry.web("",
                                    "https://example.org/"),
                            Logic.TileEntry.app("bad"),
                        }, 6);
        check("web dedup and invalid dropped",
                dedup.entries.length, 1);
        // Drag reorder moves without mutating the input.
        Logic.TileEntry[] moved = Logic.moveEntry(
                mixed.entries, 3, 0);
        check("moveEntry to front",
                moved[0].label, "天気");
        check("moveEntry keeps input",
                mixed.entries[0].pkg, "com.example.a");
        check("moveEntry clamps",
                Logic.moveEntry(mixed.entries, 0, 99)[3].pkg,
                "com.example.a");

        // ---- short names (省略名) + name switch ----
        // Short names ride on both tile kinds and survive
        // the JSON round trip; tiles without one stay
        // empty (original name).
        Logic.ShortcutConfig named =
                new Logic.ShortcutConfig(
                        new Logic.TileEntry[] {
                            Logic.TileEntry.app(
                                    "com.example.a", "例"),
                            Logic.TileEntry.web("ニュースサイト",
                                    "example.com/news", "速報"),
                            Logic.TileEntry.app("org.sample.b"),
                        }, 6, false);
        String namedJson =
                Logic.shortcutConfigToJson(named);
        Logic.ShortcutConfig namedRound =
                Logic.shortcutConfigFromJson(namedJson);
        check("short name app round trip",
                namedRound.entries[0].shortName, "例");
        check("short name web round trip",
                namedRound.entries[1].shortName, "速報");
        check("no short name stays empty",
                namedRound.entries[2].shortName, "");
        check("short name count",
                namedRound.shortNameCount(), 2);
        check("showNames off round trip",
                namedRound.showNames, false);
        check("tiles fallback unchanged by short names",
                String.join(",", namedRound.tiles),
                "com.example.a,org.sample.b");
        // Display label: short name wins, empty falls back
        // to the original name.
        check("display label uses short name",
                named.entries[0].displayLabel("長い名前"),
                "例");
        check("display label falls back to original",
                named.entries[2].displayLabel("元の名前"),
                "元の名前");
        check("display label null original",
                named.entries[2].displayLabel(null), "");
        // Editing: withShortName sets and clears, kind and
        // identity are untouched.
        Logic.TileEntry renamed =
                named.entries[2].withShortName("  短い  ");
        check("withShortName trims",
                renamed.shortName, "短い");
        check("withShortName keeps key",
                renamed.key(), named.entries[2].key());
        check("withShortName empty clears",
                renamed.withShortName("  ").shortName, "");
        check("withShortName keeps web url",
                named.entries[1].withShortName("新").url,
                "https://example.com/news");
        // Normalisation: cap, line breaks, null.
        check("short name capped",
                Logic.normalizeShortName(
                        "1234567890123456789012345").length(),
                Logic.SHORT_NAME_MAX);
        check("short name newline removed",
                Logic.normalizeShortName("あ\nい"), "あ い");
        check("short name null empty",
                Logic.normalizeShortName(null), "");
        // JSON-special characters in a short name survive.
        Logic.ShortcutConfig namedQuoted =
                Logic.shortcutConfigFromJson(
                        Logic.shortcutConfigToJson(
                                new Logic.ShortcutConfig(
                                        new Logic.TileEntry[] {
                                            Logic.TileEntry.app(
                                                    "com.example.a",
                                                    "a\"b\\c"),
                                        }, 1)));
        check("quoted short name round trip",
                namedQuoted.entries[0].shortName, "a\"b\\c");
        check("showNames defaults on in new config",
                namedQuoted.showNames, true);
        // Old stored formats: entries without short /
        // showNames (v0.5-v0.7) and tiles-only (pre-v0.5)
        // both load with names shown and no short names.
        Logic.ShortcutConfig preShort =
                Logic.shortcutConfigFromJson(
                        "{\"tileCount\":4,\"tiles\":"
                        + "[\"com.example.a\"],\"entries\":["
                        + "{\"kind\":\"app\","
                        + "\"pkg\":\"com.example.a\"},"
                        + "{\"kind\":\"web\",\"label\":\"天気\","
                        + "\"url\":\"https://example.jp/\"}]}");
        check("pre-short entries load",
                preShort.entries.length, 2);
        check("pre-short short names empty",
                preShort.entries[0].shortName
                        + preShort.entries[1].shortName, "");
        check("pre-short showNames on",
                preShort.showNames, true);
        check("tiles-only showNames on",
                migrated.showNames, true);
        check("tiles-only short names empty",
                migrated.entries[0].shortName, "");
        // Explicit showNames true / garbage value.
        check("showNames true parsed",
                Logic.shortcutConfigFromJson(
                        "{\"tileCount\":2,\"showNames\":true,"
                        + "\"tiles\":[]}").showNames, true);
        check("showNames garbage defaults on",
                Logic.shortcutConfigFromJson(
                        "{\"tileCount\":2,\"showNames\":\"no\","
                        + "\"tiles\":[]}").showNames, true);
        check("jsonBoolean absent null",
                Logic.jsonBoolean("{}", "showNames"), null);

        // ---- web URL validation ----
        check("valid https url",
                Logic.validateWebTile("例",
                        "https://example.com/path?q=1"), null);
        check("bare host valid",
                Logic.validateWebTile("例", "example.com"),
                null);
        checkTrue("http rejected",
                Logic.validateWebTile("例",
                        "http://example.com/") != null);
        checkTrue("other scheme rejected",
                Logic.validateWebTile("例",
                        "ftp://example.com/") != null);
        checkTrue("hostless rejected",
                Logic.validateWebTile("例", "https:///path")
                        != null);
        checkTrue("no dot host rejected",
                Logic.validateWebTile("例",
                        "https://localhost/") != null);
        checkTrue("space rejected",
                Logic.validateWebTile("例",
                        "https://exa mple.com/") != null);
        checkTrue("userinfo rejected",
                Logic.validateWebTile("例",
                        "https://user@example.com/") != null);
        checkTrue("empty label rejected",
                Logic.validateWebTile("  ",
                        "https://example.com/") != null);
        checkTrue("empty url rejected",
                Logic.validateWebTile("例", "") != null);
        checkTrue("bad port rejected",
                Logic.validateWebTile("例",
                        "https://example.com:abc/") != null);
        check("port kept in host",
                Logic.webHost("https://example.com:8443/x"),
                "example.com:8443");

        // ---- favicon derivation ----
        check("favicon.ico url",
                Logic.faviconIcoUrl(
                        "https://example.com/news/today"),
                "https://example.com/favicon.ico");
        check("favicon from link rel icon",
                Logic.parseFaviconHref(
                        "<link rel=\"stylesheet\" href=\"/a.css\">"
                        + "<link rel=\"icon\" "
                        + "href=\"/img/f.png\">",
                        "https://example.com/news"),
                "https://example.com/img/f.png");
        check("favicon relative href",
                Logic.parseFaviconHref(
                        "<link href='fav.png' rel='shortcut icon'>",
                        "https://example.com/news/today"),
                "https://example.com/news/fav.png");
        check("favicon protocol relative",
                Logic.parseFaviconHref(
                        "<link rel=\"apple-touch-icon\" "
                        + "href=\"//cdn.example.net/i.png\">",
                        "https://example.com/"),
                "https://cdn.example.net/i.png");
        check("http favicon rejected",
                Logic.parseFaviconHref(
                        "<link rel=\"icon\" "
                        + "href=\"http://example.com/f.png\">",
                        "https://example.com/"), null);
        check("no favicon declared",
                Logic.parseFaviconHref("<html></html>",
                        "https://example.com/"), null);
        // .ico entry selection: 16px BMP + 64px PNG,
        // the PNG wins; garbage is not an icon.
        byte[] ico = new byte[6 + 32 + 4 + 8];
        ico[2] = 1; ico[4] = 2;
        ico[6] = 16;
        ico[6 + 8] = 4; ico[6 + 12] = 38;
        ico[22] = 64;
        ico[22 + 8] = 8; ico[22 + 12] = 42;
        ico[42] = (byte) 0x89; ico[43] = 'P';
        ico[44] = 'N'; ico[45] = 'G';
        int[] best = Logic.icoBestEntry(ico);
        checkTrue("ico best is png entry",
                best != null && best[2] == 1 && best[3] == 64
                        && best[0] == 42 && best[1] == 8);
        check("ico garbage rejected",
                Logic.icoBestEntry(new byte[] {1, 2, 3}), null);

        // ---- shortcut layout ----
        int[] layout = Logic.shortcutLayout(170, 170, 6, 6);
        check("2x2 columns", layout[0], 2);
        check("2x2 shown capped by cells", layout[1], 4);
        layout = Logic.shortcutLayout(340, 260, 12, 12);
        check("4-wide columns", layout[0], 4);
        check("tall shown", layout[1], 12);
        layout = Logic.shortcutLayout(0, 0, 6, 6);
        check("unknown size assumes 2x2 cols", layout[0], 2);
        check("unknown size assumes 2x2 shown", layout[1], 4);
        layout = Logic.shortcutLayout(340, 100, 6, 6);
        check("one row high shown", layout[1], 4);
        layout = Logic.shortcutLayout(340, 260, 2, 12);
        check("chosen count caps shown", layout[1], 2);
        layout = Logic.shortcutLayout(340, 260, 6, 0);
        check("no tiles shown none", layout[1], 0);
        check("row height snug is fill",
                Logic.shortcutRowHeightDp(170, 150, 2, 2), -1);
        checkTrue("row height tall is capped",
                Logic.shortcutRowHeightDp(170, 400, 2, 2) > 0);

        // Named layout is unchanged from before v0.9 at
        // every boundary (width 110/180/250, height
        // 110/180), and the 4-arg form means names shown.
        int[][] namedWidths = {
                {60, 1}, {109, 1}, {110, 2}, {179, 2},
                {180, 3}, {249, 3}, {250, 4}, {400, 4}};
        for (int[] c : namedWidths) {
            check("named columns w=" + c[0],
                    Logic.shortcutLayout(c[0], 400, 12, 12,
                            true)[0], c[1]);
            check("named columns default w=" + c[0],
                    Logic.shortcutLayout(c[0], 400, 12, 12)[0],
                    c[1]);
        }
        int[][] namedHeights = {
                {60, 4}, {109, 4}, {110, 8}, {179, 8},
                {180, 12}, {400, 12}};
        for (int[] c : namedHeights) {
            // 340dp wide is 4 columns; shown = 4 * rows.
            check("named shown h=" + c[0],
                    Logic.shortcutLayout(340, c[0], 12, 12,
                            true)[1], c[1]);
        }

        // Names hidden: 44dp pitch, columns/rows 1-6.
        // Boundaries at 104/148/192/236/280 on each axis.
        int[][] packedWidths = {
                {60, 1}, {103, 1}, {104, 2}, {147, 2},
                {148, 3}, {191, 3}, {192, 4}, {235, 4},
                {236, 5}, {279, 5}, {280, 6}, {400, 6}};
        for (int[] c : packedWidths) {
            check("packed columns w=" + c[0],
                    Logic.shortcutLayout(c[0], 400, 12, 12,
                            false)[0], c[1]);
        }
        int[][] packedHeights = {
                {60, 2}, {103, 2}, {104, 4}, {147, 4},
                {148, 6}, {191, 6}, {192, 8}, {235, 8},
                {236, 10}, {279, 10}, {280, 12}, {400, 12}};
        for (int[] c : packedHeights) {
            // 104dp wide packs 2 columns; shown = 2 * rows.
            check("packed shown h=" + c[0],
                    Logic.shortcutLayout(104, c[0], 12, 12,
                            false)[1], c[1]);
        }
        // Same 170x170 placement: named 2x2=4, packed
        // 3x3=9 (capped by the chosen count).
        layout = Logic.shortcutLayout(170, 170, 12, 12, false);
        check("packed 170 columns", layout[0], 3);
        check("packed 170 shown", layout[1], 9);
        layout = Logic.shortcutLayout(170, 170, 6, 6, false);
        check("packed chosen count caps", layout[1], 6);
        // One-row strip keeps more tiles when packed.
        layout = Logic.shortcutLayout(170, 60, 12, 12, false);
        check("packed strip columns", layout[0], 3);
        check("packed strip shown", layout[1], 3);
        layout = Logic.shortcutLayout(0, 0, 6, 6, false);
        check("packed unknown size cols", layout[0], 2);
        check("packed unknown size shown", layout[1], 4);

        // Icon size follows the cell when packed.
        check("named icon fixed",
                Logic.shortcutIconSizeDp(true, 44, 44), 30);
        check("packed icon at pitch cell",
                Logic.shortcutIconSizeDp(false, 44, 44), 30);
        check("packed icon roomy cell",
                Logic.shortcutIconSizeDp(false, 80, 80), 40);
        check("packed icon short cell",
                Logic.shortcutIconSizeDp(false, 80, 48), 34);
        check("packed icon tiny cell floor",
                Logic.shortcutIconSizeDp(false, 30, 30), 24);
        check("packed icon unknown cell",
                Logic.shortcutIconSizeDp(false, 0, 0), 40);
        // Packed row height caps tighter than named.
        check("packed row height snug is fill",
                Logic.shortcutRowHeightDp(170, 160, 3, 3,
                        false), -1);
        check("packed row height tall capped at pitch+",
                Logic.shortcutRowHeightDp(170, 400, 3, 3,
                        false), 51);
        checkTrue("named row height unchanged tall",
                Logic.shortcutRowHeightDp(170, 400, 2, 2, true)
                        == Logic.shortcutRowHeightDp(
                                170, 400, 2, 2));
        int[] size = Logic.widgetSizeDp(false, 170, 340,
                100, 260);
        check("portrait size pairing",
                size[0] + "x" + size[1], "170x260");
        size = Logic.widgetSizeDp(true, 170, 340, 100, 260);
        check("landscape size pairing",
                size[0] + "x" + size[1], "340x100");

        // ---- calendar day-tap target ----
        // Stored values: "default" is the configure
        // screen's auto (device default calendar),
        // "auto" is the legacy pre-v0.11
        // Lifebear-preferring value kept for existing
        // instances, otherwise a chosen package.
        // Missing/corrupt values (settings written
        // before the choice existed) mean legacy auto.
        check("open choice missing is legacy auto",
                Logic.normalizeCalendarOpenChoice(null),
                Logic.CALENDAR_OPEN_AUTO);
        check("open choice empty is legacy auto",
                Logic.normalizeCalendarOpenChoice(""),
                Logic.CALENDAR_OPEN_AUTO);
        check("open choice corrupt is legacy auto",
                Logic.normalizeCalendarOpenChoice("not a pkg!"),
                Logic.CALENDAR_OPEN_AUTO);
        check("open choice legacy auto kept",
                Logic.normalizeCalendarOpenChoice("auto"),
                Logic.CALENDAR_OPEN_AUTO);
        check("open choice default (auto) kept",
                Logic.normalizeCalendarOpenChoice("default"),
                Logic.CALENDAR_OPEN_DEFAULT);
        check("open choice package kept",
                Logic.normalizeCalendarOpenChoice(
                        "com.example.calendar"),
                "com.example.calendar");
        // Save/read round trip through the normalizer, as
        // the prefs storage does, for every value kind.
        check("open choice round trip legacy auto",
                Logic.normalizeCalendarOpenChoice(
                        Logic.normalizeCalendarOpenChoice(
                                "auto")),
                "auto");
        check("open choice round trip default",
                Logic.normalizeCalendarOpenChoice(
                        Logic.normalizeCalendarOpenChoice(
                                "default")),
                "default");
        check("open choice round trip app",
                Logic.normalizeCalendarOpenChoice(
                        Logic.normalizeCalendarOpenChoice(
                                "jp.co.lifebear")),
                "jp.co.lifebear");
        // Migration at the configure screen: stored
        // value wins; no value + existing state keeps
        // legacy auto; no value + no state (brand-new
        // placement) starts on auto/default.
        check("initial stored default wins",
                Logic.initialCalendarOpenChoice(
                        "default", true),
                Logic.CALENDAR_OPEN_DEFAULT);
        check("initial stored legacy auto wins",
                Logic.initialCalendarOpenChoice(
                        "auto", true),
                Logic.CALENDAR_OPEN_AUTO);
        check("initial stored package wins",
                Logic.initialCalendarOpenChoice(
                        "com.example.calendar", true),
                "com.example.calendar");
        check("initial missing with state is legacy",
                Logic.initialCalendarOpenChoice(null, true),
                Logic.CALENDAR_OPEN_AUTO);
        check("initial missing new placement is auto",
                Logic.initialCalendarOpenChoice(null, false),
                Logic.CALENDAR_OPEN_DEFAULT);
        check("open kind legacy auto",
                Logic.calendarOpenKind("auto"), "auto");
        check("open kind default",
                Logic.calendarOpenKind("default"), "default");
        check("open kind app hides package",
                Logic.calendarOpenKind("com.example.calendar"),
                Logic.CALENDAR_OPEN_APP);
        check("open kind corrupt is legacy auto",
                Logic.calendarOpenKind(null), "auto");
        checkTrue("open package null for legacy auto",
                Logic.calendarOpenPackage("auto") == null);
        checkTrue("open package null for default",
                Logic.calendarOpenPackage("default") == null);
        check("open package for app",
                Logic.calendarOpenPackage(
                        "com.example.calendar"),
                "com.example.calendar");
        // Display: legacy auto shows as Lifebear chosen
        // when installed, as auto (no package) when not.
        check("display legacy auto with Lifebear",
                Logic.calendarOpenDisplayPackage(
                        "auto", true),
                Logic.LIFEBEAR_PACKAGE);
        checkTrue("display legacy auto without Lifebear",
                Logic.calendarOpenDisplayPackage(
                        "auto", false) == null);
        checkTrue("display missing with Lifebear",
                Logic.LIFEBEAR_PACKAGE.equals(
                        Logic.calendarOpenDisplayPackage(
                                null, true)));
        checkTrue("display default is auto row",
                Logic.calendarOpenDisplayPackage(
                        "default", true) == null);
        check("display chosen package",
                Logic.calendarOpenDisplayPackage(
                        "com.example.calendar", true),
                "com.example.calendar");
        // Target branches: legacy auto x Lifebear,
        // default (auto), chosen present/absent.
        check("legacy auto with Lifebear opens Lifebear",
                Logic.calendarOpenTarget("auto", true, false),
                Logic.CALENDAR_OPEN_LIFEBEAR);
        check("legacy auto without Lifebear is generic",
                Logic.calendarOpenTarget("auto", false, false),
                Logic.CALENDAR_OPEN_GENERIC);
        check("missing choice with Lifebear is legacy",
                Logic.calendarOpenTarget(null, true, false),
                Logic.CALENDAR_OPEN_LIFEBEAR);
        check("missing choice without Lifebear generic",
                Logic.calendarOpenTarget(null, false, false),
                Logic.CALENDAR_OPEN_GENERIC);
        check("auto/default ignores Lifebear",
                Logic.calendarOpenTarget(
                        "default", true, false),
                Logic.CALENDAR_OPEN_GENERIC);
        check("auto/default without Lifebear generic",
                Logic.calendarOpenTarget(
                        "default", false, false),
                Logic.CALENDAR_OPEN_GENERIC);
        check("chosen app present opens chosen",
                Logic.calendarOpenTarget(
                        "com.example.calendar", true, true),
                Logic.CALENDAR_OPEN_CHOSEN);
        check("chosen app absent falls back generic",
                Logic.calendarOpenTarget(
                        "com.example.calendar", true, false),
                Logic.CALENDAR_OPEN_GENERIC);
        check("chosen Lifebear present opens chosen",
                Logic.calendarOpenTarget(
                        "jp.co.lifebear", true, true),
                Logic.CALENDAR_OPEN_CHOSEN);
        check("chosen Lifebear absent falls back generic",
                Logic.calendarOpenTarget(
                        "jp.co.lifebear", false, false),
                Logic.CALENDAR_OPEN_GENERIC);

        // ---- calendar maths: 2026-12-28 is a Monday ----
        long day = Logic.calendarEpochDay(2026, 12, 28);
        int[] civil = Logic.calendarCivil(day);
        check("civil round trip",
                civil[0] + "-" + civil[1] + "-" + civil[2],
                "2026-12-28");
        check("week start of Monday",
                Logic.calendarWeekStart(day), day);
        check("week number of 2026-12-28",
                Logic.calendarWeekNumber(day), 53);
        check("weeks below min falls back to default",
                Logic.calendarClampWeeks(1),
                Logic.CALENDAR_WEEKS_DEFAULT);
        check("weeks clamp high", Logic.calendarClampWeeks(99),
                Logic.CALENDAR_WEEKS_MAX);
        // Compact month label for the weekday bar (no
        // header row): 4 weeks from 2026-12-28 cross into
        // January.
        check("month label cross year",
                Logic.calendarRangeTitle(day, 4, 2026),
                "12-1月");
        check("month label single month",
                Logic.calendarRangeTitle(
                        Logic.calendarEpochDay(2026, 12, 7), 2,
                        2026),
                "12月");
        check("month label other year",
                Logic.calendarRangeTitle(
                        Logic.calendarEpochDay(2027, 1, 4), 2,
                        2026),
                "2027年1月");
        check("lanes unknown height",
                Logic.calendarLaneCount(0, 4), 2);
        check("lanes normal height",
                Logic.calendarLaneCount(250, 4), 2);
        check("lanes tall height",
                Logic.calendarLaneCount(300, 4), 3);

        // ---- chip assignment: multi-day bar + overflow ----
        List<Logic.CalendarEvent> events = new ArrayList<>();
        // All-day bar Wed 12/30 .. Sat 1/2 (crosses month).
        events.add(new Logic.CalendarEvent("旅行", 0xFF0000,
                day + 2, day + 5, true, 0));
        // Five timed events on Monday: 2 lanes + overflow.
        for (int i = 0; i < 5; i++) {
            events.add(new Logic.CalendarEvent("予定" + i,
                    0x00FF00, day, day, false, i));
        }
        int[][] overflow = new int[4][7];
        Logic.CalendarChip[][][] cells =
                Logic.calendarAssign(events, day, 4, 2,
                        overflow);
        checkTrue("bar starts Wed",
                cells[0][2].length > 0
                        && cells[0][2][0].bar
                        && cells[0][2][0].barStart);
        checkTrue("bar continues Thu",
                cells[0][3].length > 0
                        && cells[0][3][0].bar
                        && !cells[0][3][0].barStart
                        && !cells[0][3][0].barEnd);
        checkTrue("bar ends Sat",
                cells[0][5].length > 0
                        && cells[0][5][0].bar
                        && cells[0][5][0].barEnd);
        check("monday chips capped at lanes",
                cells[0][0].length, 2);
        check("monday overflow counted", overflow[0][0], 3);
        int emptyChips = 0;
        for (Logic.CalendarChip chip : cells[1][0]) {
            if (chip != null) emptyChips++;
        }
        check("empty day no chips", emptyChips, 0);
        check("empty day no overflow", overflow[1][0], 0);

        // ---- app search (configure screen filter) ----
        String[] appLabels = {"カレンダー", "Google マップ",
                "ブラウザ", "天気予報", "Maps Go"};
        check("search empty query all",
                Logic.filterAppIndexes(appLabels, "").length,
                5);
        check("search blank query all",
                Logic.filterAppIndexes(appLabels, "  ").length,
                5);
        check("search null query all",
                Logic.filterAppIndexes(appLabels, null).length,
                5);
        check("search substring",
                Logic.filterAppIndexes(appLabels, "マップ")[0],
                1);
        check("search case-insensitive",
                Logic.filterAppIndexes(appLabels, "google")
                        .length,
                1);
        check("search case-insensitive upper",
                Logic.filterAppIndexes(appLabels, "MAPS")
                        .length,
                1);
        check("search fullwidth query",
                Logic.filterAppIndexes(appLabels, "Ｇｏｏｇｌｅ")
                        .length,
                1);
        check("search hiragana finds katakana",
                Logic.filterAppIndexes(appLabels, "かれんだー")
                        .length,
                1);
        check("search katakana finds katakana",
                Logic.filterAppIndexes(appLabels, "ブラウザ")
                        .length,
                1);
        check("search hiragana partial",
                Logic.filterAppIndexes(appLabels, "ぶらう")
                        .length,
                1);
        check("search spacing ignored",
                Logic.filterAppIndexes(appLabels,
                        "googleマップ").length,
                1);
        check("search kanji substring",
                Logic.filterAppIndexes(appLabels, "天気")
                        .length,
                1);
        check("search no match",
                Logic.filterAppIndexes(appLabels, "存在しない")
                        .length,
                0);
        check("search null labels",
                Logic.filterAppIndexes(null, "a").length, 0);
        checkTrue("search matches empty query",
                Logic.appSearchMatches("何か", ""));
        checkTrue("search label null no match",
                !Logic.appSearchMatches(null, "a"));
        // Order is preserved and indexes point at the
        // original list, so hidden selections are untouched.
        int[] mHits = Logic.filterAppIndexes(
                new String[] {"Alpha", "Beta", "Alphabet"},
                "alpha");
        check("search order preserved",
                mHits[0] + "," + mHits[1], "0,2");

        // ---- log hygiene ----
        check("mask email",
                Logic.maskSensitive("mail a.b@example.com end"),
                "mail [email] end");
        check("trim log keeps tail lines",
                Logic.trimLog("one\ntwo\nthree\n", 10),
                "three\n");

        if (failures > 0) {
            System.out.println(failures + " test(s) failed");
            System.exit(1);
        }
        System.out.println("LogicTest: all passed");
    }
}
