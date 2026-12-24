import { test } from 'node:test'
import assert from 'node:assert/strict'
import { recording } from '../public/recording.js'
import * as engine from '../public/engine.js'
import { apps } from '../public/apps.js'
import { chat, friends, pictures } from '../public/chat.js'
import { clock, display, remaining } from '../public/clock.js'
import { contacts, people } from '../public/contacts.js'
import { settings } from '../public/settings.js'
import { cleanLessonRequest, cleanRescueRequest, detours, lessonProblems } from '../lib/contract.js'

const { rescueRequest, rescueCue, start, look, press: tap, write, wants, path, attempt, reached } = engine
const fresh = () => start(clock)
const press = (state, label) => tap(clock, state, label)
const nextKey = (state, digits) => wants(clock, state, { digits })[0]
const lessonRequest = state => engine.lessonRequest(clock, state)
const verify = (state, answer) => engine.verify(clock, state, answer)
const recordedExample = saved => engine.recordedExample(clock, saved)
const localPlan = state => engine.localPlan(clock, clock.result(state))
const demo = (...taps) => taps.reduce(press, fresh())
const run = demo('Stopwatch', 'Timer', '5', '00', 'Start')
const step = (...events) => ({ events, say: { en: 'Next step' } })
const answer = { status: 'ready', goal: { en: 'Five minutes' }, steps: [step('E4'), step('E6','E8'), step('E10')] }

test('web demonstrations pass the Android endpoint schema and keep the detour for review', () => {
  const data = cleanLessonRequest(lessonRequest(run))
  assert.deepEqual(data.locales, ['en', 'hi', 'mr'])
  assert.ok(detours(data.events).certain.includes('E2'))
  assert.equal(verify(run, answer).target.digits, '500')
})

test('the proposed lesson must reproduce the demonstrated time and start it', () => {
  assert.equal(verify(run, { ...answer, steps: [step('E4','E6','E10')] }), null)
  assert.equal(verify(run, { ...answer, steps: [step('E4','E6','E8')] }), null)
  assert.equal(verify(run, { ...answer, steps: [step('E2','E4','E6','E8','E10')] }), null)
  assert.equal(verify(run, { status: 'clarify' }), null)
  assert.equal(verify(demo('Stopwatch','Timer','7','00','Start'), answer).target.digits, '700')
})

test('a recorded answer is restricted to its original taps and has translations for every language', () => {
  const { demo, plan } = recordedExample(recording)
  const request = cleanLessonRequest(lessonRequest(demo))
  assert.deepEqual(lessonProblems(recording.lesson, request.events, request.locales), [])
  assert.equal(plan.recorded, true)
  assert.equal(plan.target.digits, '500')
  assert.equal(recordedExample({ ...recording, taps: ['Timer', '7','00','Start'] }), null)
  assert.deepEqual(request.locales, ['en','hi','mr'])
})

test('local practice has its own source and the countdown follows real elapsed time', () => {
  assert.equal(localPlan(fresh()), null)
  const plan = localPlan(demo('Timer', '1', '0', '5', 'Start'))
  assert.ok(plan.local)
  assert.equal(plan.model, undefined)
  assert.equal(remaining(plan.target.digits, 0), '01:05')
  assert.equal(remaining(plan.target.digits, 6100), '00:59')
  assert.equal(remaining(plan.target.digits, 67000), '00:00')
})

test('invalid seconds and unfinished tasks cannot start a lesson', () => {
  for (const digits of ['', '60', '9999']) {
    const timer = demo('Timer', ...digits, 'Start')
    assert.equal(timer.running, false)
    assert.throws(() => lessonRequest(timer))
  }
})

test('wrong tab and wrong digits use only verified visible recovery controls', () => {
  assert.equal(nextKey(demo('Stopwatch'), '500'), 'Timer')
  const wrong = demo('Timer','7')
  assert.equal(nextKey(wrong, '500'), 'Backspace')
  const request = rescueRequest(wrong, verify(run, answer), 'en')
  const data = cleanRescueRequest(request)
  const control = data.screen.controls.find(c => c.label === 'Backspace').n
  assert.equal(rescueCue(request, { do: 'tap', control, say: 'Erase once' }, ['Backspace']), 'Erase once')
  assert.equal(rescueCue(request, { do: 'tap', control: 1, say: 'Other' }, ['Backspace']), null)
})

