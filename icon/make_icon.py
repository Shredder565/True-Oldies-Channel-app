#!/usr/bin/env python3
"""Draws the app icon (the radio face from ui.html, simplified) and builds:

    icon/icon.png               256 px preview
    icon/icon.ico               16..256 px Windows icon
    rsrc_windows_amd64.syso     the icon as a Windows resource; `go build`
                                links it into the exe automatically

Run from the repository root:  python3 icon/make_icon.py   (needs Pillow)
"""
import io
import math
import os
import random
import struct

from PIL import Image, ImageDraw, ImageFilter

SIZES = [16, 20, 24, 32, 40, 48, 64, 128, 256]
HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.dirname(HERE)

GOLD = (214, 170, 84)
GOLD_HI = (244, 214, 140)
GOLD_LO = (150, 108, 44)
CREAM = (240, 226, 190)
RED = (228, 52, 44)


def vgrad(size, top, bottom):
    """Vertical gradient image."""
    w, h = size
    col = Image.new("RGBA", (1, h))
    for y in range(h):
        t = y / max(1, h - 1)
        col.putpixel((0, y), tuple(round(a + (b - a) * t) for a, b in zip(top, bottom)) + (255,))
    return col.resize((w, h))


def paste_rounded(img, box, radius, fill_img):
    x0, y0, x1, y1 = box
    mask = Image.new("L", (x1 - x0, y1 - y0), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, x1 - x0 - 1, y1 - y0 - 1), radius, fill=255)
    img.paste(fill_img, (x0, y0), mask)


