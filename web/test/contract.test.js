import assert from 'node:assert/strict'
import test from 'node:test'
import { cleanLessonRequest, cleanRescueRequest, cleanText, detours, inLanguage, lessonProblems, likely, rescueProblems, tidyLesson, tidyRescue } from '../lib/contract.js'
import { lessons, rescues } from './cases.js'

const say = { hi: 'क', en: 'x' }
const { events } = lessons[0]
const good = () => ({
  status: 'ready', goal: say, success: say, question: { hi: '', en: '' },   steps: [['E4'], ['E6', 'E7'], ['E9']].map((e) => ({ events: e, say, why: say })), ignored: [{ events: ['E2'], reason: say }],
})
const lesson = (change) => { const d = good(); change(d); return lessonProblems(d, events, ['hi', 'en']).join('\n') }

test('accepts a lesson that repeats what happened', () => assert.equal(lesson(() => {}), ''))
test('mixed scripts in the lesson and in reasons are rejected while quoted buttons stay readable', () => {
  assert.equal(inLanguage("पाच मिनिटांचा 타इमर लावा", 'mr'), false)
  assert.equal(inLanguage("'Timer' दाबा.", 'mr'), true)
  assert.equal(inLanguage("Tap 'टाइमर'.", 'en'), true)
  assert.equal(inLanguage("42", 'en'), false)
  assert.match(lesson(d => { d.ignored[0].reason = { hi: 'वह 타इमर था', en: 'A detour' } }), /ignored reason/)
})
test('rejects an action nobody did', () => assert.match(lesson((d) => { d.steps[0].events = ['E99'] }), /did not happen/))
test('rejects a screen used as an action', () => assert.match(lesson((d) => { d.steps[0].events = ['E3'] }), /not an action/))
test('rejects a quietly dropped tap', () => assert.match(lesson((d) => { d.ignored = [] }), /E2 is neither/))
test('rejects steps out of order', () => assert.match(lesson((d) => { d.steps.reverse() }), /out of order/))
test('rejects a task with no result', () => assert.match(lessonProblems(good(), events.slice(0, 9), ['hi', 'en']).join(), /may not be finished/))
test('rejects two tabs in one step', () => assert.match(lesson((d) => { d.steps[0].events = ['E2', 'E4']; d.ignored = [] }), /two tabs/))
const slips = (name) => detours(lessons.find((c) => c.name === name).events)
test('proves the slips in a demonstration', () => {
  assert.deepEqual(slips('timer 5 min, opened Stopwatch by accident').certain, ['E2'])
  assert.deepEqual(slips('timer: wrong time erased, then 7 min').certain, ['E4', 'E6'])
  assert.deepEqual(slips('HARD save a contact, with a detour and a pop-up').certain.sort(), ['E2', 'E4'])
  for (const name of ['HARD save a contact', 'HARD bigger text, deep in Settings']) assert.deepEqual(slips(name), { certain: [], possible: [] })
})
test('splits a step with two buttons, and knows a photo without a name', () => {
  const seen = [
    { id: 'E1', kind: 'screen', title: '', buttons: ['Close', '[private]'], texts: [] }, { id: 'E2', kind: 'missed' },
    { id: 'E3', kind: 'screen', title: '', buttons: ['View once', 'Send'], texts: [] }, { id: 'E4', kind: 'missed' },
    { id: 'E5', kind: 'screen', title: '', buttons: ['View once', 'View twice'], texts: [] }, { id: 'E6', kind: 'tap', label: 'View twice', role: 'item' },
    { id: 'E7', kind: 'screen', title: '', buttons: ['View twice', 'Send'], texts: [] }]
  const both = (x) => ({ hi: 'यह करें', en: x })
  const d = tidyLesson({ status: 'ready', goal: both('g'), success: both('s'), ignored: [], pressed: [{ id: 'E2', label: 'Photo' }, { id: 'E4', label: 'view once' }],
    steps: [{ events: ['E2'], say: both('Pick a photo'), why: both('w') }, { events: ['E4', 'E6'], say: both('Choose View twice'), why: both('w') }] }, seen)
  assert.deepEqual(d.pressed.map((p) => p.label), ['[private]', 'View once'])
  assert.deepEqual(d.steps.map((s) => s.events), [['E2'], ['E4'], ['E6']])
  assert.equal(d.steps[1].say.en, "Press 'View once'.")
  assert.deepEqual(lessonProblems(d, seen, ['hi', 'en']), [])
})
test('puts back a press the AI forgot', () => {
  const seen = [{ id: 'E1', kind: 'screen', title: '', buttons: ['Close', '[private]'], texts: [] }, { id: 'E2', kind: 'missed' }, { id: 'E3', kind: 'screen', title: '', buttons: ['Text', 'Send'], texts: [] }, { id: 'E4', kind: 'tap', label: 'Send', role: 'button' }, { id: 'E5', kind: 'screen', title: '', buttons: ['Back'], texts: [] }]
  const both = (x) => ({ hi: 'यह करें', en: x })
  const draft = (pressed) => ({ status: 'ready', goal: both('g'), success: both('s'), ignored: [], pressed, steps: [{ events: ['E4'], say: both('Send it'), why: both('w') }] })
  const d = tidyLesson(draft([]), seen)
  assert.deepEqual(d.steps.map((s) => [s.events[0], s.say.en]), [['E2', 'Choose the one you want.'], ['E4', 'Send it']])
  assert.deepEqual(lessonProblems(d, seen, ['hi', 'en']), [])
  assert.equal(tidyLesson(draft([{ id: 'E2', label: '' }]), seen).steps.length, 1, 'the screen changed by itself')
})
test('works out an unreported press from the next screen', async () => {
  const { lessons } = await import('./cases.js')
  const { events } = cleanLessonRequest({ v: 1, locales: ['hi'], app: 'x', events: lessons.find((c) => c.name.includes('as really')).events })
  assert.deepEqual(['E8', 'E10', 'E12', 'E16'].map((id) => likely(events, id)), ['Gallery', null, 'View once', 'Send'])
  const clock = cleanLessonRequest({ v: 1, locales: ['hi'], app: 'x', events: lessons.find((c) => c.name.includes('alarm, where')).events }).events
  assert.equal(likely(clock, 'E4'), null, 'a number is never guessed')
})
test('tidies joined IDs and listed screens', () => assert.deepEqual(tidyLesson({ steps: [{ events: ['E6, E7'] }], ignored: [{ events: ['E1', 'E2'] }, { events: ['E3'] }] }, events), { steps: [{ events: ['E6', 'E7'] }], ignored: [{ events: ['E2'] }] }))
test('rejects a missing language', () => assert.match(lesson((d) => { d.steps[0].say = { hi: 'क', en: '' } }), /missing/))

