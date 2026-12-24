// A pretend app is plain data and rules: fresh, look, move, write, result, wants, cue. This file runs any of them.
// Nothing here touches the page, so every rule can be checked in Node.
const MORE = 'More options'
const tips = {
  1: { title: 'Tips', texts: ['Some buttons have moved. Would you like a short tour?'], controls: [{ label: 'Show me' }, { label: 'Not now' }] },
  2: { title: 'Tips', texts: ['The menu is now at the top.'], controls: [{ label: 'Got it' }] },
}
// Ways back and side trips. They are never part of a lesson.
const ASIDE = [MORE, 'Show me', 'Not now', 'Got it', 'Back', 'Cancel']

/** What is on the screen now: a title, short words and the buttons that can be used. */
export function look(app, state) {
  if (state.popup) return tips[state.popup]
  const seen = app.look(state)
  return app.result(state) ? seen : { ...seen, controls: [...seen.controls, { label: MORE, symbol: true }] }
}
export const controls = (app, state) => look(app, state).controls.filter(c => !c.off).map(c => c.label)
const find = (app, state, label) => look(app, state).controls.find(c => c.label === label && !c.off)

function screen(app, state) {
  const { title, texts, controls: all } = look(app, state)
  const on = all.filter(c => c.on).map(c => c.label)
  return { kind: 'screen', title, buttons: controls(app, state), ...(on.length && { on }), texts }
}

export function start(app) {
  const state = { ...app.fresh(), popup: 0, log: [], events: [] }
  return { ...state, events: [{ id: 'E1', ...screen(app, state) }] }
}

/** `events` may be sent for a lesson. `log` holds what was typed and stays in this browser. */
function record(app, state, event, action) {
  const n = state.events.length
  return { ...state, log: [...state.log, { id: 'E' + (n + 1), ...action }],
    events: [...state.events, { id: 'E' + (n + 1), ...event }, { id: 'E' + (n + 2), ...screen(app, state) }] }
}

/** Returns the same state when the press does nothing. */
export function press(app, state, label) {
  const control = find(app, state, label)
  if (!control || control.role === 'field' || app.result(state)) return state
  const patch = label === MORE ? { popup: 1 } : state.popup ? { popup: label === 'Show me' ? 2 : 0 } : app.move(state, label)
  if (!patch) return state
  return record(app, { ...state, ...patch }, { kind: 'tap', label, role: control.role ?? 'button',
    ...(control.symbol && { symbol: true }), ...(control.choice && { choice: control.choice }) }, { label })
}

export function write(app, state, label, value) {
  if (find(app, state, label)?.role !== 'field' || app.result(state)) return state
  const patch = app.write(state, label, value)
  if (!patch) return state
  const last = state.log.at(-1)
  const before = last?.label === label && 'value' in last ? { ...state, log: state.log.slice(0, -1), events: state.events.slice(0, -2) } : state
  return record(app, { ...before, ...patch }, { kind: 'type', label }, { label, value })
}

const same = (a, b) => JSON.stringify(a) === JSON.stringify(b)
/** True only when this attempt itself reached the goal. */
export const reached = (app, state, goal) => Boolean(app.result(state)) && same(app.result(state), goal)

/** The buttons that are right to press now. More than one means the learner chooses. */
export const wants = (app, state, goal) => app.result(state) ? [] : state.popup ? [state.popup === 1 ? 'Not now' : 'Got it'] : app.wants(state, goal)

/** Every press left until the goal, from wherever the learner is. */
export function path(app, state, goal) {
  const out = []
  while (!app.result(state) && out.length < 40) {
    const [label] = wants(app, state, goal)
    const next = find(app, state, label)?.role === 'field' ? write(app, state, label, app.example[label]) : press(app, state, label)
    if (next === state) throw Error('no way on from ' + look(app, state).title + ' with ' + label)
    out.push(label)
    state = next
  }
  return out
}

/** One press while practising. The last button waits until everything before it is right. */
export function attempt(app, state, goal, label) {
  const right = wants(app, state, goal)
  if (app.commits.includes(label) && find(app, state, label) && !right.includes(label)) return { state, slip: true, held: true }
  const next = press(app, state, label)
  if (next === state) return { state, slip: false, held: false }
  const closer = path(app, next, goal).length < path(app, state, goal).length
  return { state: next, held: false, slip: !right.includes(label) && !closer && !app.fine?.(next, goal) }
}

export function lessonRequest(app, state) {
  if (!app.result(state) || state.events.length > 79) throw Error('incomplete')
  return { v: 1, app: app.name, locales: ['en', 'hi', 'mr'], events: state.events }
}

/** Refuses an answer, however well formed, unless doing its steps here gives the result that was shown. */
export function verify(app, demo, answer) {
  if (answer?.status !== 'ready' || !app.result(demo) || !answer.steps?.length) return null
  let now = start(app)
  const seen = [look(app, now)], steps = []
  for (const step of answer.steps) {
    const labels = []
    for (const id of step.events) {
      const done = demo.log.find(a => a.id === id)
      if (!done || ASIDE.includes(done.label) || app.aside?.includes(done.label)) return null
      const typed = 'value' in done
      const next = typed ? write(app, now, done.label, done.value) : press(app, now, done.label)
      if (next === now || (!typed && seen.some(s => same(s, look(app, next))))) return null
      now = next
      seen.push(look(app, now))
      labels.push(done.label)
    }
    steps.push({ ...step, controls: labels })
  }
  if (!same(app.result(now), app.result(demo))) return null
  return { ...answer, app, steps, target: app.result(demo) }
}

/** Practice from the app's own rules. Nothing about it comes from the AI, so it must never be called an AI lesson. */
export const localPlan = (app, target, kind = 'local') => target ? { app, target, [kind]: true, goal: app.goal(target) } : null

/** The saved answer is used only with the presses it was made for. */
export function recordedExample(app, { taps, lesson }) {
  const demo = taps.reduce((s, label) => press(app, s, label), start(app))
  const plan = verify(app, demo, lesson)
  return plan && { demo, plan: { ...plan, recorded: true } }
}

export function rescueRequest(state, lesson, locale) {
  const { app, steps, target } = lesson
  const ahead = path(app, state, target).find(label => steps.some(s => s.controls.includes(label)))
  const seen = look(app, state)
  return { v: 1, app: app.name, locale, goal: lesson.goal[locale], practised: false,
    current: Math.max(0, steps.findIndex(s => s.controls.includes(ahead))) + 1,
    steps: steps.map(s => ({ say: s.say[locale], controls: s.controls })),
    recent: state.log.slice(-6).map(a => a.label),
    screen: { title: seen.title, texts: seen.texts, canScroll: false,
      controls: seen.controls.filter(c => !c.off).map(c => ({ label: c.label, role: c.role ?? 'button', on: c.on === true, filled: c.filled === true, symbol: c.symbol === true })) } }
}

/** The AI's words are used only if its button really leads back. */
export function rescueCue(request, answer, right) {
  if (answer?.do !== 'tap' || !right.includes(request.screen.controls[answer.control - 1]?.label)) return null
  return answer.say || null
}
