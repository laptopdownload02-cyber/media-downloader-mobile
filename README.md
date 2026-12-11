# Media Downloader Mobile 0.6.0-alpha

A first standalone Android preview based on the Media Downloader desktop project's workflow. This is a new native Android application, not an EXE converted into an APK. The desktop project is unchanged.

## Build the APK without Android Studio (GitHub Actions)

1. Create a GitHub repository (e.g. `media-downloader-mobile`). Private is fine if your account has Actions minutes.
2. Extract this ZIP. Upload the **contents** of the extracted project to the repository root (not the ZIP and not an enclosing folder). At the root you should see `app/`, `tests/`, `build.gradle`, `settings.gradle`, `gradle.properties` and `.github/`.
3. **Important:** the workflow must be at `.github/workflows/build-apk.yml`. Some upload tools omit hidden directories. If it is missing, use Add file > Create new file on GitHub, enter the entire path `.github/workflows/build-apk.yml`, and paste the content of the included workflow file. Commit the file to the default branch. You can use GitHub Desktop or Git if installed, but neither is required.
4. Open Actions > Build Android APK > Run workflow. Select the default branch and click Run workflow. Uploads to `main` or `master` can also trigger the build automatically. If the repository prompts you to enable Actions, enable them first.
5. Open the completed green run, scroll to Artifacts, download `Media-Downloader-Mobile-0.6.0-arm64`, and extract the downloaded artifact ZIP. Install the included `Media-Downloader-Mobile-0.6.0-arm64.apk` on your phone.
6. The artifact also includes SHA256SUMS.txt. The workflow runs the Java tests and checks the APK signature. If the workflow is red, open the failed step and copy only the relevant error lines, not any credentials.

No local Android Studio, SDK, Java, Gradle or Python installation is needed for the GitHub method. The workflow uses JDK 17, Gradle 8.9, Android Gradle Plugin 8.7.3, and Android SDK 35. It downloads dependencies from Google Maven and Maven Central. GitHub Actions availability/quotas depend on your account.

This is a debug-signed development APK. The workflow caches its generated debug signing key to aid test upgrades. Cache retention is not guaranteed; if a later build has a different signing key, Android will not update it over an earlier install. Export your videos before uninstalling an old test build. For distribution, use a proper privately held release signing key. Never commit a keystore, password, cookie file, HAR, or API credential to GitHub.

## Requirements

- Android 10 (API 29) or newer, ARM64 (`arm64-v8a`). This preview builds only ARM64 to limit APK size. Other CPU architectures need a different build.
- Free storage for the app, its extracted download engine, and recordings. The bundled Python, yt-dlp and FFmpeg mean the APK is not tiny.
- Network access to the media you are authorized to record.

## First test

1. Install the APK. Open Media Downloader. Start with a short public video URL, choose Best quality or a resolution cap, and press Start download. The Android notification represents the foreground download service. Grant notification permission if prompted.
2. After completion, use Play in Queue / History or Library. The player has Play/Pause, seeking through Android's media controls, and Snapshot. Snapshot extracts the nearest decoded video frame and saves a PNG immediately to `Downloads/Media Downloader/Screenshots` without a picker.
3. Test one public IDN or SHOWROOM active live page with Live recording enabled. A valid direct HTTPS HLS (.m3u8) URL can also be used. Press Stop after a short test and verify playback of the retained file. An interrupted recording may be incomplete or unplayable.
4. If one recording works, try two, then three concurrently. Paste one URL per line (the Live switch and quality apply to the batch). Default maximum is 3; Settings can select 1 to 6. New tasks wait in the queue. No browser or WebView is launched in this version.
5. Export important files using Export, which copies them to `Downloads/Media Downloader/Videos`. Internally the library uses app-specific Movies storage, which is removed when the app is uninstalled. Export needs sufficient free space for another copy. Snapshots and exported copies survive uninstall in shared Downloads. The app does not request broad storage access.
6. Optional: Settings > Import Netscape cookies.txt for yt-dlp. The local cookie file is private, excluded from Android backups, and copied separately per yt-dlp job. The direct FFmpeg public-stream path and public IDN/SHOWROOM metadata lookup do not use the imported cookies. Never upload these files with the source.

## Included in this alpha

