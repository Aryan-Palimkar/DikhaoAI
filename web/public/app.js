import { apps } from './apps.js'
import { clock, display, remaining } from './clock.js'
import { virtualPhoneUrl } from './config.js'
import { attempt, controls, lessonRequest, localPlan, path, press, reached, recordedExample, rescueCue, rescueRequest, start, verify, wants, write } from './engine.js'
import { recording } from './recording.js'
import { el, icon, screen } from './views.js'

const APK = 'https://github.com/Aryan-Palimkar/DikhaoAI/releases/latest/download/dikhao.apk'
const SOURCE = 'https://github.com/Aryan-Palimkar/DikhaoAI'
const $ = id => document.getElementById(id)
const languages = ['en', 'hi', 'mr']
let locale = 'en'
try {
  const saved = localStorage.getItem('dikhao-language')
  if (languages.includes(saved)) locale = saved
} catch { /* Private browsing may disable storage. */ }
const t = (en, hi, mr) => [en, hi, mr][languages.indexOf(locale)]
const say = words => words?.[locale] || words?.en
const text = (id, value) => { $(id).textContent = value }

let mode = 'home', app = clock, state = start(app), lesson
let alone = false, reveal = false, held = false, wrong = false, usual = 0
let slips = 0, hints = 0, together = null
let active, asking = false, aiCue, error = '', startedAt, tick
let available = false
const example = recordedExample(clock, recording)
/** Only a lesson that has just come from the AI may be called one. */
const live = () => !lesson.sample && !lesson.recorded && !lesson.local
const provenance = () => lesson.sample ? t('Ready-made sample lesson', 'पहले से तैयार नमूना पाठ', 'आधीच तयार केलेला नमुना धडा')
  : lesson.recorded ? t('Recorded Gemini lesson', 'पहले से बनाया Gemini पाठ', 'आधी तयार केलेला Gemini धडा')
  : lesson.local ? t('Offline practice, made without AI', 'ऑफ़लाइन अभ्यास, बिना AI के', 'ऑफलाइन सराव, AI शिवाय')
  : t('Your lesson, made by AI just now', 'आपका पाठ, AI ने अभी बनाया', 'तुमचा धडा, AI ने आत्ताच बनवला')
const task = {
  clock: () => t('Set a timer', 'टाइमर लगाएँ', 'टाइमर लावा'),
  contacts: () => t('Save a new number', 'नया नंबर सेव करें', 'नवीन नंबर सेव्ह करा'),
  chat: () => t('Send a photo that opens once', 'एक बार खुलने वाली फ़ोटो भेजें', 'एकदाच उघडणारा फोटो पाठवा'),
  settings: () => t('Make the text bigger', 'अक्षर बड़े करें', 'अक्षरे मोठी करा'),
}
const tease = {
  clock: () => t('Tap inside the ring. To see a wrong turn, open Stopwatch.', 'गोले के अंदर दबाइए। रास्ता भटककर देखना हो तो Stopwatch खोलिए।', 'वर्तुळाच्या आत दाबा. वाट चुकून पाहायची असेल तर Stopwatch उघडा.'),
  contacts: () => t('Tap inside the ring. To see a wrong turn, open Asha.', 'गोले के अंदर दबाइए। रास्ता भटककर देखना हो तो Asha खोलिए।', 'वर्तुळाच्या आत दाबा. वाट चुकून पाहायची असेल तर Asha उघडा.'),
  chat: () => lesson.target.to === 'Asha' ? t('Tap inside the ring. To see a wrong turn, open Ramesh’s chat.', 'गोले के अंदर दबाइए। रास्ता भटककर देखना हो तो Ramesh की चैट खोलिए।', 'वर्तुळाच्या आत दाबा. वाट चुकून पाहायची असेल तर Ramesh यांची चॅट उघडा.')
    : t('Tap inside the ring. To see a wrong turn, open Asha’s chat.', 'गोले के अंदर दबाइए। रास्ता भटककर देखना हो तो Asha की चैट खोलिए।', 'वर्तुळाच्या आत दाबा. वाट चुकून पाहायची असेल तर Asha यांची चॅट उघडा.'),
  settings: () => t('Tap inside the ring. To see a wrong turn, open Sound.', 'गोले के अंदर दबाइए। रास्ता भटककर देखना हो तो Sound खोलिए।', 'वर्तुळाच्या आत दाबा. वाट चुकून पाहायची असेल तर Sound उघडा.'),
}
const show = {
  clock: () => t('Choose Timer, enter a time, then press Start.', 'Timer खोलिए, समय भरिए, फिर Start दबाइए।', 'Timer उघडा, वेळ भरा, मग Start दाबा.'),
  contacts: () => t('Create a contact with a made-up name and number, then press Save.', 'बनावटी नाम और नंबर से नया contact बनाइए, फिर Save दबाइए।', 'काल्पनिक नाव आणि नंबर वापरून नवीन contact बनवा, मग Save दाबा.'),
  chat: () => t('Open a chat, choose a photo, turn on View once, then press Send.', 'चैट खोलिए, फ़ोटो चुनिए, View once चालू कीजिए, फिर Send दबाइए।', 'चॅट उघडा, फोटो निवडा, View once चालू करा, मग Send दाबा.'),
  settings: () => t('Open Display, then Text size. Change it and press Done.', 'Display और फिर Text size खोलिए। आकार बदलकर Done दबाइए।', 'Display आणि मग Text size उघडा. आकार बदलून Done दाबा.'),
}

