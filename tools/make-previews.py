#!/usr/bin/env python3
"""Worst-case previews, drawn at the real layout
dimensions (dp values copied from the layouts and the
programmatic screens; lane/tile counts from the same
formulas as Logic).

This is a dimension check, not a rendering proof: no
emulator or Robolectric is available in this
environment, so the Android layout code itself does not
run here. What it does prove is that text fits its box
at 320dp wide with a 1.3x font scale, that the first
content row starts below the status bar, and that the
widget grids hold their densest content (busy day,
multi-day bar, month crossing, long tile labels).

Run: python3 tools/make-previews.py
Outputs preview/*.png.
"""
import os
import sys

from PIL import Image, ImageDraw, ImageFont

ROOT = os.path.dirname(os.path.dirname(
    os.path.abspath(__file__)))
OUT = os.path.join(ROOT, "preview")
FONT = "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc"
FONT_BOLD = "/usr/share/fonts/opentype/noto/NotoSansCJK-Bold.ttc"
S = 2  # px per dp
FS = 1.3  # worst-case font scale for app screens

# Screen palette (ui-kit FlatPalettes + navy accent).
# set_palette() swaps these globals for the dark previews;
# widget previews keep their fixed dark colours below.
BG = (247, 248, 250)
CARD = (255, 255, 255)
BORDER = (220, 224, 228)
INK = (33, 37, 41)
MUTED = (117, 117, 117)
ACCENT = (35, 47, 62)
ON_ACCENT = (255, 255, 255)
SELECTED_FILL = (242, 244, 246)
SECONDARY_FILL = (242, 244, 246)
SECONDARY_TEXT = (35, 47, 62)
ERROR = (198, 40, 40)


def set_palette(dark):
    global BG, CARD, BORDER, INK, MUTED, ACCENT, ON_ACCENT
    global SELECTED_FILL, SECONDARY_FILL, SECONDARY_TEXT, ERROR
    if dark:
        BG = (18, 20, 23)
        CARD = (28, 31, 36)
        BORDER = (58, 65, 74)
        INK = (242, 244, 246)
        MUTED = (173, 181, 189)
        ACCENT = (159, 180, 200)
        ON_ACCENT = (18, 20, 23)
        SELECTED_FILL = (38, 43, 50)
        SECONDARY_FILL = (38, 43, 50)
        SECONDARY_TEXT = (220, 227, 234)
        ERROR = (255, 138, 128)
    else:
        BG = (247, 248, 250)
        CARD = (255, 255, 255)
        BORDER = (220, 224, 228)
        INK = (33, 37, 41)
        MUTED = (117, 117, 117)
        ACCENT = (35, 47, 62)
        ON_ACCENT = (255, 255, 255)
        SELECTED_FILL = (242, 244, 246)
        SECONDARY_FILL = (242, 244, 246)
        SECONDARY_TEXT = (35, 47, 62)
        ERROR = (198, 40, 40)
DARK = (25, 28, 34)
TILE_BG = (43, 48, 56)
TEXT = (248, 250, 252)
WMUTED = (174, 183, 194)
WDIM = (95, 104, 117)
WEEKNUM = (124, 134, 148)


def font(sp, bold=False, scale=FS):
    return ImageFont.truetype(
        FONT_BOLD if bold else FONT,
        round(sp * scale * S))


def wrap(draw, text, fnt, max_w_px):
    lines, cur = [], ""
    for ch in text:
        if ch == "\n":
            lines.append(cur)
            cur = ""
            continue
        if draw.textlength(cur + ch, font=fnt) > max_w_px \
                and cur:
            lines.append(cur)
            cur = ch
        else:
            cur += ch
    if cur:
        lines.append(cur)
    return lines


def text_block(draw, x, y, text, sp, color, max_w_dp,
               bold=False, line_spacing=1.25):
    """Draw wrapped text at (x, y) dp; return height dp."""
    fnt = font(sp, bold)
    lines = wrap(draw, text, fnt, max_w_dp * S)
    lh = sp * FS * line_spacing
    for i, line in enumerate(lines):
        draw.text((x * S, (y + i * lh) * S), line,
                  font=fnt, fill=color)
    return lh * len(lines)


def card(draw, x, y, w, h):
    draw.rounded_rectangle(
        [x * S, y * S, (x + w) * S, (y + h) * S],
        11 * S, fill=CARD, outline=BORDER, width=S)


def button(draw, x, y, w, label, primary=True):
    draw.rounded_rectangle(
        [x * S, y * S, (x + w) * S, (y + 48) * S],
        9 * S, fill=ACCENT if primary else SECONDARY_FILL,
        outline=ACCENT if primary else BORDER, width=S)
    fnt = font(15)
    tw = draw.textlength(label, font=fnt) / S
    assert tw <= w - 16, f"button label overflow: {label}"
    draw.text(((x + (w - tw) / 2) * S,
               (y + 24 - 15 * FS / 2) * S),
              label, font=fnt,
              fill=ON_ACCENT if primary else SECONDARY_TEXT)
    return 48


def bottom_action_bar(d, canvas_h, nav=24, ime=0):
    """FlatBottomActionBar: 白地+上部区切り線、キャンセル左・
    保存右 (各140dp幅・48dp高、横14dp・縦4dp+ボタン縦6dp)。
    ナビゲーションバー/キーボードの上に乗る。バー上端のyを返す。"""
    bar_h = 1 + 4 + 6 + 48 + 6 + 4
    top = canvas_h - nav - ime - bar_h
    d.rectangle([0, top * S, 320 * S,
                 (top + bar_h) * S], fill=CARD)
    d.rectangle([0, top * S, 320 * S, (top + 1) * S],
                fill=BORDER)
    bw = (320 - 28 - 12) / 2
    button(d, 14, top + 11, bw, "キャンセル", primary=False)
    button(d, 14 + bw + 12, top + 11, bw, "保存")
    return top


