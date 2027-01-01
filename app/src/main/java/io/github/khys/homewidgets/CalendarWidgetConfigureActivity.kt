package io.github.khys.homewidgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.khys.uikit.FlatCard
import io.github.khys.uikit.NoteText
import io.github.khys.uikit.SectionTitle
import io.github.khys.uikit.flatAccent
import io.github.khys.uikit.flatPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * カレンダーウィジェット設定画面: 配置時と、ランチャーが対応していれば
 * 長押しの再設定で表示される。今週から何週分を表示するか（2〜6週、
 * 既定4週）と、日タップで開くアプリ（自動＝既定のカレンダー
 * アプリ／個別のカレンダーアプリ）を選び、選択は
 * appWidgetId ごとに CalendarWidgetSupport が保存する。
 *
 * 設定画面の約束は他のウィジェット画面と同じ: 結果は最初 CANCELED なので、
 * 新規配置で戻るとウィジェットは消え、再設定で戻ると前回の選択が残る
 * （保存を押すまで何も書かない）。渡された appWidgetId がこのアプリの
 * カレンダープロバイダのものか確認してから読み書きする。
 *
 * 開くアプリの候補一覧は取得が重いので、画面を先に出してから
 * バックグラウンドで取得する（取得中は読み込み中表示。自動の
 * 選択と週数はその前から操作できる）。v0.11より前の自動
 * （ライフベア優先）は、ライフベアが入っていればライフベア選択
 * として表示し、無ければ自動表示になる（開く先は変わらない）。
 * 選んだアプリのパッケージ名は
 * ログ・診断レポートに含めない（選択種別だけ記録する）。
 *
 * 画面だけ Jetpack Compose 化（v0.3）。保存・再描画は既存 Java のまま。
 * v0.12 で ui-kit（v0.1.6）へ移行。表示テーマはトップ画面で
 * 選んだ保存値を読むだけ（ここでは変えない）。
 */
class CalendarWidgetConfigureActivity : ComponentActivity() {

    private var appWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        appWidgetId = intent?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID,
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        if (!isOurWidget(appWidgetId)) {
            finish()
            return
        }
        val initialWeeks =
            CalendarWidgetSupport.loadState(this, appWidgetId)[0].toInt()
        val initialChoice = CalendarWidgetSupport
            .loadOpenChoiceForConfigure(this, appWidgetId)
        val lifebearInstalled =
            CalendarWidgetSupport.lifebearInstalled(this)
        // 選択中のアプリ名だけ先に解決する（1件なので
        // すぐ終わる）。候補一覧の取得は画面を出した後。
        // 旧自動（ライフベア優先）はライフベア選択として
        // 表示する。
        val initialChoiceLabel = Logic
            .calendarOpenDisplayPackage(
                initialChoice, lifebearInstalled
            )?.let { pkg ->
                ShortcutWidgetSupport.appLabel(this, pkg)
            }

