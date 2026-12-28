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
        int[] size = Logic.widgetSizeDp(false, 170, 340,
                100, 260);
        check("portrait size pairing",
                size[0] + "x" + size[1], "170x260");
        size = Logic.widgetSizeDp(true, 170, 340, 100, 260);
        check("landscape size pairing",
                size[0] + "x" + size[1], "340x100");

        // ---- calendar day-tap target ----
        check("day tap with Lifebear opens Lifebear",
                Logic.calendarOpenTarget(true),
                Logic.CALENDAR_OPEN_LIFEBEAR);
        check("day tap without Lifebear is generic",
                Logic.calendarOpenTarget(false),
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