def draw_radio(px):
    """Render the icon at px by px. Small sizes drop the fine detail."""
    S = 1024
    small = px <= 24
    medium = 24 < px <= 48
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)

    # ---- cabinet -----------------------------------------------------------
    bx0, by0, bx1, by1 = 24, 132, 1000, 876
    d.rounded_rectangle((120, by1 - 30, 240, by1 + 26), 16, fill=(30, 18, 10))  # feet
    d.rounded_rectangle((784, by1 - 30, 904, by1 + 26), 16, fill=(30, 18, 10))
    d.rounded_rectangle((bx0, by0, bx1, by1), 84, fill=(58, 28, 12))  # dark edge
    wood = vgrad((bx1 - bx0 - 20, by1 - by0 - 20), (176, 98, 50), (112, 56, 24))
    if not small:
        rnd = random.Random(7)
        grain = Image.new("RGBA", wood.size, (0, 0, 0, 0))
        wd = ImageDraw.Draw(grain)
        for _ in range(150):  # wood grain
            x = rnd.randrange(wood.width)
            y = rnd.randrange(wood.height)
            shade = rnd.choice([(84, 40, 16, 70), (196, 118, 64, 60)])
            wd.line((x, y, x + rnd.randint(-4, 4), y + rnd.randint(80, 320)), fill=shade, width=rnd.choice([2, 3, 4]))
        wood = Image.alpha_composite(wood, grain.filter(ImageFilter.GaussianBlur(1.5)))
    paste_rounded(img, (bx0 + 10, by0 + 10, bx1 - 10, by1 - 10), 76, wood)
    d.rounded_rectangle((bx0 + 10, by0 + 10, bx1 - 10, by1 - 10), 76, outline=(206, 130, 76), width=5)

    rim = 10 if not small else 20

    # ---- dial --------------------------------------------------------------
    dx0, dy0, dx1, dy1 = 84, 190, 940, 404
    d.rounded_rectangle((dx0 - 12, dy0 - 12, dx1 + 12, dy1 + 12), 34, fill=(50, 24, 10))
    paste_rounded(img, (dx0, dy0, dx1, dy1), 24, vgrad((dx1 - dx0, dy1 - dy0), (36, 28, 18), (60, 46, 26)))
    d.rounded_rectangle((dx0, dy0, dx1, dy1), 24, outline=GOLD, width=rim)
    sy = dy0 + 78 if not small else (dy0 + dy1) // 2
    sx0, sx1 = dx0 + 60, dx1 - 60
    if not small:
        d.line((sx0, sy, sx1, sy), fill=GOLD, width=8 if not medium else 14)
        ticks = 9 if medium else 17
        for i in range(ticks):
            x = sx0 + (sx1 - sx0) * i / (ticks - 1)
            long = i % 2 == 0 or medium
            h = 26 if long else 14
            d.line((x, sy - h, x, sy + h), fill=GOLD_HI if long else GOLD, width=8 if not medium else 14)
        # the "now playing" strip
        d.rounded_rectangle((sx0, dy0 + 128, sx1, dy1 - 22), 10, fill=(22, 17, 11), outline=(74, 58, 32), width=3)
    nx = sx0 + (sx1 - sx0) * 0.74  # tuning needle
    nw = 16 if not small else 44
    d.line((nx, dy0 + 22, nx, dy1 - 40 if not small else dy1 - 22), fill=RED, width=nw)
    if not small:
        d.ellipse((nx - 24, dy1 - 74, nx + 24, dy1 - 26), fill=(206, 40, 34))

    # ---- speaker grille ------------------------------------------------------
    gx0, gy0, gx1, gy1 = 84, 456, 672, 792
    d.rounded_rectangle((gx0 - 12, gy0 - 12, gx1 + 12, gy1 + 12), 34, fill=(50, 24, 10))
    cloth = vgrad((gx1 - gx0, gy1 - gy0), (72, 58, 44), (48, 38, 28))
    if not small and not medium:
        cd = ImageDraw.Draw(cloth)
        for k in range(-cloth.height, cloth.width, 22):  # diamond weave
            cd.line((k, 0, k + cloth.height, cloth.height), fill=(38, 30, 22, 255), width=3)
            cd.line((k + cloth.height, 0, k, cloth.height), fill=(38, 30, 22, 255), width=3)
    paste_rounded(img, (gx0, gy0, gx1, gy1), 24, cloth)
    d.rounded_rectangle((gx0, gy0, gx1, gy1), 24, outline=GOLD, width=rim)
    bars = 3 if small else 5
    bw = 26 if not small else 52
    for i in range(bars):
        x = gx0 + 56 + (gx1 - gx0 - 112) * i / (bars - 1)
        d.rounded_rectangle((x - bw / 2, gy0 + 36, x + bw / 2, gy1 - 36), bw / 2, fill=GOLD)
        if not small:
            d.line((x - bw / 5, gy0 + 52, x - bw / 5, gy1 - 52), fill=GOLD_HI, width=6)
            d.line((x + bw / 3, gy0 + 52, x + bw / 3, gy1 - 52), fill=GOLD_LO, width=5)
    if not small and not medium:  # brass nameplate
        px0, px1 = gx0 + 150, gx1 - 150
        paste_rounded(img, (px0, gy1 - 78, px1, gy1 - 30), 8, vgrad((px1 - px0, 48), GOLD_HI, GOLD))
        d.rounded_rectangle((px0, gy1 - 78, px1, gy1 - 30), 8, outline=GOLD_LO, width=3)
        for k in range(9):  # suggestion of engraved lettering
            x = px0 + 34 + k * (px1 - px0 - 68) / 8
            d.line((x - 8, gy1 - 54, x + 8, gy1 - 54), fill=(104, 72, 26), width=7)

    # ---- knobs ---------------------------------------------------------------
    for (cx, cy, r, ang) in ((832, 530, 82, -62), (832, 716, 92, -112)):
        if small:
            r += 14
        d.ellipse((cx - r - 12, cy - r - 4, cx + r + 12, cy + r + 20), fill=(60, 30, 14))  # shadow
        d.ellipse((cx - r, cy - r, cx + r, cy + r), fill=GOLD_LO)
        d.ellipse((cx - r + 8, cy - r + 8, cx + r - 8, cy + r - 8), fill=(30, 26, 24))
        if not small:
            d.ellipse((cx - r + 20, cy - r + 20, cx + r - 20, cy + r - 20), fill=(52, 46, 42))
            d.ellipse((cx - r + 30, cy - r + 26, cx + r - 22, cy + r - 18), fill=(38, 33, 30))
        a = math.radians(ang - 90)
        r0, r1 = (r * 0.2, r * 0.72)
        d.line((cx + r0 * math.cos(a), cy + r0 * math.sin(a), cx + r1 * math.cos(a), cy + r1 * math.sin(a)),
               fill=CREAM, width=16 if not small else 30)

    return img.resize((px, px), Image.LANCZOS)


# --- .ico -------------------------------------------------------------------

