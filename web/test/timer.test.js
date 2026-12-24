import { test } from 'node:test'
import assert from 'node:assert/strict'
import { fresh, press, nextKey, lessonRequest, verify, rescueRequest, rescueCue, display } from '../public/timer.js'
import { cleanLessonRequest, cleanRescueRequest, detours } from '../lib/contract.js'

const demo = (...taps) => taps.reduce(press, fresh())
const run = demo('Stopwatch', 'Timer', '5', '00', 'Start')
const step = (...events) => ({ events, say: { en: 'Next step' } })
const answer = { status: 'ready', goal: { en: 'Five minutes' }, steps: [step('E4'), step('E6','E8'), step('E10')] }

test('web demonstrations pass the Android endpoint schema and keep the detour for review', () => {
  const data = cleanLessonRequest(lessonRequest(run, 'mr'))
  assert.deepEqual(data.locales, ['en', 'hi', 'mr'])
  assert.ok(detours(data.events).certain.includes('E2'))
  assert.equal(verify(run, answer).digits, '500')
})

test('the proposed lesson must reproduce the demonstrated time and start it', () => {
  assert.equal(verify(run, { ...answer, steps: [step('E4','E6','E10')] }), null)
  assert.equal(verify(run, { ...answer, steps: [step('E4','E6','E8')] }), null)
  assert.equal(verify(run, { ...answer, steps: [step('E2','E4','E6','E8','E10')] }), null)
  assert.equal(verify(run, { status: 'clarify' }), null)
  assert.equal(verify(demo('Stopwatch','Timer','7','00','Start'), answer).digits, '700')
})

test('invalid seconds and unfinished tasks cannot start a lesson', () => {
  for (const digits of ['', '60', '9999']) {
    const timer = demo('Timer', ...digits, 'Start')
    assert.equal(timer.running, false)
    assert.throws(() => lessonRequest(timer, 'hi'))
  }
})

test('wrong tab and wrong digits use only verified visible recovery controls', () => {
  assert.equal(nextKey(demo('Stopwatch'), '500'), 'Timer')
  const wrong = demo('Timer','7')
  assert.equal(nextKey(wrong, '500'), 'Backspace')
  const request = rescueRequest(wrong, verify(run, answer), 'en')
  const data = cleanRescueRequest(request)
  const control = data.screen.controls.find(c => c.label === 'Backspace').n
  assert.equal(rescueCue(request, { do: 'tap', control, say: 'Erase once' }, 'Backspace'), 'Erase once')
  assert.equal(rescueCue(request, { do: 'tap', control: 1, say: 'Other' }, 'Backspace'), null)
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
