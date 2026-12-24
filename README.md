# Dikhao · दिखाओ

**Older adults learning to use Android struggle to repeat tasks after a family member shows them once, which costs them time and leaves them dependent on someone being available to help.**

*एक बार दिखाओ, फिर खुद करके सीखो।*
Show me once. Let me try. Help me when I get stuck.

## How it works

1. **Show.** A family member does a task once in the real app. No special steps, and slips are fine.
2. **AI learns it.** The AI works out the goal and the steps that mattered, and leaves the slips out.
3. **Check.** The family member sees each step and why it is there, then approves it.
4. **Practise.** Dikhao circles the next button on the live screen and speaks in Hindi or English.
5. **Get rescued.** If the learner opens the wrong thing or a pop-up appears, the AI reads the screen they are on and shows the way back. Nobody has to teach the mistakes.
6. **Try alone.** The next attempt has no hints unless they ask or get stuck.

**Teach on one phone, learn on another.** A lesson can be sent as a file. On a phone with other button names or another language, the AI matches each step to that phone's own buttons once, and the phone remembers them.

**Send to one person only.** A lesson such as "send a photo to Sunita" is tied to that name. Dikhao covers the send button in any other chat, or if someone else is chosen too, also while the lesson is paused. The learner picks their own photo.

The learner makes every tap. Dikhao never taps for them.

## Where the AI is

| Job | What the AI gets | What it returns | What stops a wrong answer |
|---|---|---|---|
| Lesson | Buttons pressed and screens seen, in order | Goal, steps, reasons, what to leave out, and which button was pressed when Android did not report it | Every step must match something that really happened. If the task looks unfinished, it asks. |
| Rescue | The lesson and the buttons now on the screen | What happened, what to press, what to say | The button must be on the screen and match the words. It never points to Delete, Pay or Send unless that was taught. |
| Match | A lesson from another phone, and the buttons on this one | Which button does each step here | A number must stay the same number, and typing must stay typing. If nothing fits, it says so. |

Following the taught path, finding buttons, drawing the circle and speaking are ordinary phone code. They work offline, with a simpler way back when the AI cannot be reached.

**Staying quick.** For a wrong tab or a wrong number, the phone circles the likely way back in about half a second while the AI checks it. A way back that worked is remembered, so the same slip needs no AI next time.

## Status

| Part | State |
|---|---|
| Record, AI lesson, review, guided practice, AI rescue | Works on an Android 15 emulator: saving a contact, setting a timer, setting an alarm, making text bigger, taking a photo and calling a number |
| Try alone, and practice without the AI | Timer task finished on the emulator with the AI switched off |
| Hindi and English app | Hindi tried on the emulator, English on the real phone |
| Lesson sent to a phone in another language | Works on the emulator: contact and alarm taught in English, then done in the Hindi versions of the apps |
| A real phone | Works on a OnePlus Nord CE6 (Android 16) with OnePlus's own Clock: taught, practised with a wrong turn, finished |
| Send a photo to one person | Works in our own sample chat app: a wrong chat and a second person were both blocked. The cover during a pause is unit tested only. Not yet tried in WhatsApp. |
| Samsung, Xiaomi and other brands, a phone set to Hindi, WhatsApp | Not tested |
| Hosted AI server and public demo | Not built |

Nothing is mocked. The contacts used in testing are made up.

## Run

Needs Java 17+, Node 22+, the Android SDK (platform 36, build tools 36.0.0) and a Gemini API key.

1. Put `GEMINI_API_KEY=...` in `web/.env.local` and start the AI server:

   ```bash
   cd web
   npm run dev
   ```

2. Put your SDK path in `local.properties` as `sdk.dir=...`, then build and install on an emulator:

   ```bash
   ./gradlew testDebugUnitTest assembleDebug
   adb install -r app/build/outputs/apk/debug/app-debug.apk
   ```

`sample/` is a pretend chat app with made-up people, for testing and demos: `./gradlew :sample:installDebug`.

`npm test` checks the server rules. `npm run eval` scores the AI on made-up demonstrations and screens, using your key.

## Privacy

- Dikhao looks only while someone is teaching or learning, and only at that app. Banking and payment apps are left out.
- Nothing goes to the AI until someone agrees. Agreeing to make a lesson also allows help when the learner is stuck, and this can be turned off on the lesson page.
- The AI gets button names and short text from the screen. It never gets screenshots or what was typed.
- In personal apps such as Contacts and Phone, only the app's own fixed words are sent, such as "Save". Names, messages and dialled numbers stay on the phone.
- In Clock and Settings, short on-screen text is sent, without long numbers or email addresses. Practise with made-up details.
- A lesson sent to another phone holds only its steps and button names. Lessons about one person or chat cannot be sent, and a lesson from elsewhere is checked and shown before it is kept.
- Google may use data sent on Gemini's free plan to improve its products.

## Built with

Kotlin, Jetpack Compose, Android AccessibilityService, Node.js and Gemini. See [docs/PLAN.md](docs/PLAN.md) for what comes next.