test('every whole minute and every valid two-digit second value can be reached from a fresh clock', () => {
  for (let min = 0; min < 100; min++) for (let sec = 0; sec < 60; sec++) {
    const goal = String(100 * min + sec)
    if (goal === '0') continue
    let state = fresh()
    for (let i = 0; i < 6 && !state.running; i++) state = press(state, nextKey(state, goal))
    assert.ok(state.running)
    assert.equal(display(state.digits), display(goal))
  }
})

// Every pretend app. A step is a button, or [field, what was typed].
const play = (app, ...steps) => steps.reduce((s, x) => Array.isArray(x) ? write(app, s, ...x) : tap(app, s, x), start(app))
const shown = {
  clock: ['Stopwatch', 'Timer', '2', '00', 'Start'],
  contacts: ['Asha', 'Back', 'Create contact', ['Name', 'Me'], ['Name', 'Meena'], ['Phone', '55500 12345'], 'Save'],
  chat: ['Ramesh', 'Back', 'Sunita', 'Photos', 'Boat', 'View once', 'Send'],
  settings: ['Sound', 'Back', 'Display', 'Text size', 'Make larger', 'Done'],
}
const words = { en: 'Next step', hi: 'आगे', mr: 'पुढे' }
/** What a right answer to this demonstration looks like. */
function lessonFor(app, state, skip = 2) {
  const own = state.log.slice(app === clock ? 1 : skip)
  return { status: 'ready', goal: words, success: words, pressed: [], steps: own.map(a => ({ events: [a.id], say: words, why: words })),
    ignored: state.log.filter(a => !own.includes(a)).map(a => ({ events: [a.id], reason: words })) }
}

test('every pretend app can be finished by following the ring from any screen', () => {
  for (const app of apps) {
    const seen = new Set(), queue = [start(app)]
    for (let state; (state = queue.pop()) && seen.size < 1500;) {
      const steps = path(app, state, app.preset)
      assert.ok(steps.length < 20)
      const end = steps.reduce((s, l) => look(app, s).controls.find(c => c.label === l).role === 'field' ? write(app, s, l, app.example[l]) : tap(app, s, l), state)
      assert.ok(app.result(end) && (app.result(state) || reached(app, end, app.preset)))
      for (const label of engine.controls(app, state)) {
        const next = attempt(app, state, app.preset, label).state
        const { events, log, ...facts } = next
        if (!seen.has(JSON.stringify(facts))) { seen.add(JSON.stringify(facts)); queue.push(next) }
      }
      // Whatever is pressed while practising, a finished screen always means the goal itself.
      if (app.result(state)) assert.ok(reached(app, state, app.preset))
    }
    assert.ok(seen.size > 9, app.id)
  }
})

test('every ring has words in three languages, and names the button it points at', () => {
  for (const app of apps) {
    let state = start(app)
    for (const label of path(app, state, app.preset)) {
      const cue = app.cue(state, app.preset, label)
      if (cue) for (const l of ['en', 'hi', 'mr']) assert.ok(cue[l])
      for (const quoted of cue?.en.match(/‘[^’]+’/g) ?? []) assert.ok(engine.controls(app, state).includes(quoted.slice(1, -1)), quoted)
      state = app.example?.[label] ? write(app, state, label, app.example[label]) : tap(app, state, label)
    }
  }
})

test('requests from every app pass the server checks unchanged, and a right lesson is accepted', () => {
  for (const app of apps) {
    const state = play(app, ...shown[app.id])
    const request = engine.lessonRequest(app, state)
    const clean = cleanLessonRequest(request)
    assert.equal(clean.events.length, request.events.length)
    assert.deepEqual(clean.events.map(e => e.label ?? e.field), request.events.map(e => e.label))
    const draft = lessonFor(app, state)
    assert.deepEqual(lessonProblems(draft, clean.events, clean.locales), [])
    const plan = engine.verify(app, state, draft)
    assert.deepEqual(plan.target, app.preset, app.id)
    assert.equal(engine.verify(app, state, { ...draft, steps: draft.steps.slice(0, -1) }), null)
    assert.equal(engine.verify(app, state, { ...draft, steps: [{ events: [state.log[0].id], say: words }, ...draft.steps] }), null)
    // Something unexpected is on the screen: the AI may choose the way out and nothing risky.
    const lost = tap(app, start(app), 'More options')
    const ask = rescueRequest(lost, plan, 'hi')
    const data = cleanRescueRequest(ask)
    assert.deepEqual(data.screen.controls.map(c => [c.label, c.avoid]), [['Show me', true], ['Not now', undefined]])
    assert.equal(data.current, 1)
    assert.equal(rescueCue(ask, { do: 'tap', control: 2, say: 'x' }, wants(app, lost, plan.target)), 'x')
    assert.equal(rescueCue(ask, { do: 'tap', control: 1, say: 'x' }, wants(app, lost, plan.target)), null)
  }
})