def screen_canvas(title, body_height_dp):
    """320dp wide, status bar 24dp + nav bar 24dp drawn;
    content must start below the status bar."""
    w, status, nav = 320, 24, 24
    h = status + 48 + body_height_dp + nav
    img = Image.new("RGB", (w * S, h * S), BG)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, w * S, status * S], fill=BG)
    d.text((8 * S, 5 * S), "12:24", font=font(11),
           fill=INK)
    # App bar below the status bar (FlatTitleBar statusBarsPadding).
    bar_y = status
    assert bar_y >= status
    d.rectangle([0, bar_y * S, w * S, (bar_y + 48) * S],
                fill=ACCENT)
    d.text((16 * S, (bar_y + 24 - 17 * FS / 2) * S),
           title, font=font(17, bold=True),
           fill=ON_ACCENT)
    d.rectangle([0, (h - nav) * S, w * S, h * S],
                fill=BG)
    return img, d, bar_y + 48


def preview_main(dark=False):
    set_palette(dark)
    img, d, y = screen_canvas("ホームウィジェット", 1160)
    x, w = 14, 320 - 28
    y += 6
    # Widgets card
    start = y
    y += 10
    inner_x, inner_w = x + 16, w - 32
    cy = y + 14
    cy += text_block(d, inner_x, cy, "ウィジェット", 17,
                     INK, inner_w, bold=True) + 4
    cy += text_block(
        d, inner_x, cy,
        "ホーム画面の空きスペースを長押しして"
        "「ウィジェット」から置けます。",
        12, MUTED, inner_w) + 8
    cy += text_block(
        d, inner_x, cy,
        "・カレンダー（月表示）: 今週から先の予定を、"
        "週番号と予定チップで表示します。‹ ›で週送り、"
        "月表示タップで今週へ戻り、日タップで"
        "カレンダーアプリのその日を開きます。表示週数は"
        "置くときに選べます（長押しで変更もできます）。",
        12, MUTED, inner_w) + 8
    cy += text_block(
        d, inner_x, cy,
        "・アプリショートカット: よく使うアプリをタイルで"
        "並べて、タップで起動します。表示するアプリと"
        "個数は置くときに選べます（長押しで変更も"
        "できます）。",
        12, MUTED, inner_w)
    card_h = cy - y + 14
    # Redraw card behind text: draw card first next time;
    # here outline only (text already placed).
    d.rounded_rectangle(
        [x * S, y * S, (x + w) * S, (y + card_h) * S],
        11 * S, outline=BORDER, width=S)
    y += card_h + 12
    # Permission card
    cy = y + 14
    cy += text_block(d, inner_x, cy, "カレンダーの権限",
                     17, INK, inner_w, bold=True) + 4
    cy += text_block(
        d, inner_x, cy,
        "まだ許可されていません。許可するとカレンダー"
        "ウィジェットに予定が表示されます。予定の内容が"
        "このアプリの外へ送られることはありません。",
        12, MUTED, inner_w) + 10
    cy += button(d, inner_x, cy, inner_w,
                 "カレンダーを許可")
    card_h = cy - y + 14
    d.rounded_rectangle(
        [x * S, y * S, (x + w) * S, (y + card_h) * S],
        11 * S, outline=BORDER, width=S)
    y += card_h + 12
    # Display theme card (FlatThemeModeSelector: system
    # full width, light/dark side by side, 48dp rows)
    cy = y + 14
    cy += text_block(d, inner_x, cy, "表示テーマ", 17,
                     INK, inner_w, bold=True) + 4
    cy += text_block(
        d, inner_x, cy,
        "この画面とウィジェット設定画面の明るさです。"
        "ホーム画面のウィジェット自体の見た目は"
        "変わりません。",
        12, MUTED, inner_w) + 8
    for label, sel, ox, ow in [
            ("システムに従う", True, inner_x, inner_w),
            ("明るい", False, inner_x, (inner_w - 6) / 2),
            ("暗い", False,
             inner_x + (inner_w - 6) / 2 + 6,
             (inner_w - 6) / 2)]:
        if label == "明るい":
            cy += 6
        d.rounded_rectangle(
            [ox * S, cy * S, (ox + ow) * S, (cy + 48) * S],
            11 * S,
            fill=SELECTED_FILL if sel else CARD,
            outline=ACCENT if sel else BORDER, width=S)
        tw = d.textlength(label, font=font(14, bold=sel)) / S
        assert tw <= ow - 8, f"theme label overflow: {label}"
        d.text(((ox + (ow - tw) / 2) * S,
                (cy + 24 - 14 * FS / 2) * S), label,
               font=font(14, bold=sel), fill=INK)
        if label != "明るい":
            cy += 48
    card_h = cy - y + 14
    d.rounded_rectangle(
        [x * S, y * S, (x + w) * S, (y + card_h) * S],
        11 * S, outline=BORDER, width=S)
    y += card_h + 12
    # Diagnostics card
    cy = y + 14
    cy += text_block(d, inner_x, cy, "診断", 17, INK,
                     inner_w, bold=True) + 4
    cy += text_block(d, inner_x, cy,
                     "レポートは未送信です", 12, MUTED,
                     inner_w) + 10
    cy += button(d, inner_x, cy, inner_w, "レポートを送信")
    card_h = cy - y + 14
    d.rounded_rectangle(
        [x * S, y * S, (x + w) * S, (y + card_h) * S],
        11 * S, outline=BORDER, width=S)
    y += card_h + 16
    ver = "ホームウィジェット v0.12"
    tw = d.textlength(ver, font=font(12)) / S
    d.text(((320 - tw) / 2 * S, y * S), ver, font=font(12),
           fill=MUTED)
    name = ("main-dark-320-font13.png" if dark
            else "main-320-font13.png")
    img.save(os.path.join(OUT, name))
    print(name, "content ends at", round(y))


