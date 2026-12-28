package io.github.khys.homewidgets;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Top screen: how to place the two widgets, the calendar
 * permission state, and the 診断 card. Flat white
 * standard (Ui): #F7F8FA ground, white cards, thin
 * #DCE0E4 border, no shadows, navy #232F3E.
 *
 * The calendar widget's permission prompt lands here
 * with requestCalendarPermission.
 */
public class MainActivity extends Activity {

    private TextView permissionStatus;
    private Button permissionButton;
    private TextView reportStatus;
    private Button reportButton;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        setContentView(buildScreen());
        handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleIntent(intent);
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshState();
    }

    private void handleIntent(Intent intent) {
        if (intent != null && intent.getBooleanExtra(
                "requestCalendarPermission", false)) {
            requestCalendarPermission();
        }
    }

    private void requestCalendarPermission() {
        if (!CalendarWidgetSupport.hasPermission(this)) {
            requestPermissions(new String[] {
                    Manifest.permission.READ_CALENDAR}, 1);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode,
            String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode,
                permissions, grantResults);
        // The calendar widget re-renders with events (or
        // keeps its permission prompt) either way.
        CalendarWidgetSupport.updateAll(this);
        refreshState();
    }

    // ---- screen ----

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
        bar.addView(Ui.text(this, "ホームウィジェット", 17,
                Color.WHITE, true));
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

        // ウィジェットの置き方
        LinearLayout widgetsCard = Ui.card(this);
        widgetsCard.addView(Ui.text(this, "ウィジェット", 16,
                Ui.INK, true));
        widgetsCard.addView(caption(
                "ホーム画面の空きスペースを長押しして"
                        + "「ウィジェット」から置けます。"),
                Ui.matchWrapTop(this, 4));
        widgetsCard.addView(caption(
                "・カレンダー（月表示）: 今週から先の予定を、"
                        + "週番号と予定チップで表示します。"
                        + "‹ ›で週送り、月表示タップで今週へ"
                        + "戻り、日タップでカレンダーアプリの"
                        + "その日を開きます。表示週数は置くとき"
                        + "に選べます（長押しで変更もできます）。"),
                Ui.matchWrapTop(this, 8));
        widgetsCard.addView(caption(
                "・アプリショートカット: よく使うアプリを"
                        + "タイルで並べて、タップで起動します。"
                        + "表示するアプリと個数は置くときに"
                        + "選べます（長押しで変更もできます）。"),
                Ui.matchWrapTop(this, 8));
        body.addView(widgetsCard, Ui.matchWrapTop(this, 10));

        // カレンダー権限
        LinearLayout permissionCard = Ui.card(this);
        permissionCard.addView(Ui.text(this,
                "カレンダーの権限", 16, Ui.INK, true));
        permissionStatus = caption("");
        permissionCard.addView(permissionStatus,
                Ui.matchWrapTop(this, 4));
        permissionButton = Ui.primaryButton(this,
                "カレンダーを許可");
        permissionButton.setOnClickListener(
                v -> requestCalendarPermission());
        permissionCard.addView(permissionButton,
                Ui.matchWrapTop(this, 10));
        body.addView(permissionCard,
                Ui.matchWrapTop(this, 12));

        // 診断
        LinearLayout diagnosticsCard = Ui.card(this);
        diagnosticsCard.addView(Ui.text(this, "診断", 16,
                Ui.INK, true));
        reportStatus = caption("");
        diagnosticsCard.addView(reportStatus,
                Ui.matchWrapTop(this, 4));
        reportButton = Ui.primaryButton(this,
                "レポートを送信");
        reportButton.setOnClickListener(v -> sendReport());
        diagnosticsCard.addView(reportButton,
                Ui.matchWrapTop(this, 10));
        body.addView(diagnosticsCard,
                Ui.matchWrapTop(this, 12));

        TextView version = Ui.text(this,
                "ホームウィジェット v" + Logic.APP_VERSION,
                12, Ui.MUTED, false);
        version.setGravity(Gravity.CENTER);
        body.addView(version, Ui.matchWrapTop(this, 16));
        return screen;
    }

    private TextView caption(String s) {
        TextView t = Ui.text(this, s, 13, Ui.MUTED, false);
        t.setLineSpacing(0, 1.25f);
        return t;
    }

    // ---- state ----

    private void refreshState() {
        boolean granted =
                CalendarWidgetSupport.hasPermission(this);
        if (permissionStatus != null) {
            permissionStatus.setText(granted
                    ? "許可されています。カレンダーウィジェット"
                            + "に予定が表示されます。"
                    : "まだ許可されていません。許可すると"
                            + "カレンダーウィジェットに予定が"
                            + "表示されます。予定の内容が"
                            + "このアプリの外へ送られることは"
                            + "ありません。");
        }
        if (permissionButton != null) {
            permissionButton.setVisibility(granted
                    ? View.GONE : View.VISIBLE);
        }
        if (reportStatus != null) {
            reportStatus.setText(ReportDispatch.statusLine(
                    this, ReportLog.hasCrash(this)));
        }
    }

    private void sendReport() {
        reportButton.setEnabled(false);
        reportButton.setText("送信中…");
        boolean started = ReportDispatch.send(this, "manual",
                ReportLog.buildReport(this, null),
                (ok, message) -> runOnUiThread(() -> {
                    reportButton.setEnabled(true);
                    reportButton.setText("レポートを送信");
                    if (ok) {
                        ReportLog.clearCrash(this);
                        ReportDispatch.clearCrashPending(this);
                    }
                    Toast.makeText(this, message,
                            Toast.LENGTH_LONG).show();
                    refreshState();
                }));
        if (!started) {
            reportButton.setEnabled(true);
            reportButton.setText("レポートを送信");
            Toast.makeText(this, "送信中です",
                    Toast.LENGTH_SHORT).show();
        }
    }
}
