package io.github.khys.homewidgets

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

/**
 * 家族アプリ共通の「影なしフラット」テーマ。
 *
 * Material 3 は既定で Card に elevation 1dp、ボタンやダイアログにも
 * 影／トーンの段差を付けるため、色だけでは影なしにならない。
 * ここでは (1) colorScheme を白地＋紺 primary＋薄灰 outline に固定し
 * dynamic color を使わない、(2) 共通部品（FlatCard / FlatButton /
 * FlatOutlinedButton）で全状態の elevation を 0dp にし、枠は
 * BorderStroke 1dp で描く、の2点で表現する。傘と服装 v0.7.0 の FlatTheme.kt をコピーして適応したもの
 * （将来は共通モジュール化）。
 */
object FlatColors {
    val Navy = Color(0xFF232F3E)        // 旧 Ui.INK と同じ
    val Grey = Color(0xFF757575)        // 旧 Ui.MUTED と同じ
    val Border = Color(0xFFDCE0E4)      // 旧 Ui.BORDER と同じ
    val Background = Color(0xFFF7F8FA)
    val Surface = Color.White
    val SecondaryFill = Color(0xFFF2F4F6)
    val ErrorRed = Color(0xFFB3261E)
}

private val FlatColorScheme = lightColorScheme(
    primary = FlatColors.Navy,
    onPrimary = Color.White,
    primaryContainer = FlatColors.SecondaryFill,
    onPrimaryContainer = FlatColors.Navy,
    secondary = FlatColors.Navy,
    onSecondary = Color.White,
    secondaryContainer = FlatColors.SecondaryFill,
    onSecondaryContainer = FlatColors.Navy,
    background = FlatColors.Background,
    onBackground = FlatColors.Navy,
    surface = FlatColors.Surface,
    onSurface = FlatColors.Navy,
    surfaceVariant = FlatColors.SecondaryFill,
    onSurfaceVariant = FlatColors.Grey,
    // M3 の surface container 系はトーンで段差を付ける仕組み。
    // 全部白に寄せて、段差は枠線だけで表す。
    surfaceContainerLowest = FlatColors.Surface,
    surfaceContainerLow = FlatColors.Surface,
    surfaceContainer = FlatColors.Surface,
    surfaceContainerHigh = FlatColors.Surface,
    surfaceContainerHighest = FlatColors.SecondaryFill,
    outline = FlatColors.Border,
    outlineVariant = FlatColors.Border,
)

private val FlatTypography = Typography(
    titleLarge = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold),
    titleMedium = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.Bold),
    bodyLarge = TextStyle(fontSize = 16.sp),
    bodyMedium = TextStyle(fontSize = 14.sp),
    bodySmall = TextStyle(fontSize = 12.sp),
)

@Composable
fun FlatTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FlatColorScheme,
        typography = FlatTypography,
        content = content,
    )
}

val FlatCardShape = RoundedCornerShape(11.dp)
val FlatButtonShape = RoundedCornerShape(9.dp)

/** 白地・薄灰枠・影なしのカード。画面の区切りはこれだけを使う。 */
@Composable
fun FlatCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 7.dp),
        shape = FlatCardShape,
        colors = CardDefaults.cardColors(containerColor = FlatColors.Surface),
        border = BorderStroke(1.dp, FlatColors.Border),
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
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            content = content,
        )
    }
}

/** 紺地・白文字の主ボタン。押下時も浮かない（全状態 elevation 0）。 */
@Composable
fun FlatButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp)
            .heightIn(min = 48.dp),
        shape = FlatButtonShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = FlatColors.Navy,
            contentColor = Color.White,
            disabledContainerColor = FlatColors.SecondaryFill,
            disabledContentColor = FlatColors.Grey,
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
    ) {
        Text(
            label,
            fontSize = 15.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

/** 薄灰地・薄灰枠・紺文字の副ボタン。 */
@Composable
fun FlatOutlinedButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = true,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .then(if (fillWidth) Modifier.fillMaxWidth() else Modifier)
            .padding(vertical = 6.dp)
            .heightIn(min = 48.dp),
        shape = FlatButtonShape,
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = FlatColors.SecondaryFill,
            contentColor = FlatColors.Navy,
        ),
        border = BorderStroke(1.dp, FlatColors.Border),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            focusedElevation = 0.dp,
            hoveredElevation = 0.dp,
            disabledElevation = 0.dp,
        ),
    ) {
        Text(
            label,
            fontSize = 15.sp,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = FlatColors.Navy)
}

@Composable
fun NoteText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = FlatColors.Grey,
        lineHeight = 17.sp,
        modifier = modifier,
    )
}

@Composable
fun BodyText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = FlatColors.Navy,
        lineHeight = 20.sp,
        modifier = modifier,
    )
}

/** ラベル＋補足を左、Switch を右に置く行。行全体でも切り替えられる。 */
@Composable
fun SwitchRow(
    label: String,
    note: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(label, fontSize = 16.sp, color = FlatColors.Navy)
            if (note != null) {
                Spacer(Modifier.height(2.dp))
                NoteText(note)
            }
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = FlatColors.Navy,
                checkedBorderColor = FlatColors.Navy,
                uncheckedThumbColor = Color.White,
                uncheckedTrackColor = FlatColors.SecondaryFill,
                uncheckedBorderColor = FlatColors.Border,
            ),
        )
    }
}