function button(parent, label, run, style = '') {
  const b = el('button', style, label)
  b.onclick = run
  parent.append(b)
  return b
}
const action = (label, run, secondary = false) => button($('actions'), label, run, secondary ? 'secondary' : 'primary')
function link(parent, label, href, style = '') {
  const a = el('a', style, label)
  a.href = href
  a.rel = 'noopener'
  parent.append(a)
}
const detail = (title, info) => $('details').append(el('details', '', el('summary', '', title), info))

function cancel() {
  active?.abort()
  active = aiCue = null
  asking = false
}
async function post(job, body, timeout) {
  cancel()
  const controller = new AbortController()
  active = controller
  const timer = setTimeout(() => controller.abort(), timeout)
  try {
    const response = await fetch('/api/' + job, { method: 'POST', headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(body), signal: controller.signal })
    if (!response.ok) throw Error('unavailable')
    const data = await response.json()
    return controller === active ? data : null
  } catch (e) {
    if (controller !== active) return null
    throw e
  } finally {
    clearTimeout(timer)
    if (controller === active) active = null
  }
}
function change(next, reset = true) {
  cancel()
  mode = next
  if (mode === 'done') startedAt = Date.now()
  if (reset) state = start(app)
  error = ''
  reveal = wrong = held = false
  render()
  $('title').focus({ preventScroll: true })
  window.scrollTo(0, 0)
}
const home = () => { lesson = null; change('home') }
const pick = () => { lesson = null; change('pick') }
const teach = chosen => { app = chosen; lesson = null; change('teach') }
function practise(plan, solo = false) {
  lesson = plan
  app = plan.app
  alone = solo
  slips = hints = 0
  if (!solo) together = null
  change('play')
}
const sample = chosen => practise(localPlan(chosen, chosen.preset, 'sample'))
const withoutAi = () => practise(localPlan(app, app.result(state)))
function playback() {
  lesson = example.plan
  app = clock
  state = example.demo
  change('review', false)
}
async function generate() {
  change('loading', false)
  try {
    const answer = await post('lesson', lessonRequest(app, state), 49000)
    if (!answer) return
    lesson = verify(app, state, answer)
    if (lesson) return change('review', false)
    error = say(answer.question) || t('The AI’s steps did not give the same result here, so we did not use them.', 'AI के बताए कदमों से यही काम पूरा नहीं हुआ, इसलिए उन्हें नहीं लिया।', 'AI ने सांगितलेल्या कृतींनी हेच काम पूर्ण झाले नाही, म्हणून त्या घेतल्या नाहीत.')
  } catch {
    error = t('The AI is busy or cannot be reached. What you showed is still here.', 'AI अभी व्यस्त है या उससे संपर्क नहीं हुआ। आपने जो दिखाया वह यहीं है।', 'AI सध्या व्यस्त आहे किंवा संपर्क झाला नाही. तुम्ही दाखवलेले काम इथेच आहे.')
  }
  mode = 'error'
  render()
  $('title').focus({ preventScroll: true })
}
/** The page knows its own way back. Only an unexpected message, which nobody taught, is taken to the AI. */
async function rescue() {
  if (!state.popup || !live() || !available) return
  const request = rescueRequest(state, lesson, locale)
  const right = wants(app, state, lesson.target)
  try {
    const waiting = post('rescue', request, 11000)
    asking = true
    decorate()
    const result = await waiting
    if (!result) return
    aiCue = rescueCue(request, result, right)
  } catch { /* The ring below still shows the page's own way back. */ }
  asking = false
  decorate()
}
function tap(label) {
  if (mode === 'teach') {
    const next = press(app, state, label)
    if (next === state) return
    if (next.events.length > 79) return change('limit')
    state = next
    if (app.result(state)) {
      if (available) return change('consent', false)
      lesson = localPlan(app, app.result(state))
      return change('local', false)
    }
  } else {
    const before = path(app, state, lesson.target).length
    const turn = attempt(app, state, lesson.target, label)
    if (turn.state === state && !turn.held) return
    cancel()
    if (turn.slip) {
      slips++
      if (!wrong) usual = before
    }
    state = turn.state
    held = turn.held
    if (reached(app, state, lesson.target)) {
      if (!alone) together = slips
      return change('done', false)
    }
    wrong = turn.slip || (wrong && path(app, state, lesson.target).length > usual)
    reveal = false
  }
  phone()
  const again = [...$('screen').querySelectorAll('[data-key]')].find(b => b.dataset.key === label && !b.disabled)
  ;(again ?? $('screen').querySelector('.tip button, h2'))?.focus({ preventScroll: true })
  if (mode === 'play' && !alone) rescue()
}
function typed(label, input) {
  state = write(app, state, label, input.value)
  held = false
  decorate()
}

