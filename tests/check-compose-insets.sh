#!/bin/bash
# Compose insets guard: targetSdk 36 は edge-to-edge が既定のため、
# Compose 画面のルートに insets 対応がないとタイトルが
# ステータスバーに重なる。再発防止は「気をつける」でなくここで止める:
#  1. setContent を持つ全 Kotlin ファイルが、insets 内蔵の
#     FlatTitleBar（AppUi.kt、statusBarsPadding）か明示的な
#     insets padding を使うこと
#  2. AppUi.kt の FlatTitleBar から statusBarsPadding が
#     消えていないこと（部品を骨抜きにできない）
#  3. 全画面が保存済み表示テーマで HomeWidgetsTheme を
#     適用していること（明暗切り替えが一部画面だけに
#     ならないように）
#  4. ui-kit submodule が取得できていること
#  5. setContentView を持つ Java Activity が WindowInsets を
#     処理していること (旧View画面も同じ崩れ方をする)
# このスクリプトは tests/run-tests.sh 経由で CI でも必ず走る。
set -u
cd "$(dirname "$0")/.."
fail=0
SRC=app/src/main/java
APPUI="$SRC/io/github/khys/homewidgets/AppUi.kt"
THEME="libs/ui-kit/ui-kit/src/main/java/io/github/khys/uikit/FlatTheme.kt"

# 1+3. Compose 画面
for f in $(grep -rl 'setContent' "$SRC" --include='*.kt'); do
  if ! grep -qE 'FlatTitleBar\(|FlatScreen\(|safeDrawingPadding|statusBarsPadding|windowInsetsPadding|WindowInsets' "$f"; then
    echo "FAIL: Compose screen without FlatTitleBar/insets padding: $f"
    fail=1
  fi
  if ! grep -q 'HomeWidgetsTheme(' "$f"; then
    echo "FAIL: screen does not apply HomeWidgetsTheme (theme mode): $f"
    fail=1
  fi
done

# 2. アプリ固有部品そのもの
if [ ! -f "$APPUI" ]; then
  echo "FAIL: AppUi.kt not found"
  fail=1
else
  grep -q 'fun FlatTitleBar' "$APPUI" || {
    echo "FAIL: FlatTitleBar missing in AppUi.kt"; fail=1; }
  grep -q 'statusBarsPadding()' "$APPUI" || {
    echo "FAIL: FlatTitleBar lost statusBarsPadding"; fail=1; }
fi

# 4. ui-kit submodule
if [ ! -f "$THEME" ]; then
  echo "FAIL: ui-kit submodule not fetched ($THEME missing)"
  fail=1
fi

# 5. 旧View画面
for f in $(grep -rl 'setContentView' "$SRC" --include='*.java'); do
  if ! grep -qE 'WindowInsets|OnApplyWindowInsetsListener' "$f"; then
    echo "FAIL: View activity without WindowInsets handling: $f"
    fail=1
  fi
done

if [ "$fail" -eq 0 ]; then
  echo "compose-insets check: OK"
fi
exit "$fail"