test('typed words stay in the browser', () => {
  const state = play(contacts, ...shown.contacts)
  const sent = JSON.stringify(engine.lessonRequest(contacts, state))
  assert.doesNotMatch(sent, /Meena|55500|12345/)
  assert.equal(state.events.filter(e => e.kind === 'type').length, 2)
  const request = rescueRequest(play(contacts, 'Create contact', ['Name', 'Meena']), engine.verify(contacts, state, lessonFor(contacts, state)), 'en')
  assert.doesNotMatch(JSON.stringify(request), /Meena/)
  assert.equal(request.screen.controls.find(c => c.label === 'Name').filled, true)
})

test('a contact counts only when it is saved now, with a name and a number', () => {
  for (const name of people) assert.equal(reached(contacts, play(contacts, name), contacts.preset), false)
  for (const form of [[], [['Name', 'Meena']], [['Phone', '55500 12345']], [['Name', '  '], ['Phone', '55500 12345']], [['Name', 'Meena'], ['Phone', '12']]])
    assert.equal(reached(contacts, play(contacts, 'Create contact', ...form, 'Save'), contacts.preset), false)
  assert.equal(reached(contacts, play(contacts, 'Create contact', ['Phone', '55500 12345'], ['Name', 'मीना'], 'Save'), contacts.preset), true)
  assert.equal(play(contacts, 'Create contact', ['Phone', 'call me']).phone.trim(), '')
  assert.deepEqual(wants(contacts, play(contacts, 'Create contact', ['Name', 'Meena'], 'Cancel', 'Create contact'), contacts.preset), ['Name'])
})

test('an old view-once photo, another person or a photo without view once is never a success', () => {
  const goal = chat.preset
  for (const name of friends) {
    const open = play(chat, name)
    assert.match(look(chat, open).texts.join(), /view-once photo, opened/)
    assert.equal(reached(chat, open, goal), false)
    // Going back to check the name changes nothing either.
    assert.equal(reached(chat, play(chat, name, 'Photos', 'Boat', 'View once', 'Back', 'Back', 'Back', name), goal), false)
  }
  const wrong = play(chat, 'Asha', 'Photos', 'Boat', 'View once')
  assert.equal(chat.covered(wrong, goal), 'Send')
  assert.deepEqual(attempt(chat, wrong, goal, 'Send'), { state: wrong, slip: true, held: true })
  const plain = play(chat, 'Sunita', 'Photos', 'Boat')
  assert.equal(chat.covered(plain, goal), null)
  assert.equal(attempt(chat, plain, goal, 'Send').held, true)
  for (const picture of pictures) assert.ok(reached(chat, attempt(chat, play(chat, 'Sunita', 'Photos', picture, 'View once'), goal, 'Send').state, goal))
  assert.equal(reached(chat, play(chat, 'Sunita', 'Photos', 'Boat', 'Send'), goal), false)
})

test('the text size counts only when the right size is confirmed', () => {
  const at = (...more) => play(settings, 'Display', 'Text size', ...more)
  assert.equal(reached(settings, at('Make larger'), settings.preset), false)
  assert.equal(at('Done').done, false)
  assert.equal(attempt(settings, at('Make larger', 'Make larger'), settings.preset, 'Done').held, true)
  assert.equal(reached(settings, at('Make larger', 'Done'), settings.preset), true)
  assert.equal(at('Make larger', 'Back').size, 1)
})

test('a wrong turn is counted once, and the way back is not', () => {
  const slips = (app, ...labels) => {
    let state = start(app)
    return labels.map(label => { const r = attempt(app, state, app.preset, label); state = r.state; return r.slip })
  }
  assert.deepEqual(slips(clock, 'Stopwatch', 'Timer', '6', 'Start', 'Backspace', '2', '0', '0', 'Start'), [true, false, true, true, false, false, false, false, false])
  assert.deepEqual(slips(contacts, 'Asha', 'Back', 'Create contact', 'Cancel'), [true, false, false, true])
  assert.deepEqual(slips(chat, 'Asha', 'Back', 'Sunita', 'Photos', 'Tea', 'Send', 'View once', 'View once', 'View once', 'Send'), [true, false, false, false, false, true, false, true, false, false])
  assert.deepEqual(slips(settings, 'Display', 'Brightness', 'Back', 'Text size', 'More options', 'Show me', 'Got it'), [false, true, false, false, true, true, false])
})
