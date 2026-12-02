<#
.SYNOPSIS
  Pair with / connect to the Galaxy Watch over wireless ADB and (optionally) install an APK.

.EXAMPLE
  # First time: on the watch, Developer options > Wireless debugging > "Pair new device"
  .\tools\watch-adb.ps1 -Pair 192.168.1.50:41234 -Code 123456
  # Every time (the port on the Wireless debugging main screen, not the pairing one):
  .\tools\watch-adb.ps1 -Connect 192.168.1.50:37123 -Apk app\build\outputs\apk\debug\app-debug.apk
#>
param(
    [string]$Pair,
    [string]$Code,
    [string]$Connect,
    [string]$Apk,
    [switch]$Launch
)

$adb = Join-Path $env:LOCALAPPDATA "Android\Sdk\platform-tools\adb.exe"
if (-not (Test-Path $adb)) { $adb = "adb" }

if ($Pair) {
    if (-not $Code) { throw "-Pair needs -Code (the 6-digit code shown on the watch)" }
    & $adb pair $Pair $Code
}
if ($Connect) {
    & $adb connect $Connect
}

& $adb devices -l

if ($Apk) {
    if (-not (Test-Path $Apk)) { throw "APK not found: $Apk" }
    & $adb install -r $Apk
}
if ($Launch) {
    & $adb shell am start -n com.stastyle.chatgptwatch/.StartActivity
}
