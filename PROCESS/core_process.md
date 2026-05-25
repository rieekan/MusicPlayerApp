# Core Process

## Development Loop

1. Edit code in `app/src/main/`
2. Bump `version.properties` (patch/minor/major + always bump build)
3. Build: `.\gradlew.bat assembleDebug`
4. Deploy: `adb install -r <apk>` to physical device
5. Test on device — no emulator used

## Tools

- **IDE:** Android Studio
- **Build:** Gradle 7.5 via `.\gradlew.bat` (PowerShell only — Bash cannot resolve the wrapper on Windows)
- **Deployment:** ADB over USB to a physical Android device
- **Version control:** Git

## Running Tests

```powershell
# Unit tests (local JVM)
.\gradlew.bat test

# Single test class
.\gradlew.bat test --tests "com.example.musicapp.ExampleUnitTest"

# Instrumented tests (requires connected device)
.\gradlew.bat connectedAndroidTest
```

## Project Folder Conventions

| Folder | Purpose |
|---|---|
| `ASSETS/` | Source images and media at original resolution |
| `DEPLOYMENT/` | Build and deployment procedures |
| `PROCESS/` | Development workflow and conventions |
| `SPEC/` | Feature specifications and requirements |

## Versioning

Format: `MAJOR.MINOR.PATCH (build)` — displayed in the app action bar title.
Single source of truth: `version.properties` at repo root. `app/build.gradle` reads it.

| Change type | Bump |
|---|---|
| Bug fix / UI tweak | patch |
| New user-facing feature | minor (reset patch to 0) |
| Major redesign / overhaul | major (reset minor + patch to 0) |
| Every build + deploy | build (always, no exceptions) |

## Android SDK

Local SDK path: `C:\Users\bryan\AppData\Local\Android\Sdk`
Configured in `local.properties` (not committed).

---

## Android-Specific Lessons Learned

### 1 — Never use `<Button>` for icon controls

Under `Theme.MaterialComponents`, `<Button>` inflates as `MaterialButton` which hijacks the background with its own `MaterialShapeDrawable` tinted by `colorPrimary`. No amount of `android:background`, `android:tint`, `android:backgroundTint`, or programmatic `setBackgroundTintList()` will reliably override it.

**Rule:** Use `<ImageButton>` for any tap target that is purely an icon with no text label. Set the icon via `android:src`, tint via `android:tint` on the vector drawable, and set `android:background="@android:color/transparent"`.

**Corollary:** When swapping icons at runtime (e.g., play/pause toggle), use `setImageResource()` — not `setBackgroundResource()`.

### 2 — Never use `android:background` on a ViewGroup to display a photo

`android:background` on a `View` or `ViewGroup` always stretches the drawable to fill the bounds with no aspect ratio control. For any background image that needs proper scaling:

- Wrap content in a `FrameLayout`
- Place an `ImageView` as the first (bottom) child with the desired `scaleType`
- Common values: `fitStart` (fill width, anchor top, preserve ratio), `centerCrop` (fill bounds, crop excess, centered)
- Set the `FrameLayout`'s `android:background` to a fallback color (e.g., `@color/black`) for areas not covered by the image

### 3 — Use `LinearLayout gravity="center"` for inline label groups

In a `RelativeLayout`, combining `layout_centerInParent="true"` with `layout_marginStart` on the first element of a chain shifts the anchor point off-center, making the entire group drift right. The sibling labels (`toRightOf`) compound the drift.

**Rule:** For a group of inline labels that should be centered as a unit (e.g., `00:00:00 / 00:00:00`), use a horizontal `LinearLayout` with `android:gravity="center"`. The group centers naturally with no anchor math.

### 4 — Use FrameLayout layers for independently positioned elements

When different UI elements need to be positioned independently (e.g., a title that sits at exactly 2/3 screen height while controls sit in the lower-middle), stacking multiple full-screen `LinearLayout` children inside a `FrameLayout` is cleaner than fighting a single layout's constraint system.

Each layer uses weighted `Space` views to position its content. Layers are visually stacked (later children draw on top).

### 5 — Stop background threads before releasing MediaPlayer in onDestroy()

A `Thread` in a sleep loop and a `Handler` posting delayed runnables both hold references to `MediaPlayer`. Releasing the player first and then nulling it causes a `NullPointerException` on the next loop tick — an uncaught exception on a background thread kills the process.

**Correct teardown order in `onDestroy()`:**
1. `thread.interrupt()` — wakes the sleeping thread; catch `InterruptedException` with `return` (not just `printStackTrace`)
2. `handler.removeCallbacksAndMessages(null)` — cancels all pending runnables
3. `audioManager.abandonAudioFocus(...)` — release audio focus
4. `mediaPlayer.stop()` / `mediaPlayer.release()` / `mediaPlayer = null`
