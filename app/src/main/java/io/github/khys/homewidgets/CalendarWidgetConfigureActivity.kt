package io.github.khys.homewidgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * カレンダーウィジェット設定画面: 配置時と、ランチャーが対応していれば
 * 長押しの再設定で表示される。今週から何週分を表示するか（2〜6週、
 * 既定4週）を選び、選択は appWidgetId ごとに CalendarWidgetSupport が保存する。
 *
 * 設定画面の約束は他のウィジェット画面と同じ: 結果は最初 CANCELED なので、
 * 新規配置で戻るとウィジェットは消え、再設定で戻ると前回の選択が残る
 * （保存を押すまで何も書かない）。渡された appWidgetId がこのアプリの
 * カレンダープロバイダのものか確認してから読み書きする。
 *
 * 画面だけ Jetpack Compose 化（v0.3）。保存・再描画は既存 Java のまま。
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

        setContent {
            FlatTheme {
                var selectedWeeks by remember {
                    mutableIntStateOf(initialWeeks)
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FlatColors.Background),
                ) {
                    FlatTitleBar("カレンダーウィジェット設定")

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(
                                horizontal = 2.dp,
                                vertical = 10.dp,
                            )
                            .padding(bottom = 14.dp),
                    ) {
                        FlatCard {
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

                        Column(
                            modifier = Modifier.padding(
                                horizontal = 14.dp,
                            ),
                        ) {
                            FlatButton("保存", onClick = {
                                save(selectedWeeks)
                            })
                            FlatOutlinedButton(
                                "キャンセル",
                                onClick = { finish() },
                            )
                        }
                    }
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

    private fun save(selectedWeeks: Int) {
        val state = CalendarWidgetSupport.loadState(
            this, appWidgetId
        )
        CalendarWidgetSupport.saveState(
            this, appWidgetId, selectedWeeks, state[1]
        )
        CalendarWidgetSupport.updateWidget(
            this, AppWidgetManager.getInstance(this), appWidgetId
        )
        WidgetLog.log(
            this, "widget",
            "configured calendar id=" + appWidgetId +
                " weeks=" + selectedWeeks,
        )
        val result = Intent()
        result.putExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId
        )
        setResult(RESULT_OK, result)
        finish()
    }
}
