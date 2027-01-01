package io.github.khys.homewidgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.graphics.Bitmap
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.lifecycle.lifecycleScope
import io.github.khys.uikit.FlatCard
import io.github.khys.uikit.FlatCheckbox
import io.github.khys.uikit.FlatOutlinedButton
import io.github.khys.uikit.FlatSwitchRow
import io.github.khys.uikit.FlatTextField
import io.github.khys.uikit.NoteText
import io.github.khys.uikit.SectionTitle
import io.github.khys.uikit.flatAccent
import io.github.khys.uikit.flatPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * アプリショートカット設定画面: 配置時と、ランチャーが対応していれば
 * 長押しの再設定で表示される。タイルはアプリ起動とWebサイトの混在で、
 * 1つの順序付きリストとして選ぶ（選んだ順が表示順。選択中リストの
 * 長押しドラッグでも並び替えられる）。最大表示個数もここで決め、
 * 選択は appWidgetId ごとに ShortcutWidgetSupport が保存する。
 *
 * 設定画面の約束はカレンダー画面と同じ: 結果は最初 CANCELED なので、
 * 新規配置で戻るとウィジェットは消え、再設定で戻ると前回の選択が残る
 * （保存を押すまで何も書かない）。渡された appWidgetId がこのアプリの
 * ショートカットプロバイダのものか確認してから読み書きする。
 *
 * アプリ一覧は表示名で検索して絞り込める（大文字小文字・
 * カタカナ/ひらがなの揺れは吸収）。絞り込みは表示だけで、
 * 検索で隠れた選択済みアプリのチェックや順序は変わらない。
 *
 * タイルごとに省略名を付けられる（選択中リストの「名前」
 * から編集、空欄なら元の名前）。名前を表示するかどうかは
 * 配置ごとの切替で、オフならアイコンだけ表示する。
 * 省略名はログ・診断レポートに含めない（個数だけ記録）。
 *
 * Webサイトの追加は手入力だけ（候補と混ぜない）。https のURLだけ
 * 受け付け、不正な入力は理由を表示して追加させない。表示名とURLは
 * ログ・診断レポートに含めない（個数だけ記録する）。
 *
 * v0.12 で ui-kit（v0.1.6）へ移行。表示テーマはトップ画面で
 * 選んだ保存値を読むだけ（ここでは変えない）。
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
        // 選択中タイルの名前だけ先に解決する（数件なので
        // すぐ終わる）。全アプリ一覧の取得は重いので画面を
        // 出した後、バックグラウンドで行う。
        val selectedLabels = config.entries
            .filter { !it.isWeb }
            .associate {
                it.pkg to ShortcutWidgetSupport.appLabel(
                    this, it.pkg
                )
            }

        setContent {
            HomeWidgetsTheme(
                themeModeOf(ThemeStore.themeMode(this))
            ) {
                // 選択中のタイル（アプリ＋Web混在）。
                // 順序がそのまま表示順になる。
                var entries by remember {
                    mutableStateOf(config.entries.toList())
                }
                var tileCount by remember {
                    mutableIntStateOf(config.tileCount)
                }
                // 名前表示は配置ごとの切替（既定オン）。
                var showNames by remember {
                    mutableStateOf(config.showNames)
                }
                // 省略名を編集中のタイル（key）と下書き。
                // 決定するまで entries には触れない。
                var editingKey by remember {
                    mutableStateOf<String?>(null)
                }
                var shortDraft by remember {
                    mutableStateOf("")
                }
                var webLabel by remember { mutableStateOf("") }
                var webUrl by remember { mutableStateOf("") }
                var webError by remember {
                    mutableStateOf<String?>(null)
                }
                // アプリ一覧の検索語。絞り込みは表示だけで、
                // 選択中タイル・チェック状態・順序には
                // 触れない（隠れた選択済みも保持される）。
                var appQuery by rememberSaveable {
                    mutableStateOf("")
                }
                // アプリ一覧は取得完了まで null（読み込み中）。
                // 個数・選択中・Web追加はその前から操作できる。
                var apps by remember {
                    mutableStateOf<List<Array<String>>?>(null)
                }
                LaunchedEffect(Unit) {
                    apps = withContext(Dispatchers.IO) {
                        ShortcutWidgetSupport.launcherApps(
                            this@ShortcutWidgetConfigureActivity
                        )
                    }
                }
                val appLabels = apps?.associate {
                    it[0] to it[1]
                } ?: selectedLabels

                fun toggleApp(pkg: String, checked: Boolean) {
                    entries = if (checked) {
                        if (entries.any {
                                !it.isWeb && it.pkg == pkg
                            }) {
                            entries
                        } else {
                            entries + Logic.TileEntry.app(pkg)
                        }
                    } else {
                        entries.filter {
                            it.isWeb || it.pkg != pkg
                        }
                    }
                }

                fun addWeb() {
                    val error = Logic.validateWebTile(
                        webLabel, webUrl
                    )
                    if (error != null) {
                        webError = error
                        return
                    }
                    val entry = Logic.TileEntry.web(
                        webLabel.trim(), webUrl
                    )
                    if (entries.any { it.key() == entry.key() }) {
                        webError = "同じURLが既にあります"
                        return
                    }
                    entries = entries + entry
                    webLabel = ""
                    webUrl = ""
                    webError = null
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(flatPalette().background),
                ) {
                    FlatTitleBar("アプリショートカット設定")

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
                        // 表示する個数
                        FlatCard(
                            modifier = Modifier.padding(
                                horizontal = 14.dp,
                                vertical = 7.dp,
                            ),
                        ) {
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
                                    color = flatPalette().text,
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
                            FlatSwitchRow(
                                label = "タイルの名前を表示",
                                checked = showNames,
                                onCheckedChange = {
                                    showNames = it
                                },
                                note = "オフにするとアイコンだけ" +
                                    "表示され、詰めて並ぶので" +
                                    "小さい配置でも多く表示" +
                                    "できます",
                            )
                        }

                        // 選択中のタイル（表示順）
                        FlatCard(
                            modifier = Modifier.padding(
                                horizontal = 14.dp,
                                vertical = 7.dp,
                            ),
                        ) {
                            SectionTitle("選択中のタイル")
                            Spacer(Modifier.height(4.dp))
                            NoteText(
                                if (entries.isEmpty()) {
                                    "まだありません。下でアプリを選ぶか、" +
                                        "Webサイトを追加してください。"
                                } else {
                                    entries.size.toString() +
                                        "個を選択中（この順に表示。" +
                                        "長押しドラッグで並び替え、" +
                                        "「名前」で省略名）"
                                }
                            )
                            entries.forEachIndexed { index, entry ->
                                SelectedRow(
                                    activity =
                                        this@ShortcutWidgetConfigureActivity,
                                    entry = entry,
                                    label = if (entry.isWeb()) {
                                        entry.label
                                    } else {
                                        appLabels[entry.pkg]
                                            ?: entry.pkg
                                    },
                                    index = index,
                                    entries = entries,
                                    onMove = { from, to ->
                                        entries = Logic.moveEntry(
                                            entries.toTypedArray(),
                                            from, to,
                                        ).toList()
                                    },
                                    onRemove = {
                                        entries = entries.filter {
                                            it.key() != entry.key()
                                        }
                                    },
                                    onEditName = {
                                        editingKey = entry.key()
                                        shortDraft =
                                            entry.shortName
                                    },
                                )
                            }
                        }

                        // Webサイトを追加
                        FlatCard(
                            modifier = Modifier.padding(
                                horizontal = 14.dp,
                                vertical = 7.dp,
                            ),
                        ) {
                            SectionTitle("Webサイトを追加")
                            Spacer(Modifier.height(4.dp))
                            NoteText(
                                "タップでブラウザを開くタイルです。" +
                                    "httpsのURLだけ登録できます。"
                            )
                            FlatTextField(
                                value = webLabel,
                                onValueChange = {
                                    webLabel = it
                                    webError = null
                                },
                                hint = "表示名（例: ニュース）",
                                modifier = Modifier.padding(
                                    vertical = 6.dp,
                                ),
                            )
                            FlatTextField(
                                value = webUrl,
                                onValueChange = {
                                    webUrl = it
                                    webError = null
                                },
                                hint = "URL（例: https://example.com）",
                                modifier = Modifier.padding(
                                    vertical = 6.dp,
                                ),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType =
                                        KeyboardType.Uri,
                                    autoCorrectEnabled = false,
                                ),
                            )
                            if (webError != null) {
                                Text(
                                    webError!!,
                                    fontSize = 13.sp,
                                    color = flatPalette().error,
                                    modifier = Modifier.padding(
                                        vertical = 2.dp,
                                    ),
                                )
                            }
                            FlatOutlinedButton(
                                "Webサイトを追加",
                                onClick = { addWeb() },
                            )
                        }

                        // 表示するアプリ
                        FlatCard(
                            modifier = Modifier.padding(
                                horizontal = 14.dp,
                                vertical = 7.dp,
                            ),
                        ) {
                            SectionTitle("表示するアプリ")
                            Spacer(Modifier.height(4.dp))
                            NoteText(
                                "チェックした順に、選択中のタイルの" +
                                    "末尾へ追加されます"
                            )
                            // 検索欄はこの一覧専用なので、カードの
                            // 上部に置いて一覧と一緒にスクロール
                            // させる（画面上部に固定すると、他の
                            // カードの操作中も場所を取り続ける）。
                            // 読み込み中も出しておき、先に入力した
                            // 検索語は一覧が来たらそのまま効く。
                            FlatSearchField(
                                value = appQuery,
                                onValueChange = { appQuery = it },
                                hint = "アプリ名で検索",
                            )
                            val loadedApps = apps
                            if (loadedApps == null) {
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
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                            } else {
                                // 絞り込みは表示だけ。チェック状態は
                                // entries から引くので、検索で隠れた
                                // 選択済みアプリもそのまま保持される。
                                val visibleApps = remember(
                                    loadedApps, appQuery
                                ) {
                                    val labels = loadedApps
                                        .map { it[1] }
                                        .toTypedArray()
                                    Logic.filterAppIndexes(
                                        labels, appQuery
                                    ).map { loadedApps[it] }
                                }
                                if (appQuery.isNotBlank()) {
                                    NoteText(
                                        visibleApps.size.toString() +
                                            "件が該当（全" +
                                            loadedApps.size.toString() +
                                            "件）"
                                    )
                                }
                                if (visibleApps.isEmpty()) {
                                    Text(
                                        "該当するアプリがありません",
                                        fontSize = 15.sp,
                                        color = flatPalette().muted,
                                        modifier = Modifier.padding(
                                            vertical = 14.dp,
                                        ),
                                    )
                                }
                                for (app in visibleApps) {
                                    AppRow(
                                        activity = this@ShortcutWidgetConfigureActivity,
                                        pkg = app[0],
                                        label = app[1],
                                        checked = entries.any {
                                            !it.isWeb &&
                                                it.pkg == app[0]
                                        },
                                        onCheckedChange = { checked ->
                                            toggleApp(app[0], checked)
                                        },
                                    )
                                }
                            }
                        }
                    }

                    // 保存・キャンセルは下部固定バー（常時表示）。
                    FlatBottomActionBar(
                        onSave = {
                            save(entries, tileCount, showNames)
                        },
                        onCancel = { finish() },
                    )

                    // 省略名の編集ダイアログ。決定で entries に
                    // 反映するだけ（保存までは書き込まない）。
                    val editingEntry = entries.firstOrNull {
                        it.key() == editingKey
                    }
                    if (editingEntry != null) {
                        val originalLabel =
                            if (editingEntry.isWeb()) {
                                editingEntry.label
                            } else {
                                appLabels[editingEntry.pkg]
                                    ?: editingEntry.pkg
                            }
                        FlatEditDialog(
                            title = originalLabel,
                            note = "ウィジェットに表示する" +
                                "省略名です（" +
                                Logic.SHORT_NAME_MAX.toString() +
                                "文字以内）。空欄にすると元の" +
                                "名前で表示されます。",
                            value = shortDraft,
                            onValueChange = {
                                shortDraft = it.take(
                                    Logic.SHORT_NAME_MAX
                                )
                            },
                            hint = "省略名を入力",
                            onConfirm = {
                                entries = entries.map {
                                    if (it.key() ==
                                        editingEntry.key()
                                    ) {
                                        it.withShortName(
                                            shortDraft
                                        )
                                    } else {
                                        it
                                    }
                                }
                                editingKey = null
                            },
                            onDismiss = { editingKey = null },
                        )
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

    private fun save(
        entries: List<Logic.TileEntry>,
        tileCount: Int,
        showNames: Boolean,
    ) {
        // Glance の再描画は非同期。再描画が終わるまで
        // 画面を閉じず、保存の二重押しも防ぐ。
        if (saving) return
        saving = true
        val config = Logic.ShortcutConfig(
            entries.toTypedArray(), tileCount, showNames
        )
        ShortcutWidgetSupport.saveConfig(
            this, appWidgetId, config
        )
        lifecycleScope.launch {
            updateShortcutWidget(
                this@ShortcutWidgetConfigureActivity,
                appWidgetId,
            )
            // 個数だけ記録する（表示名・省略名・URL・
            // パッケージはログに入れない）。
            WidgetLog.log(
                this@ShortcutWidgetConfigureActivity, "widget",
                "configured shortcut id=" + appWidgetId +
                    " tiles=" + config.entries.size +
                    " web=" + config.webTileCount() +
                    " short=" + config.shortNameCount() +
                    " names=" + config.showNames +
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

/**
 * 選択中タイル1件の行: アイコン＋名前＋種類（アプリ/Webサイト）
 * ＋「名前」（省略名の編集）＋削除。長押しドラッグで並び替え
 * （行が指についてきて、隣の行を越えたら入れ替わる普通の
 * リストの作法）。省略名があるときはそれを主表示にし、
 * 元の名前を副表示に残す。
 */
@Composable
private fun SelectedRow(
    activity: ShortcutWidgetConfigureActivity,
    entry: Logic.TileEntry,
    label: String,
    index: Int,
    entries: List<Logic.TileEntry>,
    onMove: (Int, Int) -> Unit,
    onRemove: () -> Unit,
    onEditName: () -> Unit,
) {
    val density = LocalDensity.current.density
    // アイコン生成は重いのでバックグラウンドで読み、
    // それまではプレースホルダを出す。
    val iconBitmap by produceState<Bitmap?>(
        initialValue = null, entry.key()
    ) {
        value = withContext(Dispatchers.IO) {
            val tile = ShortcutWidgetSupport.Tile(entry, label)
            ShortcutWidgetSupport.tileIconBitmap(
                activity, tile,
                Logic.widgetAppIconBitmapEdgePx(32, density),
            )
        }
    }
    var rowHeightPx by remember { mutableIntStateOf(0) }
    var dragOffsetY by remember(entry.key()) {
        mutableFloatStateOf(0f)
    }
    var dragging by remember(entry.key()) {
        mutableStateOf(false)
    }
    val currentIndex by rememberUpdatedState(index)
    val currentEntries by rememberUpdatedState(entries)
    val currentOnMove by rememberUpdatedState(onMove)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .offset {
                IntOffset(
                    0,
                    if (dragging) dragOffsetY.roundToInt()
                    else 0,
                )
            }
            .background(
                if (dragging) flatPalette().secondaryFill
                else flatPalette().surface,
                RoundedCornerShape(9.dp),
            )
            .border(
                1.dp,
                if (dragging) flatAccent()
                else flatPalette().border,
                RoundedCornerShape(9.dp),
            )
            .onSizeChanged { rowHeightPx = it.height }
            .pointerInput(entry.key()) {
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        dragging = true
                        dragOffsetY = 0f
                    },
                    onDragEnd = {
                        dragging = false
                        dragOffsetY = 0f
                    },
                    onDragCancel = {
                        dragging = false
                        dragOffsetY = 0f
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragOffsetY += dragAmount.y
                        val step = rowHeightPx
                            .coerceAtLeast(1).toFloat()
                        while (dragOffsetY > step / 2 &&
                            currentIndex <
                            currentEntries.size - 1
                        ) {
                            currentOnMove(
                                currentIndex, currentIndex + 1
                            )
                            dragOffsetY -= step
                        }
                        while (dragOffsetY < -step / 2 &&
                            currentIndex > 0
                        ) {
                            currentOnMove(
                                currentIndex, currentIndex - 1
                            )
                            dragOffsetY += step
                        }
                    },
                )
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "≡",
            fontSize = 18.sp,
            color = flatPalette().muted,
            modifier = Modifier.padding(end = 4.dp),
        )
        val loadedIcon = iconBitmap
        if (loadedIcon != null) {
            Image(
                bitmap = loadedIcon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(32.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        flatPalette().secondaryFill,
                        RoundedCornerShape(8.dp),
                    )
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                entry.displayLabel(label),
                fontSize = 15.sp,
                color = flatPalette().text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                if (entry.shortName.isEmpty()) {
                    if (entry.isWeb()) "Webサイト" else "アプリ"
                } else {
                    // 省略名があるときは元の名前を副表示に
                    // （種類まで入れると狭い画面で切れる）。
                    "元の名前: " + label
                },
                fontSize = 12.sp,
                color = flatPalette().muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Box(
            modifier = Modifier
                .clickable { onEditName() }
                .padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            Text(
                "名前",
                fontSize = 14.sp,
                color = flatPalette().text,
            )
        }
        Box(
            modifier = Modifier
                .clickable { onRemove() }
                .padding(horizontal = 6.dp, vertical = 8.dp),
        ) {
            Text(
                "削除",
                fontSize = 14.sp,
                color = flatPalette().error,
            )
        }
    }
    Spacer(Modifier.height(6.dp))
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
    val iconBitmap by produceState<Bitmap?>(
        initialValue = null, pkg
    ) {
        value = withContext(Dispatchers.IO) {
            ShortcutWidgetSupport.tileIconBitmap(
                activity, pkg,
                Logic.widgetAppIconBitmapEdgePx(36, density),
            )
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val loadedIcon = iconBitmap
        if (loadedIcon != null) {
            Image(
                bitmap = loadedIcon.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
        } else {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(
                        flatPalette().secondaryFill,
                        RoundedCornerShape(8.dp),
                    )
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            label,
            fontSize = 15.sp,
            color = flatPalette().text,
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
