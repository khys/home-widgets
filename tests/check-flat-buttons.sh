#!/bin/bash
# Flat-button guard (Compose + ui-kit): カード・ボタンが elevation の
# 影を持たないことと、共通UIが ui-kit 固定版であることを守る。
#  1. Button / OutlinedButton の直接使用はアプリ側に無い
#     （ui-kit の FlatButton / FlatOutlinedButton を使う）。
#     Card の直接使用は AppUi.kt の編集ダイアログだけ
#  2. elevation / shadowElevation / tonalElevation は 0.dp のみ
#  3. ローカル FlatTheme.kt が復活していない（共通部品は ui-kit）
#  4. ui-kit の版固定: .gitmodules / settings.gradle の
#     includeBuild / 依存行の版数 / workflow の submodules:true
#  5. 固定色 Color(0x...) は暗テーマ用accentだけ（他は役割色。
#     ウィジェット本体の固定ダーク配色は Glance/RemoteViews 側で、
#     この検査の対象は画面側 Kotlin のみ）
#  6. 旧View側（styles.xml の FlatButton）の影なし指定も残っている
set -u
cd "$(dirname "$0")/.."
fail=0
SRC=app/src/main/java
RES=app/src/main/res
UIKIT_VERSION="0.1.6"

# 1. Material部品の直接使用（Card は AppUi.kt のみ許可）
hits=$(grep -rnE '(^|[^A-Za-z])(Button|OutlinedButton|ElevatedCard|ElevatedButton)\(' \
  "$SRC" --include='*.kt' || true)
if [ -n "$hits" ]; then
  echo "FAIL: Material button used directly (use ui-kit Flat*):"; echo "$hits"; fail=1
fi
hits=$(grep -rnE '(^|[^A-Za-z])Card\(' "$SRC" --include='*.kt' \
  | grep -v '/AppUi\.kt:' || true)
if [ -n "$hits" ]; then
  echo "FAIL: Card used outside AppUi.kt (use ui-kit FlatCard):"; echo "$hits"; fail=1
fi
for pat in "defaultElevation = 0.dp" "pressedElevation = 0.dp" \
           "BorderStroke(1.dp, p.border)"; do
  grep -qF "$pat" "$SRC/io/github/khys/homewidgets/AppUi.kt" || {
    echo "FAIL: AppUi.kt lost $pat"; fail=1; }
done

# 2. 非ゼロの elevation 指定
hits=$(grep -rnE '(Elevation|elevation) *= *[0-9]' "$SRC" --include='*.kt' \
  | grep -vE '= *0(\.0)?\.dp' | grep -vE ':[0-9]+: *\*' || true)
if [ -n "$hits" ]; then
  echo "FAIL: non-zero elevation in Compose code:"; echo "$hits"; fail=1
fi
hits=$(grep -rnE 'set(Elevation|TranslationZ)\(' "$SRC" --include='*.java' \
  | grep -vE 'set(Elevation|TranslationZ)\(0(\.0)?f?\)' || true)
if [ -n "$hits" ]; then
  echo "FAIL: non-zero elevation/translationZ in Java code:"; echo "$hits"; fail=1
fi

# 3. ローカル FlatTheme の復活禁止
if [ -e "$SRC/io/github/khys/homewidgets/FlatTheme.kt" ]; then
  echo "FAIL: local FlatTheme.kt exists (common UI belongs in ui-kit)"; fail=1
fi

# 4. ui-kit 版固定
grep -q 'path = libs/ui-kit' .gitmodules 2>/dev/null || {
  echo "FAIL: .gitmodules lost libs/ui-kit"; fail=1; }
grep -q 'url = https://github.com/khys/ui-kit.git' .gitmodules 2>/dev/null || {
  echo "FAIL: .gitmodules lost ui-kit url"; fail=1; }
grep -q 'includeBuild("libs/ui-kit")' settings.gradle || {
  echo "FAIL: settings.gradle lost ui-kit includeBuild"; fail=1; }
grep -q "io.github.khys:ui-kit:$UIKIT_VERSION" app/build.gradle || {
  echo "FAIL: app/build.gradle lost ui-kit $UIKIT_VERSION dependency"; fail=1; }
grep -q 'submodules: true' .github/workflows/build.yml || {
  echo "FAIL: workflow checkout lost submodules: true"; fail=1; }

# 5. 固定色は暗テーマ用accentだけ（画面側のみ。ウィジェット描画は対象外）
hits=$(grep -rnE 'Color\(0x[0-9A-Fa-f]+\)' "$SRC" --include='*.kt' \
  | grep -v 'ShortcutGlanceWidget\.kt' \
  | grep -vE 'Color\(0xFF9FB4C8\)' || true)
if [ -n "$hits" ]; then
  echo "FAIL: fixed Color outside dark accent (use role colors):"; echo "$hits"; fail=1
fi

# 6. 旧View側の指定（ダイアログ等のプラットフォーム部品用）
for pat in 'android:elevation">0dp<' 'android:stateListAnimator">@null<'; do
  grep -qF "$pat" "$RES/values/styles.xml" || {
    echo "FAIL: styles.xml FlatButton lost $pat"; fail=1; }
done

if [ "$fail" -eq 0 ]; then
  echo "flat-button check: OK (no shadows, ui-kit $UIKIT_VERSION pinned)"
fi
exit "$fail"