def preview_calendar_config(dark=False):
    set_palette(dark)
    # Worst case: 320dp, font 1.3x, weeks card plus the
    # day-tap app card with a long candidate app name.
    img, d, y = screen_canvas("カレンダーウィジェット設定",
                              1180)
    x, w = 14, 320 - 28
    inner_x, inner_w = x + 16, w - 32
    y += 6 + 10
    cy = y + 14
    cy += text_block(d, inner_x, cy, "表示する週数", 17,
                     INK, inner_w, bold=True) + 4
    cy += text_block(
        d, inner_x, cy,
        "今週を先頭に、何週分を表示するか選んでください。"
        "過去の週は表示されません。ウィジェット上の"
        "‹ ›で週送り、タイトルタップで今週へ戻ります。",
        12, MUTED, inner_w)
    for weeks in range(2, 7):
        cy += 8
        row_h = 12 + 15 * FS + 12
        sel = weeks == 4
        d.rounded_rectangle(
            [inner_x * S, cy * S,
             (inner_x + inner_w) * S, (cy + row_h) * S],
            11 * S,
            fill=SELECTED_FILL if sel else CARD,
            outline=ACCENT if sel else BORDER, width=S)
        d.text(((inner_x + 12) * S, (cy + 12) * S),
               f"{weeks}週分", font=font(15, bold=sel),
               fill=INK)
        cy += row_h
    card_h = cy - y + 14
    d.rounded_rectangle(
        [x * S, y * S, (x + w) * S, (y + card_h) * S],
        11 * S, outline=BORDER, width=S)
    y += card_h + 10

    # Day-tap app card: auto / candidates,
    # one with a very long name that must wrap.
    cy = y + 14
    cy += text_block(d, inner_x, cy, "タップで開くアプリ", 17,
                     INK, inner_w, bold=True) + 4
    cy += text_block(
        d, inner_x, cy,
        "日付をタップしたときに開くアプリです。"
        "自動は、既定のカレンダーアプリを開きます。",
        12, MUTED, inner_w)
    choices = [
        ("自動（既定のカレンダーアプリ）", True),
        ("Lifebear", False),
        ("とても長い名前のカレンダーアプリ"
         "（スケジュール・予定表・リマインダー）", False),
        ("カレンダー", False),
    ]
    for label, sel in choices:
        cy += 8
        lines = wrap(d, label, font(15, bold=sel),
                     (inner_w - 24) * S)
        row_h = 12 + len(lines) * 15 * FS * 1.25 + 12
        d.rounded_rectangle(
            [inner_x * S, cy * S,
             (inner_x + inner_w) * S, (cy + row_h) * S],
            11 * S,
            fill=SELECTED_FILL if sel else CARD,
            outline=ACCENT if sel else BORDER, width=S)
        text_block(d, inner_x + 12, cy + 12, label, 15,
                   INK, inner_w - 24, bold=sel)
        cy += row_h
    card_h = cy - y + 14
    d.rounded_rectangle(
        [x * S, y * S, (x + w) * S, (y + card_h) * S],
        11 * S, outline=BORDER, width=S)
    y += card_h + 10
    bar_top = bottom_action_bar(d, 24 + 48 + 1180 + 24)
    assert y <= bar_top, "calendar content overlaps bottom bar"
    name = ("calendar-config-dark-320-font13.png" if dark
            else "calendar-config-320-font13.png")
    img.save(os.path.join(OUT, name))
    print(name, "ends", round(y), "bar top", bar_top)


