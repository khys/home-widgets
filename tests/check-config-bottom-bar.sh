#!/bin/bash
# 設定画面の保存ボタン位置ガード (2026-12-31 ユーザー指摘
# 「保存ボタンが下すぎる」): 保存・キャンセルはスクロール
# 一覧の末尾ではなく、下部固定バー FlatBottomActionBar に
# 置く。バーが消えたり、inset 処理 (ナビゲーションバー∪
# キーボード) が骨抜きになったりしたらここで止める。
set -u
cd "$(dirname "$0")/.."
fail=0
SRC=app/src/main/java/io/github/khys/homewidgets

for f in ShortcutWidgetConfigureActivity.kt \
         CalendarWidgetConfigureActivity.kt; do
  if ! grep -q 'FlatBottomActionBar(' "$SRC/$f"; then
    echo "FAIL: $f does not use FlatBottomActionBar"
    fail=1
  fi
  # 保存ボタンがスクロール内に戻っていないこと
  if grep -q 'FlatButton("保存"' "$SRC/$f"; then
    echo "FAIL: $f has save button outside the bottom bar"
    fail=1
  fi
done

THEME="$SRC/FlatTheme.kt"
grep -q 'fun FlatBottomActionBar' "$THEME" || {
  echo "FAIL: FlatBottomActionBar missing in FlatTheme.kt"
  fail=1; }
grep -q 'WindowInsets.navigationBars' "$THEME" || {
  echo "FAIL: bottom bar lost navigationBars inset"
  fail=1; }
grep -q 'WindowInsets.ime' "$THEME" || {
  echo "FAIL: bottom bar lost ime inset (keyboard overlap)"
  fail=1; }

if [ "$fail" -eq 0 ]; then
  echo "config-bottom-bar check: OK"
fi
exit "$fail"
