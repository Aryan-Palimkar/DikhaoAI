# Dikhao · दिखाओ

**Older adults learning to use Android struggle to repeat tasks after a family member shows them once, which costs them time and leaves them dependent on someone being available to help.**

*एक बार दिखाओ, फिर खुद करके सीखो।*
Show me once. Let me try. Help me when I get stuck.

## Try it

| | |
|---|---|
| **[Download the Android app](https://github.com/Aryan-Palimkar/DikhaoAI/releases/latest/download/dikhao.apk)** | Android 8 or newer. Allow installing, then turn on Dikhao under Settings > Accessibility. If it is greyed out: App info > menu > Allow restricted settings. For safe practice, add the pretend [Sample Chat](https://github.com/Aryan-Palimkar/DikhaoAI/releases/latest/download/sample-chat.apk). |
| **[Try it online](https://dikhao-ai.vercel.app)** | No install and no login. Four ready tasks in a pretend phone: set a timer, save a number, send a photo that opens once, make text bigger. Or teach one your own way to the live AI. |
| **[Open the real app on a virtual phone](https://appetize.io/app/b_emge376hmr4pgxc4ffe7tmbtxi?device=pixel7&osVersion=15.0&adbShellCommand=nohup%20sh%20-c%20%27sleep%208%3B%20pm%20uninstall%20io.appetize.automations%3B%20settings%20put%20secure%20enabled_accessibility_services%20in.dikhao.app%2Fin.dikhao.app.phone.GuideService%3B%20settings%20put%20secure%20accessibility_enabled%201%27%20%3E%2Fdev%2Fnull%202%3E%261%20%26)** | The Android app in your browser, about 3 minutes a visit. Press Tap to Start, wait 15 seconds while the screen permission is set, press Skip, then Show a task and choose Clock. If it is busy or used up for the month, use one of the two above. |

Making a lesson and getting AI help need the internet. Following a lesson does not.

## How it works

1. **Show.** A family member does a task once in the real app. No special steps, and slips are fine. Dikhao notes which button was touched. If it cannot tell, it asks them.
2. **AI learns it.** The AI works out the goal and the steps that mattered, and leaves the slips out.
3. **Check.** The family member sees each step and why it is there, then approves it.
4. **Practise.** Dikhao circles the next button on the live screen and speaks in Hindi or English.
5. **Get rescued.** If the learner opens the wrong thing, Dikhao says where they are and shows the way back. When the phone does not know the way, the AI works it out from the buttons on the screen. Nobody has to teach the mistakes.
6. **Try alone.** The next attempt has no hints unless they ask or get stuck.

**Teach on one phone, learn on another.** A lesson can be sent as a file. On a phone with other button names or another language, the AI matches each step to that phone's own buttons once, and the phone remembers them.

**Send to one person only.** A lesson such as "send a photo to Sunita" is tied to that name. Dikhao covers the send button in any other chat, or if someone else is chosen too, also while the lesson is paused. The learner picks their own photo.

The learner makes every tap. Dikhao never taps for them.

**No video is made.** Dikhao notes which buttons were pressed and in what order, as short text. The AI turns that into steps, and the phone finds the same buttons on the live screen.

## Where the AI is

| Job | What the AI gets | What it returns | What stops a wrong answer |
|---|---|---|---|
| Lesson | Buttons pressed and screens seen, in order | Goal, steps, reasons, what to leave out, and which button was pressed when Android did not report it | Every step must match something that really happened. If the task looks unfinished, it asks. |
| Rescue | The lesson and the buttons now on the screen | What happened, what to press, what to say | The button must be on the screen and match the words. It may only point to a taught button, a tab, or a way back such as Cancel. On another phone, where names differ, it still never points to an untaught Delete, Pay or Send. |
| Match | A lesson from another phone, and the buttons on this one | Which button does each step here | A number must stay the same number, and typing must stay typing. If nothing fits, it says so. |

Following the taught path, finding buttons, drawing the circle and speaking are ordinary phone code. They work offline, with a simpler way back when the AI cannot be reached.

**Staying quick.** The phone fixes a wrong tab, a wrong page or a wrong number by itself, without waiting for the AI. A way back that the AI found is remembered, so the same slip needs no AI next time.

## Status

| Part | State |
|---|---|
| Record, AI lesson, review, guided practice, AI rescue | Works on an Android 15 emulator: saving a contact, setting a timer, setting an alarm, making text bigger, taking a photo and calling a number |
| Try alone, and practice without the AI | On the emulator: a contact saved alone with no hints, the timer and the photo to one person finished with AI help off |
| Hindi and English app | Hindi tried on the emulator, English on the real phone |
| Lesson sent to a phone in another language | Works on the emulator: contact and alarm taught in English, then done in the Hindi versions of the apps |
| A real phone | Works on a OnePlus Nord CE6 (Android 16) with OnePlus's own Clock: taught, practised with a wrong turn, finished |
| Send a photo to one person | Works in our own sample chat app: a wrong chat and a second person were both blocked, and Send stayed covered through a pause. With an old view-once photo already in the chat, going back without sending is not taken for success, and really sending is. Not yet tried in WhatsApp or, since this change, in Instagram. |
| Gmail, Instagram and similar apps | Everyday button names are now understood. The AI made correct lessons from made-up recordings of both. Instagram does not report every press, so earlier lessons lost steps. It is not yet tried again with the new recording below, and Gmail is not tried yet. |
| Touch recording (Android 13+) | Pixel 7 emulator, Android 15. After ✓ appeared, 5/5 Clock launches captured both early taps. Settings recorded just the intended button after a fling. A fresh six-minute AI lesson recovered from Stopwatch and a wrong digit, then finished with no hints on retry. Taps during launch can still be lost. |
| Samsung, Xiaomi and other brands, a phone set to Hindi, WhatsApp | Not tested |
| Wrong presses | Tried on the emulator in Contacts and Clock: wrong tab, wrong person, menu, wrong box, saving an empty form, wrong number, a list opened over the form, closing the form halfway, Home, and turning the phone |
| Demo video | [1:49, silent](web/public/dikhao.mp4): a real recording of the app and the live AI on the emulator, partly sped up |
| Browser demo (`web/`) | Four pretend apps, each guided, alone, and taught to the live AI. Checked in Chrome on a computer, in English, Hindi and Marathi. Live on Vercel, in Mumbai, with the AI. |

The two-minute timer lesson in the app is a fixed sample that works offline, and it is labelled so. The ready tasks in the browser demo are fixed samples too, and say so. Lessons made by showing a task are from the live AI. The contacts used in testing are made up.

## Run

Needs Java 17+, Node 22+, the Android SDK (platform 36, build tools 36.0.0) and a Gemini API key.

1. Put `GEMINI_API_KEY=...` in `web/.env.local` and start the AI server:

   ```bash
   cd web
   npm run dev
   ```

2. Put your SDK path in `local.properties` as `sdk.dir=...`. The app uses the public server unless you add `dikhao.server=http://10.0.2.2:3000` there, which is your computer as seen from the emulator. Then build and install on an emulator:

   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

For one USB phone, keep the server running on your computer and use these commands from the project root. Repeat the reverse command after reconnecting. Enable Dikhao manually in Accessibility only if you agree to screen access. Stop if Android blocks it.

```bash
./gradlew -Pdikhao.usb=true :app:assembleDebug
adb -d install -r app/build/outputs/apk/debug/app-debug.apk
adb -d reverse tcp:3000 tcp:3000
```

`sample/` is a pretend chat app with made-up people, for testing and demos: `./gradlew :sample:installDebug`.

`npm test` checks the server rules. `npm run eval` scores the AI on made-up demonstrations and screens, using your key.

## Privacy

- Dikhao looks only while someone is teaching or learning, and only at that app. While teaching, Android also tells it when the screen is touched and, from Android 13, where. The place is used only to find the button and is not kept. While a keyboard is open, only the fact of a touch is told. Banking and payment apps are left out.
- Nothing goes to the AI until someone agrees. Making a lesson and getting AI help while practising are asked separately, because practice reads the learner's own screen. AI help is off until someone says yes for that lesson, and can be turned off again.
- The AI gets button names and short text from the screen. It never gets screenshots or what was typed.
- In personal apps such as Contacts, Gmail and Instagram, only the app's own fixed words, a built-in list of everyday button words, and what the app's makers call a button are sent, such as "Save" or "composer camera". Names, messages and dialled numbers stay on the phone.
- In Clock and Settings, short on-screen text is sent, without long numbers or email addresses. Practise with made-up details.
- A lesson sent to another phone holds only its steps and button names. Lessons about one person or chat cannot be sent, and a lesson from elsewhere is checked and shown before it is kept.
- Google may use data sent on Gemini's free plan to improve its products.

## Built with

Kotlin, Jetpack Compose, Android AccessibilityService, Node.js and Gemini. See [docs/PLAN.md](docs/PLAN.md) for what comes next.
