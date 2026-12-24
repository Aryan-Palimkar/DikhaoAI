# Dikhao · दिखाओ

**Older adults learning to use Android struggle to repeat tasks after a family member shows them once, which costs them time and leaves them dependent on someone being available to help.**

*एक बार दिखाओ, फिर खुद करके सीखो।*
Show me once. Let me try. Help me when I get stuck.

## How it works

1. **Show.** A family member does a task once in the real app.
2. **AI learns it.** The AI works out the goal, the steps that mattered and the mistakes to ignore, then writes a short lesson.
3. **Check.** The family member sees why each step is there, then approves it.
4. **Practise.** Dikhao circles the next button on the live screen and speaks in the learner's language. After a wrong turn, it guides them back.
5. **Try alone.** The next attempt starts with no hints.

The learner makes every tap. Dikhao never taps for them.

## Where the AI is

The AI turns a messy demonstration into a lesson. Change the demonstration and the lesson changes. Every step must point to something that really happened, and if part of the task is missing, the AI asks instead of guessing.

Finding buttons, drawing the circle and speaking are ordinary phone code, so an approved lesson works offline.

## Status

| Part | State |
|---|---|
| Circle, wrong-tab recovery and Hindi voice in the real Clock app | Works on an Android 15 emulator, using a fixed test script |
| Recording a demonstration | Not built |
| AI lesson from a demonstration | Not built |
| Review, guided practice and retry | Not built |
| Hindi and English app | Not built |
| Public demo | Not built |

## Run

Needs Java 17+ and the Android SDK (platform 36, build tools 36.0.0). Put your SDK path in `local.properties` as `sdk.dir=...`.

```bash
./gradlew testDebugUnitTest assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

## Privacy

Dikhao watches only during a session you start, and only in the Clock app. It takes no screenshots, and will send the AI only simple events such as "Timer opened" or "120 seconds shown".

## Built with

Kotlin and Android AccessibilityService. See [docs/PLAN.md](docs/PLAN.md) for what comes next.