        setContent {
            HomeWidgetsTheme(
                themeModeOf(ThemeStore.themeMode(this))
            ) {
                var selectedWeeks by rememberSaveable {
                    mutableIntStateOf(initialWeeks)
                }
                // 日タップで開くアプリ: "default"（自動）/
                // 旧 "auto"（ライフベア優先、既存配置のみ）/
                // 選択したアプリのパッケージ名。
                var openChoice by rememberSaveable {
                    mutableStateOf(initialChoice)
                }
                // 候補一覧は取得完了まで null（読み込み中）。
                var calendarApps by remember {
                    mutableStateOf<List<Array<String>>?>(null)
                }
                LaunchedEffect(Unit) {
                    calendarApps = withContext(Dispatchers.IO) {
                        CalendarWidgetSupport.calendarApps(
                            this@CalendarWidgetConfigureActivity
                        )
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(flatPalette().background),
                ) {
                    FlatTitleBar("カレンダーウィジェット設定")

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(
                                horizontal = 2.dp,
                                vertical = 10.dp,
                            )
                            .padding(bottom = 14.dp),
                    ) {
                        FlatCard(
                            modifier = Modifier.padding(
                                horizontal = 14.dp,
                                vertical = 7.dp,
                            ),
                        ) {
                            SectionTitle("表示する週数")
                            Spacer(Modifier.height(4.dp))
                            NoteText(
                                "今週を先頭に、何週分を表示するか選んで" +
                                    "ください。過去の週は表示されません。" +
                                    "ウィジェット上の‹ ›で週送り、タイトル" +
                                    "タップで今週へ戻ります。"
                            )
                            for (weeks in Logic.CALENDAR_WEEKS_MIN
                                ..Logic.CALENDAR_WEEKS_MAX) {
                                FlatSelectableRow(
                                    label = weeks.toString() + "週分",
                                    selected = weeks == selectedWeeks,
                                    onClick = {
                                        selectedWeeks = weeks
                                    },
                                )
                            }
                        }

                        FlatCard(
                            modifier = Modifier.padding(
                                horizontal = 14.dp,
                                vertical = 7.dp,
                            ),
                        ) {
                            SectionTitle("タップで開くアプリ")
                            Spacer(Modifier.height(4.dp))
                            NoteText(
                                "日付をタップしたときに開くアプリです。" +
                                    "自動は、既定のカレンダーアプリを" +
                                    "開きます。"
                            )
                            FlatSelectableRow(
                                label = "自動（既定のカレンダーアプリ）",
                                // 旧自動でライフベアが無い端末は
                                // 開く先が同じなので自動表示。
                                // 触らず保存すれば旧値のまま残る。
                                selected = openChoice ==
                                    Logic.CALENDAR_OPEN_DEFAULT ||
                                    (openChoice ==
                                        Logic.CALENDAR_OPEN_AUTO &&
                                        !lifebearInstalled),
                                onClick = {
                                    openChoice =
                                        Logic.CALENDAR_OPEN_DEFAULT
                                },
                            )
                            val loadedApps = calendarApps
                            if (loadedApps == null) {
                                // 選択中の個別アプリは、候補が
                                // 来る前でも選択状態が見える
                                // よう先に出す。
                                val chosenPkg = Logic
                                    .calendarOpenDisplayPackage(
                                        openChoice,
                                        lifebearInstalled,
                                    )
                                if (chosenPkg != null) {
                                    FlatSelectableRow(
                                        label = initialChoiceLabel
                                            ?: chosenPkg,
                                        selected = true,
                                        onClick = {},
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 14.dp),
                                    verticalAlignment =
                                        Alignment.CenterVertically,
                                ) {
                                    CircularProgressIndicator(
                                        color = flatAccent(),
                                        strokeWidth = 3.dp,
                                        modifier =
                                            Modifier.size(24.dp),
                                    )
                                    Spacer(Modifier.width(12.dp))
                                    Text(
                                        "アプリ一覧を読み込んでいます…",
                                        fontSize = 15.sp,
                                        color = flatPalette().muted,
                                        modifier =
                                            Modifier.weight(1f),
                                    )
                                }
                            } else {
                                for (app in loadedApps) {
                                    FlatSelectableRow(
                                        label = app[1],
                                        // 旧自動はライフベア選択
                                        // として表示する。
                                        selected =
                                            openChoice == app[0] ||
                                            (openChoice ==
                                                Logic.CALENDAR_OPEN_AUTO &&
                                                app[0] ==
                                                Logic.LIFEBEAR_PACKAGE),
                                        onClick = {
                                            openChoice = app[0]
                                        },
                                    )
                                }
                                // 選択中のアプリが候補に無い
                                // （削除済み等）場合も、選択
                                // 状態が見えて変更できるよう
                                // 行を残す。開けなければ既定へ
                                // フォールバックする。
                                val chosenPkg = Logic
                                    .calendarOpenDisplayPackage(
                                        openChoice,
                                        lifebearInstalled,
                                    )
                                if (chosenPkg != null &&
                                    loadedApps.none {
                                        it[0] == chosenPkg
                                    }
                                ) {
                                    FlatSelectableRow(
                                        label = (initialChoiceLabel
                                            ?: chosenPkg) +
                                            "（見つかりません）",
                                        selected = true,
                                        onClick = {},
                                    )
                                    NoteText(
                                        "選択中のアプリが見つかりません。" +
                                            "タップ時は既定の" +
                                            "カレンダーアプリを開きます。"
                                    )
                                }
                                if (loadedApps.isEmpty()) {
                                    NoteText(
                                        "選べるカレンダーアプリが" +
                                            "ありません。自動を" +
                                            "選んでください。"
                                    )
                                }
                            }
                        }
                    }

                    // 保存・キャンセルは下部固定バー（常時表示）。
                    FlatBottomActionBar(
                        onSave = {
                            save(selectedWeeks, openChoice)
                        },
                        onCancel = { finish() },
                    )
                }
            }
        }
    }

    private fun isOurWidget(id: Int): Boolean {
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            return false
        }
        return try {
            val info = AppWidgetManager.getInstance(this)
                .getAppWidgetInfo(id)
            info != null && info.provider != null &&
                packageName == info.provider.packageName &&
                CalendarWidgetProvider::class.java.name ==
                info.provider.className
        } catch (e: RuntimeException) {
            false
        }
    }

    private fun save(selectedWeeks: Int, openChoice: String) {
        val state = CalendarWidgetSupport.loadState(
            this, appWidgetId
        )
        CalendarWidgetSupport.saveState(
            this, appWidgetId, selectedWeeks, state[1]
        )
        CalendarWidgetSupport.saveOpenChoice(
            this, appWidgetId, openChoice
        )
        CalendarWidgetSupport.updateWidget(
            this, AppWidgetManager.getInstance(this), appWidgetId
        )
        // 選択種別だけ記録する（パッケージ名は入れない）。
        WidgetLog.log(
            this, "widget",
            "configured calendar id=" + appWidgetId +
                " weeks=" + selectedWeeks +
                " open=" + Logic.calendarOpenKind(openChoice),
        )
        val result = Intent()
        result.putExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId
        )
        setResult(RESULT_OK, result)
        finish()
    }
}
