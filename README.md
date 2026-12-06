# CallVault

Offline, privacy-respecting call monitoring and recording organizer built for personal use on **Samsung Galaxy A12 (SM-A125F/DS), Android 12, One UI Core 4.1**.

## Honest Technical Reality

- **NO root, NO Accessibility tricks, NO hidden APIs, NO `INTERNET` permission, NO cloud, NO ads.**
- Standard third-party apps on Android 12+ **cannot** capture both sides of a cellular voice call.
- **Primary strategy (Best Path)**: Enable your Samsung Phone app's built-in auto call recorder (`Phone > Settings > Record calls`), then link that folder (typically `Internal storage/Recordings/Call`) inside **CallVault** via Storage Access Framework (`ACTION_OPEN_DOCUMENT_TREE`). CallVault monitors call start/end via `TelephonyCallback` and automatically imports, deduplicates, timestamps, and organizes recordings into `CallVault/{Incoming,Outgoing,Unknown}/YYYY/MM/`.
- **Optional Microphone Fallback (Off by default)**: Records `MediaRecorder.AudioSource.MIC` only while a call is active. Every file is strictly labeled `MICROPHONE_ONLY` with a warning banner.
- **Manual Two-Way Verification**: `isTwoWayVerified` always defaults to `false`. It only becomes `true` after you listen to the audio and tap **"I Heard Both Sides — Verify Two-Way"**.

## Build in Android Studio

1. Open the repository in Android Studio (JDK 17+ configured).
2. Let Gradle sync.
3. Select **Build > Build Bundle(s) / APK(s) > Build APK(s)**.
4. Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Build via GitHub Actions

Push to `main` (or trigger **Actions > Build Debug APK > Run workflow**). Download the `callvault-debug-apk` artifact containing `app-debug.apk`.

## Install & Setup on Samsung Galaxy A12 (Android 12)

1. Transfer `app-debug.apk` to your phone and tap to install (enable **Settings > Apps > Special access > Install unknown apps** for your file manager/browser).
2. Open **CallVault** and review & accept the one-time **Privacy & Technical Disclosure** screen.
3. Open **Settings > Permissions & Setup Wizard**:
   - Grant **READ_PHONE_STATE** (required for automatic call start/end detection).
   - Grant **POST_NOTIFICATIONS** (required on Android 13+; automatic on Android 12).
   - Tap **Link Recordings Folder (SAF)** and select `Internal storage/Recordings/Call` (or wherever Samsung Phone saves recordings).
   - Tap **Battery Optimization Settings** and set CallVault to **Unrestricted** so One UI Core 4.1 does not terminate `CallMonitorService`.
4. Enable **Auto Call Monitoring** on the Home screen.

## Known Limitations

- `TelephonyCallback.CallStateListener` only reports `IDLE`, `RINGING`, and `OFFHOOK`. Outgoing calls without `READ_CALL_LOG` are stored as `UNKNOWN` (`OUTGOING_OR_UNKNOWN`).
- Android 12+ may throw `ForegroundServiceStartNotAllowedException` if the app attempts to start a `microphone` foreground service from the background while mic fallback is enabled. CallVault catches this and posts an explanatory notification.
- After reboot, `BootReceiver` attempts to restart `CallMonitorService` if enabled, though One UI battery rules may delay background start until the app is opened.

## Physical Device Test Matrix (Galaxy A12 — Pending On-Device Run)

| Scenario | Started? | Stopped? | Valid File? | Local Voice? | Remote Voice? | Verified 2-Way by User? |
|---|---|---|---|---|---|---|
| Incoming answered | Pending device test | Pending | Pending | Pending | Pending | Pending |
| Outgoing answered | Pending device test | Pending | Pending | Pending | Pending | Pending |
| Missed call | Pending device test | N/A | None expected | N/A | N/A | N/A |
| Rejected call | Pending device test | N/A | None expected | N/A | N/A | N/A |
| Remote hangup | Pending device test | Pending | Pending | Pending | Pending | Pending |
| Call waiting | Pending device test | Pending | Single session | Pending | Pending | Pending |
| Screen locked | Pending device test | Pending | Pending | Pending | Pending | Pending |
| App backgrounded | Pending device test | Pending | Pending | Pending | Pending | Pending |
| Device reboot | Pending device test | N/A | N/A | N/A | N/A | N/A |
| Storage nearly full (<100 MB) | Blocked by policy | N/A | Blocked | N/A | N/A | N/A |
| Mic permission denied | Blocked by policy | N/A | Blocked | N/A | N/A | N/A |
| Bluetooth headset | Pending device test | Pending | Pending | Pending | Pending | Pending |
| Wired headset | Pending device test | Pending | Pending | Pending | Pending | Pending |
| Speakerphone | Pending device test | Pending | Pending | Pending | Pending | Pending |
| System-recording SAF import | Pending device test | N/A | Pending | Pending | Pending | Pending |
| Mic-only labeling | Pending device test | Pending | Labeled `MICROPHONE_ONLY` | Pending | Not guaranteed | Must remain `false` unless confirmed |
