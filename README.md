<p align="center"><img src="web/public/logo.svg" width="72" alt=""></p>
<h1 align="center">Dikhao · दिखाओ</h1>
<p align="center"><strong>एक बार दिखाओ, फिर खुद करके सीखो।</strong><br>Show me once. Let me try. Help me when I get stuck.</p>
<p align="center">
  <a href="https://dikhao-ai.vercel.app/"><strong>Try the web demo</strong></a> ·
  <a href="https://dikhao-ai.vercel.app/dikhao.mp4">Watch the 1:49 video</a> ·
  <a href="https://github.com/Aryan-Palimkar/DikhaoAI/releases/latest/download/dikhao.apk">Download the Android APK</a>
</p>

Dikhao turns a family member’s demonstration into a lesson an older adult can repeat inside the same Android app. If you open **Stopwatch** while setting a timer, Dikhao circles **Timer** and reads the next step aloud. **You make every tap.**

<p align="center">
  <img src="docs/images/welcome.png" width="23%" alt="Illustrated introduction showing a family member teaching a task">
  <img src="docs/images/library.png" width="23%" alt="Lesson library with search, favourites, filters and delete controls">
  <img src="docs/images/practice.png" width="23%" alt="Six-minute timer steps with guided and independent practice options">
  <img src="docs/images/settings.png" width="23%" alt="English and Hindi settings with voice speed and sample playback">
</p>
<p align="center"><sub>Android on a Pixel 7 emulator · Illustrative lesson data</sub></p>

## Try it in a minute

