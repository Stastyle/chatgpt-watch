# ChatGPT Watch (`ChatGPT מהשעון`)

<img src="docs/logo.png" width="96" align="right" alt="app icon">

A tiny Wear OS app for Stas's **Galaxy Watch Ultra**: one press on the watch starts the real
ChatGPT app on the paired Galaxy Z Fold, with the watch as microphone and speaker.

The watch does one thing: it posts to a [Touchless](https://github.com/Stastyle) webhook on the
phone. Everything after that (Bluetooth audio link to the watch, pressing the Assist key that
ChatGPT is bound to) is a Touchless automation on the phone.

```
Home double-press ─▶ ChatGPT Watch ─▶ HTTPS POST {"action":"start"} ─▶ Touchless webhook (phone)
                                                                          └─▶ BT audio to watch + Assist key ─▶ ChatGPT
```

| | |
|---|---|
| Package | `com.stastyle.chatgptwatch` |
| Target | Wear OS 5/6 (API 34/35), minSdk 30, standalone (no companion app) |
| Stack | Kotlin, Compose for Wear OS, OkHttp |
| UI | Hebrew only, forced RTL (no English resources: the watch runs en-GB and must still show Hebrew) |
| Version | see `version.properties` and [RELEASE_NOTES.md](RELEASE_NOTES.md) |

## What it does

1. **Open** (launcher entry "ChatGPT מהשעון", meant for the Home double-press): a short haptic
   click, the screen says "מחבר ל-ChatGPT…", and `{"action":"start"}` is POSTed to the webhook
   (`Content-Type: application/json`; 5 s to reach the phone, up to 30 s for the answer).
2. **Request sent** (the phone is now running the automation): two haptic ticks, a check mark with
   "ChatGPT מקשיב", and the activity finishes itself after 1.5 s. The relay's answer arrives only
   when the automation has finished (~12 s measured), so the screen does not wait for it; the
   answer is logged under the `ChatGptWatch` logcat tag.
3. **A quick refusal or a transport failure**: one long buzz, the reason in Hebrew
   ("הטלפון החזיר שגיאה 409", "אין חיבור לטלפון (UnknownHostException)", "לא הוגדר webhook בבנייה")
   and a "נסה שוב" chip.
4. **Toggle**: the main entry remembers its session. A press while a session it started is open
   (less than 5 min ago, not stopped since) posts `{"action":"stop"}`; after that, or after 5 min,
   the next press is `start` again. A second press within 5 s of a start is a double-press that
   registered twice and is not sent (the phone would refuse it as a loop).
5. **Stop**: the second launcher entry "סיום ChatGPT", or a long press anywhere on the screen,
   always posts `{"action":"stop"}`.

No `Application` class, no service, no receiver, no WorkManager: the app consumes nothing while it
is closed. Permissions: `INTERNET`, `VIBRATE`.

## Code map

| File | Role |
|---|---|
| `app/src/main/kotlin/.../ActionActivity.kt` | The whole flow; `StartActivity` and `StopActivity` are its two launcher entries |
| `.../WebhookClient.kt` | One OkHttp call, 5 s timeouts, result reduced to `Ok / Rejected / Unreachable / NotConfigured` |
| `.../Haptics.kt` | Click / two ticks / long buzz |
| `.../ui/ActionScreen.kt`, `ui/Theme.kt` | The single Compose screen and the palette |
| `tools/make_icon.py` | Generates every icon PNG and `docs/logo*.png` (Pillow) |
| `tools/watch-adb.ps1` | Pair, connect and install over wireless ADB |

## Secrets

The webhook URL contains a token, so it is **never in git**. `app/build.gradle.kts` reads it at
build time into `BuildConfig.WEBHOOK_URL`, in this order:

1. `local.properties`: `touchless.webhook.url=https://…`
2. environment variable `TOUCHLESS_GPT_WEBHOOK`
3. Gradle property `-Pwebhook.url=…`

Without any of them the app builds (CI does this) and says "לא הוגדר webhook בבנייה" when run.

Release signing works the same way: `local.properties` → `signing.propertiesFile=<path>` (or the
environment variable `CHATGPT_WATCH_SIGNING_PROPERTIES`) points to a properties file **outside the
repository** with `storeFile`, `storePassword`, `keyAlias`, `keyPassword`. Without it the release
APK is left unsigned.

## Build

```powershell
.\gradlew.bat :app:assembleDebug      # app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat :app:assembleRelease    # signed only when signing.propertiesFile is set
```

Requires JDK 17 and the Android SDK (`sdk.dir` in `local.properties`, platform 35).

## Install on the watch (wireless ADB)

On the watch: **Settings → About watch → Software**, tap **Software version** 7 times →
**Developer options** → turn on **ADB debugging** and **Wireless debugging** → **Pair new device**
(shows an IP:port and a 6-digit code). The watch and the PC must be on the same Wi-Fi.

```powershell
.\tools\watch-adb.ps1 -Pair <ip>:<pair-port> -Code <6 digits>          # once
.\tools\watch-adb.ps1 -Connect <ip>:<port> -Apk app\build\outputs\apk\debug\app-debug.apk -Launch
```

Then in **Galaxy Wearable → Watch settings → Advanced features → Customize buttons → Home button →
Double press → ChatGPT מהשעון**.

## Releases

Stas's rules: version `v1.xx.yy` (xx = PR number, yy = commit number within the PR) in
`version.properties`, every version listed in `RELEASE_NOTES.md`, and after a tested release build
a GitHub Release carrying the signed APK, which [Stas App Hub](https://github.com/Stastyle/stas-app-hub)
picks up.

## Roadmap

- Tile with one button (same action) — phase 2.
