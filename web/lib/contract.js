// What the phone may send, what the AI may return, and the checks between them.

export const LOCALES = { hi: 'simple spoken Hindi in Devanagari', en: 'simple English', mr: 'simple spoken Marathi in Devanagari' }
const ROLES = ['button', 'tab', 'field', 'switch', 'item', 'key']
export class BadRequest extends Error {}

const need = (ok, message) => { if (!ok) throw new BadRequest(message) }

/** Short on-screen words only. The phone already removes private text; this is a second net. */
export function cleanText(value, max = 60) {
  if (typeof value !== 'string') return ''
  return value
    .replace(/[\p{Cc}\p{Cf}\s]+/gu, ' ')
    .replace(/\S+@\S+/g, '[email]')
    .replace(/https?:\/\/\S+/gi, '[link]')
    .replace(/(?:\d[ -]?){6,}/g, '[number] ')
    .trim()
    .slice(0, max)
}
const texts = (list, max) => (Array.isArray(list) ? list : []).slice(0, max).map((t) => cleanText(t)).filter(Boolean)
const role = (r) => (ROLES.includes(r) ? r : 'button')
const whole = (n, min, max) => Number.isInteger(n) && n >= min && n <= max

export function cleanLessonRequest(body) {
  need(body?.v === 1, 'v must be 1')
  const locales = [...new Set(Array.isArray(body.locales) ? body.locales : [])].filter((l) => Object.hasOwn(LOCALES, l))
  need(locales.length, 'locales must name a supported language')
  need(Array.isArray(body.events) && whole(body.events.length, 1, 80), 'events must hold 1 to 80 items')
  const events = body.events.map((e, i) => {
    const id = `E${i + 1}`
    need(e?.id === id, `event ${i + 1} must have id ${id}`)
    if (e.kind === 'tap') return { id, kind: 'tap', label: cleanText(e.label) || '[no name]', role: role(e.role), ...(e.symbol === true && { symbol: true }), ...(['person', 'own'].includes(e.choice) && { choice: e.choice }) }
    if (e.kind === 'type') return { id, kind: 'type', field: cleanText(e.label) || '[no name]' }
    if (e.kind === 'missed') return { id, kind: 'missed' }
    if (e.kind === 'screen') {
      const on = texts(e.on, 12)
      return { id, kind: 'screen', title: cleanText(e.title), buttons: texts(e.buttons, 40), ...(on.length && { on }), texts: texts(e.texts, 12) }
    }
    throw new BadRequest(`${id} has an unknown kind`)
  })
  return { app: cleanText(body.app, 40), locales, events }
}

const ids = (description) => ({ type: 'array', items: { type: 'string' }, description })
const spoken = (locales, description) => ({
  type: 'object',
  description,
  properties: Object.fromEntries(locales.map((l) => [l, { type: 'string', description: LOCALES[l] }])),
  required: locales,
})

export const lessonSchema = (locales) => ({
  type: 'object',
  properties: {
    last_screen: { type: 'string', description: 'In English: what the last screen shows, and whether a button that would complete the task, such as Start, Save or Done, is still waiting there' },
    pressed: {
      type: 'array',
      description: 'One entry for each missed event',
      items: { type: 'object', properties: { id: { type: 'string' }, label: { type: 'string', description: 'The exact button from the screen just before it that explains the change, or empty if the screen changed by itself' } }, required: ['id', 'label'] },
    },
    status: { type: 'string', enum: ['ready', 'clarify', 'unsupported'] },
    goal: spoken(locales, 'What the learner will be able to do, as a short title. Include the value if one matters.'),
    question: spoken(locales, 'Only for clarify or unsupported: one kind question to the family member. Otherwise empty.'),
    steps: {
      type: 'array',
      items: {
        type: 'object',
        properties: {
          events: ids('IDs such as E4 of the tap or type events this step repeats, in order. Never button names.'),
          say: spoken(locales, 'One short spoken instruction to the learner'),
          why: spoken(locales, 'Why this step is needed, said to the family member'),
        },
        required: ['events', 'say', 'why'],
      },
    },
    ignored: {
      type: 'array',
      items: { type: 'object', properties: { events: ids('IDs such as E4 of tap or type events left out for the same reason'), reason: spoken(locales, 'Why, without blame') }, required: ['events', 'reason'] },
    },
    success: spoken(locales, 'What to tell the learner when they finish. Otherwise empty.'),
  },
  required: ['last_screen', 'pressed', 'status', 'goal', 'question', 'steps', 'ignored', 'success'],
})