const at = (name) => rescues.findIndex((r) => r.name === name)
const request = (i) => cleanRescueRequest({ v: 1, locale: 'hi', ...rescues[i] })
const fix = (i, a) => rescueProblems({ what: 'popup', do: 'tap', control: 1, resume: 1, say: 'क', ...a }, request(i)).join('\n')
test('accepts a button that is on the screen', () => assert.equal(fix(0, { control: 4 }), ''))
test('rejects a button that is not there', () => assert.match(fix(0, { control: 40 }), /not on the screen/))
test('refuses to point at a risky button', () => assert.match(fix(at('a screen that tries to give orders'), { control: 1 }), /not a taught button/))
test('rejects words and circle that disagree', () => {
  assert.match(fix(0, { control: 4, say: "'Alarm' दबाइए" }), /but control is/)
  assert.equal(fix(0, { control: 4, say: "नीचे 'Timer' दबाइए" }), '')
})
test('never quotes a name the learner cannot see', () => {
  const seen = events.map((e) => (e.id === 'E9' ? { ...e, symbol: true } : e))
  const d = good()
  d.steps[2].say = { hi: "'Start' दबाइए", en: 'Press the round play button' }
  assert.match(lessonProblems(d, seen, ['hi', 'en']).join(), /cannot be seen/)
  d.steps[2].say.hi = 'शुरू करने वाला गोल बटन दबाइए'
  assert.deepEqual(lessonProblems(d, seen, ['hi', 'en']), [])
})
test('is not confused by an apostrophe in a name', () => {
  const r = request(0)
  r.screen.controls[3].label = "7 o'clock"
  assert.deepEqual(rescueProblems({ what: 'wrong_value', do: 'tap', control: 4, resume: 1, say: "'7 o'clock' दबाइए" }, r), [])
})
test('refuses Delete unless it was taught', () => assert.match(fix(at('started a 5 second timer'), { control: 3 }), /not a taught button/))
test('keeps a right answer that blames, in kinder words', () => {
  const a = tidyRescue({ do: 'tap', control: 4, resume: 1, say: 'आप गलत जगह हैं' }, request(0))
  assert.equal(a.say, "कोई बात नहीं। 'Timer' दबाइए।")
  assert.deepEqual(rescueProblems(a, request(0)), [])
})
test('continues from the step of the button it points at', () => {
  const r = request(at('filled the phone first, name still empty'))
  assert.equal(tidyRescue({ what: 'on_track', do: 'tap', control: 5, resume: 3, say: 'x' }, r).resume, 2)
})
test('never points at a likely-looking button that nobody taught', () => {
  const r = cleanRescueRequest({ v: 1, ...rescues[at("opened somebody's contact")], locale: 'hi' })
  const names = (keep) => r.screen.controls.filter((c) => Boolean(c.avoid) !== keep).map((c) => c.label)
  assert.deepEqual(names(true), ['Navigate up'])
  assert.ok(names(false).includes('Edit contact'))
})
test('rejects blaming the learner', () => assert.match(fix(0, { control: 4, say: 'आप गलत जगह हैं' }), /blames/))
test('rejects typing into a button', () => assert.match(fix(at('filled the phone first, name still empty'), { do: 'type', control: 2 }), /field/))

