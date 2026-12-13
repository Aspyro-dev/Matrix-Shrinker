# Matrix Shrinker

An offline Android video compressor for sharing clips on the **matrix.org Free** plan. Open a video from your gallery, choose how much data to use and share a verified MP4 with your preferred Matrix client. Android 10 or later.

<p>
  <img src="docs/home.webp" width="290" alt="Home screen with size presets and the two rolling data budgets">
  <img src="docs/usage.webp" width="290" alt="Usage screen showing an example account reading">
</p>

## Quick start

1. Open **Data usage** with the bar chart in the top right. If you've already used data, open your [Matrix Plan page](https://account.matrix.org/account?action=org.matrix.plan_management) and enter both amounts **used**.
2. Choose a clip or use **Gallery → Share → Matrix Shrinker**.
3. Pick **3 MB**, **5 MB**, **7.5 MB** or a custom limit from 0.1 to 9.9 MB. Leave video and audio on Auto, or select a resolution, frame rate and sound profile. Trim a long clip if the available bitrate is too low.
4. Keep Shrinker open during export. Preview the result, save a copy to Movies or use **Share video**. Choose original quality or send as a file if your client offers that option.
5. On return, confirm only successful Matrix sends. You can remove a mistaken entry in **Data usage**.

## How the budget works

The [matrix.org plan page](https://matrix.org/homeserver/pricing/) lists the Free limits below. These are specific to that homeserver and plan. Other providers can use different policies.

| Limit | App behavior |
| --- | --- |
| 10 MB per attachment | Uses decimal bytes and defaults to 7.5 MB to leave headroom for client processing. |
| 100 MB per rolling 24 hours | Each confirmed upload leaves this estimate exactly 24 hours after logging. |
| 500 MB per rolling 28 days | The same upload leaves the longer window after 28 days. |

Shrinker estimates usage locally. Each confirmed send counts the actual file size plus a **125 kB thumbnail allowance**. The target is capped by the smaller remaining budget, after reserving that allowance. The thumbnail estimate is a design choice. Link previews, thumbnails, uploads from other devices and any re-encoding by your client can make the server's reading different. Use the Plan page as the authoritative source.

Entering fresh account totals **replaces** the local log to avoid double counting. Each entered total is held for its entire window starting at the time of entry because the upload times are unknown. This can temporarily underestimate remaining data. Generating, previewing, saving and cancelling a share do not use the budget.

## Encoding and privacy

- Kotlin, Jetpack Compose and AndroidX Media3 Transformer. Device codecs encode H.264 video with optional AAC audio. HDR conversion and high-resolution inputs depend on device support.
- Auto adjusts bitrate, resolution and frame rate to the duration. Speech targets 48 kbps, music 128 kbps. Mute removes the audio track. Frame rates and encoder bitrates are approximate.
- Each completed file is measured before sharing. Oversized exports retry from the original with a smaller bitrate, up to four passes total. If the clip can't fit, the app offers editing options.
- An unedited, compatible MP4 that already fits can be used as-is with Auto, preserving its original metadata. Shrinker is not a metadata scrubber.
- No Matrix login, Internet permission, analytics, device administration or broad gallery permission. Account management opens in the browser. Shrinker cannot tell whether a client successfully uploaded a file.
- The selected video is staged in private cache, so leave enough storage for one input copy. Shared files are exposed through a read-only URI grant. Old cache files are pruned on startup after 24 hours. Saved copies stay in **Movies/Matrix Shrinker**. The local log stores timestamps and byte counts.

## Build and test

Use Android Studio or a JDK 21+ shell with Android SDK Platform 37.0 and Build Tools 37.0.0. The project includes Gradle 9.6.0 and uses Android Gradle Plugin 9.4.1 with built-in Kotlin.

```sh
./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug
```

Install `app/build/outputs/apk/debug/app-debug.apk` on your own test device. Debug keys differ across machines. For persistent distribution, sign a release with a key you maintain.

```sh
./gradlew :app:connectedDebugAndroidTest
```

The device tests exercise real MediaCodec export with audio, trimming, muting and output verification. They use a four-second synthetic color pattern and tone under `app/src/androidTest/assets`, excluded from the application APK. The JVM suite covers rolling-window boundaries, output sizing, settings persistence, sharing and Compose interactions.

Independent project. No affiliation with the Matrix.org Foundation.