1. Open the [browser demo](https://dikhao-ai.vercel.app/) and choose **Try it online → Set a timer → Practise**. No install or login is required.
2. Tap **Stopwatch** on purpose. Follow the ring back to **Timer**, then tap **2 → 00 → Start**.
3. Choose **Try it alone**. Finish without the ring or ask for a hint. Compare wrong turns and hints on the result screen.

<details>
<summary>See how Dikhao guides you back from Stopwatch</summary>

![The web demo explains the wrong turn and rings the Timer tab](docs/images/timer-recovery.png)

</details>

**Try a live AI lesson.** Choose **Teach it your own way** and demonstrate a different duration, such as six minutes. Review the actions before choosing **Yes, make my lesson**. Check which steps Gemini kept and which it left out. If the AI is busy, choose **Practise without AI**. Ready-made samples and recorded Gemini lessons are labelled separately.

**Try native Android.** Use the [APK](https://github.com/Aryan-Palimkar/DikhaoAI/releases/latest/download/dikhao.apk) on Android 8+ or [launch a virtual Pixel](https://appetize.io/app/b_emge376hmr4pgxc4ffe7tmbtxi?device=pixel7&osVersion=15.0) while session minutes are available. The [release page](https://github.com/Aryan-Palimkar/DikhaoAI/releases/latest) includes debug APKs and [SHA-256 checksums](https://github.com/Aryan-Palimkar/DikhaoAI/releases/latest/download/checksums.txt). For photo practice, install [Sample Chat](https://github.com/Aryan-Palimkar/DikhaoAI/releases/latest/download/sample-chat.apk) with fictional contacts.

## Teach once, practise independently

| Stage | On Android |
|---|---|
| Show | Choose **Show a task**. Review the screen access disclosure and enable Dikhao in **Settings → Accessibility** only if you agree. If access is blocked, use the web demo. Choose an app, wait for **✓**, demonstrate the task and tap **✓** to finish. |
| Review | Resolve any unclear taps. Inspect **Review what will be sent** before requesting a lesson. Check the goal, steps and reasons, then choose **Looks right, keep it**. |
| Practise | **Do it together** adds a ring, captions and optional Hindi or English speech. Move the controls, replay a cue or pause. **Try it alone** starts without prompts. |
| Revisit | Search by app or lesson in either language. Star favourites, filter by progress or delete with confirmation. Share eligible lessons as files and review them on the other phone with **Import**. |

Saved lessons and familiar recovery paths run on the phone. New AI lessons, optional AI help and matching unfamiliar controls on another phone need a connection. On phones with Google Clock, completing the **Offline sample** starts a real two-minute timer in Clock. Stop it after practice.

## Stack

**Android interface** — Compose renders the lesson library, bilingual tour and review screens. Android text-to-speech reads cues at the learner’s chosen speed.

![Language Kotlin](https://img.shields.io/badge/Language-Kotlin-7053BD?style=for-the-badge) ![UI Jetpack Compose](https://img.shields.io/badge/UI-Jetpack_Compose-17694E?style=for-the-badge) ![Design Material 3](https://img.shields.io/badge/Design-Material_3-365B91?style=for-the-badge)

**Live guidance** — The [accessibility service](app/src/main/java/in/dikhao/app/phone/GuideService.kt) locates controls as the screen changes. The [guide](app/src/main/java/in/dikhao/app/core/Guide.kt) checks progress locally and positions hints without pressing buttons.

![Platform Android 8+](https://img.shields.io/badge/Platform-Android_8%2B-17694E?style=for-the-badge) ![Guidance AccessibilityService](https://img.shields.io/badge/Guidance-AccessibilityService-286081?style=for-the-badge) ![Voice Android TTS](https://img.shields.io/badge/Voice-Android_TTS-7053BD?style=for-the-badge)

**Lesson generation and recovery** — [Server functions](web/api/) keep the Gemini key off clients. [Validation rules](web/lib/contract.js) check proposed steps against the demonstration and recovery suggestions against visible controls. The model cannot declare success.

![Model Google Gemini](https://img.shields.io/badge/Model-Google_Gemini-365B91?style=for-the-badge) ![Runtime Node.js](https://img.shields.io/badge/Runtime-Node.js-347136?style=for-the-badge) ![Hosting Vercel](https://img.shields.io/badge/Hosting-Vercel-181818?style=for-the-badge)

**Browser and tests** — A [simulated phone](web/public/) offers Clock, Contacts, Chat and Settings. Playwright exercises the browser flows, while JUnit and Node tests cover Android logic and server rules.

![Web JavaScript](https://img.shields.io/badge/Web-JavaScript-8C5900?style=for-the-badge) ![Browser Playwright](https://img.shields.io/badge/Browser-Playwright-17694E?style=for-the-badge) ![Android JUnit](https://img.shields.io/badge/Android-JUnit-954257?style=for-the-badge)

## Repository

[Android app](app/) · [Lesson engine](app/src/main/java/in/dikhao/app/core/) · [Sample Chat](sample/) · [Web demo](web/public/) · [AI and validation](web/lib/) · [Release workflow](.github/workflows/release.yml)

## Run locally

Run these commands from the repository root. Android uses the hosted API by default. Only a local AI server needs your own key.

### Android

Use JDK 21, Android SDK Platform 36, Build Tools 36.0.0 and Platform Tools. Open the project in Android Studio or set `sdk.dir` in `local.properties`. Connect one emulator or USB device.

```bash
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r sample/build/outputs/apk/debug/sample-debug.apk
```

### Web demo and API

Use Node.js 22+ and npm. For live generation, set `GEMINI_API_KEY` in the ignored `web/.env.local` before starting. Without a key, use the samples and local practice.

```bash
npm --prefix web ci
npm --prefix web test
npm --prefix web run dev
```

Open [127.0.0.1:3000](http://127.0.0.1:3000/). In a second terminal, run `npm --prefix web run browser` with Chrome installed. The default browser tests make no live AI calls. The optional `npm --prefix web run eval` uses your Gemini quota.

<details>
<summary>Point Android at your local server</summary>

**Emulator** — Add `dikhao.server=http://10.0.2.2:3000` to `local.properties` and reinstall the rebuilt APK. Remove the override to use the hosted API again.

**USB phone** — Keep the local server running. Repeat the port forwarding command after reconnecting the cable.

```bash
./gradlew -Pdikhao.usb=true :app:assembleDebug
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
adb -d reverse tcp:3000 tcp:3000
```

</details>

## Privacy and safety

- Use fictional details. During teaching, Dikhao records the order of actions and short labels. It sends no screenshots, video or typed input to Gemini. Android 13+ touch locations help identify controls locally. Banking and payment apps are excluded.
- Lesson creation and AI help during practice have separate consent. Screen labels can still reveal context. Personal apps use a restricted vocabulary. Clock and Settings can include short screen text. Review the preview before sending. Google may use free-tier requests to improve its products.
- Lessons tied to one recipient stay on the device. Dikhao covers **Send** for a mismatched or additional recipient, including during a pause. Use Sample Chat to test this behaviour.

## Tested scope and limits

| Environment | Evidence |
|---|---|
| Pixel 7 emulator · Android 15 | A six-minute Clock lesson recovered from a wrong tab and digit. The solo retry finished with zero hints. Taps during app launch can be missed. Wait for **✓**. |
| OnePlus hardware | Nord CE6 on Android 16 completed a Clock lesson with a wrong turn. On a 10R running Android 15, the updated library displayed all three saved lessons. |
| Sample Chat | Tests covered the wrong chat, multiple recipients and returning to an old view-once photo without sending. These checks do not establish reliability in other messaging apps. |
| WhatsApp, Instagram and Gmail | A WhatsApp Settings demonstration reached review on the 10R. View-once sending remains unverified there. Instagram can omit taps. Gmail and the latest Instagram flow still need device testing. |
| Chrome | Four simulated tasks tested in English, Hindi and Marathi. Marathi is available in the browser only. AI availability depends on network and quota. |