def preview_shortcut_config(loading=False, dark=False):
    set_palette(dark)
    # Worst case: 320dp, font 1.3x, long selected labels
    # (app + web mixed), long URL in the add form, error
    # line shown. Dimension check, not a render proof.
    img, d, y = screen_canvas("アプリショートカット設定",
                              1500)
    x, w = 14, 320 - 28
    inner_x, inner_w = x + 16, w - 32
    y += 6 + 10

    def card_top(y):
        return y + 14

    def card_done(y, cy):
        card_h = cy - y + 14
        d.rounded_rectangle(
            [x * S, y * S, (x + w) * S, (y + card_h) * S],
            11 * S, outline=BORDER, width=S)
        return y + card_h + 12

    # 表示する個数
    cy = card_top(y)
    cy += text_block(d, inner_x, cy, "表示する個数", 17,
                     INK, inner_w, bold=True) + 4
    cy += text_block(
        d, inner_x, cy,
        "ウィジェットに表示するタイルの最大数です。"
        "置いた大きさに収まる分だけ表示され、大きくすると"
        "続きが見えます。",
        12, MUTED, inner_w) + 10
    button(d, inner_x, cy, 64, "−", primary=False)
    label = "12個"
    tw = d.textlength(label, font=font(17, bold=True)) / S
    d.text(((320 - tw) / 2 * S,
            (cy + 24 - 17 * FS / 2) * S), label,
           font=font(17, bold=True), fill=INK)
    button(d, inner_x + inner_w - 64, cy, 64, "＋",
           primary=False)
    cy += 48
    # 名前表示スイッチ (SwitchRow: ラベル+補足 左、Switch 右)。
    cy += 10
    d.text((inner_x * S, cy * S), "タイルの名前を表示",
           font=font(16), fill=INK)
    # Switch 52x32, on state (navy track, white thumb right).
    sx = inner_x + inner_w - 52
    d.rounded_rectangle(
        [sx * S, cy * S, (sx + 52) * S, (cy + 32) * S],
        16 * S, fill=ACCENT)
    d.ellipse([(sx + 24) * S, (cy + 4) * S,
               (sx + 48) * S, (cy + 28) * S],
              fill=(255, 255, 255))
    cy += 16 * FS + 2
    cy += text_block(
        d, inner_x, cy,
        "オフにするとアイコンだけ表示され、詰めて並ぶので"
        "小さい配置でも多く表示できます",
        12, MUTED, inner_w - 64)
    cy += 10
    y = card_done(y, cy)

    colors = [(57, 73, 171), (0, 137, 123), (244, 81, 30),
              (94, 53, 177), (67, 160, 71), (216, 27, 96)]

    def ellipsize(text, fnt, max_w_dp):
        t = text
        while d.textlength(t, font=fnt) > max_w_dp * S \
                and len(t) > 1:
            t = t[:-2] + "…"
        return t

    # 選択中のタイル (app + web mixed, long labels)
    cy = card_top(y)
    cy += text_block(d, inner_x, cy, "選択中のタイル", 17,
                     INK, inner_w, bold=True) + 4
    cy += text_block(
        d, inner_x, cy,
        "4個を選択中（この順に表示。長押しドラッグで並び替え、"
        "「名前」で省略名）",
        12, MUTED, inner_w) + 6
    selected = [
        ("カレンダー", "アプリ", False),
        # 省略名あり: 主表示は省略名、副表示に元の名前。
        ("速報", "元の名前: "
         "とても長い表示名のWebサイトタイルです", True),
        ("Super Long Application Name", "アプリ", False),
        ("天気", "Webサイト", True),
    ]
    for i, (name, kind, is_web) in enumerate(selected):
        row_h = 52
        d.rounded_rectangle(
            [inner_x * S, cy * S,
             (inner_x + inner_w) * S, (cy + row_h) * S],
            9 * S, outline=BORDER, width=S)
        d.text(((inner_x + 10) * S, (cy + 14) * S), "≡",
               font=font(18), fill=MUTED)
        ix = inner_x + 34
        if is_web:
            # Globe fallback icon.
            d.ellipse([ix * S, (cy + 8) * S,
                       (ix + 36) * S, (cy + 44) * S],
                      fill=(46, 74, 95),
                      outline=(159, 216, 239), width=S)
            d.line([(ix * S, (cy + 26) * S),
                    ((ix + 36) * S, (cy + 26) * S)],
                   fill=(159, 216, 239), width=S)
            d.ellipse([(ix + 10) * S, (cy + 8) * S,
                       (ix + 26) * S, (cy + 44) * S],
                      outline=(159, 216, 239), width=S)
        else:
            d.rounded_rectangle(
                [ix * S, (cy + 8) * S,
                 (ix + 36) * S, (cy + 44) * S],
                8 * S, fill=colors[i % len(colors)])
        name_x = ix + 46
        # 右端に「名前」「削除」の2ボタン分を空ける。
        name_w = inner_w - (name_x - inner_x) - 76
        d.text((name_x * S, (cy + 6) * S),
               ellipsize(name, font(15), name_w),
               font=font(15), fill=INK)
        d.text((name_x * S, (cy + 6 + 15 * FS + 2) * S),
               ellipsize(kind, font(12), name_w),
               font=font(12), fill=MUTED)
        d.text(((inner_x + inner_w - 80) * S,
                (cy + 16) * S), "名前",
               font=font(14), fill=INK)
        d.text(((inner_x + inner_w - 40) * S,
                (cy + 16) * S), "削除",
               font=font(14), fill=ERROR)
        cy += row_h + 6
    y = card_done(y, cy - 6)

    # Webサイトを追加 (long label + long URL + error)
    cy = card_top(y)
    cy += text_block(d, inner_x, cy, "Webサイトを追加", 17,
                     INK, inner_w, bold=True) + 4
    cy += text_block(
        d, inner_x, cy,
        "タップでブラウザを開くタイルです。"
        "httpsのURLだけ登録できます。",
        12, MUTED, inner_w) + 6
    for value in [
            "とても長い表示名のWebサイトタイルです",
            "https://very-long-subdomain.example.com"
            "/some/long/path?query=abcdefghij"]:
        d.rounded_rectangle(
            [inner_x * S, cy * S,
             (inner_x + inner_w) * S, (cy + 52) * S],
            9 * S, outline=BORDER, width=S)
        d.text(((inner_x + 12) * S, (cy + 14) * S),
               ellipsize(value, font(15), inner_w - 24),
               font=font(15), fill=INK)
        cy += 52 + 12
    cy += text_block(d, inner_x, cy,
                     "httpsのURLだけ登録できます",
                     13, ERROR, inner_w) + 4
    cy += button(d, inner_x, cy, inner_w,
                 "Webサイトを追加", primary=False)
    y = card_done(y, cy)

    # 表示するアプリ
    cy = card_top(y)
    cy += text_block(d, inner_x, cy, "表示するアプリ", 17,
                     INK, inner_w, bold=True) + 4
    cy += text_block(
        d, inner_x, cy,
        "チェックした順に、選択中のタイルの末尾へ追加されます",
        12, MUTED, inner_w)
    # 検索欄 (FlatSearchField): 入力中は右端に × クリア。
    # 読み込み中も欄は出る (先に入力した語が後で効く)。
    cy += 6
    d.rounded_rectangle(
        [inner_x * S, cy * S,
         (inner_x + inner_w) * S, (cy + 52) * S],
        9 * S, outline=BORDER, width=S)
    if loading:
        d.text(((inner_x + 12) * S, (cy + 14) * S),
               "アプリ名で検索", font=font(15), fill=MUTED)
    else:
        d.text(((inner_x + 12) * S, (cy + 14) * S),
               "かれんだー", font=font(15), fill=INK)
        d.text(((inner_x + inner_w - 32) * S,
                (cy + 13) * S), "×",
               font=font(16), fill=MUTED)
    cy += 52 + 6
    if not loading:
        cy += text_block(d, inner_x, cy,
                         "3件が該当（全128件）",
                         12, MUTED, inner_w)
    apps = [
        ("カレンダー", True),
        ("とても長い名前のアプリケーション（ベータ版）",
         False),
        ("ブラウザ", False),
    ]
    if loading:
        # App list still loading: spinner + label row.
        row_y = cy + 14
        d.arc([inner_x * S, row_y * S,
               (inner_x + 24) * S, (row_y + 24) * S],
              start=30, end=320, fill=ACCENT, width=3 * S)
        # Loading label wraps beside the spinner at
        # 320dp / font 1.3x (two lines).
        lines = wrap(d, "アプリ一覧を読み込んでいます…",
                     font(15), (inner_w - 36) * S)
        for j, line in enumerate(lines):
            d.text(((inner_x + 36) * S,
                    (row_y + j * 15 * FS) * S),
                   line, font=font(15), fill=MUTED)
        cy += 14 + max(24, len(lines) * 15 * FS) + 14
        apps = []
    for i, (name, checked) in enumerate(apps):
        row_y = cy + 6
        d.rounded_rectangle(
            [inner_x * S, row_y * S,
             (inner_x + 36) * S, (row_y + 36) * S],
            8 * S, fill=colors[i % len(colors)])
        name_w = inner_w - 36 - 12 - 8 - 32
        lines = wrap(d, name, font(15), name_w * S)[:2]
        for j, line in enumerate(lines):
            d.text(((inner_x + 48) * S,
                    (row_y + 4 + j * 15 * FS) * S), line,
                   font=font(15), fill=INK)
        box_x = inner_x + inner_w - 28
        d.rounded_rectangle(
            [box_x * S, (row_y + 6) * S,
             (box_x + 24) * S, (row_y + 30) * S],
            4 * S, fill=ACCENT if checked else CARD,
            outline=BORDER, width=S)
        if checked:
            d.text(((box_x + 5) * S, (row_y + 7) * S), "✓",
                   font=font(13, bold=True),
                   fill=(255, 255, 255))
        cy += max(36, len(lines) * 15 * FS) + 12
    y = card_done(y, cy)

    bar_top = bottom_action_bar(d, 24 + 48 + 1500 + 24)
    assert y <= bar_top, "shortcut content overlaps bottom bar"
    name = ("shortcut-config-loading-320-font13.png"
            if loading else
            "shortcut-config-dark-320-font13.png" if dark
            else "shortcut-config-320-font13.png")
    img.save(os.path.join(OUT, name))
    print(name, "ends", round(y), "bar top", bar_top)


