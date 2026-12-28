package io.github.khys.homewidgets;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * Calendar widget configuration screen: shown when the widget is placed, and again on
 * reconfigure where the launcher supports it. The user
 * picks how many weeks from the current week the grid
 * shows (2-6, default 4); the choice is stored per
 * appWidgetId by CalendarWidgetSupport.
 *
 * Same configure contract as the other widget screens:
 * the result starts out CANCELED, so backing out of a
 * fresh placement removes the widget, and backing out of
 * a reconfigure keeps the previous choice (nothing is
 * written until 保存). The given appWidgetId is checked
 * to belong to this app's calendar provider before
 * anything is read or written.
 */
public class CalendarWidgetConfigureActivity
        extends Activity {

    private static final int PRIMARY = Color.rgb(35, 47, 62);
    private static final int PRIMARY_PRESSED =
            Color.rgb(52, 68, 86);
    private static final int BG = Color.rgb(247, 248, 250);
    private static final int BORDER = Color.rgb(220, 224, 228);
    private static final int MUTED = Color.rgb(117, 117, 117);
    private static final int INK = Color.rgb(33, 37, 41);
    private static final int PRESSED_BG =
            Color.rgb(238, 240, 243);

    private int appWidgetId =
            AppWidgetManager.INVALID_APPWIDGET_ID;
    private int selectedWeeks = Logic.CALENDAR_WEEKS_DEFAULT;
    private final List<Integer> rowWeeks = new ArrayList<>();
    private final List<LinearLayout> rows = new ArrayList<>();

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setResult(RESULT_CANCELED);
        Intent intent = getIntent();
        if (intent != null) {
            appWidgetId = intent.getIntExtra(
                    AppWidgetManager.EXTRA_APPWIDGET_ID,
                    AppWidgetManager.INVALID_APPWIDGET_ID);
        }
        if (!isOurWidget(appWidgetId)) {
            finish();
            return;
        }
        selectedWeeks = (int) CalendarWidgetSupport
                .loadState(this, appWidgetId)[0];
        setContentView(buildScreen());
    }

    private boolean isOurWidget(int id) {
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return false;
        }
        try {
            AppWidgetProviderInfo info = AppWidgetManager
                    .getInstance(this).getAppWidgetInfo(id);
            return info != null && info.provider != null
                    && getPackageName().equals(
                            info.provider.getPackageName())
                    && CalendarWidgetProvider.class
                            .getName().equals(
                                    info.provider
                                            .getClassName());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private View buildScreen() {
        LinearLayout screen = column();
        screen.setBackgroundColor(BG);
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(PRIMARY);
        bar.setPadding(dp(12), 0, dp(12), 0);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                dp(Logic.BAR_HEIGHT_DP)));
        bar.addView(text("カレンダーウィジェット設定", 17,
                Color.WHITE, true));
        screen.addView(bar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = column();
        body.setPadding(dp(16), dp(6), dp(16), dp(24));
        scroll.addView(body);
        screen.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        Ui.applyInsets(screen, this);

        LinearLayout card = card();
        card.addView(text("表示する週数", 16, INK, true));
        card.addView(caption(
                "今週を先頭に、何週分を表示するか選んで"
                + "ください。過去の週は表示されません。"
                + "ウィジェット上の‹ ›で週送り、タイトル"
                + "タップで今週へ戻ります。"));
        for (int w = Logic.CALENDAR_WEEKS_MIN;
                w <= Logic.CALENDAR_WEEKS_MAX; w++) {
            card.addView(weekRow(w));
        }
        body.addView(card);

        Button save = wideButton("保存", true);
        save.setOnClickListener(v -> save());
        body.addView(save);
        Button cancel = wideButton("キャンセル", false);
        cancel.setOnClickListener(v -> finish());
        body.addView(cancel);
        refreshRows();
        return screen;
    }

    private View weekRow(final int weeks) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(12), dp(12), dp(12), dp(12));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        row.setLayoutParams(lp);
        row.addView(text(weeks + "週分", 15, INK, false));
        row.setOnClickListener(v -> {
            selectedWeeks = weeks;
            refreshRows();
        });
        rowWeeks.add(weeks);
        rows.add(row);
        return row;
    }

    private void refreshRows() {
        for (int i = 0; i < rows.size(); i++) {
            boolean selected =
                    rowWeeks.get(i) == selectedWeeks;
            LinearLayout row = rows.get(i);
            row.setBackground(stateBg(
                    selected ? PRESSED_BG : Color.WHITE,
                    PRESSED_BG,
                    selected ? PRIMARY : BORDER, 11));
            TextView label = (TextView) row.getChildAt(0);
            label.setTypeface(label.getTypeface(), selected
                    ? android.graphics.Typeface.BOLD
                    : android.graphics.Typeface.NORMAL);
        }
    }

    private void save() {
        long[] state = CalendarWidgetSupport.loadState(
                this, appWidgetId);
        CalendarWidgetSupport.saveState(this, appWidgetId,
                selectedWeeks, state[1]);
        CalendarWidgetSupport.updateWidget(this,
                AppWidgetManager.getInstance(this),
                appWidgetId);
        WidgetLog.log(this, "widget",
                "configured calendar id=" + appWidgetId
                        + " weeks=" + selectedWeeks);
        Intent result = new Intent();
        result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                appWidgetId);
        setResult(RESULT_OK, result);
        finish();
    }

    // ---- small UI helpers (MainActivity texture) ----

    private int dp(int v) {
        return Math.round(v * getResources()
                .getDisplayMetrics().density);
    }

    private TextView text(String s, int sp, int color,
            boolean bold) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        if (bold) {
            t.setTypeface(t.getTypeface(),
                    android.graphics.Typeface.BOLD);
        }
        return t;
    }

    private LinearLayout column() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private GradientDrawable flatRect(int fill, int stroke,
            int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(radiusDp));
        g.setColor(fill);
        g.setStroke(dp(1), stroke);
        return g;
    }

    private StateListDrawable stateBg(int normal, int pressed,
            int stroke, int radiusDp) {
        StateListDrawable s = new StateListDrawable();
        s.addState(new int[]{android.R.attr.state_pressed},
                flatRect(pressed, stroke, radiusDp));
        s.addState(new int[]{},
                flatRect(normal, stroke, radiusDp));
        return s;
    }

    private Button button(String s, boolean primary) {
        Button b = new Button(this);
        b.setText(s);
        b.setAllCaps(false);
        b.setTextSize(14);
        b.setMinHeight(dp(44));
        b.setPadding(dp(16), 0, dp(16), 0);
        b.setElevation(0);
        b.setStateListAnimator(null);
        if (primary) {
            b.setBackground(stateBg(PRIMARY, PRIMARY_PRESSED,
                    PRIMARY, 11));
            b.setTextColor(Color.WHITE);
        } else {
            b.setBackground(stateBg(Color.WHITE, PRESSED_BG,
                    BORDER, 11));
            b.setTextColor(INK);
        }
        return b;
    }

    private Button wideButton(String s, boolean primary) {
        Button b = button(s, primary);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        b.setLayoutParams(lp);
        return b;
    }

    private LinearLayout card() {
        LinearLayout c = column();
        GradientDrawable g = new GradientDrawable();
        g.setCornerRadius(dp(12));
        g.setColor(Color.WHITE);
        g.setStroke(dp(1), BORDER);
        c.setBackground(g);
        c.setPadding(dp(16), dp(16), dp(16), dp(16));
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        c.setLayoutParams(lp);
        return c;
    }

    private TextView caption(String s) {
        TextView t = text(s, 12, MUTED, false);
        t.setLineSpacing(0, 1.25f);
        LinearLayout.LayoutParams lp =
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(4);
        t.setLayoutParams(lp);
        return t;
    }
}
