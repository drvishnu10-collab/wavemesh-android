# WaveMesh Sync — Android Multi-Speaker Bluetooth Audio

## Build APK Without Installing Android Studio (GitHub Cloud)
1. Create a free repository on GitHub and upload all unzipped files from this folder.
2. Open the repository's **Actions** tab and click **Build WaveMesh Android APK** -> **Run workflow**.
3. After ~2 minutes, download the **WaveMesh-debug-apk** artifact and open `app-debug.apk` on your Android phone.

## Or Open in Android Studio
Open this folder directly in Android Studio Ladybug (or newer), let Gradle sync, and choose **Build > Build APK(s)**.

## Included Capabilities
1. LE Audio Auracast Broadcast (Android 13+ / API 33+) via `BluetoothLeBroadcast` & `BluetoothLeBroadcastAssistant`.
2. Per-speaker latency compensation & hardware `AudioTimestamp` alignment via `SyncAudioEngine.kt`.
3. Multi-phone Wi-Fi/Hotspot clock sync via `LanRelaySyncEngine.kt` for pairing older classic A2DP Bluetooth speakers.