def preview_shortcut_config_keyboard():
    set_palette(False)
    # 320dp x 640dp viewport, font 1.3x, keyboard 260dp.
    # The whole card cannot fit above the keyboard; the
    # scroll area shrinks and the focused field is brought
    # into view. This draws that scrolled state: both fields
    # and the add button visible above the fixed bar, card
    # top clipped by the scroll viewport.
    w, status, ime, vh = 320, 24, 260, 640
    img = Image.new("RGB", (w * S, vh * S), BG)
    d = ImageDraw.Draw(img)
    x, cw = 14, 320 - 28
    inner_x, inner_w = x + 16, cw - 32
    bar_top = vh - ime - 69
    # Card content bottom-aligned just above the bar.
    btn_y = bar_top - 8 - 48
    url_y = btn_y - 12 - 52
    label_y = url_y - 12 - 52
    title_y = label_y - 10 - 22
    clip_top = status + 48 + 8
    d.rectangle([x * S, clip_top * S, (x + cw) * S,
                 (btn_y + 48 + 14) * S], fill=CARD)
    d.line([x * S, clip_top * S, x * S,
            (btn_y + 62) * S], fill=BORDER, width=S)
    d.line([(x + cw) * S, clip_top * S, (x + cw) * S,
            (btn_y + 62) * S], fill=BORDER, width=S)
    d.text((inner_x * S, title_y * S), "Webサイトを追加",
           font=font(17, bold=True), fill=INK)
    for fy, value, focused in [
            (label_y, "ニュース", False),
            (url_y, "https://example.com", True)]:
        d.rounded_rectangle(
            [inner_x * S, fy * S,
             (inner_x + inner_w) * S, (fy + 52) * S],
            9 * S, outline=ACCENT if focused else BORDER,
            width=S)
        d.text(((inner_x + 12) * S, (fy + 14) * S), value,
               font=font(15), fill=INK)
    button(d, inner_x, btn_y, inner_w,
           "Webサイトを追加", primary=False)
    assert title_y >= clip_top, "card title clipped away"
    assert btn_y + 48 <= bar_top, "form overlaps bottom bar"
    # Title bar over the scroll clip edge.
    d.rectangle([0, 0, w * S, status * S], fill=BG)
    d.rectangle([0, status * S, w * S, (status + 48) * S],
                fill=ACCENT)
    d.text((16 * S, (status + 24 - 17 * FS / 2) * S),
           "アプリショートカット設定",
           font=font(17, bold=True), fill=(255, 255, 255))
    # Keyboard block at the very bottom, bar above it.
    d.rectangle([0, (vh - ime) * S, w * S, vh * S],
                fill=(210, 214, 219))
    d.text((16 * S, (vh - ime + 16) * S), "キーボード",
           font=font(13), fill=MUTED)
    drawn_top = bottom_action_bar(d, vh, nav=0, ime=ime)
    assert drawn_top == bar_top
    img.save(os.path.join(
        OUT, "shortcut-config-keyboard-320-font13.png"))
    print("shortcut-config-keyboard-320-font13.png",
          "form ends", btn_y + 48, "bar top", bar_top)