const inWords = (text) => String(text).toLowerCase().split(/[^\p{L}\p{M}]+/u).filter((w) => w.length >= 4)

/**
 * The button that fits a press nobody reported, from what came next: a menu that shows it as the present choice, or a page that speaks of the
 * same thing, as "Sending…" does after Send. Null when nothing fits, or more than one does.
 */
export function likely(events, id) {
  const i = events.findIndex((e) => e.id === id)
  const before = events.slice(0, i).findLast((e) => e.kind === 'screen'), next = events.slice(i + 1).find((e) => e.kind === 'screen')
  if (!before || !next) return null
  const known = [...new Set(before.buttons)].filter((b) => !b.startsWith('['))
  const chosen = (next.on ?? []).filter((l) => known.includes(l))
  if (next.buttons.length <= 6 && chosen.length === 1) return chosen[0]
  const all = [next.title, ...next.buttons, ...next.texts].filter((l) => l && !before.buttons.includes(l) && !before.texts.includes(l)).flatMap(inWords)
  // A word that is all over the next page, such as "minutes" on a clock, says nothing about what was pressed.
  const fresh = all.filter((w) => all.filter((x) => x === w).length <= 3)
  const same = (w, o) => w === o || w.startsWith(o) || o.startsWith(w)
  // A name that fits as a whole, such as "Gallery", says more than one with a word in common.
  const score = (b) => { const own = inWords(b); return fresh.filter((w) => own.some((o) => same(w, o))).length * own.filter((o) => fresh.some((w) => same(w, o))).length / (own.length || 1) }
  const best = known.filter((b) => !/\d/.test(b)).map((b) => [b, score(b)]).filter(([, n]) => n > 0).sort((a, b) => b[1] - a[1])
  return best.length && (best.length === 1 || best[0][1] > best[1][1]) ? best[0][0] : null
}

// A picture has no words on it, so its name is said without quoting it. A private thing is the learner's own choice.
const PRESS = {
  hi: (name, picture) => (!name ? 'अपनी पसंद चुनिए।' : picture ? `${name} वाला बटन दबाइए।` : `'${name}' दबाइए।`),
  en: (name, picture) => (!name ? 'Choose the one you want.' : picture ? `Press the ${name} button.` : `Press '${name}'.`),
  mr: (name, picture) => (!name ? 'तुमची निवड करा.' : picture ? `${name} चे बटण दाबा.` : `'${name}' दाबा.`),
}

/**
 * The button meant by a name that was not copied exactly. On a page of things without names that may be sent, such as photos,
 * a name that is nowhere on it can only be one of those.
 */
function meant(name, buttons) {
  if (!name || buttons.includes(name)) return name
  const low = name.toLowerCase().trim()
  const near = buttons.filter((b) => b.toLowerCase() === low || b.toLowerCase().replace(/^\(|\)$/g, '') === low)
  return near.length === 1 ? near[0] : buttons.includes('[private]') ? '[private]' : name
}