/** The words above the phone, and the buttons that get the ring. */
function guide() {
  const plan = mode === 'play'
  const right = plan ? wants(app, state, lesson.target) : []
  const ring = plan && !asking && (!alone || reveal)
  text('guide-label', aiCue || asking ? t('AI help, live', 'AI की मदद, अभी', 'AI ची मदत, आत्ता') : t('Dikhao guide', 'दिखाओ की मदद', 'दिखाओचे मार्गदर्शन'))
  let cue = mode === 'home' ? t('Tap a task to start.', 'शुरू करने के लिए कोई काम दबाइए।', 'सुरू करण्यासाठी एखादे काम दाबा.') : t('A safe place to practise.', 'यहाँ बेफ़िक्र होकर अभ्यास कीजिए।', 'इथे निर्धास्तपणे सराव करा.')
  if (mode === 'teach') cue = show[app.id]()
  else if (mode === 'done') cue = done()
  else if (plan) {
    const label = right[0]
    const step = !wrong && lesson.steps?.find(s => s.controls.length === 1 && right.includes(s.controls[0]))
    const own = state.popup ? t('A small message has opened. Tap ‘' + label + '’ to close it.', 'एक छोटा संदेश खुला है। उसे बंद करने के लिए ‘' + label + '’ दबाइए।', 'एक छोटा संदेश उघडला आहे. तो बंद करण्यासाठी ‘' + label + '’ दाबा.')
      : say(step?.say) || say(app.cue(state, lesson.target, label)) || t('Tap ‘' + label + '’.', '‘' + label + '’ दबाइए।', '‘' + label + '’ दाबा.')
    cue = asking ? t('The AI is looking at this screen…', 'AI यह स्क्रीन देख रहा है…', 'AI ही स्क्रीन पाहत आहे…') : ring ? aiCue || own
      : t('Try it yourself. Ask for a hint if you need one.', 'खुद करके देखिए। ज़रूरत हो तो मदद माँगिए।', 'स्वतः करून पाहा. गरज वाटल्यास मदत मागा.')
    if (held) cue = t('Not yet. Something is still left to do. ', 'अभी रुकिए। कुछ बाकी है। ', 'थोडे थांबा. काही बाकी आहे. ') + cue
  }
  if ($('cue').textContent !== cue) text('cue', cue)
  return ring ? right : []
}
function done() {
  return app === clock ? t('Timer started', 'टाइमर शुरू हुआ', 'टाइमर सुरू झाला') + ' • ' + display(state.digits)
    : app.id === 'contacts' ? t('The new number is saved.', 'नया नंबर सेव हो गया।', 'नवीन नंबर सेव्ह झाला.')
    : app.id === 'chat' ? t('The photo went to ' + state.person + '.', 'फ़ोटो ' + state.person + ' को चली गई।', 'फोटो ' + state.person + ' यांना गेला.')
    : t('The new text size is on.', 'अक्षरों का नया आकार लग गया।', 'अक्षरांचा नवा आकार लागू झाला.')
}
/** Ring, cover and which buttons work. It changes what is there, so that typing is never interrupted. */
function decorate() {
  const right = guide()
  const usable = mode === 'teach' || mode === 'play' ? controls(app, state) : []
  const covered = mode === 'play' && app.covered?.(state, lesson.target)
  for (const b of $('screen').querySelectorAll('[data-key]')) {
    const label = b.dataset.key
    b.disabled = !usable.includes(label) || label === covered
    b.classList.toggle('point', right.length === 1 && label === right[0])
    if (label !== covered) continue
    b.classList.add('covered')
    b.textContent = t('Do not send yet', 'अभी मत भेजिए', 'आता पाठवू नका')
    b.setAttribute('aria-label', b.textContent)
  }
  $('screen').querySelector('[data-group]')?.classList.toggle('point', right.length > 1)
}
function key(label, { text: words = label, name = '', inside, pressed } = {}) {
  const b = el('button', name, ...(inside ?? [words]))
  b.dataset.key = label
  b.setAttribute('aria-label', label)
  if (pressed !== undefined) b.setAttribute('aria-pressed', pressed)
  b.onclick = () => tap(label)
  return b
}
function field(label, value, type) {
  const input = el('input')
  Object.assign(input, { type, value, autocomplete: 'off', spellcheck: false, maxLength: 40 })
  input.dataset.key = label
  input.oninput = () => typed(label, input)
  input.onkeydown = e => { if (e.key === 'Enter') [...$('screen').querySelectorAll('input, .main')].find(x => x.compareDocumentPosition(input) & 2 && !x.disabled)?.focus() }
  return el('label', 'field', label, input)
}
function phone() {
  clearInterval(tick)
  $('playground').hidden = mode === 'pick'
  $('playground').setAttribute('aria-label', t('Pretend phone', 'अभ्यास का फ़ोन', 'सरावाचा फोन'))
  $('reset').hidden = mode === 'home'
  $('reset').onclick = pick
  text('reset', t('Other tasks', 'दूसरे काम', 'इतर कामे'))
  $('screen').dataset.app = mode === 'home' ? 'launcher' : app.id
  if (mode === 'home') {
    $('screen').replaceChildren(...apps.map(a => {
      const b = el('button', 'app', el('span', 'tile ' + a.id, icon(a.id)), el('span', '', task[a.id]()))
      b.dataset.task = a.id
      b.onclick = () => sample(a)
      return b
    }))
    return guide()
  }
  $('screen').replaceChildren(...screen(app, state, key, field))
  decorate()
  if (mode !== 'done' || app !== clock) return
  const face = $('screen').querySelector('.display')
  face.setAttribute('role', 'timer')
  const count = () => {
    face.textContent = remaining(state.digits, Date.now() - startedAt)
    if (face.textContent !== '00:00') return
    clearInterval(tick)
    text('cue', t('Time’s up. You can practise again.', 'समय पूरा हो गया। फिर से अभ्यास कर सकते हैं।', 'वेळ संपली. पुन्हा सराव करू शकता.'))
  }
  tick = setInterval(count, 1000)
  count()
}

