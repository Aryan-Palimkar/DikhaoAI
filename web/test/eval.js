// Runs the cases through the real AI: npm run eval [lesson|rescue]
import { existsSync } from 'node:fs'
const env = new URL('../.env.local', import.meta.url)
if (existsSync(env)) process.loadEnvFile(env)
const { makeLesson, rescue } = await import('../lib/ai.js')
const { lessons, rescues } = await import('./cases.js')

async function lesson(c) {
  const r = await makeLesson({ v: 1, locales: ['hi', 'en'], app: c.app, events: c.events })
  const bad = []
  if (![c.want.status].flat().includes(r.status)) bad.push(`status ${r.status}`)
  const left = r.ignored.flatMap((x) => x.events)
  if (r.status === 'ready' && c.want.ignored) for (const id of c.want.ignored) if (!left.includes(id)) bad.push(`taught the slip ${id}`)
  if (r.status === 'ready' && c.want.ignored?.length === 0 && left.length) bad.push(`ignored ${left}`)
  if (c.want.groups && JSON.stringify(r.steps.map((s) => s.events)) !== JSON.stringify(c.want.groups)) bad.push(`steps ${JSON.stringify(r.steps.map((s) => s.events))}`)
  if (c.want.pressed && JSON.stringify(r.pressed.map((p) => p.label)) !== JSON.stringify(c.want.pressed)) bad.push(`pressed ${JSON.stringify(r.pressed)}`)
  const notes = r.status === 'ready' ? [r.goal.hi, ...r.steps.map((s) => `- ${s.say.hi} (${s.events})`), ...r.ignored.map((x) => `x ${x.events} ${x.reason.en}`)] : [`? ${r.question.hi}`]
  return { r, bad, notes }
}
async function save(c) {
  const { want, name, ...body } = c
  const r = await rescue({ v: 1, locale: 'hi', ...body })
  const target = r.do === 'scroll' ? 'SCROLL' : r.do === 'go_back' ? 'BACK' : r.do === 'nothing' ? 'NOTHING' : c.screen.controls[r.control - 1].label
  const bad = []
  if (!want.what.includes(r.what)) bad.push(`what ${r.what}`)
  if (want.tap.length ? !want.tap.includes(target) : target !== 'NOTHING') bad.push(`pointed at ${target}`)
  if (want.does && !want.does.includes(r.does_step)) bad.push(`does_step ${r.does_step}`)
  if (want.also && JSON.stringify(r.also.map((a) => a.does_step + ' ' + c.screen.controls[a.control - 1].label)) !== JSON.stringify(want.also)) bad.push(`also ${JSON.stringify(r.also)}`)
  if (want.resume && !want.resume.includes(r.resume)) bad.push(`resume ${r.resume}`)
  return { r, bad, notes: [`${r.what} -> ${target}${want.does ? ` (step ${r.does_step})` : ''}, then step ${r.resume}: ${r.say}`] }
}

const pick = process.argv[2]
const only = process.argv[3] ?? '' // part of a case name
const jobs = [...(pick === 'rescue' ? [] : lessons.filter((c) => c.name.includes(only)).map((c) => [lesson, c])), ...(pick === 'lesson' ? [] : rescues.filter((c) => c.name.includes(only)).map((c) => [save, c]))]
const rows = []
let next = 0
await Promise.all(Array.from({ length: Number(process.env.AT_ONCE ?? 2) }, async () => {
  while (next < jobs.length) {
    const i = next++
    const [run, c] = jobs[i]
    rows[i] = { c, run, ...(await run(c).catch((e) => ({ r: {}, bad: [e.message], notes: [] }))) }
  }
}))
for (const { c, r, bad, notes } of rows) {
  console.log(`${bad.length ? 'FAIL' : 'ok  '} ${c.name} [${r.model ?? '-'} ${r.ms ?? '-'}ms]${bad.length ? ' <<< ' + bad.join('; ') : ''}`)
  if (r.rejected?.length) console.log('     retried after:', r.rejected.join(' | '))
  for (const n of notes) console.log('    ', n)
}
for (const [name, run] of [['lesson', lesson], ['rescue', save]]) {
  const mine = rows.filter((x) => x.run === run)
  const ms = mine.map((x) => x.r.ms).filter(Boolean).sort((a, b) => a - b)
  if (mine.length) console.log(`${name}: ${mine.filter((x) => !x.bad.length).length}/${mine.length} passed, median ${ms[ms.length >> 1]}ms, slowest ${ms.at(-1)}ms`)
}
process.exitCode = rows.some((x) => x.bad.length) ? 1 : 0