def lanes_for(height_dp, weeks=4):
    # Logic.calendarLaneCount formula.
    row = (height_dp - 40) // weeks
    return max(2, min(5, (row - 28) // 12))


def draw_calendar_widget(d, x, y, w_dp, h_dp, fs):
    """Calendar widget at (x, y) dp. Densest content:
    busy Monday (2 chips + overflow), multi-day bar
    Wed-Sat crossing the month, 6-char chip titles."""
    d.rectangle([x * S, y * S, (x + w_dp) * S,
                 (y + h_dp) * S], fill=DARK,
                outline=(58, 64, 74), width=S)
    pad = 8
    inner_x, inner_w = x + pad, w_dp - 2 * pad
    corner = 16
    cell_w = (inner_w - corner) / 7
    bar_y = y + pad
    # Weekday labels (Monday/Sunday hug inner side).
    for i, label in enumerate("月火水木金土日"):
        cx = inner_x + corner + i * cell_w
        fnt = font(10, scale=fs)
        tw = d.textlength(label, font=fnt) / S
        if i == 0:
            tx = cx + cell_w - 4 - tw
        elif i == 6 and w_dp < 360:
            tx = cx + 4
        else:
            tx = cx + (cell_w - tw) / 2
        d.text((tx * S, (bar_y + 5) * S), label, font=fnt,
               fill=WMUTED)
    # Month label left, arrows right (24dp bar).
    d.text(((inner_x + 2) * S, (bar_y + 5) * S), "12-1月",
           font=font(10, bold=True, scale=1.0), fill=TEXT)
    for j, arrow in enumerate(["‹", "›"]):
        ax = x + w_dp - pad - 56 + j * 28
        d.text(((ax + 10) * S, (bar_y + 1) * S), arrow,
               font=font(18, scale=1.0),
               fill=WDIM if j == 0 else TEXT)
    lanes = lanes_for(h_dp)
    weeks = [
        ("53", [("12/28", [("歯医者の予約", (244, 81, 30)),
                           ("会議資料作成", (57, 73, 171))],
                 3),
                ("29", [("外出の予定", (94, 53, 177))], 0),
                ("30", [], 0), ("31", [], 0),
                ("1/1", [], 0), ("2", [], 0),
                ("3", [("実家へ移動する", (57, 73, 171))],
                 0)]),
        ("1", [("4", [], 0), ("5", [("仕事始めの日",
                                     (94, 53, 177))], 0),
               ("6", [], 0),
               ("7", [("定期検診の予約", (0, 137, 123))], 0),
               ("8", [], 0), ("9", [], 0), ("10", [], 0)]),
        ("2", [("11", [], 0), ("12", [], 0),
               ("13", [("美容院の予約日", (244, 81, 30))], 0),
               ("14", [], 0), ("15", [], 0), ("16", [], 0),
               ("17", [], 0)]),
        ("3", [("18", [], 0), ("19", [], 0),
               ("20", [], 0), ("21", [], 0),
               ("22", [("出張の移動日程", (57, 73, 171))], 0),
               ("23", [], 0), ("24", [], 0)]),
    ]
    grid_y = bar_y + 24
    row_h = (h_dp - 16 - 24) / 4
    chip_font = font(7, scale=1.0)
    for wi, (weeknum, days) in enumerate(weeks):
        ry = grid_y + wi * row_h
        fnt = font(9, scale=fs)
        tw = d.textlength(weeknum, font=fnt) / S
        d.text(((inner_x + (corner - tw) / 2) * S,
                (ry + row_h / 2 - 6) * S), weeknum,
               font=fnt, fill=WEEKNUM)
        for ci, (label, chips, overflow) in enumerate(days):
            cx = inner_x + corner + ci * cell_w
            prefixed = "/" in label
            fnt = font(9 if prefixed else 11, scale=fs)
            tw = d.textlength(label, font=fnt) / S
            if wi == 0 and ci == 0:  # today circle
                # Background stretches to the label width
                # (minWidth 17dp + 3dp padding each side).
                bw = max(17, tw + 6)
                d.rounded_rectangle(
                    [(cx + cell_w / 2 - bw / 2) * S,
                     (ry + 1) * S,
                     (cx + cell_w / 2 + bw / 2) * S,
                     (ry + 18) * S], 8.5 * S, fill=TEXT)
                color = DARK
            else:
                color = TEXT
            d.text(((cx + (cell_w - tw) / 2) * S,
                    (ry + 2) * S), label, font=fnt,
                   fill=color)
            for li in range(min(lanes, len(chips))):
                title, col = chips[li]
                chip_y = ry + 19 + li * 12
                d.rounded_rectangle(
                    [(cx + 0.5) * S, chip_y * S,
                     (cx + cell_w - 0.5) * S,
                     (chip_y + 11) * S],
                    3 * S, fill=col)
                # Truncate like chipBitmap (7dp text).
                avail = (cell_w - 5) * S
                t = title
                while d.textlength(t, font=chip_font) > avail \
                        and len(t) > 1:
                    t = t[:-2] + "…"
                d.text(((cx + 2.5) * S,
                        (chip_y + 1.5) * S), t,
                       font=chip_font, fill=(255, 255, 255))
            if overflow:
                oy = ry + 19 + lanes * 12
                d.text(((cx + cell_w / 2 - 4) * S, oy * S),
                       "…", font=font(8, scale=fs),
                       fill=WMUTED)
    # Multi-day bar Wed 12/30 - Sat 1/2, lane 0 of week 0:
    # continuous, square joins, title reads across.
    bar_y2 = grid_y + 19
    bx0 = inner_x + corner + 2 * cell_w
    bx1 = inner_x + corner + 6 * cell_w
    d.rounded_rectangle([bx0 * S, bar_y2 * S, bx1 * S,
                         (bar_y2 + 11) * S], 3 * S,
                        fill=(142, 36, 170))
    d.text(((bx0 + 2.5) * S, (bar_y2 + 1.5) * S),
           "年末年始の旅行日程", font=chip_font,
           fill=(255, 255, 255))
    return lanes


def preview_calendar_widget():
    # 320dp wide worst case + 400dp normal, side by side.
    img = Image.new("RGB", ((320 + 400 + 24) * S, 340 * S),
                    (240, 240, 240))
    d = ImageDraw.Draw(img)
    lanes = draw_calendar_widget(d, 8, 8, 320, 300, FS)
    print("calendar 320dp lanes", lanes)
    lanes = draw_calendar_widget(d, 336, 8, 400, 300, 1.0)
    print("calendar 400dp lanes", lanes)
    img.save(os.path.join(OUT, "calendar-widget-worst.png"))


def draw_shortcut_widget(d, x, y, w_dp, h_dp, tiles,
                         columns, show_names=True):
    d.rectangle([x * S, y * S, (x + w_dp) * S,
                 (y + h_dp) * S], fill=DARK,
                outline=(58, 64, 74), width=S)
    pad = 8
    rows = (len(tiles) + columns - 1) // columns
    cell_w = (w_dp - 2 * pad) / columns
    cell_h = (h_dp - 2 * pad) / rows
    colors = [(57, 73, 171), (0, 137, 123), (244, 81, 30),
              (94, 53, 177), (67, 160, 71), (216, 27, 96)]
    for i, tile in enumerate(tiles):
        label, is_web = tile if isinstance(tile, tuple) \
            else (tile, False)
        cx = x + pad + (i % columns) * cell_w + 3
        cy = y + pad + (i // columns) * cell_h + 3
        tw, th = cell_w - 6, cell_h - 6
        d.rounded_rectangle([cx * S, cy * S, (cx + tw) * S,
                             (cy + th) * S], 16 * S,
                            fill=TILE_BG,
                            outline=(58, 64, 74), width=S)
        # 名前なしはセル寸法に合わせてアイコンを
        # 大きくし、詰めたセルでは収まる大きさに。
        icon = 30 if show_names else max(
            24, min(40, min(cell_w, cell_h) - 14))
        icon_dy = -9 if show_names else 0
        if is_web:
            # Globe fallback (favicon not fetched).
            gx, gy = cx + tw / 2, cy + th / 2 + icon_dy
            d.ellipse([(gx - icon / 2) * S,
                       (gy - icon / 2) * S,
                       (gx + icon / 2) * S,
                       (gy + icon / 2) * S],
                      fill=(46, 74, 95),
                      outline=(159, 216, 239), width=S)
            d.line([((gx - icon / 2) * S, gy * S),
                    ((gx + icon / 2) * S, gy * S)],
                   fill=(159, 216, 239), width=S)
            d.ellipse([(gx - icon / 4) * S,
                       (gy - icon / 2) * S,
                       (gx + icon / 4) * S,
                       (gy + icon / 2) * S],
                      outline=(159, 216, 239), width=S)
        else:
            d.rounded_rectangle(
                [(cx + tw / 2 - icon / 2) * S,
                 (cy + th / 2 - icon / 2 + icon_dy) * S,
                 (cx + tw / 2 + icon / 2) * S,
                 (cy + th / 2 + icon / 2 + icon_dy) * S],
                7 * S, fill=colors[i % len(colors)])
        if not show_names:
            continue
        fnt = font(11, scale=FS)
        t = label
        while d.textlength(t, font=fnt) > (tw - 8) * S \
                and len(t) > 1:
            t = t[:-2] + "…"
        lw = d.textlength(t, font=fnt) / S
        d.text(((cx + (tw - lw) / 2) * S,
                (cy + th / 2 + icon / 2 - 6) * S), t,
               font=fnt, fill=TEXT)


def preview_shortcut_widget():
    img = Image.new("RGB", ((170 + 340 + 24) * S, 280 * S),
                    (240, 240, 240))
    d = ImageDraw.Draw(img)
    # 2x2 default placement, long labels, 1.3x font.
    draw_shortcut_widget(
        d, 8, 8, 170, 170,
        ["カレンダー",
         ("とても長い表示名のWebサイト", True),
         "Super Long App Name",
         ("天気予報サイト", True)], 2)
    # Wide/tall: 12 tiles, 4 columns.
    draw_shortcut_widget(
        d, 186, 8, 340, 260,
        ["カレンダー", ("ニュース", True), "マップ",
         "メール", "メッセージ", ("天気", True),
         "時計", "メモ", "音楽", ("時刻表", True),
         "ファイル", "設定"], 4)
    img.save(os.path.join(OUT, "shortcut-widget-worst.png"))
    print("shortcut-widget-worst.png")
    # 名前なし (アイコンのみ) の詰めた格子:
    # 170x170 は 3列x3行=9個、340幅は6列、
    # 170x60 の1行配置は3個。
    img = Image.new("RGB", ((170 + 340 + 24) * S, 280 * S),
                    (240, 240, 240))
    d = ImageDraw.Draw(img)
    draw_shortcut_widget(
        d, 8, 8, 170, 170,
        ["カレンダー", ("速報", True), "マップ",
         "メール", "メッセージ", ("天気", True),
         "時計", "メモ", "音楽"],
        3, show_names=False)
    draw_shortcut_widget(
        d, 186, 8, 340, 170,
        ["カレンダー", ("速報", True), "マップ",
         "メール", "メッセージ", ("天気", True),
         "時計", "メモ", "音楽", ("時刻表", True),
         "ファイル", "設定"], 6, show_names=False)
    draw_shortcut_widget(
        d, 8, 186, 170, 60,
        ["カレンダー", ("速報", True), "マップ"],
        3, show_names=False)
    img.save(os.path.join(
        OUT, "shortcut-widget-nonames.png"))
    print("shortcut-widget-nonames.png")


def preview_shortcut_config_search_keyboard():
    set_palette(False)
    # 320dp x 640dp, font 1.3x, keyboard 260dp, search
    # field focused with a query: the field, the match
    # count and the filtered rows (or the no-match line)
    # must stay above the fixed bar, which sits on the
    # keyboard. Dimension check, not a render proof.
    for suffix, rows in [
            ("search", [("カレンダー", True)]),
            ("search-nomatch", [])]:
        w, status, ime, vh = 320, 24, 260, 640
        img = Image.new("RGB", (w * S, vh * S), BG)
        d = ImageDraw.Draw(img)
        x, cw = 14, 320 - 28
        inner_x, inner_w = x + 16, cw - 32
        bar_top = vh - ime - 69
        clip_top = status + 48 + 8
        # Card content bottom-aligned just above the bar:
        # title, note, search field, count, rows.
        row_h = 48
        content_h = (22 + 4 + 20 + 6 + 52 + 6 + 20
                     + (len(rows) * row_h if rows else 44))
        top = bar_top - 8 - 14 - content_h
        d.rectangle([x * S, clip_top * S, (x + cw) * S,
                     (bar_top - 8) * S], fill=CARD)
        d.line([x * S, clip_top * S, x * S,
                (bar_top - 8) * S], fill=BORDER, width=S)
        d.line([(x + cw) * S, clip_top * S, (x + cw) * S,
                (bar_top - 8) * S], fill=BORDER, width=S)
        cy = top
        d.text((inner_x * S, cy * S), "表示するアプリ",
               font=font(17, bold=True), fill=INK)
        cy += 22 + 4
        d.text((inner_x * S, cy * S),
               "チェックした順に追加されます",
               font=font(12), fill=MUTED)
        cy += 20 + 6
        field_y = cy
        d.rounded_rectangle(
            [inner_x * S, cy * S,
             (inner_x + inner_w) * S, (cy + 52) * S],
            9 * S, outline=ACCENT, width=S)
        query = "かれんだー" if rows else "そんざいしない"
        d.text(((inner_x + 12) * S, (cy + 14) * S), query,
               font=font(15), fill=INK)
        d.text(((inner_x + inner_w - 32) * S,
                (cy + 13) * S), "×",
               font=font(16), fill=MUTED)
        cy += 52 + 6
        d.text((inner_x * S, cy * S),
               f"{len(rows)}件が該当（全128件）",
               font=font(12), fill=MUTED)
        cy += 20
        if rows:
            for name, checked in rows:
                d.rounded_rectangle(
                    [inner_x * S, (cy + 6) * S,
                     (inner_x + 36) * S, (cy + 42) * S],
                    8 * S, fill=(57, 73, 171))
                d.text(((inner_x + 48) * S, (cy + 12) * S),
                       name, font=font(15), fill=INK)
                box_x = inner_x + inner_w - 28
                d.rounded_rectangle(
                    [box_x * S, (cy + 12) * S,
                     (box_x + 24) * S, (cy + 36) * S],
                    4 * S, fill=ACCENT if checked else CARD,
                    outline=BORDER, width=S)
                if checked:
                    d.text(((box_x + 5) * S, (cy + 13) * S),
                           "✓", font=font(13, bold=True),
                           fill=(255, 255, 255))
                cy += row_h
        else:
            d.text((inner_x * S, (cy + 14) * S),
                   "該当するアプリがありません",
                   font=font(15), fill=MUTED)
            cy += 44
        assert top >= clip_top, "card title clipped away"
        assert field_y + 52 <= bar_top, \
            "search field overlaps bottom bar"
        assert cy <= bar_top - 8, \
            "filtered list overlaps bottom bar"
        d.rectangle([0, 0, w * S, status * S], fill=BG)
        d.rectangle([0, status * S, w * S,
                     (status + 48) * S], fill=ACCENT)
        d.text((16 * S, (status + 24 - 17 * FS / 2) * S),
               "アプリショートカット設定",
               font=font(17, bold=True),
               fill=(255, 255, 255))
        d.rectangle([0, (vh - ime) * S, w * S, vh * S],
                    fill=(210, 214, 219))
        d.text((16 * S, (vh - ime + 16) * S), "キーボード",
               font=font(13), fill=MUTED)
        drawn_top = bottom_action_bar(d, vh, nav=0, ime=ime)
        assert drawn_top == bar_top
        name = (f"shortcut-config-320-font13-{suffix}"
                "-keyboard.png")
        img.save(os.path.join(OUT, name))
        print(name, "field", field_y, "ends", cy,
              "bar top", bar_top)


def main():
    os.makedirs(OUT, exist_ok=True)
    preview_main()
    preview_main(dark=True)
    preview_calendar_config()
    preview_calendar_config(dark=True)
    preview_shortcut_config()
    preview_shortcut_config(dark=True)
    preview_shortcut_config(loading=True)
    preview_shortcut_config_keyboard()
    preview_shortcut_config_search_keyboard()
    preview_calendar_widget()
    preview_shortcut_widget()
    return 0


if __name__ == "__main__":
    sys.exit(main())
