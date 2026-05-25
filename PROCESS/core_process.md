# Core Process

## Development Loop

1. Edit code in `app/src/main/`
2. Build: `.\gradlew.bat assembleDebug`
3. Deploy: `adb install -r <apk>` to physical device
4. Test on device — no emulator used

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
| `DEPLOYMENT/` | Build and deployment procedures |
| `PROCESS/` | Development workflow and conventions |
| `SPEC/` | Feature specifications and requirements |

## Android SDK

Local SDK path: `C:\Users\bryan\AppData\Local\Android\Sdk`  
Configured in `local.properties` (not committed).
