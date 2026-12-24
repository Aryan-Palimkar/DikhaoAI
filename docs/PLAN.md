# Plan

**Goal:** someone shows a timer of any length. The AI writes the lesson. A learner takes a wrong turn, recovers, finishes, then repeats it without hints.

**Scope:** the real Clock app, same phone for teaching and practice, Hindi and English. A stopwatch lap is the second task. Marathi comes after a speaker checks it.

## Build order

1. **Record** a demonstration as simple events: tab opened, duration shown, start pressed, countdown running.
2. **AI lesson** from those events, checked against the tests below.
3. **Review** screen with "Why this step?".
4. **Guided practice** using the approved lesson, with recovery.
5. **Try alone**, counting the hints used.
6. **Finished design**, Hindi and English, offline practice.
7. **Public demo** page and a physical phone test.

## AI lesson

A small server holds the key and calls the model. It receives numbered events and never the expected answer.

It returns `ready`, `clarify` or `unsupported`, with the goal, steps, ignored events and the proof of completion. Each step lists the events it came from. The app rejects any step whose events, button or value were not in the demonstration.

**It must pass these:**

| Demonstration | Expected |
|---|---|
| Opens Stopwatch by mistake, then sets 2 minutes | A 2-minute timer lesson. Stopwatch is kept only as a possible wrong turn. |
| The same with 5 minutes | A 5-minute lesson, with no code change |
| Enters a wrong time, clears it, enters another | Only the final time is taught |
| Stops before pressing Start | Asks what was meant |
| Records a stopwatch lap | A stopwatch lesson, never a timer one |
| No internet | Says so. Saved lessons still work. |

## Live guidance rules

- Judge progress by the screen, not by the tap.
- Find the button again on every screen. Never reuse an old position.
- If the button is missing or unclear, hide the circle and say so.
- Hide everything when the app changes, a call arrives or the session stops.
- Never stop or change a timer that is already running.
- Always show captions, in case the voice is missing or muted.

## Design

Calm and warm, with one clear action per screen and large text. Cream `#FAF8F3`, ink `#172B2A`, teal `#00665D`. The circle is the logo and the pointer. No scores, no red, no time pressure.

## Known risks

- Google can block apps like this in India when they are installed from a browser or WhatsApp, so the public demo cannot depend on the APK. ([Google](https://blog.google/intl/en-in/products/launching-enhanced-fraud-protection-pilot-in-india/))
- Appetize has not been tested with this app.
- Clock apps differ between phone brands.
