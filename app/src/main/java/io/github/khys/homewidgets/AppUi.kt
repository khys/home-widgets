package io.github.khys.homewidgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import io.github.khys.uikit.FlatButton
import io.github.khys.uikit.FlatButtonShape
import io.github.khys.uikit.FlatCardShape
import io.github.khys.uikit.FlatColors
import io.github.khys.uikit.FlatOutlinedButton
import io.github.khys.uikit.FlatTheme
import io.github.khys.uikit.FlatThemeMode
import io.github.khys.uikit.NoteText
import io.github.khys.uikit.flatAccent
import io.github.khys.uikit.flatPalette

/**
 * このアプリ固有の画面部品。共通部品（カード・ボタン・
 * テキスト・スイッチ・表示テーマ選択）は ui-kit
 * （libs/ui-kit submodule、v0.1.6 固定）を使い、ここには
 * ui-kit に無いものだけを置く。色は固定色でなく
 * ui-kit の役割色（flatPalette / flatAccent）で引くので、
 * 明暗テーマの切り替えにそのまま追随する。
 *
 * アプリ色は家族用アプリとして紺のまま。暗テーマでは
 * 紺を明るくした色を accentDark に渡す（既定の白寄せだと
 * 選択枠や「名前」などの文字が沈むため、ワンタイムコード
 * v1.15 と同じ色で明示する）。
 */
@Composable
fun HomeWidgetsTheme(
    mode: FlatThemeMode,
    content: @Composable () -> Unit,
) {
    FlatTheme(
        accent = FlatColors.Navy,
        accentDark = Color(0xFF9FB4C8),
        mode = mode,
        content = content,
    )
}

/** ThemeStore の保存文字列を ui-kit のモードへ。 */
fun themeModeOf(saved: String): FlatThemeMode = when (saved) {
    "light" -> FlatThemeMode.Light
    "dark" -> FlatThemeMode.Dark
    else -> FlatThemeMode.System
}

/** ui-kit のモードを ThemeStore の保存文字列へ。 */
fun themeModeName(mode: FlatThemeMode): String = when (mode) {
    FlatThemeMode.Light -> "light"
    FlatThemeMode.Dark -> "dark"
    FlatThemeMode.System -> "system"
}

/**
 * アプリ色のタイトルバー。全画面共通（高さは
 * Logic.BAR_HEIGHT_DP）。上部 inset はここで処理する
 * （statusBarsPadding）ので、呼び出し側で付けないこと。
 * 暗テーマでは accent が明るくなるため、文字色は
 * 背景色側へ切り替えてコントラストを保つ。
 */
@Composable
fun FlatTitleBar(title: String) {
    val p = flatPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(flatAccent())
            .statusBarsPadding()
            .height(Logic.BAR_HEIGHT_DP.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = if (p.dark) p.background else Color.White,
        )
    }
}

/**
 * 選択肢の行（カレンダー設定の週数など）。選択中は
 * secondaryFill 地＋accent 枠＋太字、未選択は surface 地＋
 * border 枠。影は付けない。
 */
@Composable
fun FlatSelectableRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val p = flatPalette()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(
                if (selected) p.secondaryFill else p.surface,
                FlatCardShape,
            )
            .border(
                1.dp,
                if (selected) flatAccent() else p.border,
                FlatCardShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = if (selected) {
                FontWeight.Bold
            } else {
                FontWeight.Normal
            },
            color = p.text,
        )
    }
}

/**
 * 一覧の絞り込み用検索欄。入力で即時絞り込み、右端の × で
 * 空に戻す（空なら × は出さない）。見た目は ui-kit の
 * FlatTextField と同じ surface 地・border 枠・影なし。
 * 検索対象は呼び出し側の表示だけで、選択状態には触れない。
 */
