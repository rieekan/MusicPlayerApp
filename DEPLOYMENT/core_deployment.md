# Core Deployment

## Build

```powershell
cd "D:\DEV\repos\MusicPlayerApp"
.\gradlew.bat assembleDebug
```

Output APK: `app/build/outputs/apk/debug/app-debug.apk`

## Deploy to Device

ADB is not on PATH — use the full SDK path:

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
& $adb install -r "D:\DEV\repos\MusicPlayerApp\app\build\outputs\apk\debug\app-debug.apk"
```

The `-r` flag replaces the existing install without wiping app data.

## Check Device Connection

```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" devices
```

If the device shows `unauthorized`, unlock the phone and tap **Allow** on the USB debugging prompt.

## ADB Shell File Operations

Paths with spaces or special characters must be single-quoted inside the shell command:

```powershell
& $adb shell "mv '/sdcard/Download/File With Spaces.webm' /sdcard/MusicPlayerApp/"
```

## Media Folder on Device

`/storage/emulated/0/MusicPlayerApp/`

The app scans only this folder. Add or remove files here to control the playlist.
