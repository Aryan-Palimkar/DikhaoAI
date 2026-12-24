// The browser is a controlled exercise. It only knows its own tabs, keys and timer.
export const tabs = ['Clock', 'Timer', 'Stopwatch']
export const keys = ['1','2','3','4','5','6','7','8','9','00','0','Backspace']
export const display = digits => digits.padStart(4, '0').replace(/(\d\d)(\d\d)/, '$1:$2')
export const seconds = digits => Math.floor(Number(digits) / 100) * 60 + Number(digits) % 100
const valid = digits => Number(digits) > 0 && Number(digits) % 100 < 60
const role = label => tabs.includes(label) ? 'tab' : keys.includes(label) ? 'key' : 'button'

export function controls(state) {
  const { tab, digits, running } = state
  if (tab !== 'Timer') return tabs
  return [...tabs, ...(running ? [] : [...keys, ...(valid(digits) ? ['Start'] : [])])]
}

function screen(state) {
  const value = display(state.digits)
  return { kind: 'screen', title: state.tab, buttons: controls(state), on: [state.tab],
    texts: state.tab !== 'Timer' ? [] : [state.running ? value + ' countdown started' : value + ' (minutes:seconds)'] }
}

export function fresh() {
  const state = { tab: 'Clock', digits: '', running: false, events: [] }
  return { ...state, events: [{ id: 'E1', ...screen(state) }] }
}

export function press(state, label) {
  if (state.running || !controls(state).includes(label) || label === state.tab) return state
  const next = { ...state }
  if (tabs.includes(label)) next.tab = label
  else if (label === 'Start') next.running = true
  else if (label === 'Backspace') next.digits = state.digits.slice(0, -1)
  else {
    const digits = (state.digits + label).replace(/^0+/, '')
    if (digits.length > 4) return state
    next.digits = digits
  }
  if (next.tab === state.tab && next.digits === state.digits && !next.running) return state
  const n = state.events.length
  next.events = [...state.events, { id: 'E' + (n + 1), kind: 'tap', label, role: role(label) },
    { id: 'E' + (n + 2), ...screen(next) }]
  return next
}

export function lessonRequest(state) {
  if (!state.running || state.events.length > 79) throw Error('incomplete')
  return { v: 1, app: 'Practice Clock', locales: ['en', 'hi', 'mr'], events: state.events }
}

// Reject even a schema-valid answer if its proposed actions do not reproduce this exact timer.
export function verify(demo, answer) {
  if (answer?.status !== 'ready' || !demo.running || !answer.steps?.length) return null
  let replay = fresh()
  const steps = []
  for (const step of answer.steps) {
    const labels = []
    for (const id of step.events) {
      const action = demo.events.find(e => e.id === id && e.kind === 'tap')
      if (!action || ['Backspace', 'Stopwatch', 'Clock'].includes(action.label)) return null
      const next = press(replay, action.label)
      if (next === replay) return null
      replay = next
      labels.push(action.label)
    }
    steps.push({ ...step, controls: labels })
  }
  if (!replay.running || replay.digits !== demo.digits) return null
  return { ...answer, steps, digits: demo.digits, sample: false }
}

export function nextKey(state, goal) {
  if (state.tab !== 'Timer') return 'Timer'
  if (!goal.startsWith(state.digits)) return 'Backspace'
  if (state.digits === goal) return 'Start'
  const rest = goal.slice(state.digits.length)
  return rest.startsWith('00') ? '00' : rest[0]
}

export function recordedExample({ taps, lesson }) {
  const demo = taps.reduce(press, fresh())
  const checked = verify(demo, lesson)
  if (!checked) return null
  return { demo, plan: { ...checked, recorded: true } }
}

// A device-local exercise for any duration. It contains no interpretation of the teacher's actions.
export function localPlan(state) {
  if (!state.running) return null
  const time = display(state.digits)
  return { digits: state.digits, local: true, goal: {
    en: 'Start a ' + time + ' timer', hi: time + ' का टाइमर लगाएँ', mr: time + ' चा टाइमर लावा',
  } }
}

export function remaining(digits, elapsedMs) {
  const left = Math.max(0, seconds(digits) - Math.floor(Math.max(0, elapsedMs) / 1000))
  return display(String(Math.floor(left / 60) * 100 + left % 60))
}

export function rescueRequest(state, lesson, locale) {
  const current = state.tab !== 'Timer' ? 1 : state.digits === lesson.digits ? lesson.steps.length : Math.min(2, lesson.steps.length)
  return { v: 1, app: 'Practice Clock', locale, goal: lesson.goal[locale], current, practised: false,
    steps: lesson.steps.map(s => ({ say: s.say[locale], controls: s.controls })),
    recent: state.events.filter(e => e.kind === 'tap').slice(-6).map(e => e.label),
    screen: { title: state.tab, texts: screen(state).texts, canScroll: false,
      controls: controls(state).map(label => ({ label, role: role(label), on: label === state.tab })) } }
}

export function rescueCue(request, answer, expected) {
  if (answer?.do !== 'tap' || request.screen.controls[answer.control - 1]?.label !== expected) return null
  return answer.say || null
}
