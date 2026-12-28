package io.github.khys.homewidgets;

/** JVM tests for ReportSender's pure logic (payload building,
 * JSON escaping/extraction, body trimming). */
public final class ReportSenderTest {
    private static int failures;

    private static void check(String name, Object actual, Object expected) {
        boolean ok = expected == null ? actual == null
                : expected.equals(actual);
        if (!ok) {
            failures++;
            System.out.println("FAIL " + name + ": expected <" + expected
                    + "> but was <" + actual + ">");
        }
    }

    private static void checkTrue(String name, boolean cond) {
        if (!cond) {
            failures++;
            System.out.println("FAIL " + name);
        }
    }

    public static void main(String[] args) {
        check("jsonEscape quote", ReportSender.jsonEscape("a\"b"),
                "a\\\"b");
        check("jsonEscape backslash", ReportSender.jsonEscape("a\\b"),
                "a\\\\b");
        check("jsonEscape newline", ReportSender.jsonEscape("a\nb"),
                "a\\nb");
        check("jsonEscape control", ReportSender.jsonEscape(""),
                "\\u0001");
        check("jsonEscape japanese", ReportSender.jsonEscape("診断"),
                "診断");

        check("jsonString basic",
                ReportSender.jsonString("{\"idToken\":\"abc\"}", "idToken"),
                "abc");
        check("jsonString missing",
                ReportSender.jsonString("{\"x\":1}", "idToken"), null);
        check("jsonString null input",
                ReportSender.jsonString(null, "idToken"), null);

        check("trimBody null", ReportSender.trimBody(null), "");
        check("trimBody short", ReportSender.trimBody("abc"), "abc");
        StringBuilder longBody = new StringBuilder();
        for (int i = 0; i < 100000; i++) {
            longBody.append("line").append(i).append('\n');
        }
        String trimmed = ReportSender.trimBody(longBody.toString());
        checkTrue("trimBody keeps tail within limit",
                trimmed.length() <= ReportSender.BODY_MAX_CHARS
                        && longBody.toString().endsWith(trimmed));

        String payload = ReportSender.buildPayload(
                "homewidgets", "ホームウィジェット", "0.1", 3, "manual", "uid123",
                "body \"quoted\"", 1700000000000L);
        checkTrue("payload has project path",
                payload.contains("/databases/(default)/documents/reports/"));
        checkTrue("payload escapes body",
                payload.contains("body \\\"quoted\\\""));
        checkTrue("payload server timestamp",
                payload.contains("\"setToServerValue\":\"REQUEST_TIME\""));
        checkTrue("payload versionCode",
                payload.contains("\"integerValue\":\"3\""));

        checkTrue("docId sanitizes uid",
                ReportSender.docId(123L, "a/b-c!d").startsWith("123-abcd-"));
        checkTrue("rfc3339 shape",
                ReportSender.rfc3339(0L).matches(
                        "\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z"));

        if (failures > 0) {
            System.out.println(failures + " test(s) failed");
            System.exit(1);
        }
        System.out.println("ReportSenderTest: all passed");
    }
}