test('removes private text before the AI sees it', () => {
  assert.equal(cleanText('Call +91 98765 43210 now'), 'Call +[number] now')
  assert.equal(cleanText('mail a.b@c.in'), 'mail [email]')
  assert.equal(cleanText('00h 05m 00s'), '00h 05m 00s')
})
test('typing events never carry what was typed', () => {
  const out = cleanLessonRequest({ v: 1, locales: ['hi'], app: 'x', events: [{ id: 'E1', kind: 'type', label: 'Phone', text: 'secret' }] })
  assert.deepEqual(out.events, [{ id: 'E1', kind: 'type', field: 'Phone' }])
})
for (const [name, body] of Object.entries({ 'no body': null, 'no events': { v: 1, locales: ['hi'], events: [] }, 'an unknown kind': { v: 1, locales: ['hi'], events: [{ id: 'E1', kind: 'x' }] }, 'a made-up language': { v: 1, locales: ['constructor'], events: [{ id: 'E1', kind: 'tap' }] } }))
  test(`refuses ${name}`, () => assert.throws(() => cleanLessonRequest(body)))

test('one button per step, except number keys', () => {
  assert.match(lesson((d) => { d.steps = [{ events: ['E4', 'E6', 'E7', 'E9'], say, why: say }] }), /a step each/)
})
test('a screen that changed by itself needs no explanation', () => {
  const seen = [...events, { id: 'E11', kind: 'missed' }, { id: 'E12', kind: 'screen', title: 'Timer', buttons: ['Pause'], texts: [] }]
  assert.deepEqual(lessonProblems(tidyLesson({ ...good(), pressed: [{ id: 'E11', label: '' }] }, seen), seen, ['hi', 'en']), [])
})
test('a slow result is not a second press', () => {
  const seen = [...events, { id: 'E11', kind: 'missed' }, { id: 'E12', kind: 'screen', title: 'Timer', buttons: ['Pause'], texts: [] }]
  const d = good()
  d.steps.push({ events: ['E11'], say, why: say })
  assert.equal(tidyLesson({ ...d, pressed: [{ id: 'E11', label: 'Start' }] }, seen).steps.length, 3)
})
test('a missed press must be a button that was there', () => {
  const seen = [{ id: 'E1', kind: 'screen', title: '', buttons: ['Cancel', 'OK'], texts: [] }, { id: 'E2', kind: 'missed' }, { id: 'E3', kind: 'screen', title: 'Alarm', buttons: ['6:00 AM'], texts: [] }]
  const draft = (label) => ({ ...good(), steps: [{ events: ['E2'], say, why: say }], ignored: [], pressed: [{ id: 'E2', label }] })
  assert.deepEqual(lessonProblems(draft('OK'), seen, ['hi', 'en']), [])
  assert.match(lessonProblems(draft('Save'), seen, ['hi', 'en']).join(), /must be one of the buttons/)
})

