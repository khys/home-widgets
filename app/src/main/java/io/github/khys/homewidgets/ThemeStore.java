package io.github.khys.homewidgets;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * 表示テーマ（システムに従う／明るい／暗い）の保存。
 * ui-kit の FlatThemeMode の選択保存はアプリ側の約束なので、
 * ここで "system" / "light" / "dark" の文字列として持つ。
 *
 * 保存先は既存の "homewidgets" prefs で、キーは "themeMode"
 * だけを新しく足す。ウィジェットごとの設定キー
 * （cal-widget-<id> 等）には触れないので、配置・設定の
 * 引き継ぎは変わらない。ウィジェット本体の見た目
 * （固定ダーク配色）もこの設定では変わらない。
 */
public final class ThemeStore {
    private ThemeStore() {}

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences("homewidgets",
                Context.MODE_PRIVATE);
    }

    /** "system" / "light" / "dark"。未保存・未知の値は "system"。 */
    public static String themeMode(Context ctx) {
        String v = prefs(ctx).getString("themeMode", "system");
        return ("light".equals(v) || "dark".equals(v)) ? v : "system";
    }

    public static void saveThemeMode(Context ctx, String mode) {
        prefs(ctx).edit().putString("themeMode", mode).apply();
    }
}
