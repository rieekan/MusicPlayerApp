"""
Regenerates the MusicPlayerApp launcher icon from scratch: a black (0x000000)
tenor/C-clef symbol on a white (0xFFFFFF) background.

Requirements:
    pip install Pillow

Usage (from anywhere):
    python TOOLING/icon/generate_icon.py

Writes directly into app/src/main/res/mipmap-*/, overwriting the existing
icon files. Re-run this any time the icon needs to be regenerated (e.g. after
a Pillow/font update) — it is fully reproducible from the two files in this
directory (generate_icon.py + Bravura.otf), no network access required.

Why Bravura and not a plain Unicode glyph: the generic Unicode "MUSICAL
SYMBOL C CLEF" codepoint (U+1D11C) renders as an unimplemented placeholder
(a literal checkerboard-of-boxes outline) in every font checked on the dev
machine, including Windows' Segoe UI Symbol and even Google's own Noto Music
font. Bravura (Steinberg's SMuFL reference font, used by Dorico/MuseScore)
has a correct, professionally engraved C-clef glyph, addressed via SMuFL's
private-use-area codepoint U+E05C ("cClef") rather than the broken Unicode
Plane-1 codepoint. See Bravura-OFL.txt for its license (SIL OFL 1.1 — free
to use/redistribute, must keep attribution + license text alongside it,
which this directory does).
"""

import os
from PIL import Image, ImageDraw, ImageFont

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))
REPO_ROOT = os.path.abspath(os.path.join(SCRIPT_DIR, "..", ".."))
FONT_PATH = os.path.join(SCRIPT_DIR, "Bravura.otf")
RES_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "res")

GLYPH = chr(0xE05C)  # SMuFL "cClef" glyph in Bravura
BLACK = (0, 0, 0, 255)
WHITE_OPAQUE = (255, 255, 255, 255)
TRANSPARENT = (0, 0, 0, 0)

# Legacy launcher icons (pre-Android-8 / API < 26): flat image, opaque white
# background, glyph filling most of the canvas.
LEGACY_SIZES_PX = {"mdpi": 48, "hdpi": 72, "xhdpi": 96, "xxhdpi": 144, "xxxhdpi": 192}
LEGACY_BOX_FRACTION = 0.62

# Adaptive icon foreground layer (API 26+, 108dp canvas): glyph kept within
# the inner "safe zone" so circle/squircle/rounded-square launcher masks
# don't clip it. Background layer is a plain white color, no image needed.
ADAPTIVE_SIZES_PX = {"mdpi": 108, "hdpi": 162, "xhdpi": 216, "xxhdpi": 324, "xxxhdpi": 432}
ADAPTIVE_BOX_FRACTION = 0.42


def fitted_font(box_w, box_h):
    """Largest font size whose glyph bbox fits within box_w x box_h."""
    size = 8
    best = ImageFont.truetype(FONT_PATH, size)
    while True:
        candidate = ImageFont.truetype(FONT_PATH, size + 1)
        bbox = candidate.getbbox(GLYPH)
        w, h = bbox[2] - bbox[0], bbox[3] - bbox[1]
        if w > box_w or h > box_h:
            break
        best = candidate
        size += 1
    return best


def render(canvas_px, box_fraction, bg_color, out_path):
    img = Image.new("RGBA", (canvas_px, canvas_px), bg_color)
    draw = ImageDraw.Draw(img)
    box = int(canvas_px * box_fraction)
    font = fitted_font(box, box)
    draw.text((canvas_px / 2, canvas_px / 2), GLYPH, font=font, fill=BLACK, anchor="mm")
    os.makedirs(os.path.dirname(out_path), exist_ok=True)
    img.save(out_path, "PNG")
    print("wrote", os.path.relpath(out_path, REPO_ROOT), f"{canvas_px}px")


def main():
    for density, px in LEGACY_SIZES_PX.items():
        for name in ("ic_launcher.png", "ic_launcher_round.png"):
            render(px, LEGACY_BOX_FRACTION, WHITE_OPAQUE, os.path.join(RES_DIR, f"mipmap-{density}", name))

    for density, px in ADAPTIVE_SIZES_PX.items():
        render(px, ADAPTIVE_BOX_FRACTION, TRANSPARENT,
               os.path.join(RES_DIR, f"mipmap-{density}", "ic_launcher_foreground.png"))

    print("done. Adaptive icon background is @android:color/white "
          "(see mipmap-anydpi-v26/ic_launcher.xml) — no file needed for it.")


if __name__ == "__main__":
    main()