def dib(img):
    """32-bit BMP icon image (XOR bitmap + AND mask), as stored in .ico files."""
    w, h = img.size
    px = img.load()
    xor = bytearray()
    and_ = bytearray()
    row_pad = (-((w + 7) // 8)) % 4
    for y in range(h - 1, -1, -1):
        bits = 0
        row = bytearray()
        for x in range(w):
            r, g, b, a = px[x, y]
            xor += bytes((b, g, r, a))
            bits = (bits << 1) | (1 if a == 0 else 0)
            if x % 8 == 7:
                row.append(bits)
                bits = 0
        if w % 8:
            row.append(bits << (8 - w % 8))
        and_ += row + b"\0" * row_pad
    head = struct.pack("<IiiHHIIiiII", 40, w, h * 2, 1, 32, 0, len(xor) + len(and_), 0, 0, 0, 0)
    return head + bytes(xor) + bytes(and_)


def png(img):
    b = io.BytesIO()
    img.save(b, "PNG", optimize=True)
    return b.getvalue()


def ico_bytes(images):
    out = struct.pack("<HHH", 0, 1, len(images))
    offset = 6 + 16 * len(images)
    for img, data in images:
        s = img.width % 256
        out += struct.pack("<BBBBHHII", s, s, 0, 0, 1, 32, len(data), offset)
        offset += len(data)
    return out + b"".join(data for _, data in images)


# --- .syso (COFF object holding a .rsrc section) ----------------------------

RT_ICON, RT_GROUP_ICON, LANG_EN_US = 3, 14, 0x0409
GROUP_ID = 1  # main.go passes this as WindowOptions.IconId


def syso_bytes(images):
    group = struct.pack("<HHH", 0, 1, len(images))
    for n, (img, data) in enumerate(images):
        s = img.width % 256
        group += struct.pack("<BBBBHHIH", s, s, 0, 0, 1, 32, len(data), n + 1)

    # type -> [(resource id, data)]
    tree = [(RT_ICON, [(n + 1, data) for n, (_, data) in enumerate(images)]),
            (RT_GROUP_ICON, [(GROUP_ID, group)])]
    leaves = [(rid, data) for _, items in tree for rid, data in items]

    def dir_size(n):
        return 16 + 8 * n

    # layout: root dir, one dir per type, one language dir per resource,
    # then the data entries, then the data itself.
    type_dir_off, off = [], dir_size(len(tree))
    for _, items in tree:
        type_dir_off.append(off)
        off += dir_size(len(items))
    lang_dir_off = []
    for _ in leaves:
        lang_dir_off.append(off)
        off += dir_size(1)
    entry_off = [off + 16 * i for i in range(len(leaves))]
    off += 16 * len(leaves)
    data_off = []
    for _, data in leaves:
        data_off.append(off)
        off += (len(data) + 7) & ~7
    total = off

    def directory(ids_and_offsets, subdir):
        b = struct.pack("<IIHHHH", 0, 0, 0, 0, 0, len(ids_and_offsets))
        for rid, o in ids_and_offsets:
            b += struct.pack("<II", rid, o | (0x80000000 if subdir else 0))
        return b

    sec = directory([(t, type_dir_off[i]) for i, (t, _) in enumerate(tree)], True)
    leaf = 0
    for _, items in tree:
        sec += directory([(rid, lang_dir_off[leaf + k]) for k, (rid, _) in enumerate(items)], True)
        leaf += len(items)
    for i in range(len(leaves)):
        sec += directory([(LANG_EN_US, entry_off[i])], False)
    relocs = b""
    for i, (_, data) in enumerate(leaves):
        # The data RVA is section-relative here; the linker rebases it.
        sec += struct.pack("<IIII", data_off[i], len(data), 0, 0)
        relocs += struct.pack("<IIH", entry_off[i], 0, 3)  # IMAGE_REL_AMD64_ADDR32NB
    for _, data in leaves:
        sec += data + b"\0" * ((-len(data)) % 8)
    assert len(sec) == total

    sec_ptr = 20 + 40
    rel_ptr = sec_ptr + len(sec)
    sym_ptr = rel_ptr + len(relocs)
    header = struct.pack("<HHIIIHH", 0x8664, 1, 0, sym_ptr, 1, 0, 0)
    section = struct.pack("<8sIIIIIIHHI", b".rsrc", 0, 0, len(sec), sec_ptr, rel_ptr, 0,
                          len(leaves), 0, 0x40000040)  # initialized data, readable
    symbol = struct.pack("<8sIhHBB", b".rsrc", 0, 1, 0, 3, 0)  # static section symbol
    return header + section + sec + relocs + symbol + struct.pack("<I", 4)


def main():
    rendered = [draw_radio(s) for s in SIZES]
    images = [(im, png(im) if im.width >= 256 else dib(im)) for im in rendered]
    rendered[-1].save(os.path.join(HERE, "icon.png"), optimize=True)
    with open(os.path.join(HERE, "icon.ico"), "wb") as f:
        f.write(ico_bytes(images))
    with open(os.path.join(ROOT, "rsrc_windows_amd64.syso"), "wb") as f:
        f.write(syso_bytes(images))
    print("wrote icon/icon.png, icon/icon.ico, rsrc_windows_amd64.syso")


if __name__ == "__main__":
    main()