@Composable
fun FlatSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    val p = flatPalette()
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = {
            Text(hint, color = p.muted, fontSize = 15.sp)
        },
        singleLine = true,
        shape = FlatButtonShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = p.surface,
            unfocusedContainerColor = p.surface,
            focusedBorderColor = flatAccent(),
            unfocusedBorderColor = p.border,
            focusedTextColor = p.text,
            unfocusedTextColor = p.text,
            cursorColor = flatAccent(),
        ),
        keyboardOptions = KeyboardOptions(
            imeAction = ImeAction.Search,
        ),
        trailingIcon = if (value.isEmpty()) {
            null
        } else {
            {
                Box(
                    modifier = Modifier
                        .semantics {
                            contentDescription = "検索をクリア"
                        }
                        .clickable { onValueChange("") }
                        .padding(
                            horizontal = 12.dp, vertical = 10.dp,
                        ),
                ) {
                    Text("×", fontSize = 16.sp, color = p.muted)
                }
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    )
}

/**
 * 設定画面下部の固定アクションバー: 保存＋キャンセルを
 * スクロール位置によらず常時見える位置に置く（長い一覧の
 * 末尾までスクロールしないと保存できない形にしない）。
 * surface 地＋上部の区切り線でコンテンツと分け、影は
 * 付けない。キャンセルが従（左）、保存が主（右）。
 *
 * 下部 inset はここだけで処理する: ナビゲーションバーと
 * キーボード（IME）の和集合ぶん空けるので、キーボード
 * 表示時はバーがキーボードの上に乗り、二重にも空かない。
 * 呼び出し側のスクロール領域には navigationBarsPadding を
 * 付けないこと。バーはレイアウトフロー内にあるため、
 * 一覧の末尾がバーの下に隠れることはない。
 */
@Composable
fun FlatBottomActionBar(
    onSave: () -> Unit,
    onCancel: () -> Unit,
    saveLabel: String = "保存",
    cancelLabel: String = "キャンセル",
) {
    val p = flatPalette()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(p.surface)
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.ime)
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(p.border)
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(modifier = Modifier.weight(1f)) {
                FlatOutlinedButton(cancelLabel, onClick = onCancel)
            }
            Spacer(Modifier.padding(horizontal = 6.dp))
            Box(modifier = Modifier.weight(1f)) {
                FlatButton(saveLabel, onClick = onSave)
            }
        }
    }
}

/**
 * 1件の名前を編集するダイアログ: 対象の元の名前を題にし、
 * 入力欄＋補足＋キャンセル／決定を置く普通の形。
 * surface 地・border 枠・影なし（Card の elevation は
 * 全状態 0）。入力の確定・検証は呼び出し側が持つ
 * （ここは表示だけ）。
 */
@Composable
fun FlatEditDialog(
    title: String,
    note: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    confirmLabel: String = "決定",
    cancelLabel: String = "キャンセル",
) {
    val p = flatPalette()
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = FlatCardShape,
            colors = CardDefaults.cardColors(
                containerColor = p.surface,
            ),
            border = BorderStroke(1.dp, p.border),
            elevation = CardDefaults.cardElevation(
                defaultElevation = 0.dp,
                pressedElevation = 0.dp,
                focusedElevation = 0.dp,
                hoveredElevation = 0.dp,
                draggedElevation = 0.dp,
                disabledElevation = 0.dp,
            ),
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = 16.dp, vertical = 14.dp,
                ),
            ) {
                Text(
                    title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = p.text,
                )
                Spacer(Modifier.height(4.dp))
                NoteText(note)
                io.github.khys.uikit.FlatTextField(
                    value = value,
                    onValueChange = onValueChange,
                    hint = hint,
                    modifier = Modifier.padding(vertical = 6.dp),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        FlatOutlinedButton(
                            cancelLabel, onClick = onDismiss,
                        )
                    }
                    Spacer(Modifier.padding(horizontal = 6.dp))
                    Box(modifier = Modifier.weight(1f)) {
                        FlatButton(
                            confirmLabel, onClick = onConfirm,
                        )
                    }
                }
            }
        }
    }
}