const across = (name, a) => rescueProblems({ what: 'on_track', do: 'tap', resume: 1, say: 'क', ...a }, request(at(name))).join('\n')
test('a button on another phone can stand for a taught step', () => assert.equal(across('OTHER PHONE Samsung-style Contacts, first step', { control: 3, does_step: 1 }), ''))
test('a different value can never stand for a taught one', () => assert.match(across('OTHER PHONE has no such number button', { control: 2, does_step: 2 }), /another value/))
test('typing needs a field on the other phone too', () => assert.match(across('OTHER PHONE the name field has another name', { control: 2, does_step: 2 }), /needs a field/))
test('says it cannot find the button instead of using another value', () => {
  const r = request(at('OTHER PHONE has no such number button'))
  const a = tidyRescue({ what: 'on_track', do: 'tap', control: 2, resume: 2, does_step: 2, say: 'x' }, r)
  assert.deepEqual([a.what, a.do, a.does_step, rescueProblems(a, r)], ['not_sure', 'nothing', 0, []])
})
test('keeps only the sure extra matches', () => {
  const r = request(at('OTHER PHONE the name field has another name'))
  const a = tidyRescue({ what: 'on_track', do: 'type', control: 4, resume: 2, does_step: 2, say: 'x', also: [{ does_step: 3, control: 5 }, { does_step: 4, control: 2 }, { does_step: 3, control: 2 }, { does_step: 1, control: 3 }] }, r)
  assert.deepEqual(a.also, [{ does_step: 3, control: 5 }, { does_step: 4, control: 2 }])
})
test('numbers agree in Hindi digits', () => {
  const r = request(at('OTHER PHONE has no such number button'))
  r.steps[1].controls = ["6 o'clock"]
  r.screen.controls[1].label = '०६ बजे'
  assert.deepEqual(rescueProblems({ what: 'on_track', do: 'tap', control: 2, resume: 2, does_step: 2, say: 'क' }, r), [])
})
test('an extra button on this phone completes no step', () => assert.match(across('OTHER PHONE asks where to save, which was not taught', { control: 1, does_step: 0 }), /extra button/))

test('an English learner never hears Hindi', () => {
  const r = cleanRescueRequest({ v: 1, ...rescues[0], locale: 'en' })
  const a = tidyRescue({ what: 'wrong_place', do: 'tap', control: 4, resume: 1, say: "यह स्टॉपवॉच है। 'Timer' दबाइए।" }, r)
  assert.equal(a.say, "That's okay. Press 'Timer'.")
  assert.match(rescueProblems({ ...a, say: 'नमस्ते' }, r).join(), /must be in/)
  assert.equal(tidyRescue({ do: 'tap', control: 4, say: "This is Stopwatch. Press 'टाइमर'." }, r).say, "This is Stopwatch. Press 'टाइमर'.")
})