function cards() {
  for (const a of apps) {
    const card = el('article', 'card', el('span', 'tile ' + a.id, icon(a.id)), el('h2', '', task[a.id]()))
    card.dataset.task = a.id
    const row = el('div', 'choices')
    button(row, t('Practise', 'अभ्यास करें', 'सराव करा'), () => sample(a), 'primary')
    button(row, t('Teach it your own way', 'अपने तरीके से सिखाएँ', 'तुमच्या पद्धतीने शिकवा'), () => teach(a), 'secondary')
    card.append(el('p', 'small', t('Ready-made sample lesson', 'पहले से तैयार नमूना पाठ', 'आधीच तयार केलेला नमुना धडा')), row)
    $('details').append(card)
  }
}
function score() {
  const row = (name, value) => el('div', '', el('dt', '', name), el('dd', '', String(value)))
  $('details').append(el('dl', 'score',
    ...(together == null ? [] : [row(t('Wrong turns together', 'साथ में रास्ता भटके', 'एकत्र करताना वाट चुकली'), together)]),
    ...(alone ? [row(t('Wrong turns alone', 'अकेले रास्ता भटके', 'एकट्याने करताना वाट चुकली'), slips), row(t('Hints asked for', 'मदद माँगी', 'मदत मागितली'), hints)] : [])))
}

