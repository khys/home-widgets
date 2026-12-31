package io.github.khys.homewidgets

import android.appwidget.AppWidgetManager
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.state.GlanceStateDefinition
import androidx.glance.state.PreferencesGlanceStateDefinition
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * アプリショートカットウィジェットの Glance 実装（v0.4で本採用）。
 *
 * 現行 RemoteViews 方式（ShortcutWidgetSupport.buildRemoteViews
 * ＋ widget_shortcut*.xml 一式）の置き換え候補。設定の保存先
 * （shortcut-config-<id>）、タイル解決、アイコン取得、タップ時の
 * 起動処理は既存 Java のまま使い、描画だけをここに移した。
 *
 * プロバイダのクラス名は ShortcutWidgetProvider のまま。
 * 配置済みウィジェットはプロバイダの ComponentName で
 * 紐づくので、クラス名と設定キーを変えなければ、更新しても
 * 配置と設定は残る想定（実機で確認する）。
 */
class ShortcutWidgetProvider : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget =
        ShortcutGlanceWidget()
}

class ShortcutGlanceWidget : GlanceAppWidget() {

    // 配置サイズそのもので描く。列数・表示個数は
    // Logic.shortcutLayout がサイズから決める（現行と同じ）。
    override val sizeMode: SizeMode = SizeMode.Exact

    // 設定自体は既存 prefs のまま。Glance 状態には
    // 再描画を促すリビジョンだけを持つ（外部 prefs を
    // 読むだけだと、リサイズ後の保存で表示が古いままに
    // なる現象を実機で確認したため）。
    override val stateDefinition: GlanceStateDefinition<*> =
        PreferencesGlanceStateDefinition

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val appWidgetId =
            GlanceAppWidgetManager(context).getAppWidgetId(id)
        provideContent {
            ShortcutContent(appWidgetId)
        }
    }

    override suspend fun onDelete(
        context: Context,
        glanceId: GlanceId,
    ) {
        val appWidgetId =
            GlanceAppWidgetManager(context)
                .getAppWidgetId(glanceId)
        ShortcutWidgetSupport.deleteConfig(context, appWidgetId)
    }
}

/** タップで渡す値: どのタイルかと、どの配置か。 */
private val TileKeyKey =
    ActionParameters.Key<String>("tileKey")
private val TileWidgetIdKey =
    ActionParameters.Key<Int>("appWidgetId")

/** タイルのタップ。起動処理は既存 Java に任せる。 */
class ShortcutClickAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        ShortcutWidgetSupport.handleClick(
            context,
            parameters[TileWidgetIdKey]
                ?: AppWidgetManager.INVALID_APPWIDGET_ID,
            parameters[TileKeyKey],
        )
    }
}

private val RevisionKey =
    intPreferencesKey("shortcutRevision")

/** 設定画面から呼ぶ再描画。終わるまで待てる形。 */
suspend fun updateShortcutWidget(
    context: Context,
    appWidgetId: Int,
) {
    try {
        val glanceId = GlanceAppWidgetManager(context)
            .getGlanceIdBy(appWidgetId)
        val widget = ShortcutGlanceWidget()
        updateAppWidgetState(
            context,
            PreferencesGlanceStateDefinition,
            glanceId,
        ) { prefs ->
            prefs.toMutablePreferences().apply {
                this[RevisionKey] =
                    (prefs[RevisionKey] ?: 0) + 1
            }
        }
        widget.update(context, glanceId)
    } catch (e: Exception) {
        WidgetLog.log(
            context, "widget",
            "shortcut glance update id=" + appWidgetId +
                " failed " + e.javaClass.simpleName,
        )
    }
}

/** 全配置の再描画（待たない版）。 */
fun updateShortcutWidgetsAsync(context: Context) {
    CoroutineScope(SupervisorJob() + Dispatchers.Default)
        .launch {
            try {
                val manager =
                    AppWidgetManager.getInstance(context)
                val ids = manager.getAppWidgetIds(
                    android.content.ComponentName(
                        context,
                        ShortcutWidgetProvider::class.java,
                    ),
                )
                for (id in ids) {
                    updateShortcutWidget(context, id)
                }
            } catch (e: Exception) {
                WidgetLog.log(
                    context, "widget",
                    "shortcut glance updateAll failed " +
                        e.javaClass.simpleName,
                )
            }
        }
}

// ---- 描画 ----

// 現行 widget_bg.xml / widget_shortcut*.xml と同じ色。
private val WidgetBackground = Color(0xF5191C22)
private val EmptyTextColor = Color(0xFFAEB7C2)
private val TileLabelColor = Color(0xFFF8FAFC)

@Composable
private fun ShortcutContent(appWidgetId: Int) {
    // リビジョンを読むことで、保存のたびに再描画される。
    currentState<Preferences>()[RevisionKey]
    val context = LocalContext.current
    val config =
        ShortcutWidgetSupport.loadConfig(context, appWidgetId)
    val tiles =
        ShortcutWidgetSupport.resolveTiles(context, config)
    val size = LocalSize.current
    val layout = Logic.shortcutLayout(
        size.width.value.toInt(),
        size.height.value.toInt(),
        config.tileCount,
        tiles.size,
        config.showNames,
    )
    val columns = layout[0]
    val shown = layout[1]

    // 背景は四角。角丸はランチャー任せ（現行と同じ）。
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(ColorProvider(WidgetBackground))
            .padding(8.dp),
    ) {
        if (shown == 0) {
            EmptyContent()
        } else {
            TileGrid(
                appWidgetId = appWidgetId,
                tiles = tiles.subList(0, shown),
                showNames = config.showNames,
                columns = columns,
                widthDp = size.width.value.toInt(),
                heightDp = size.height.value.toInt(),
            )
        }
    }
}