- Native dark Android UI using Java and standard Android Views (no Compose runtime or WebView needed).
- Batch links, Android share target, persistent task history, duplicate active-link prevention, stop/retry/delete actions, optional cookies and resolution selection. Download and live concurrency limits are independent and configurable from 1 to 6. Ordinary downloads support a speed cap and configurable parallel fragments.
- Video downloads with optional playlist handling, MP3 audio extraction, and subtitle sidecar downloads when the source provides subtitles. Default choices are configurable and saved with each task, then restored by Retry.
- Foreground download service with notification, bounded wake lock, stop-all action, and Android 15 timeout callback. Screen-off downloads are intended, but OEM battery management and Android's dataSync time limit can interrupt them. Android 15+ limits target-35 dataSync services to 6 hours total per 24-hour period while the app is in the background; foreground interaction can reset the quota. Do not assume uninterrupted recording.
- yt-dlp Android and FFmpeg 0.18.1 from Maven Central. Generic HTTPS download support via the library, plus public IDN and SHOWROOM live URL resolution adapted from the desktop implementation. Public site metadata can change or refuse access. No access bypass, DRM bypass or private-room support.
- Direct FFmpeg stream-copy mode for simple public muxed HLS (AVC/AAC master or plain TS media playlist) when compatible; one FFmpeg child per direct recording. Other formats use yt-dlp. No guarantee that every site supports every quality cap.
- Built-in VideoView player and immediate PNG snapshot, no extra FFmpeg process for snapshot. Codec support depends on Android/device. Retained partial recordings are not guaranteed playable. Stop uses graceful FFmpeg quit for the direct path, and the library's process cancellation API for yt-dlp fallback; cancellation/child cleanup requires device testing.
- Storage via app-scoped files and MediaStore Downloads exports; no server.

## Images and galleries in 0.6.0-alpha

- Auto selects Images for recognized photo and gallery links. Choose Images manually for ambiguous links and Video for video posts. The gallery engine handles supported posts and galleries from sites such as TikTok, Facebook, Instagram, X, Pinterest, Imgur, Reddit, Flickr and Pixiv. Site extractor coverage, login requirements and current platform behavior determine which links work.
- Open completed image jobs in the gallery viewer. Export one image or the entire gallery to Downloads/Media Downloader/Images. Images keep their downloaded format. Android image decoder support determines preview availability.
- The build packages gallery-dl 1.30.10 and its pinned Python dependencies using Python 3 with pip. Set Gradle property galleryPython to change the executable. gallery-dl reuses the Python runtime already included for yt-dlp. Normal app use does not require installing Python or pip on the phone.

## New Android behavior in 0.5.0-alpha

- Downloads and History pages. Search by title, site, link or note, filter available/missing/pinned/failed entries, audit local files and export links.
- Pause waiting ordinary downloads, resume the queue and export queued or failed URLs. Statistics summarize completed jobs, failures, saved bytes, site counts and the past seven days.
- Choose individual files when playing or exporting a downloaded playlist. The player offers ten-second jumps, speed, mute, fullscreen, PNG snapshot and clip marks. Clip cutting uses stream copy and is limited by source keyframes and MP4 codec support.
- Progress ring, animated wave and glow, completion and failure animations, and tab fades are individually configurable. Android battery saver suppresses the optional effects.
- Optional speed-cap schedule, waiting for a public IDN or SHOWROOM live, YouTube SponsorBlock and direct HLS recording toggle.
- Manual and automatic conversion presets for MP3, M4A, 720p H.264, H.265 and normalized audio. Encoder availability depends on the bundled Android FFmpeg. Converted copies and clips go to shared Downloads/Media Downloader/Conversions.
- Optional automatic PNG screenshots after single video downloads, spaced across the file. The Android frame decoder selects nearby keyframes.

## Not yet ported

Comment features are outside this port. Desktop parity remains incomplete. Missing or partial areas include the Watch page and automatic recording, reconnection and sync tools, desktop external fallback providers, advanced library reports and statistics, task scheduling, smart routing, more media tools, backup and restore, theme palettes, and the remaining playback and card effects. Android uses native touch controls and app-scoped storage. Network and codec support still depend on each site, Android version, and device.

## Local development (optional)

With JDK 17, Gradle 8.9, SDK 35, and Python 3 with pip: `gradle :app:assembleDebug`. The artifact is `app/build/outputs/apk/debug/app-debug.apk`. There is intentionally no local Gradle wrapper binary; the provided workflow provisions the exact Gradle version. Pure Java checks: `bash tests/run.sh` (JDK 17+ only).

## Validation performed for this source package

- The 32 pure Java rule checks passed. The Java sources compiled against Android SDK 35 and the app dependency classes. The gallery-dl archive started successfully on the build host.
- The ZIP includes source and the GitHub Actions APK build workflow. Media downloads, site login, and playback still need tests on an Android device.

## Dependencies and reference documentation

- [youtubedl-android 0.18.1](https://github.com/yausername/youtubedl-android/tree/0.18.1), Android wrapper, yt-dlp, Python, QuickJS, and FFmpeg. Review upstream component licenses before distributing APKs publicly.
- [Android foreground-service timeouts](https://developer.android.com/develop/background-work/services/fgs/timeout).
- Desktop Media Downloader v8.41.40 public stream resolver and direct HLS approach, adapted into Java. The existing desktop code and its credentials are not bundled.
