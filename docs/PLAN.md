# Plan

**Goal:** someone shows a task once. A learner takes a wrong turn, is guided back by the AI, finishes, then repeats it without hints.

**Main task:** save a new contact. **Easy task:** set a timer. Other everyday apps should work the same way, but have to be tried.

## Next

1. Done: the web page and AI server run at https://dikhao-ai.vercel.app (Vercel, Mumbai). Every push to `main` deploys again.
2. Try the current version on a real phone, including WhatsApp, and send a lesson to a different brand.
3. A limit on AI use for the public demo.
4. A more natural voice.
5. Marathi in the app, after a speaker checks it.

## How the code is split

- `app/.../core`: recorder, lesson and guide. No Android code, so it is all unit tested.
- `app/.../core/Shared.kt`: sending a lesson, and opening one safely.
- `app/.../phone`: reads the screen, draws the circle, speaks, calls the server.
- `app/.../ui`: Dikhao's own screens.
- `web/lib/contract.js`: what may be sent, and the checks on every AI answer.
- `web/lib/ai.js`: the two prompts and the model calls.
- `web/test/cases.js`: the demonstrations and screens the AI is scored on.

## Recording rules

- One touch is one press (`Recorder.onTouch`). From Android 13 its place tells which button it was (`Touches.kt`). On older phones the app's own report does, though apps report only some presses, and some late.
- Pass every touch on at once. Nothing slow may run on the main thread while someone teaches, so pages are read in `TeachingDesk.kt`.
- In a scroll the rows move together and take the touched one along (`roll`). A pressed button stays or goes.
- Touches that scroll, type, move the keyboard or do nothing are dropped. Nothing else may vanish.
- What stays unknown is asked, with a guess first (`unsure`, `likelyPress`). The AI never fills it in.

## Guidance rules

- Judge progress by the screen as well as the tap.
- Find the button again on every screen. Never reuse an old position.
- The AI alone cannot declare success, and a result left from last time does not count.
- Never make her wait for the AI if the phone knows a way back. After 4 seconds, show the best one known. The AI is for what the phone cannot know, such as what a pop-up says.
- Never circle something that lies under an open list.
- Drop an AI answer if the learner has already moved on.
- Hide everything when the app changes or the session stops.
- Always show captions, in case the voice is missing or muted.

## Design

Calm and warm, with one clear action per screen and large text. Cream `#FAF8F3`, ink `#172B2A`, teal `#00665D`. A night look has its own colours, and `ThemeTest` checks that both can be read. The circle is the logo and the pointer. No points, no red, no time pressure.

Movement (`Motion.kt`) shows what changed, then stops. Nothing blinks, buttons work from the start, and it all follows the phone's own animation setting.

## Known risks

- Google can block apps like this in India when they are installed from a browser or WhatsApp, so the public demo cannot depend on the APK. ([Google](https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/))
- The virtual phone (Appetize) is on a free plan with 30 minutes a month. The web demo does not depend on it.
- Apps differ between phone brands and versions.
- The free AI plan has a rate limit, which repeated testing already hits. A slow or refused answer falls back to a simpler way back.