/** 表示できるタイルがないとき。タップでアプリを開く。 */
@Composable
private fun EmptyContent() {
    Box(
        modifier = GlanceModifier
            .fillMaxSize()
            .clickable(actionStartActivity<MainActivity>())
            .padding(8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = "表示するタイルがありません。" +
                "長押しして設定してください",
            style = TextStyle(
                color = ColorProvider(EmptyTextColor),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
            ),
        )
    }
}

@Composable
private fun TileGrid(
    appWidgetId: Int,
    tiles: List<ShortcutWidgetSupport.Tile>,
    showNames: Boolean,
    columns: Int,
    widthDp: Int,
    heightDp: Int,
) {
    val rows = (tiles.size + columns - 1) / columns
    // 縦長配置ではタイルを引き伸ばさず、自然な高さの
    // 塊を中央に置く（現行 capped レイアウトと同じ）。
    val rowHeightDp = Logic.shortcutRowHeightDp(
        widthDp, heightDp, columns, rows, showNames,
    )
    // アイコン寸法はセル寸法から決める。名前オフの
    // 詰めたセルでは 40dp 固定だと溢れるため。
    val cellWidthDp = if (widthDp > 0 && columns > 0) {
        (widthDp - 16) / columns
    } else {
        0
    }
    val cellHeightDp = when {
        rowHeightDp > 0 -> rowHeightDp
        heightDp > 0 && rows > 0 -> (heightDp - 16) / rows
        else -> 0
    }
    val iconSizeDp = Logic.shortcutIconSizeDp(
        showNames, cellWidthDp, cellHeightDp,
    )
    if (rowHeightDp > 0) {
        Box(
            modifier = GlanceModifier.fillMaxSize(),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = GlanceModifier.fillMaxWidth(),
            ) {
                for (row in 0 until rows) {
                    Row(
                        modifier = GlanceModifier
                            .fillMaxWidth()
                            .height(rowHeightDp.dp),
                    ) {
                        TileRow(
                            appWidgetId, tiles, showNames,
                            columns, row, iconSizeDp,
                        )
                    }
                }
            }
        }
    } else {
        Column(modifier = GlanceModifier.fillMaxSize()) {
            for (row in 0 until rows) {
                Row(
                    modifier = GlanceModifier
                        .fillMaxWidth()
                        .defaultWeight(),
                ) {
                    TileRow(
                        appWidgetId, tiles, showNames,
                        columns, row, iconSizeDp,
                    )
                }
            }
        }
    }
}

/** 1行分。短い最終行は空きセルで列幅をそろえる。 */
@Composable
private fun androidx.glance.layout.RowScope.TileRow(
    appWidgetId: Int,
    tiles: List<ShortcutWidgetSupport.Tile>,
    showNames: Boolean,
    columns: Int,
    row: Int,
    iconSizeDp: Int,
) {
    for (cell in 0 until columns) {
        val index = row * columns + cell
        Box(
            modifier = GlanceModifier
                .defaultWeight()
                .fillMaxHeight()
                .padding(3.dp),
        ) {
            if (index < tiles.size) {
                Tile(
                    appWidgetId, tiles[index],
                    showNames, iconSizeDp,
                )
            }
        }
    }
}

/**
 * タイル1枚: アイコン＋ラベル、タップで起動。
 * ラベルは省略名があればそれ（解決側で差し替え済み）。
 * 名前表示オフの配置ではラベルを出さず、格子を
 * 詰めて並べる（Logic.shortcutLayout）。アイコンは
 * セル寸法に合わせて中央に置く。タップ範囲は
 * セル全体のまま。
 */
@Composable
private fun Tile(
    appWidgetId: Int,
    tile: ShortcutWidgetSupport.Tile,
    showNames: Boolean,
    iconSizeDp: Int,
) {
    val context = LocalContext.current
    val iconBitmap = ShortcutWidgetSupport.tileIconBitmap(
        context,
        tile,
        Logic.widgetAppIconBitmapEdgePx(
            iconSizeDp,
            context.resources.displayMetrics.density,
        ),
    )
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(
                ImageProvider(R.drawable.widget_button_bg),
            )
            .clickable(
                actionRunCallback<ShortcutClickAction>(
                    actionParametersOf(
                        TileKeyKey to tile.key(),
                        TileWidgetIdKey to appWidgetId,
                    ),
                ),
            )
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconBitmap != null) {
            Image(
                provider = ImageProvider(iconBitmap),
                contentDescription = tile.label,
                modifier = GlanceModifier.size(iconSizeDp.dp),
            )
        } else {
            Image(
                provider = ImageProvider(R.mipmap.ic_launcher),
                contentDescription = tile.label,
                modifier = GlanceModifier.size(iconSizeDp.dp),
            )
        }
        if (showNames) {
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = tile.label,
                maxLines = 1,
                style = TextStyle(
                    color = ColorProvider(TileLabelColor),
                    fontSize = 11.sp,
                    textAlign = TextAlign.Center,
                ),
            )
        }
    }
}
