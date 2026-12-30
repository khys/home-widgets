package io.github.khys.homewidgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch

/**
 * アプリショートカット設定画面: 配置時と、ランチャーが対応していれば
 * 長押しの再設定で表示される。タイルに並べるアプリ（表示順はチェックした順、
 * 初期値は現在の選択）と最大表示個数を選び、選択は appWidgetId ごとに
 * ShortcutWidgetSupport が保存する。
 *
 * 設定画面の約束はカレンダー画面と同じ: 結果は最初 CANCELED なので、
 * 新規配置で戻るとウィジェットは消え、再設定で戻ると前回の選択が残る
 * （保存を押すまで何も書かない）。渡された appWidgetId がこのアプリの
 * ショートカットプロバイダのものか確認してから読み書きする。
 *
 * 画面だけ Jetpack Compose 化（v0.3）。保存・アイコン取得は
 * 既存 Java のまま。再描画は Glance の update を
 * 待ってから RESULT_OK を返す（保存→再描画→結果の順序は維持）。
 */
class ShortcutWidgetConfigureActivity : ComponentActivity() {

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
        val config = ShortcutWidgetSupport.loadConfig(
            this, appWidgetId
        )
        val apps = ShortcutWidgetSupport.launcherApps(this)

        setContent {
            FlatTheme {
                // 選択中のパッケージ。順序がそのまま表示順になる
                var selected by remember {
                    mutableStateOf(config.tiles.toList())
                }
                var tileCount by remember {
                    mutableIntStateOf(config.tileCount)
                }

                fun toggle(pkg: String, checked: Boolean) {
                    selected = if (checked) {
                        if (selected.contains(pkg)) {
                            selected
                        } else {
                            selected + pkg
                        }
                    } else {
                        selected - pkg
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(FlatColors.Background),
                ) {
                    FlatTitleBar("アプリショートカット設定")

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
                        // 表示する個数
                        FlatCard {
                            SectionTitle("表示する個数")
                            Spacer(Modifier.height(4.dp))
                            NoteText(
                                "ウィジェットに表示するタイルの最大数です。" +
                                    "置いた大きさに収まる分だけ表示され、" +
                                    "大きくすると続きが見えます。"
                            )
                            Spacer(Modifier.height(4.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment =
                                    Alignment.CenterVertically,
                            ) {
                                FlatOutlinedButton(
                                    "−",
                                    onClick = {
                                        tileCount = maxOf(
                                            Logic.TILE_COUNT_MIN,
                                            tileCount - 1,
                                        )
                                    },
                                    modifier = Modifier.width(64.dp),
                                    fillWidth = false,
                                )
                                Text(
                                    tileCount.toString() + "個",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = FlatColors.Navy,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f),
                                )
                                FlatOutlinedButton(
                                    "＋",
                                    onClick = {
                                        tileCount = minOf(
                                            Logic.TILE_COUNT_MAX,
                                            tileCount + 1,
                                        )
                                    },
                                    modifier = Modifier.width(64.dp),
                                    fillWidth = false,
                                )
                            }
                        }

                        // 表示するアプリ
                        FlatCard {
                            SectionTitle("表示するアプリ")
                            Spacer(Modifier.height(4.dp))
                            NoteText(
                                selected.size.toString() +
                                    "個のアプリを選択中（選んだ順に表示）"
                            )
                            for (app in apps) {
                                AppRow(
                                    activity = this@ShortcutWidgetConfigureActivity,
                                    pkg = app[0],
                                    label = app[1],
                                    checked = selected.contains(app[0]),
                                    onCheckedChange = { checked ->
                                        toggle(app[0], checked)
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
                                save(selected, tileCount)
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
                ShortcutWidgetProvider::class.java.name ==
                info.provider.className
        } catch (e: RuntimeException) {
            false
        }
    }

    private var saving = false

    private fun save(selected: List<String>, tileCount: Int) {
        // Glance の再描画は非同期。再描画が終わるまで
        // 画面を閉じず、保存の二重押しも防ぐ。
        if (saving) return
        saving = true
        ShortcutWidgetSupport.saveConfig(
            this, appWidgetId,
            Logic.ShortcutConfig(
                selected.toTypedArray(), tileCount
            ),
        )
        lifecycleScope.launch {
            updateShortcutWidget(
                this@ShortcutWidgetConfigureActivity,
                appWidgetId,
            )
            WidgetLog.log(
                this@ShortcutWidgetConfigureActivity, "widget",
                "configured shortcut id=" + appWidgetId +
                    " tiles=" + selected.size +
                    " count=" + tileCount,
            )
            val result = Intent()
            result.putExtra(
                AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId
            )
            setResult(RESULT_OK, result)
            finish()
        }
    }
}

/** アプリ1件の行: アイコン＋名前＋チェック。行全体でも切り替えられる。 */
@Composable
private fun AppRow(
    activity: ShortcutWidgetConfigureActivity,
    pkg: String,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    val density = LocalDensity.current.density
    val iconBitmap = remember(pkg) {
        ShortcutWidgetSupport.tileIconBitmap(
            activity, pkg,
            Logic.widgetAppIconBitmapEdgePx(36, density),
        )
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconBitmap != null) {
            Image(
                bitmap = iconBitmap.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
        } else {
            Image(
                painter = painterResource(R.mipmap.ic_launcher),
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            fontSize = 15.sp,
            color = FlatColors.Navy,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        FlatCheckbox(
            checked = checked,
            onCheckedChange = onCheckedChange,
        )
    }
}
