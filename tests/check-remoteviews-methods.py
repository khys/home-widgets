#!/usr/bin/env python3
"""RemoteViews method guard.

RemoteViews.setInt/setFloat/... take a method name as a
string and invoke it reflectively in the launcher
process. Only methods annotated @RemotableViewMethod in
the Android framework may be used; anything else makes
the launcher throw ActionException ("can't use method
with RemoteViews: ...") and the widget shows as
"ウィジェットを読み込めません" with no error in this
app's own process. That is exactly what
View.setMinimumWidth/setMinimumHeight (no annotation)
did to the shortcut widget; ImageView.setMaxWidth/
setMaxHeight and View.setBackgroundResource do carry
the annotation (checked against AOSP source
2026-12-31).

This guard fails the test run if any reflective
RemoteViews call names a method outside the allowlist.
Adding a method here requires checking the annotation
in the framework source for the target class first.
Prefer the dedicated RemoteViews APIs
(setTextViewTextSize, setViewVisibility, ...) where
they exist.
"""
import re
import sys
from pathlib import Path

ALLOWED = {
    # ImageView, @RemotableViewMethod in AOSP
    "setMaxWidth",
    "setMaxHeight",
    # View, @RemotableViewMethod in AOSP
    "setBackgroundResource",
    "setBackgroundColor",
    "setVisibility",
}

CALL = re.compile(
    r"\.set(?:Int|Float|Boolean|Double|Long|String|"
    r"CharSequence|Uri|Bitmap|Color|IntDimen|FloatDimen|"
    r"ColorInt|Icon|Intent)\s*\((.*?)\)\s*;",
    re.DOTALL,
)
NAME = re.compile(r'"([A-Za-z][A-Za-z0-9]*)"')

root = Path(__file__).resolve().parent.parent
src = root / "app/src/main/java"
fail = 0
checked = 0
for path in sorted(src.rglob("*.java")) + sorted(src.rglob("*.kt")):
    text = path.read_text(encoding="utf-8")
    for call in CALL.finditer(text):
        names = NAME.findall(call.group(1))
        if not names:
            continue
        method = names[0]
        checked += 1
        if method not in ALLOWED:
            line = text[: call.start()].count("\n") + 1
            print(
                f"FAIL: {path.relative_to(root)}:{line}: "
                f"RemoteViews reflective call to "
                f'"{method}" is not in the '
                f"@RemotableViewMethod allowlist"
            )
            fail = 1

if not fail:
    print(
        f"remoteviews-method check: OK "
        f"({checked} reflective calls, all allowlisted)"
    )
sys.exit(fail)
