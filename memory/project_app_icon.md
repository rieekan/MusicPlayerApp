---
name: project_app_icon
description: "MusicPlayerApp's launcher icon (black tenor/C-clef on white) and how to regenerate it entirely from files already in this repo"
metadata:
  type: project
---

## What it is

App icon: a black (`0x000000`) tenor/C-clef symbol on a white (`0xFFFFFF`) background. Requested 2026-08-08. Same visual treatment (legacy + adaptive icon variants, all densities) as the sibling app [[MusicPlayerApp versioning]] pattern references — see `Personal-Tracker-App`'s equivalent "PT" text-logo icon for the analogous setup in that repo.

## Regenerating it

Everything needed lives in `TOOLING/icon/` — no internet access required:
- `generate_icon.py` — run `python TOOLING/icon/generate_icon.py` from repo root (needs `pip install -r TOOLING/icon/requirements.txt`, i.e. just Pillow). Overwrites `app/src/main/res/mipmap-*/ic_launcher*.png` directly.
- `Bravura.otf` — the font supplying the actual clef glyph.
- `Bravura-OFL.txt` — Bravura's SIL Open Font License text (required to accompany redistribution of the font file).

This was verified reproducible: deleting all `ic_launcher*.png` files and re-running the script produces byte-identical output to what's committed.

## Why Bravura, not a plain Unicode glyph

The generic Unicode codepoint for a C-clef, `U+1D11C` (MUSICAL SYMBOL C CLEF), turned out to be an **unimplemented placeholder** — it renders as a literal checkerboard-of-boxes outline — in every font checked on the dev machine, including Windows' Segoe UI Symbol *and* Google's own dedicated Noto Music font (confirmed by inspecting the `glyf` table directly with fontTools, not just visually). G-clef and F-clef render correctly in Noto Music; only the C-clef codepoint is broken.

Fix: Bravura (Steinberg's SMuFL reference font, the one Dorico/MuseScore use) has a correct, professionally engraved C-clef glyph, addressed via SMuFL's private-use-area codepoint `U+E05C` ("cClef") rather than the broken Unicode Plane-1 codepoint. If a future icon needs another musical symbol, check Bravura's SMuFL glyph names first rather than assuming the "obvious" Unicode musical-symbols-block codepoint actually has a real glyph anywhere.

## Icon layout convention (mirrors Personal-Tracker-App)

- Legacy (API < 26): flat PNG, opaque white background, glyph at ~62% of canvas, at `mdpi/hdpi/xhdpi/xxhdpi/xxxhdpi` = `48/72/96/144/192`px. `ic_launcher.png` and `ic_launcher_round.png` are identical images.
- Adaptive (API 26+): `mipmap-anydpi-v26/ic_launcher.xml` + `ic_launcher_round.xml` reference `<background android:drawable="@android:color/white"/>` (no file needed) and `<foreground android:drawable="@mipmap/ic_launcher_foreground"/>`, a transparent-background PNG at the 108dp-based sizes (`108/162/216/324/432`px) with the glyph kept to ~42% of canvas so it isn't clipped by circle/squircle masks.
- The old Android-Studio-template `ic_launcher_background.xml` / `ic_launcher_foreground.xml` vector drawables and the `.webp` legacy icons were deleted — fully superseded.