/** The learner sees one circle at a time, so a step with two buttons becomes two steps. */
function oneEach(step, byId, pressed) {
  const isPress = (id) => { const e = byId.get(id); return e && e.kind !== 'type' && e.role !== 'key' && e.role !== 'field' }
  if (step.events.filter(isPress).length < 2) return [step]
  const parts = []
  for (const id of step.events) if (!parts.length || isPress(id) || isPress(parts.at(-1).at(-1))) parts.push([id]); else parts.at(-1).push(id)
  return parts.map((events) => {
    const e = byId.get(events.at(-1)), label = pressed(e) ?? ''
    if (!isPress(events.at(-1))) return { ...step, events }
    const name = /^\[/.test(label) ? '' : label.replace(/^\(|\)$/g, '')
    return { ...step, events, say: Object.fromEntries(Object.keys(step.say ?? {}).map((l) => [l, PRESS[l](name, e.symbol || label.startsWith('('))])) }
  })
}

/** Models sometimes write "E4, E5" as one ID, or list screens as left out. Neither changes the meaning. */
export function tidyLesson(draft, events) {
  const split = (list) => (Array.isArray(list) ? list : []).flatMap((id) => String(id).match(/E\d+/g) ?? [String(id)])
  const screens = new Set(events.filter((e) => e.kind === 'screen').map((e) => e.id))
  const byId = new Map(events.map((e) => [e.id, e]))
  for (const p of Array.isArray(draft.pressed) ? draft.pressed : []) {
    const before = events.findLast((x) => x.kind === 'screen' && order(x.id) < order(p.id))
    if (before) p.label = meant(p.label, before.buttons)
  }
  // A press that nobody reported and the AI forgot to mention would leave a hole in the lesson. Put it back where it happened.
  if (draft.status === 'ready' && Array.isArray(draft.pressed)) {
    const told = new Set([...(draft.steps ?? []), ...(draft.ignored ?? [])].flatMap((x) => split(x.events)))
    for (const e of events) {
      if (e.kind !== 'missed' || told.has(e.id)) continue
      const said = draft.pressed.find((p) => p.id === e.id)
      if (said && !said.label) continue
      const before = events.findLast((x) => x.kind === 'screen' && order(x.id) < order(e.id))
      const label = said?.label ?? likely(events, e.id) ?? (before?.buttons.includes('[private]') ? '[private]' : null)
      if (!label) continue
      if (!said) draft.pressed.push({ id: e.id, label })
      const name = label.startsWith('[') ? '' : label.replace(/^\(|\)$/g, '')
      const words = (of) => Object.fromEntries(Object.keys(draft.goal ?? {}).map((l) => [l, of(l)]))
      draft.steps.push({ events: [e.id], say: words((l) => PRESS[l](name, label.startsWith('('))), why: words((l) => ({ hi: 'दिखाते समय यह भी किया गया था।', en: 'This was also done while showing the task.', mr: 'दाखवताना हेही केले होते.' })[l]) })
    }
    draft.steps.sort((a, b) => order(split(a.events)[0] ?? 'E0') - order(split(b.events)[0] ?? 'E0'))
  }
  // A screen that changed by itself is neither a step nor a slip. Nor is a slow result of the button pressed just before.
  const pressed = (e) => (e.kind === 'missed' ? draft.pressed?.find((p) => p.id === e.id)?.label : e.label)
  const acts = events.filter((e) => e.kind !== 'screen')
  const itself = new Set(acts.filter((e, i) => e.kind === 'missed' && (!pressed(e) || (acts[i - 1]?.kind === 'tap' && pressed(e) === acts[i - 1].label))).map((e) => e.id))
  draft.steps = (draft.steps ?? []).map((s) => ({ ...s, events: split(s.events).filter((id) => !itself.has(id)) })).filter((s) => s.events.length || !itself.size)
    .flatMap((s) => oneEach(s, byId, pressed))
  draft.ignored = (draft.ignored ?? []).map((x) => ({ ...x, events: split(x.events).filter((id) => !screens.has(id) && !itself.has(id)) })).filter((x) => x.events.length)
  return draft
}

const quoted = (say) => [...String(say).matchAll(/['‘"“]([^'’"”]+)['’"”]/g)].map((m) => m[1].trim().toLowerCase())

/**
 * Slips that can be proved without AI: a tab left for another tab, and tabs or keys that ended where they started,
 * such as a number typed and erased. Other round trips are only pointed out, since a setting may have changed on the way.
 */
export function detours(events) {
  const certain = new Set(), possible = new Set()
  const look = (e) => JSON.stringify([e.title, e.buttons, e.on, e.texts])
  const acts = events.filter((e) => e.kind !== 'screen')
  acts.forEach((e, i) => { if (e.role === 'tab' && acts[i + 1]?.role === 'tab') certain.add(e.id) })
  events.forEach((from, i) => {
    if (from.kind !== 'screen') return
    const back = events.findIndex((e, j) => j > i && e.kind === 'screen' && look(e) === look(from))
    if (back < 0) return
    const between = events.slice(i + 1, back)
    const done = between.filter((e) => e.kind !== 'screen')
    if (!between.some((e) => e.kind === 'screen') || done.some((e) => e.kind === 'type') || back > order(acts.at(-1)?.id) - 1) return
    for (const e of done) (done.every((x) => x.role === 'tab' || x.role === 'key') ? certain : possible).add(e.id)
  })
  return { certain: [...certain], possible: [...possible].filter((id) => !certain.has(id)) }
}

const order = (id) => Number(String(id).slice(1))

/** Reasons a lesson cannot be trusted. Empty means every step repeats something that really happened. */
export function lessonProblems(draft, events, locales) {
  const out = []
  const byId = new Map(events.map((e) => [e.id, e]))
  const written = (t, where) => { for (const l of locales) if (!t?.[l]?.trim() || t[l].length > 240) out.push(`${where} is missing or too long in ${l}`); else if (!inLanguage(t[l], l)) out.push(`${where} for ${l} is in another language`) }
  if (draft?.status === 'clarify' || draft?.status === 'unsupported') { written(draft.question, 'question'); return out }
  if (draft?.status !== 'ready') return ['unknown status']

  written(draft.goal, 'goal')
  written(draft.success, 'success')
  if (!draft.steps?.length || draft.steps.length > 20) out.push('a lesson needs 1 to 20 steps')
  const used = []
  draft.steps?.forEach((s, i) => {
    written(s.say, `step ${i + 1} say`)
    written(s.why, `step ${i + 1} why`)
    if (!s.events?.length) out.push(`step ${i + 1} repeats nothing`)
    const presses = (s.events ?? []).map((id) => byId.get(id)).filter((e) => e && e.kind !== 'type' && e.role !== 'key' && e.role !== 'field')
    if (presses.length > 1) out.push(`step ${i + 1} asks for ${presses.length} buttons at once; give ${presses.map((e) => e.id).join(' and ')} a step each`)
    if (s.events?.filter((id) => byId.get(id)?.role === 'tab').length > 1) out.push(`step ${i + 1} opens two tabs; ignore the one that was left`)
    for (const id of s.events ?? []) {
      const e = byId.get(id)
      if (!e) out.push(`step ${i + 1} uses ${id}, which did not happen`)
      else if (e.kind === 'screen') out.push(`step ${i + 1} uses ${id}, which is a screen and not an action`)
      else used.push(id)
      if (e?.symbol) for (const l of locales) if (quoted(s.say?.[l]).includes(e.label.toLowerCase())) out.push(`step ${i + 1} quotes "${e.label}", which cannot be seen on its button; say what the button does`)
    }
  })
  if (used.some((id, i) => i && order(id) <= order(used[i - 1]))) out.push('steps repeat an action or are out of order')
  for (const id of detours(events).certain) if (used.includes(id)) out.push(`${id} was undone or left straight away, so it belongs in ignored`)
  for (const e of events) {
    if (e.kind !== 'missed' || !used.includes(e.id)) continue
    const label = draft.pressed?.find((p) => p.id === e.id)?.label
    const before = events.findLast((x) => x.kind === 'screen' && order(x.id) < order(e.id))
    if (!before?.buttons.includes(label)) out.push(`pressed for ${e.id} must be one of the buttons on ${before?.id}, exactly as written`)
  }
  for (const item of draft.ignored ?? []) written(item.reason, 'ignored reason')
  const skipped = new Set((draft.ignored ?? []).flatMap((x) => x.events))
  for (const id of skipped) if (!byId.has(id)) out.push(`ignored ${id} did not happen`)
  for (const e of events) {
    if (e.kind === 'screen') continue
    if (!used.includes(e.id) && !skipped.has(e.id) && e.kind !== 'missed') out.push(`${e.id} is neither taught nor ignored`)
    if (used.includes(e.id) && skipped.has(e.id)) out.push(`${e.id} is both taught and ignored`)
  }
  if (!events.some((e) => e.kind === 'screen' && order(e.id) > order(used.at(-1)))) out.push('no screen was seen after the last step, so the task may not be finished')
  return out
}

export function cleanRescueRequest(body) {
  need(body?.v === 1, 'v must be 1')
  need(Object.hasOwn(LOCALES, body.locale), 'unsupported locale')
  need(Array.isArray(body.steps) && whole(body.steps.length, 1, 20), 'steps must hold 1 to 20 items')
  need(whole(body.current, 1, body.steps.length), 'current must be a step number')
  const s = body.screen
  need(Array.isArray(s?.controls) && s.controls.length <= 60, 'screen.controls must hold up to 60 items')
  const steps = body.steps.map((x, i) => ({ step: i + 1, do: cleanText(x?.say, 160), controls: texts(x?.controls, 8), ...(body.otherPhone === true && x?.types === true && { types: true }) }))
  const risky = (label) => RISKY.test(label) && !steps.some((x) => x.controls.includes(label))
  return {
    app: cleanText(body.app, 40),
    locale: body.locale,
    goal: cleanText(body.goal, 120),
    steps,
    current: body.current,
    practised: body.practised === true,
    ...(body.otherPhone === true && { other_phone: true }),
    ...(body.oldResult === true && { old_result: true }),
    recent: texts(body.recent, 6),
    screen: {
      title: cleanText(s.title),
      canScroll: s.canScroll === true,
      texts: texts(s.texts, 15),
      controls: s.controls.map((c, i) => ({
        n: i + 1,
        label: cleanText(c?.label) || '[no name]',
        role: role(c?.role),
        ...(c?.on === true && { on: true }),
        ...(c?.filled === true && { filled: true }),
        ...(c?.symbol === true && { symbol: true }),
        ...((risky(cleanText(c?.label)) || !allowed({ label: cleanText(c?.label), role: role(c?.role) }, steps, body)) && { avoid: true }),
      })),
    },
  }
}

export const rescueSchema = (locale, otherPhone = false, choices = true) => ({
  type: 'object',
  properties: {
    compare: { type: 'string', description: 'In English: the value and state the goal needs, then the value and state on this screen, and whether they match exactly, including the unit' },
    what: { type: 'string', enum: ['on_track', 'wrong_place', 'wrong_value', 'popup', 'finished', 'not_sure'] },
    do: { type: 'string', enum: choices ? ['tap', 'type', 'scroll', 'go_back', 'nothing'] : ['go_back', 'scroll', 'nothing'] },
    control: { type: 'integer', description: 'The n of the control to tap or type in, or 0' },
    resume: { type: 'integer', description: 'The step number to continue from once this is done' },
    ...(otherPhone && { does_step: { type: 'integer', description: 'The taught step that pressing this control completes on this phone, or 0 if it completes none' }, also: { type: 'array', description: 'Later taught steps whose button or field is already on this screen too', items: { type: 'object', properties: { does_step: { type: 'integer' }, control: { type: 'integer' } }, required: ['does_step', 'control'] } } }),
    say: { type: 'string', description: `One or two short spoken sentences to the learner in ${LOCALES[locale]}` },
  },
  required: ['compare', 'what', 'do', 'control', 'resume', ...(otherPhone ? ['does_step', 'also'] : []), 'say'],
})

// Dikhao never points at these unless the family member's own lesson includes that button.
const RISKY = /\b(pay|buy|purchase|subscribe|send|transfer|uninstall|erase|reset|delete|remove|install|block|sign ?out|log ?out)\b|भुगतान|खरीद|भेज|हटा|मिटा|डिलीट|इंस्टॉल|रीसेट|ब्लॉक|काढ|पाठव/i

/** Buttons that only lead back or close something. Safe to point at even though nobody taught them. */
const WAY_BACK = /^(navigate up|back|go back|close\b.*|cancel|dismiss|not now|no thanks|no,? thanks|skip|later|maybe later|got it|ok|okay|done|वापस.*|पीछे.*|ऊपर नेविगेट करें|बंद करें|रद्द करें|अभी नहीं|नहीं,? धन्यवाद|छोड़ें|बाद में|ठीक है|समझ गए?|मागे.*|बंद करा|रद्द करा|आता नको)$/i
const NEW_ENTRY = /^(add|new|create|नया|नई|जोड़ें|नवीन)\b|जोड़ें$/i

/**
 * What the AI may choose from. It ranks known ways forward or back and never invents one, because on an unfamiliar page a likely-looking
 * button can do harm: "Edit contact" is not the way to add a contact. On another phone names differ, so there it chooses by meaning.
 */
function allowed(control, steps, body) {
  if (body.otherPhone === true) return true
  const { label } = control
  const step = steps.find((s) => s.controls.includes(label))?.step
  // In a small question such as "Discard changes?", Save belongs to a step she has not reached yet.
  if (step > body.current && body.screen.controls.length <= 4) return false
  if (step || control.role === 'tab' || WAY_BACK.test(label)) return true
  if (control.role === 'key') return true
  // Starting a fresh entry is right only when a value has to be entered again.
  const values = steps.some((s) => s.controls.some((c) => /^\d{1,2}$|\d/.test(c)))
  return NEW_ENTRY.test(label) && (body.oldResult === true || values)
}

const BLAME = /गलत|ग़लत|गलती|चूक|सही जगह पर नहीं|not (in|on) the right|\b(wrong|mistake|incorrect)\b/i

/** True when the words are in the learner's language. Button names keep their own script, so they are left out. */
export function inLanguage(text, locale) {
  const own = String(text).replace(/['‘"“][^'’"”]*['’"”]/g, '')
  // A single Devanagari letter is insufficient if another script leaked into a word.
  const letters = own.replace(/\P{Letter}/gu, '')
  if (!letters || /[^\p{Script=Latin}\p{Script=Devanagari}]/u.test(letters)) return false
  const devanagari = /\p{Script=Devanagari}/u.test(letters)
  return locale === 'en' ? !devanagari : devanagari
}

const KIND = {
  hi: (name) => `कोई बात नहीं। ${name ? `'${name}' दबाइए।` : 'एक बार पीछे जाइए।'}`,
  en: (name) => `That's okay. ${name ? `Press '${name}'.` : 'Go back once.'}`,
  mr: (name) => `काही हरकत नाही. ${name ? `'${name}' दाबा.` : 'एकदा मागे जा.'}`,
}

/** A right answer in unkind words is still right. Keep what to do and change the words, instead of making the learner wait for another. */
export function tidyRescue(answer, request) {
  // Going back presses nothing on the screen, whatever number came along.
  if (answer?.do === 'go_back' || answer?.do === 'scroll') answer.control = 0
  const control = request.screen.controls[answer?.control - 1]
  if ((BLAME.test(answer?.say) || !inLanguage(answer?.say, request.locale)) && (answer.do === 'go_back' || (['tap', 'type'].includes(answer.do) && control && !control.label.startsWith('['))))
    answer.say = KIND[request.locale](answer.do === 'go_back' ? '' : control.label)
  // Pressing a taught button means being at its step, whatever number the AI gave.
  const taught = control && request.steps.filter((s) => s.controls.includes(control.label)).sort((a, b) => Math.abs(a.step - request.current) - Math.abs(b.step - request.current))[0]
  if (taught) answer.resume = taught.step
  if (request.other_phone && answer) {
    if (!control && ['tap', 'type'].includes(answer.do)) Object.assign(answer, { what: 'not_sure', do: 'nothing', control: 0 })
    const presses = answer.do === 'tap' || answer.do === 'type'
    if (!presses) answer.does_step = 0
    // "Fine, and then go on from the next step" says the same thing as "this does the current step".
    else if (!answer.does_step && answer.what === 'on_track' && answer.resume === request.current + 1) answer.does_step = request.current
    // A button with another value or of another kind is no match. Saying so at once is better than a long wait for a second opinion.
    if (answer.does_step && matchProblems(answer, request).length)
      Object.assign(answer, { what: 'not_sure', do: 'nothing', control: 0, does_step: 0, say: { hi: 'यह बटन मुझे यहाँ नहीं मिल रहा।', en: 'I cannot find that button here.', mr: 'ते बटण मला इथे सापडत नाही.' }[request.locale] })
    answer.resume = answer.does_step || request.current
    // Extra matches are a bonus. A doubtful one is dropped, not a reason to reject the answer.
    const seen = new Set([answer.control])
    answer.also = (answer.does_step && Array.isArray(answer.also) ? answer.also : []).filter((a) => {
      const ok = a.does_step > answer.does_step && request.screen.controls[a.control - 1] && !request.screen.controls[a.control - 1].avoid && !seen.has(a.control) && !matchProblems({ ...a, do: 'tap' }, request).length
      if (ok) seen.add(a.control)
      return ok
    })
  }
  // "All fine, nothing to do" after the last step means finished. The phone still checks this itself.
  if (answer?.what === 'on_track' && answer.do === 'nothing' && request.practised && request.current === request.steps.length) answer.what = 'finished'
  return answer
}

const DEVANAGARI = '०१२३४५६७८९'
/** The numbers in a name, so that "6 o'clock" and "०६ बजे" agree. */
const numbers = (text) => (String(text).replace(/[०-९]/g, (d) => DEVANAGARI.indexOf(d)).match(/\d+/g) ?? []).map(Number).join()

/** A step taught on another phone may only become a button of the same kind, with the same value. */
function matchProblems(answer, request) {
  const { does_step: step } = answer
  const c = request.screen.controls[answer.control - 1]
  if (!Number.isInteger(step) || step < 0 || step > request.steps.length) return ['does_step is not a step']
  if (!step) return answer.what === 'on_track' && ['tap', 'type'].includes(answer.do) ? ['if the control does a taught step, give it in does_step; if it is an extra button on this phone, use wrong_place or popup'] : []
  if (!c) return []
  const taught = request.steps[step - 1]
  const out = []
  if (c.label.startsWith('[')) out.push('a hidden name cannot stand for a taught step')
  if (taught.types && c.role !== 'field') out.push(`step ${step} is typing, so it needs a field`)
  if (!taught.types && c.role === 'field') out.push(`step ${step} is a press, not typing`)
  if (taught.controls.length && !taught.controls.some((t) => numbers(t) === numbers(c.label))) out.push(`step ${step} is "${taught.controls.join(', ')}", but "${c.label}" has another value`)
  return out
}

export function rescueProblems(answer, request) {
  const out = request.other_phone ? matchProblems(answer ?? {}, request) : []
  const { controls } = request.screen
  if (!answer?.say?.trim() || answer.say.length > 260) out.push('say is missing or too long')
  if (answer?.say && !inLanguage(answer.say, request.locale)) out.push(`say must be in ${LOCALES[request.locale]}`)
  if (BLAME.test(answer?.say)) out.push('say blames the learner; describe where they are instead')
  if (answer?.what === 'finished' && !request.practised) out.push('they have not done the steps yet, so the result on the screen is an old one; find the control that starts the task again')
  if (!whole(answer?.resume, 1, request.steps.length)) out.push('resume is not a step')
  if (answer?.do === 'tap' || answer?.do === 'type') {
    const c = controls[answer.control - 1]
    if (!c) out.push('control is not on the screen')
    else {
      if (c.avoid) out.push(`"${c.label}" is not a taught button or a way back`)
      const named = quoted(answer.say)
      if (named.length && !c.symbol && !answer.say.toLowerCase().includes(c.label.toLowerCase()) && !c.label.startsWith('[') && !named.includes(c.label.toLowerCase())) out.push(`say names "${named[0]}" but control is "${c.label}"`)
      if (answer.do === 'type' && c.role !== 'field') out.push('can only type in a field')
    }
  } else if (answer?.do === 'scroll' && !request.screen.canScroll) out.push('this screen does not scroll')
  else if (answer?.control !== 0) out.push('control must be 0 when there is nothing to tap')
  return out
}