@Composable
fun FlatTextField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
    numeric: Boolean = false,
    uri: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(hint, color = FlatColors.Grey, fontSize = 15.sp) },
        singleLine = true,
        shape = FlatButtonShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = FlatColors.Surface,
            unfocusedContainerColor = FlatColors.Surface,
            focusedBorderColor = FlatColors.Navy,
            unfocusedBorderColor = FlatColors.Border,
            focusedTextColor = FlatColors.Navy,
            unfocusedTextColor = FlatColors.Navy,
            cursorColor = FlatColors.Navy,
        ),
        keyboardOptions = if (numeric) {
            androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
            )
        } else if (uri) {
            androidx.compose.foundation.text.KeyboardOptions(
                keyboardType = androidx.compose.ui.text.input.KeyboardType.Uri,
                autoCorrectEnabled = false,
            )
        } else {
            androidx.compose.foundation.text.KeyboardOptions.Default
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    )
}

/**
 * 一覧の絞り込み用検索欄。入力で即時絞り込み、右端の × で
 * 空に戻す（空なら × は出さない）。見た目は FlatTextField と
 * 同じ白地・薄灰枠・影なし。検索対象は呼び出し側の表示だけ
 * で、選択状態には触れない。
 */
@Composable
fun FlatSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    modifier: Modifier = Modifier,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        placeholder = { Text(hint, color = FlatColors.Grey, fontSize = 15.sp) },
        singleLine = true,
        shape = FlatButtonShape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = FlatColors.Surface,
            unfocusedContainerColor = FlatColors.Surface,
            focusedBorderColor = FlatColors.Navy,
            unfocusedBorderColor = FlatColors.Border,
            focusedTextColor = FlatColors.Navy,
            unfocusedTextColor = FlatColors.Navy,
            cursorColor = FlatColors.Navy,
        ),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
            imeAction = androidx.compose.ui.text.input.ImeAction.Search,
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
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        "×",
                        fontSize = 16.sp,
                        color = FlatColors.Grey,
                    )
                }
            }
        },
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
    )
}

/** 紺地・白文字のタイトルバー。全画面共通（高さは Logic.BAR_HEIGHT_DP）。 */
@Composable
fun FlatTitleBar(title: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(FlatColors.Navy)
            .statusBarsPadding()
            .height(Logic.BAR_HEIGHT_DP.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            color = Color.White,
        )
    }
}

/**
 * 選択肢の行（カレンダー設定の週数など）。選択中は薄灰地＋紺枠＋太字、
 * 未選択は白地＋薄灰枠。影は付けない。
 */
@Composable
fun FlatSelectableRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(
                if (selected) FlatColors.SecondaryFill else FlatColors.Surface,
                FlatCardShape,
            )
            .border(
                1.dp,
                if (selected) FlatColors.Navy else FlatColors.Border,
                FlatCardShape,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            fontSize = 15.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = FlatColors.Navy,
        )
    }
}

/** 紺のチェックボックス（アプリ選択行用）。 */
@Composable
fun FlatCheckbox(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Checkbox(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = CheckboxDefaults.colors(
            checkedColor = FlatColors.Navy,
            checkmarkColor = Color.White,
            uncheckedColor = FlatColors.Grey,
        ),
    )
}

/**
 * 設定画面下部の固定アクションバー: 保存＋キャンセルを
 * スクロール位置によらず常時見える位置に置く（長い一覧の
 * 末尾までスクロールしないと保存できない形にしない）。
 * 白地＋上部の薄い区切り線でコンテンツと分け、影は付けない。
 * キャンセルが従（左・薄灰）、保存が主（右・紺）。
 *
 * 下部 inset はここだけで処理する: ナビゲーションバーと
 * キーボード（IME）の和集合ぶん空けるので、キーボード表示時は
 * バーがキーボードの上に乗り、二重にも空かない。呼び出し側の
 * スクロール領域には navigationBarsPadding を付けないこと。
 * バーはレイアウトフロー内にあるため、一覧の末尾がバーの
 * 下に隠れることはない。
 */
@Composable
fun FlatBottomActionBar(
    onSave: () -> Unit,
    onCancel: () -> Unit,
    saveLabel: String = "保存",
    cancelLabel: String = "キャンセル",
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(FlatColors.Surface)
            .windowInsetsPadding(
                WindowInsets.navigationBars
                    .union(WindowInsets.ime)
            ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(FlatColors.Border)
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
            Spacer(Modifier.width(12.dp))
            Box(modifier = Modifier.weight(1f)) {
                FlatButton(saveLabel, onClick = onSave)
            }
        }
    }
}

/**
 * 1件の名前を編集するダイアログ: 対象の元の名前を題にし、
 * 入力欄＋補足＋キャンセル／決定を置く普通の形。
 * 白地・薄灰枠・影なし（Card の elevation は全状態 0）。
 * 入力の確定・検証は呼び出し側が持つ（ここは表示だけ）。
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
    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = FlatCardShape,
            colors = CardDefaults.cardColors(
                containerColor = FlatColors.Surface,
            ),
            border = BorderStroke(1.dp, FlatColors.Border),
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
                    color = FlatColors.Navy,
                )
                Spacer(Modifier.height(4.dp))
                NoteText(note)
                FlatTextField(
                    value = value,
                    onValueChange = onValueChange,
                    hint = hint,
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
                    Spacer(Modifier.width(12.dp))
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
