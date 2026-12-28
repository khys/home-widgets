package io.github.khys.homewidgets;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProviderInfo;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;

/**
 * App-shortcut widget configuration screen: shown when
 * the widget is placed, and again on reconfigure where
 * the launcher supports it. The user picks which
 * installed apps appear as tiles (display order is the
 * order they were checked, starting from the current
 * selection) and how many tiles show at most; the choice
 * is stored per appWidgetId by ShortcutWidgetSupport.
 *
 * Same configure contract as the calendar screen: the
 * result starts out CANCELED, so backing out of a fresh
 * placement removes the widget, and backing out of a
 * reconfigure keeps the previous choice (nothing is
 * written until 保存). The given appWidgetId is checked
 * to belong to this app's shortcut provider before
 * anything is read or written.
 */
public class ShortcutWidgetConfigureActivity
        extends Activity {

    private int appWidgetId =
            AppWidgetManager.INVALID_APPWIDGET_ID;
    private final List<String> selected = new ArrayList<>();
    private int tileCount = Logic.TILE_COUNT_DEFAULT;
    private TextView countLabel;
    private TextView selectedLabel;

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
        Logic.ShortcutConfig config =
                ShortcutWidgetSupport.loadConfig(this,
                        appWidgetId);
        for (String pkg : config.tiles) selected.add(pkg);
        tileCount = config.tileCount;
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
                    && ShortcutWidgetProvider.class.getName()
                            .equals(info.provider
                                    .getClassName());
        } catch (RuntimeException e) {
            return false;
        }
    }

    private View buildScreen() {
        LinearLayout screen = Ui.column(this);
        screen.setBackgroundColor(Ui.BG);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(Ui.INK);
        bar.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 16),
                0);
        bar.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Ui.dp(this, Logic.BAR_HEIGHT_DP)));
        bar.addView(Ui.text(this, "アプリショートカット設定",
                17, Color.WHITE, true));
        screen.addView(bar);

        ScrollView scroll = new ScrollView(this);
        LinearLayout body = Ui.column(this);
        body.setPadding(Ui.dp(this, 16), Ui.dp(this, 6),
                Ui.dp(this, 16), Ui.dp(this, 24));
        scroll.addView(body);
        screen.addView(scroll,
                new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        0, 1));
        Ui.applyInsets(screen, this);

        // Tile count stepper.
        LinearLayout countCard = Ui.card(this);
        countCard.addView(Ui.text(this, "表示する個数", 16,
                Ui.INK, true));
        TextView countCaption = Ui.text(this,
                "ウィジェットに表示するタイルの最大数です。"
                        + "置いた大きさに収まる分だけ表示され、"
                        + "大きくすると続きが見えます。",
                13, Ui.MUTED, false);
        countCard.addView(countCaption,
                Ui.matchWrapTop(this, 4));
        LinearLayout stepper = new LinearLayout(this);
        stepper.setOrientation(LinearLayout.HORIZONTAL);
        stepper.setGravity(Gravity.CENTER_VERTICAL);
        Button minus = Ui.plainButton(this, "−");
        minus.setOnClickListener(v -> {
            tileCount = Math.max(Logic.TILE_COUNT_MIN,
                    tileCount - 1);
            refreshLabels();
        });
        countLabel = Ui.text(this, "", 17, Ui.INK, true);
        countLabel.setGravity(Gravity.CENTER);
        Button plus = Ui.plainButton(this, "＋");
        plus.setOnClickListener(v -> {
            tileCount = Math.min(Logic.TILE_COUNT_MAX,
                    tileCount + 1);
            refreshLabels();
        });
        stepper.addView(minus,
                new LinearLayout.LayoutParams(
                        Ui.dp(this, 64),
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        stepper.addView(countLabel,
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1));
        stepper.addView(plus,
                new LinearLayout.LayoutParams(
                        Ui.dp(this, 64),
                        ViewGroup.LayoutParams.WRAP_CONTENT));
        countCard.addView(stepper, Ui.matchWrapTop(this, 10));
        body.addView(countCard, Ui.matchWrapTop(this, 10));

        // App picker.
        LinearLayout appsCard = Ui.card(this);
        appsCard.addView(Ui.text(this, "表示するアプリ", 16,
                Ui.INK, true));
        selectedLabel = Ui.text(this, "", 13, Ui.MUTED,
                false);
        appsCard.addView(selectedLabel,
                Ui.matchWrapTop(this, 4));
        for (String[] app :
                ShortcutWidgetSupport.launcherApps(this)) {
            appsCard.addView(appRow(app[0], app[1]));
        }
        body.addView(appsCard, Ui.matchWrapTop(this, 12));

        Button save = Ui.primaryButton(this, "保存");
        save.setOnClickListener(v -> save());
        body.addView(save, Ui.matchWrapTop(this, 12));
        Button cancel = Ui.plainButton(this, "キャンセル");
        cancel.setOnClickListener(v -> finish());
        body.addView(cancel, Ui.matchWrapTop(this, 10));

        refreshLabels();
        return screen;
    }

    private View appRow(final String pkg, String label) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Ui.dp(this, 6), 0, Ui.dp(this, 6));
        row.setLayoutParams(Ui.matchWrap());

        ImageView icon = new ImageView(this);
        int edge = Ui.dp(this, 36);
        icon.setLayoutParams(new LinearLayout.LayoutParams(
                edge, edge));
        android.graphics.Bitmap bmp =
                ShortcutWidgetSupport.tileIconBitmap(this,
                        pkg, Logic.widgetAppIconBitmapEdgePx(
                                36, getResources()
                                        .getDisplayMetrics()
                                        .density));
        if (bmp != null) {
            icon.setImageBitmap(bmp);
        } else {
            icon.setImageResource(R.mipmap.ic_launcher);
        }
        row.addView(icon);

        TextView name = Ui.text(this, label, 15, Ui.INK,
                false);
        name.setMaxLines(2);
        name.setEllipsize(
                android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nameLp =
                new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT,
                        1);
        nameLp.leftMargin = Ui.dp(this, 12);
        nameLp.rightMargin = Ui.dp(this, 8);
        row.addView(name, nameLp);

        CheckBox check = new CheckBox(this);
        check.setChecked(selected.contains(pkg));
        check.setOnCheckedChangeListener((button, isChecked) -> {
            if (isChecked) {
                if (!selected.contains(pkg)) {
                    selected.add(pkg);
                }
            } else {
                selected.remove(pkg);
            }
            refreshLabels();
        });
        row.addView(check);
        row.setOnClickListener(
                v -> check.setChecked(!check.isChecked()));
        return row;
    }

    private void refreshLabels() {
        if (countLabel != null) {
            countLabel.setText(tileCount + "個");
        }
        if (selectedLabel != null) {
            selectedLabel.setText(selected.size()
                    + "個のアプリを選択中（選んだ順に表示）");
        }
    }

    private void save() {
        ShortcutWidgetSupport.saveConfig(this, appWidgetId,
                new Logic.ShortcutConfig(
                        selected.toArray(new String[0]),
                        tileCount));
        ShortcutWidgetSupport.updateWidget(this,
                AppWidgetManager.getInstance(this),
                appWidgetId);
        WidgetLog.log(this, "widget",
                "configured shortcut id=" + appWidgetId
                        + " tiles=" + selected.size()
                        + " count=" + tileCount);
        Intent result = new Intent();
        result.putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,
                appWidgetId);
        setResult(RESULT_OK, result);
        finish();
    }
}
