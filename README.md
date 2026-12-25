# PayEcho Soundbox

An offline-first, privacy-focused Android soundbox app that listens for incoming UPI payment notifications and announces them aloud with an optional chime — no hardware soundbox, no cloud server, and no internet connection required.

## Highlights

- **100% On-Device & Private by Design** — Intentionally declares **no `INTERNET` permission** and **no `SMS` permissions**. `allowBackup` is disabled, and all notification parsing, deduplication, history storage, and Text-to-Speech (TTS) run locally on your device.
- **Strict UPI App Allowlist** — Only inspects notifications whose exact Android package name matches a verified list of official Indian UPI and banking apps (prevents spoofed SMS or arbitrary third-party alerts).
- **Multi-Language Voice Readouts** — Supports **English (India)**, **Hindi**, and **Hinglish**, with selectable offline TTS voices, speech rate, and pitch controls.
- **Serialized FIFO Audio Engine** — Queues back-to-back payments so overlapping alerts never cut each other off, plays an optional chime (`payment_chime.wav`) before speech, ducks background media via `AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK`, and uses a bounded partial wake lock for reliable screen-off announcements.
- **Loud Mode** — Temporarily boosts media volume (to 90%) during announcements and restores the previous level after the queue drains.
- **Smart Deduplication** — Tracks both notification keys and `(package, amount, sender)` fingerprints over a 45-second window so updated or re-posted notifications aren't announced twice.
- **Always-Ready Listener** — Includes an optional low-priority keep-alive foreground service and `BOOT_COMPLETED` / `MY_PACKAGE_REPLACED` receiver to keep payment alerts responsive after reboots or app updates.
- **Lock-Screen Privacy** — Option to mask sender names and amounts on the lock screen.

## Supported UPI & Banking Apps

| App | Package Name | Enabled by Default |
| --- | --- | :---: |
| Google Pay | `com.google.android.apps.nbu.paisa.user` | Yes |
| PhonePe | `com.phonepe.app` | Yes |
| Paytm | `net.one97.paytm` | Yes |
| BHIM UPI | `in.org.npci.upiapp` | Yes |
| Amazon Pay | `in.amazon.mShop.android.shopping` | Yes |
| CRED | `com.dreamplug.androidapp` | Yes |
| Navi UPI | `com.naviapp` | Yes |
| super.money | `money.super.payments` | Yes |
| WhatsApp Pay | `com.whatsapp` | Yes |
| MobiKwik | `com.mobikwik_new` | No |
| Freecharge | `com.freecharge.android` | No |
| YONO SBI | `com.sbi.lotusintouch` | No |
| iMobile Pay (ICICI) | `com.csam.icici.bank.imobile` | No |
| HDFC Bank | `com.snapwork.hdfc` | No |
| Axis Mobile | `com.axis.mobile` | No |
| Kotak811 | `com.msf.kbank.mobile` | No |

Each app can be toggled individually inside PayEcho settings.

## Permissions Used

| Permission | Purpose |
| --- | --- |
| `BIND_NOTIFICATION_LISTENER_SERVICE` | Read notifications from allowlisted UPI apps only (granted manually by the user in Android Settings) |
| `POST_NOTIFICATIONS` | Show payment confirmation notifications on Android 13+ |
| `WAKE_LOCK` | Keep CPU awake briefly while a queued payment alert is spoken |
| `FOREGROUND_SERVICE` / `FOREGROUND_SERVICE_SPECIAL_USE` | Optional keep-alive service to prevent Doze / OEM battery killers from delaying alerts |
| `MODIFY_AUDIO_SETTINGS` | Audio focus ducking and temporary volume boost in Loud Mode |
| `RECEIVE_BOOT_COMPLETED` | Re-sync the listener after device reboot or app update |

## Tech Stack

- **Language:** Kotlin 2.2.10 (JVM 17)
- **UI:** Jetpack Compose + Material 3
- **Build:** Gradle 8.14.3, Android Gradle Plugin 8.13.0
- **SDK Levels:** `minSdk 26` (Android 8.0), `compileSdk 36`, `targetSdk 36`
- **Testing:** JUnit 4

## Getting Started

### Prerequisites

- Android Studio (with Android SDK Platform 36)
- JDK 17
- An Android device running Android 8.0 (API 26) or higher with an offline TTS engine installed (e.g., Google Speech Services)

### Build & Run

1. Clone the repository:
   ```bash
   git clone https://github.com/<your-username>/<your-repo>.git
   cd <your-repo>
   ```
2. Open the project in Android Studio and let Gradle sync, **or** build from the command line:
   ```bash
   # Linux / macOS
   ./gradlew assembleDebug

   # Windows (PowerShell / CMD)
   .\gradlew.bat assembleDebug
   ```
3. Install the debug APK on your device:
   ```bash
   ./gradlew installDebug
   ```
4. Launch **PayEcho Soundbox** and grant **Notification Access** when prompted (and optionally `POST_NOTIFICATIONS` on Android 13+).

### Running Unit Tests

```bash
# Linux / macOS
./gradlew testDebugUnitTest

# Windows
.\gradlew.bat testDebugUnitTest
```

Unit tests in `app/src/test/java/com/payecho/soundbox/UpiNotificationParserTest.kt` cover notification parsing across multiple UPI apps, amount/sender extraction, filtering out failed/promotional alerts, and deduplication.

## Project Structure

```text
app/src/main/java/com/payecho/soundbox/
├── MainActivity.kt                         # Single-activity Compose entry point
├── PayEchoApp.kt                           # Application class wiring store & audio engine
├── audio/
│   └── SoundboxAudioManager.kt             # FIFO chime + offline TTS queue & audio focus
├── data/
│   ├── Models.kt                           # Domain models, VoiceLanguage, AppSettings
│   ├── PaymentDeduplicator.kt              # Time-window notification deduplication
│   ├── PaymentStore.kt                     # On-device persistence for settings & history
│   ├── UpiAppRegistry.kt                   # Verified UPI & banking app allowlist
│   └── UpiNotificationParser.kt            # Regex/heuristic parser & spoken-text builder
├── service/
│   ├── BootCompletedReceiver.kt            # Re-syncs after reboot / package replacement
│   ├── PaymentNotificationHelper.kt        # Visual payment confirmation notifications
│   ├── PaymentNotificationListenerService.kt # Allowlisted NotificationListenerService
│   └── SoundboxKeepAliveService.kt         # Optional foreground keep-alive service
└── ui/
    ├── screens/PayEchoScreens.kt           # Jetpack Compose screens
    └── theme/Theme.kt                      # Material 3 theming
```

## Notes

- **Debug vs. Release IDs:** Debug builds use the application ID suffix `.debug` (`com.payecho.soundbox.debug`) so they can live alongside release builds.
- **OEM Battery Optimization:** On devices with aggressive background killing (e.g., Xiaomi, Oppo, Vivo, Realme, OnePlus), enable unrestricted battery usage for PayEcho to keep announcements instant.
- **TTS Voice Packs:** For **Hindi** or **English (India)** readouts, make sure the corresponding offline voice pack is downloaded in your device's Text-to-Speech settings.

## Disclaimer

PayEcho is an independent project and is not affiliated with, endorsed by, or sponsored by NPCI, Google, PhonePe, Paytm, Amazon, WhatsApp, or any listed bank or payment provider. It relies on standard Android payment notification formats, which may change with upstream app updates.
