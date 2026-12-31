#!/bin/bash
# JVM tests (Logic / ReportSender pure logic) plus
# source guards: widget layout classes, version stamps,
# fully-qualified manifest components, porting leftovers.
set -e
cd "$(dirname "$0")/.."
bash tests/check-flat-buttons.sh
bash tests/check-compose-insets.sh
bash tests/check-screen-previews.sh
bash tests/check-config-bottom-bar.sh
python3 tests/check-remoteviews-methods.py
TC="${ANDROID_TOOLCHAIN:-$HOME/workspace/android-toolchain}"
if [ -z "$JAVA_HOME" ] && [ -x "$TC/jdk/bin/javac" ]; then
  export JAVA_HOME="$TC/jdk"
fi
if [ -n "$JAVA_HOME" ]; then
  PATH="$JAVA_HOME/bin:$PATH"
fi
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$TC/sdk}}"
AJAR="$SDK/platforms/android-36/android.jar"
SRC=app/src/main/java/io/github/khys/homewidgets
OUT=tests/build; rm -rf "$OUT"; mkdir -p "$OUT"
javac -encoding UTF-8 -cp "$AJAR" -d "$OUT" \
  "$SRC/Logic.java" \
  "$SRC/ReportSender.java" \
  tests/LogicTest.java \
  tests/ReportSenderTest.java
java -cp "$OUT:$AJAR" io.github.khys.homewidgets.LogicTest
java -cp "$OUT:$AJAR" io.github.khys.homewidgets.ReportSenderTest

# Widget layouts must only use RemoteViews-safe classes.
python3 tools/check-widget-layouts.py

# Version stamps must agree everywhere.
V_LOGIC="$(grep -o 'APP_VERSION = "[^"]*"' "$SRC/Logic.java" | cut -d'"' -f2)"
V_GRADLE="$(grep -o "versionName '[^']*'\|versionName \"[^\"]*\"" app/build.gradle | cut -d'"' -f2)"
if [ "$V_LOGIC" != "$V_GRADLE" ]; then
  echo "VERSION MISMATCH: Logic=$V_LOGIC gradle=$V_GRADLE" >&2
  exit 1
fi
echo "version stamps in sync: $V_LOGIC"

# Manifest components must be fully qualified.
if grep -E 'android:name="\.' app/src/main/AndroidManifest.xml; then
  echo "RELATIVE COMPONENT NAME IN MANIFEST" >&2
  exit 1
fi
echo "manifest components fully qualified"

# Porting leftover guard: no references to the apps this
# code was ported from. (Lifebear is named on purpose:
# the calendar day tap addresses it when installed.)
if grep -rniE 'devtools|jp\.muse|price-checker|benefit-checker' app/src; then
  echo "PORTING LEFTOVER FOUND (see above)" >&2
  exit 1
fi
echo "no porting leftovers in app/src"