function render() {
  document.documentElement.lang = locale
  document.body.dataset.mode = mode
  document.querySelectorAll('[data-lang]').forEach(b => {
    b.setAttribute('aria-pressed', b.dataset.lang === locale)
    b.disabled = mode === 'loading'
  })
  for (const id of ['actions', 'details', 'links']) $(id).replaceChildren()
  text('note', '')
  text('scope', t('The phone and its apps on this page are pretend, and the people are made up. The Android app guides you inside real apps. Dikhao never taps for you.',
    'इस पन्ने का फ़ोन और उसके ऐप अभ्यास के लिए बनाए गए हैं, और लोग काल्पनिक हैं। Android ऐप असली ऐप में रास्ता दिखाता है। दिखाओ आपकी जगह कभी बटन नहीं दबाता।',
    'या पानावरचा फोन आणि त्यातील ॲप सरावासाठी बनवले आहेत, आणि माणसे काल्पनिक आहेत. Android ॲप खऱ्या ॲपमध्ये मार्ग दाखवते. दिखाओ तुमच्यासाठी कधीही बटण दाबत नाही.'))
  text('film-title', t('Saving a phone number with Dikhao', 'दिखाओ के साथ फ़ोन नंबर सहेजना', 'दिखाओसोबत फोन नंबर जतन करणे'))
  text('close', t('Close', 'बंद करें', 'बंद करा'))
  text('film-info', t(
    'Silent recording of the real app on an Android 15 emulator, partly sped up. Gemini leaves out a wrong tab. The learner is guided back from three wrong turns, then does it again without hints.',
    'Android 15 एम्युलेटर पर असली ऐप का बिना आवाज़ वाला वीडियो, कहीं-कहीं तेज़ किया हुआ। Gemini ने गलत टैब हटा दिया। सीखने वाला तीन बार रास्ता भटककर लौटा, फिर बिना मदद के काम दोहराया।',
    'Android 15 एम्युलेटरवरील खऱ्या ॲपचा मूक व्हिडिओ, काही ठिकाणी वेगवान. Gemini ने चुकीचा टॅब वगळला. शिकणारा तीनदा वाट चुकून परत आला आणि मग मदतीशिवाय काम पुन्हा केले.'))
  text('film-link', t('Open the video directly', 'वीडियो अलग से खोलें', 'व्हिडिओ स्वतंत्रपणे उघडा'))

  const title = (phase, name, intro) => { text('phase', phase); text('title', name); text('intro', intro) }
  const trace = () => detail(t('What was shown', 'जो दिखाया गया', 'जे दाखवले'), state.log.map(a => a.label).join('  →  '))
  const again = t('Show it again', 'फिर से दिखाएँ', 'पुन्हा दाखवा')
  const guided = t('Start guided practice', 'साथ में अभ्यास करें', 'मार्गदर्शनासह सराव करा')
  const solo = t('Try it alone', 'खुद करके देखें', 'स्वतः करून पाहा')
  const own = t('Teach it your own way', 'अपने तरीके से सिखाएँ', 'तुमच्या पद्धतीने शिकवा')
  const other = t('Try another task', 'दूसरा काम आज़माएँ', 'दुसरे काम करून पाहा')
  switch (mode) {
    case 'home':
      title(t('Learn your phone together', 'फ़ोन साथ में सीखें', 'फोन एकत्र शिकूया'),
        t('Show me once.\nLet me try.', 'एक बार दिखाओ।\nखुद करने दो।', 'एकदा दाखवा.\nमला करू द्या.'),
        t('Someone in the family shows a phone task once. AI turns it into a lesson. Then you practise with a ring on the next button, and it guides you back if you get lost.',
          'घर का कोई सदस्य फ़ोन पर एक बार काम करके दिखाता है। AI उससे पाठ बनाता है। फिर आप अभ्यास करते हैं, गोला अगला बटन दिखाता है और भटकने पर वापस लाता है।',
          'घरातील कोणीतरी फोनवर एकदा काम करून दाखवते. AI त्यातून धडा बनवते. मग तुम्ही सराव करता. वर्तुळ पुढचे बटण दाखवते आणि वाट चुकल्यास परत आणते.'))
      action(t('Try it online', 'यहीं आज़माएँ', 'इथेच करून पाहा'), pick)
      link($('actions'), t('Download the Android app', 'Android ऐप डाउनलोड करें', 'Android ॲप डाउनलोड करा'), APK, 'secondary')
      text('note', t('Android 8 or newer. Android will ask you to allow installing, then to turn on Dikhao in Accessibility.', 'Android 8 या उससे नया। Android पहले इंस्टॉल करने की अनुमति माँगेगा, फिर Accessibility में दिखाओ चालू करने को कहेगा।', 'Android 8 किंवा त्यापुढील. Android आधी इंस्टॉल करण्याची परवानगी विचारेल, मग Accessibility मध्ये दिखाओ चालू करायला सांगेल.'))
      detail(t('Is the Accessibility switch greyed out?', 'Accessibility का बटन धुंधला दिख रहा है?', 'Accessibility चे बटण फिके दिसते आहे?'), t(
        'Open App info for Dikhao, tap the menu at the top, then Allow restricted settings. Now the switch will work.',
        'दिखाओ का App info खोलिए, ऊपर मेन्यू दबाइए, फिर Allow restricted settings चुनिए। अब बटन काम करेगा।',
        'दिखाओचे App info उघडा, वरचा मेनू दाबा, मग Allow restricted settings निवडा. आता बटण काम करेल.'))
      if (virtualPhoneUrl.startsWith('https://')) link($('links'), t('Open the real app on a virtual phone', 'असली ऐप वर्चुअल फ़ोन पर खोलें', 'खरे ॲप व्हर्च्युअल फोनवर उघडा'), virtualPhoneUrl)
      const watch = button($('links'), t('Watch the Android film', 'Android का वीडियो देखें', 'Android चा व्हिडिओ पाहा'), () => {
        $('demo').showModal()
        film.play().catch(() => { /* Native controls and a direct link remain available. */ })
      }, 'link')
      watch.id = 'watch'
      watch.setAttribute('aria-haspopup', 'dialog')
      link($('links'), t('Source code', 'सोर्स कोड', 'सोर्स कोड'), SOURCE)
      break
    case 'pick':
      title(t('Try it online', 'यहीं आज़माएँ', 'इथेच करून पाहा'), t('Choose a task', 'कोई काम चुनिए', 'एखादे काम निवडा'),
        available ? t('Practise a ready-made lesson, or show the task yourself and let the AI make the lesson.', 'तैयार पाठ का अभ्यास कीजिए, या काम खुद दिखाइए और AI से पाठ बनवाइए।', 'तयार धड्याचा सराव करा, किंवा काम स्वतः दाखवा आणि AI कडून धडा बनवून घ्या.')
          : t('Practise a ready-made lesson, or show the task yourself. The live AI is not available right now, so your own task becomes practice without AI.', 'तैयार पाठ का अभ्यास कीजिए, या काम खुद दिखाइए। अभी AI उपलब्ध नहीं है, इसलिए आपके काम का अभ्यास बिना AI के होगा।', 'तयार धड्याचा सराव करा, किंवा काम स्वतः दाखवा. सध्या AI उपलब्ध नाही, म्हणून तुमच्या कामाचा सराव AI शिवाय होईल.'))
      cards()
      if (example) button($('links'), t('See a recorded AI lesson', 'पहले से बना AI पाठ देखें', 'आधी तयार केलेला AI धडा पाहा'), playback, 'link').id = 'recorded'
      button($('links'), t('Back to start', 'शुरुआत पर जाएँ', 'सुरुवातीला जा'), home, 'link')
      break
    case 'teach':
      title(t('Show it once', 'एक बार दिखाइए', 'एकदा दाखवा'), task[app.id](), t('Do it your own way on the phone. Small slips are fine.', 'फ़ोन पर अपने तरीके से कीजिए। छोटी-मोटी भूल से कोई बात नहीं।', 'फोनवर तुमच्या पद्धतीने करा. छोट्या चुका झाल्या तरी हरकत नाही.'))
      break
    case 'local':
      title(provenance(), say(lesson.goal), t('The live AI is not available, so this practice uses the pretend app’s own rules. Nothing was sent.', 'अभी AI उपलब्ध नहीं है, इसलिए यह अभ्यास इसी ऐप के नियमों से बना है। कुछ भी भेजा नहीं गया।', 'सध्या AI उपलब्ध नाही, म्हणून हा सराव याच ॲपच्या नियमांवर बनला आहे. काहीही पाठवले नाही.'))
      trace()
      action(guided, () => practise(lesson))
      action(again, () => teach(app), true)
      break
    case 'consent':
      title(t('Before we ask the AI', 'AI से पूछने से पहले', 'AI ला विचारण्याआधी'), t('Make a lesson from this?', 'इससे पाठ बनाएँ?', 'यातून धडा बनवायचा?'),
        t('We will send Google’s Gemini the buttons you pressed and the words on this pretend phone. What you typed is not sent. If an unexpected message opens while you practise, the AI may be asked again.',
          'आपने जो बटन दबाए और इस अभ्यास वाले फ़ोन पर लिखे शब्द Google के Gemini को भेजे जाएँगे। आपने जो टाइप किया वह नहीं भेजा जाता। अभ्यास में कोई अनजान संदेश खुले तो AI से फिर पूछा जा सकता है।',
          'तुम्ही दाबलेली बटणे आणि या सरावाच्या फोनवरील शब्द Google च्या Gemini ला पाठवले जातील. तुम्ही टाइप केलेले पाठवले जात नाही. सरावात अनपेक्षित संदेश उघडल्यास AI ला पुन्हा विचारले जाऊ शकते.'))
      trace()
      action(t('Yes, make my lesson', 'हाँ, पाठ बनाएँ', 'हो, धडा बनवा'), generate)
      action(t('Practise without AI', 'बिना AI के अभ्यास', 'AI शिवाय सराव'), withoutAi, true)
      text('note', t('Google may use free-plan requests to improve its products.', 'Google अपनी सेवाएँ सुधारने के लिए यह जानकारी इस्तेमाल कर सकता है।', 'Google आपल्या सेवा सुधारण्यासाठी ही माहिती वापरू शकते.'))
      break
    case 'loading':
      title('Gemini', t('Making your lesson…', 'पाठ बन रहा है…', 'धडा तयार होत आहे…'), t('Checking each step against what you showed. This can take up to a minute.', 'हर कदम को आपके दिखाए काम से मिला रहे हैं। एक मिनट तक लग सकता है।', 'प्रत्येक कृती तुम्ही दाखवलेल्या कामाशी तपासत आहोत. एक मिनिटापर्यंत लागू शकते.'))
      action(t('Cancel', 'रद्द करें', 'रद्द करा'), () => change('consent', false), true)
      break
    case 'review':
      title(provenance(), say(lesson.goal), lesson.recorded
        ? t('This is a saved Gemini answer, not a live one. The teacher opened Stopwatch first. See what was kept.', 'यह Gemini का सहेजा हुआ उत्तर है, अभी का नहीं। पहले Stopwatch खुला था। देखिए क्या रखा गया।', 'हे Gemini चे जतन केलेले उत्तर आहे, आत्ताचे नाही. आधी Stopwatch उघडले होते. काय ठेवले ते पाहा.')
        : t('Open a step to see why the AI kept it.', 'AI ने कदम क्यों रखा, यह देखने के लिए उसे खोलिए।', 'AI ने कृती का ठेवली हे पाहण्यासाठी ती उघडा.'))
      if (lesson.recorded) trace()
      lesson.steps.forEach((s, i) => detail((i + 1) + '. ' + say(s.say), say(s.why) + ' · ' + s.controls.join(' → ')))
      for (const x of lesson.ignored) {
        const names = x.events.map(id => state.log.find(a => a.id === id)?.label).filter(Boolean)
        if (names.length) detail([t('Left out', 'हटाया गया', 'वगळले'), ...names].join(' · '), say(x.reason))
      }
      action(guided, () => practise(lesson))
      action(again, () => teach(app), true)
      text('note', lesson.model + ' · ' + (lesson.ms / 1000).toFixed(1) + ' s')
      break
    case 'play':
      title(provenance(), say(lesson.goal), [!say(lesson.goal).includes(lesson.target.to) && say(app.aim?.(lesson.target)), alone ? t('No ring this time, unless you ask.', 'इस बार माँगने पर ही गोला दिखेगा।', 'यावेळी मागितल्यावरच वर्तुळ दिसेल.') : tease[app.id]()].filter(Boolean).join(' '))
      if (alone) action(t('Give me a hint', 'मदद चाहिए', 'मदत हवी'), () => {
        if (!reveal) hints++
        reveal = true
        decorate()
        rescue()
      }, true)
      break
    case 'done':
      title(provenance(), !alone ? t('Done! ✓', 'हो गया! ✓', 'झाले! ✓') : hints ? t('Done, with a little help ✓', 'थोड़ी मदद से हो गया ✓', 'थोड्या मदतीने झाले ✓') : t('You did it yourself! ✓', 'आपने खुद कर लिया! ✓', 'तुम्ही स्वतः केले! ✓'),
        alone ? '' : t('Now try the same task without the ring.', 'अब यही काम बिना गोले के करके देखिए।', 'आता हेच काम वर्तुळाशिवाय करून पाहा.'))
      score()
      if (!alone || hints) action(solo, () => practise(lesson, true))
      if (live()) action(other, pick, alone && !hints ? false : true)
      else action(own, () => teach(app), !(alone && !hints))
      break
    default:
      title(t('Let’s try again', 'फिर कोशिश करें', 'पुन्हा प्रयत्न करूया'), t('No lesson was made', 'पाठ नहीं बना', 'धडा तयार झाला नाही'),
        error || t('That was a long one. Please show a shorter way.', 'यह थोड़ा लंबा था। छोटे रास्ते से दिखाइए।', 'हे थोडे लांब होते. लहान मार्गाने दाखवा.'))
      if (mode === 'error') {
        action(t('Ask the AI again', 'AI से फिर पूछें', 'AI ला पुन्हा विचारा'), generate)
        action(t('Practise without AI', 'बिना AI के अभ्यास', 'AI शिवाय सराव'), withoutAi, true)
      }
      action(again, () => teach(app), mode === 'error')
  }
  phone()
}
const film = $('demo').querySelector('video')
$('demo').onclose = () => { film.pause(); $('watch')?.focus() }
document.querySelectorAll('[data-lang]').forEach(b => {
  b.onclick = () => {
    cancel()
    locale = b.dataset.lang
    try { localStorage.setItem('dikhao-language', locale) } catch { /* Still usable without storage. */ }
    render()
  }
})
render()
// Only the server can report whether live lessons are configured. Everything else works without it.
fetch('/api/health', { cache: 'no-store', signal: AbortSignal.timeout?.(4000) })
  .then(r => r.ok ? r.json() : null)
  .then(status => {
    available = status?.configured === true
    if (available && mode === 'pick' && !$('details').contains(document.activeElement)) render()
  }).catch(() => {})
