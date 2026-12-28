#!/usr/bin/env python3
"""Fail if a widget layout uses a class the widget host
cannot inflate.

RemoteViews only supports a fixed set of layout/widget
classes; a plain View or custom view builds fine but
makes the whole widget fail to load on the launcher.
This scans every layout under res/layout (all of them
are widget layouts in this app) and checks each element
against the supported set. It can also scan a packaged
APK's binary layouts by class-name strings:

    python3 tools/check-widget-layouts.py
    python3 tools/check-widget-layouts.py app.apk
"""
import os
import re
import sys
import zipfile

SUPPORTED = {
    "LinearLayout", "FrameLayout", "RelativeLayout",
    "GridLayout", "TextView", "ImageView", "Button",
    "ImageButton", "ProgressBar", "Chronometer",
    "AnalogClock", "ViewFlipper", "ListView", "GridView",
    "StackView", "AdapterViewFlipper", "ViewStub",
    "Space",
}
ROOT = os.path.dirname(os.path.dirname(
    os.path.abspath(__file__)))


def check_source():
    layout_dir = os.path.join(
        ROOT, "app/src/main/res/layout")
    bad = []
    for name in sorted(os.listdir(layout_dir)):
        if not name.endswith(".xml"):
            continue
        text = open(os.path.join(layout_dir, name),
                    encoding="utf-8").read()
        text = re.sub(r"<!--.*?-->", "", text, flags=re.S)
        for tag in re.findall(r"<([A-Za-z][\w.]*)", text):
            cls = tag.split(".")[-1]
            if cls not in SUPPORTED:
                bad.append(f"{name}: <{tag}>")
    return bad


def check_apk(path):
    """Binary XML keeps class names as strings; look for
    known unsupported view class names in layout entries.
    This is a smoke check on the packaged form, the
    source scan above is the precise one."""
    bad = []
    unsupported = ["android.view.View",
                   "android.widget.ScrollView",
                   "android.widget.CheckBox",
                   "android.widget.EditText",
                   "android.widget.Switch",
                   "android.webkit.WebView"]
    with zipfile.ZipFile(path) as z:
        for name in z.namelist():
            if "/layout" not in name and not name.startswith(
                    "res/layout"):
                continue
            data = z.read(name)
            # Binary XML strings are UTF-16LE or UTF-8.
            for cls in unsupported:
                if cls.encode() in data or cls.encode(
                        "utf-16-le") in data:
                    bad.append(f"{name}: {cls}")
    return bad


def main():
    bad = check_source()
    if len(sys.argv) > 1:
        bad += check_apk(sys.argv[1])
    if bad:
        print("Unsupported widget layout classes:",
              file=sys.stderr)
        for line in bad:
            print(" ", line, file=sys.stderr)
        return 1
    print("widget layouts: all classes RemoteViews-safe")
    return 0


if __name__ == "__main__":
    sys.exit(main())
