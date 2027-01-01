package io.github.khys.homewidgets

import android.Manifest
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.khys.uikit.FlatButton
import io.github.khys.uikit.FlatCard
import io.github.khys.uikit.FlatThemeMode
import io.github.khys.uikit.FlatThemeModeSelector
import io.github.khys.uikit.NoteText
import io.github.khys.uikit.SectionTitle
import io.github.khys.uikit.flatPalette

/**
 * トップ画面: ウィジェットの置き方、カレンダー権限の状態、診断カード。
 * 画面だけ Jetpack Compose 化（v0.3）。権限判定・ウィジェット描画・
 * レポート送信は既存 Java（CalendarWidgetSupport / ReportDispatch /
 * ReportLog）をそのまま使う。
 *
 * カレンダーウィジェットの権限案内タップは
 * requestCalendarPermission 付きでここへ来る。
 *
 * v0.12 で共通UIライブラリ ui-kit（v0.1.6）へ移行し、
 * 表示テーマ（システムに従う／明るい／暗い）をここで
 * 選べるようにした。アプリ色は紺のまま、固定色は役割色に
 * 寄せた。ウィジェット本体の見た目（固定ダーク配色）と
 * ウィジェットごとの設定は変わらない（表示テーマの保存
 * だけ ThemeStore に追加）。
 */
class MainActivity : ComponentActivity() {

    // 権限状態など、画面外で変わるものを onResume で読み直すための合図
    private var resumeTick by mutableIntStateOf(0)
    private var themeMode by mutableStateOf(FlatThemeMode.System)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        themeMode = themeModeOf(ThemeStore.themeMode(this))
        setContent {
            HomeWidgetsTheme(themeMode) {
                MainScreen(this, resumeTick, themeMode) { mode ->
                    themeMode = mode
                    ThemeStore.saveThemeMode(
                        this, themeModeName(mode)
                    )
                }
            }
        }
        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        resumeTick++
    }

    private fun handleIntent(intent: Intent?) {
        if (intent != null && intent.getBooleanExtra(
                "requestCalendarPermission", false
            )
        ) {
            requestCalendarPermission()
        }
    }

    fun requestCalendarPermission() {
        if (!CalendarWidgetSupport.hasPermission(this)) {
            requestPermissions(
                arrayOf(Manifest.permission.READ_CALENDAR), 1
            )
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )
        // 許可されれば予定入り、されなければ権限案内のまま再描画する
        CalendarWidgetSupport.updateAll(this)
        resumeTick++
    }
}

@Composable
private fun MainScreen(
    activity: MainActivity,
    resumeTick: Int,
    themeMode: FlatThemeMode,
    onThemeModeChange: (FlatThemeMode) -> Unit,
) {
    // resumeTick が変わるたびに権限状態と診断ステータスを読み直す
    val permissionGranted = remember(resumeTick) {
        CalendarWidgetSupport.hasPermission(activity)
    }
    var reportVersion by remember { mutableIntStateOf(0) }
    val reportStatus = remember(resumeTick, reportVersion) {
        ReportDispatch.statusLine(
            activity, ReportLog.hasCrash(activity)
        )
    }
    var sending by remember { mutableStateOf(false) }

    fun sendReport() {
        sending = true
        val started = ReportDispatch.send(
            activity, "manual",
            ReportLog.buildReport(activity, null),
        ) { ok, message ->
            activity.runOnUiThread {
                sending = false
                if (ok) {
                    ReportLog.clearCrash(activity)
                    ReportDispatch.clearCrashPending(activity)
                }
                Toast.makeText(
                    activity, message, Toast.LENGTH_LONG
                ).show()
                reportVersion++
            }
        }
        if (!started) {
            sending = false
            Toast.makeText(
                activity, "送信中です", Toast.LENGTH_SHORT
            ).show()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(flatPalette().background),
    ) {
        FlatTitleBar("ホームウィジェット")

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(top = 10.dp, bottom = 24.dp),
        ) {
            // ウィジェットの置き方
            FlatCard(
                modifier = Modifier.padding(
                    horizontal = 14.dp, vertical = 7.dp,
                ),
            ) {
                SectionTitle("ウィジェット")
                Spacer(Modifier.height(4.dp))
                NoteText(
                    "ホーム画面の空きスペースを長押しして" +
                        "「ウィジェット」から置けます。"
                )
                Spacer(Modifier.height(8.dp))
                NoteText(
                    "・カレンダー（月表示）: 今週から先の予定を、" +
                        "週番号と予定チップで表示します。" +
                        "‹ ›で週送り、月表示タップで今週へ" +
                        "戻り、日タップでカレンダーアプリの" +
                        "その日を開きます。表示週数は置くとき" +
                        "に選べます（長押しで変更もできます）。"
                )
                Spacer(Modifier.height(8.dp))
                NoteText(
                    "・アプリショートカット: よく使うアプリを" +
                        "タイルで並べて、タップで起動します。" +
                        "表示するアプリと個数は置くときに" +
                        "選べます（長押しで変更もできます）。"
                )
            }

            // カレンダー権限
            FlatCard(
                modifier = Modifier.padding(
                    horizontal = 14.dp, vertical = 7.dp,
                ),
            ) {
                SectionTitle("カレンダーの権限")
                Spacer(Modifier.height(4.dp))
                NoteText(
                    if (permissionGranted) {
                        "許可されています。カレンダーウィジェット" +
                            "に予定が表示されます。"
                    } else {
                        "まだ許可されていません。許可すると" +
                            "カレンダーウィジェットに予定が" +
                            "表示されます。予定の内容が" +
                            "このアプリの外へ送られることは" +
                            "ありません。"
                    }
                )
                if (!permissionGranted) {
                    Spacer(Modifier.height(4.dp))
                    FlatButton("カレンダーを許可", onClick = {
                        activity.requestCalendarPermission()
                    })
                }
            }

            // 表示テーマ（選択の保存は ThemeStore）
            FlatCard(
                modifier = Modifier.padding(
                    horizontal = 14.dp, vertical = 7.dp,
                ),
            ) {
                SectionTitle("表示テーマ")
                Spacer(Modifier.height(4.dp))
                NoteText(
                    "この画面とウィジェット設定画面の" +
                        "明るさです。ホーム画面の" +
                        "ウィジェット自体の見た目は" +
                        "変わりません。"
                )
                Spacer(Modifier.height(8.dp))
                FlatThemeModeSelector(
                    themeMode,
                    onModeChange = onThemeModeChange,
                )
            }

            // 診断
            FlatCard(
                modifier = Modifier.padding(
                    horizontal = 14.dp, vertical = 7.dp,
                ),
            ) {
                SectionTitle("診断")
                Spacer(Modifier.height(4.dp))
                NoteText(reportStatus)
                Spacer(Modifier.height(4.dp))
                FlatButton(
                    if (sending) "送信中…" else "レポートを送信",
                    onClick = { sendReport() },
                    enabled = !sending,
                )
            }

            Spacer(Modifier.height(16.dp))
            Text(
                "ホームウィジェット v" + Logic.APP_VERSION,
                fontSize = 12.sp,
                color = flatPalette().muted,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
