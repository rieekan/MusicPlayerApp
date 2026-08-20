# Core UI Spec

## Color Palette

Defined in `app/src/main/res/values/colors.xml`:

| Name | Hex | Used for |
|---|---|---|
| `electric_blue` | `#0BAAFF` | (reserved — was version label overlay, now unused) |
| `dark_feldgrau` | `#3A4A3E` | Media control icon tint |
| `medium_feldgrau` | `#6D7D70` | Time elapsed / duration text |
| `black` | `#000000` | Song list background; player fallback background |
| `white` | `#FFFFFF` | Song title text |

## TrackSelectionActivity — Track List Screen

Reached by tapping an album on the Album Grid screen (`MainActivity2`, the current launcher).
`list_item.xml` is shared with the legacy `MainActivity` (flat list, no longer wired to the
launcher — kept as a rollback copy), so changes here affect both.

- Action bar title: album name; subtitle: artist name
- Background: black
- ListView: transparent divider, `4dp` divider height, `8dp` padding
- List item (`list_item.xml`): CardView, `4dp` margin-top, `4dp` internal padding, `32×32dp`
  track icon (`@mipmap/ic_launcher`, the app's C-clef logo — white background, black glyph),
  `32dp` tall song name TextView with marquee scroll
- Row and icon background: `@drawable/list_bg`, solid black, **no border** — it had a `1dp`
  red (`#FF362E`) stroke around both the row and the icon until 2026-08-20; removed, solid black only now

## PlayerActivity — Now Playing Screen

### Layout Architecture: 3-Layer FrameLayout

```
FrameLayout (black background fallback)
 ├── Layer 1: ImageView — background photo
 │     scaleType="fitStart" — fills width, top-anchored, aspect ratio preserved
 │     src: @drawable/player_bg  (ASSETS/705939135_...n.jpg)
 │
 ├── Layer 2: LinearLayout — controls (weightSum=10)
 │     ├── Space          weight=5  (empty — upper half)
 │     ├── LinearLayout   weight=3  (controls band, gravity=center)
 │     │     ├── SeekBar            (250dp wide, marginBottom=16dp)
 │     │     ├── LinearLayout       (time display, gravity=center, marginBottom=16dp)
 │     │     │     └── [txtsstart] "  /  " [txtsstop]  — 18sp, medium_feldgrau
 │     │     └── RelativeLayout     (media buttons, 90dp tall)
 │     │           └── [btnfr] [btnprev] [btnplay] [btnnext] [btnff]
 │     └── Space          weight=2  (bottom buffer — keeps controls away from nav bar)
 │
 └── Layer 3: LinearLayout — song title overlay (weightSum=3)
       ├── Space    weight=2  (pushes title to 2/3 screen height)
       └── TextView txtsn — 22sp, white, italic, centered, paddingBottom=12dp
```

### Media Controls

All five controls are `ImageButton` (NOT `Button`). This is intentional and critical.

**Why `ImageButton` not `Button`:**
Under `Theme.MaterialComponents`, `<Button>` inflates as `MaterialButton` which replaces the background with its own `MaterialShapeDrawable` tinted by `colorPrimary`. This overrides any `android:background`, `android:tint`, or `android:backgroundTint` set on the drawable or the view. `ImageButton` does not have this behavior — it renders `android:src` directly and respects `android:tint` on the vector drawable.

| Button | Drawable src | Icon tint |
|---|---|---|
| `btnplay` | `@drawable/pause` (default) / `@drawable/play` | `dark_feldgrau` via vector `android:tint` |
| `btnnext` | `@drawable/next` | `dark_feldgrau` |
| `btnprev` | `@drawable/previous` | `dark_feldgrau` |
| `btnff` | `@drawable/fastforward` | `dark_feldgrau` |
| `btnfr` | `@drawable/rewind` | `dark_feldgrau` |

All use `android:background="@android:color/transparent"`.

Play/pause icon swap at runtime uses `btnplay.setImageResource(R.drawable.play/pause)` — `setBackgroundResource()` is wrong for `ImageButton`.

### Time Display Format

`HH:MM:SS / HH:MM:SS` — implemented in `PlayerActivity.createTime(int durationMs)`.
Important for files with durations > 1 hour (e.g., 10-hour rain/thunder tracks in the playlist).

## Assets

`ASSETS/` folder at repo root holds source images in original resolution.
Production copies are placed in `app/src/main/res/drawable/` (may be compressed by aapt).

Current background: `ASSETS/705939135_10240918566078976_3335838586631845344_n.jpg`
(desert yucca with lightning storm — photo credit: Tim McKenna)
