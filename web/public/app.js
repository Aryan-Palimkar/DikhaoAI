import { recording } from './recording.js'
import { fresh, display, press, keys, tabs, controls, nextKey, lessonRequest, verify, rescueRequest, rescueCue, recordedExample, localPlan, remaining } from './timer.js'

const $ = id => document.getElementById(id)
const languages = ['en', 'hi', 'mr']
let locale = 'en'
try {
  const saved = localStorage.getItem('dikhao-language')
  if (languages.includes(saved)) locale = saved
} catch { /* Private browsing may disable storage. */ }
const t = (en, hi, mr) => [en, hi, mr][languages.indexOf(locale)]
const say = words => words?.[locale] || words?.en
const sample = {
  digits: '200', sample: true,
  goal: { en: 'Start a two-minute timer', hi: 'दो मिनट का टाइमर लगाएँ', mr: 'दोन मिनिटांचा टाइमर लावा' },
}
let mode = 'home', state = fresh(), lesson, alone = false, hints = 0, reveal = false, wrong = false
let active, aiCue, error = '', lastGuided, startedAt, tick
let available = false
const example = recordedExample(recording)
const provenance = () => lesson.sample ? t('Offline sample', 'ऑफ़लाइन नमूना', 'ऑफलाइन नमुना')
  : lesson.recorded ? t('Recorded Gemini lesson', 'पहले से बनाया Gemini पाठ', 'आधी तयार केलेला Gemini धडा')
  : lesson.local ? t('Offline practice', 'ऑफ़लाइन अभ्यास', 'ऑफलाइन सराव')
  : t('Your AI lesson', 'आपका AI पाठ', 'तुमचा AI धडा')
const text = (id, value) => { $(id).textContent = value }
function button(id, label, action, style = '') {
  const b = document.createElement('button')
  b.textContent = label
  b.className = style
  b.onclick = action
  $(id).append(b)
  return b
}
const action = (label, run, secondary = false) => button('actions', label, run, secondary ? 'secondary' : 'primary')
function detail(title, info) {
  const d = document.createElement('details')
  const summary = document.createElement('summary')
  summary.textContent = title
  d.append(summary, document.createTextNode(info))
  $('details').append(d)
}
function cancel() {
  active?.abort()
  active = null
  aiCue = null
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
  if (reset) state = fresh()
  error = ''
  reveal = wrong = false
  render()
  $('title').focus({ preventScroll: true })
  window.scrollTo(0, 0)
}
function home() { lesson = null; lastGuided = null; change('home') }
function practise(plan, solo = false) {
  lesson = plan
  alone = solo
  hints = 0
  if (!solo) lastGuided = null
  change('play')
}
async function generate() {
  change('loading', false)
  try {
    const answer = await post('lesson', lessonRequest(state), 49000)
    if (!answer) return
    lesson = verify(state, answer)
    if (lesson) return change('review', false)
    error = say(answer.question) || t('The proposed steps did not reproduce this timer.', 'कदमों से यही टाइमर नहीं बन पाया।', 'या सूचनांमधून तोच टाइमर सुरू झाला नाही.')
  } catch {
    error = t('The AI is unavailable. Your demonstration is still here.', 'AI से संपर्क नहीं हुआ। आपने जो दिखाया वह अभी भी यहाँ है।', 'AI शी संपर्क झाला नाही. तुम्ही दाखवलेले काम इथेच आहे.')
  }
  mode = 'error'
  render()
}
async function rescue() {
  if (lesson.sample || lesson.recorded || lesson.local || !lesson.goal[locale]) return
  const request = rescueRequest(state, lesson, locale)
  const expected = nextKey(state, lesson.digits)
  try {
    const result = await post('rescue', request, 11000)
    if (!result) return
    aiCue = rescueCue(request, result, expected)
    if (aiCue) guide()
  } catch { /* Keep the verified local circle. */ }
}
function tap(label) {
  const next = press(state, label)
  if (state === next) return
  cancel()
  if (mode === 'teach') {
    if (next.events.length > 79) return change('limit')
    state = next
    if (state.running) {
      if (available) return change('consent', false)
      lesson = localPlan(state)
      return change('local', false)
    }
  } else if (mode === 'play') {
    const expected = nextKey(state, lesson.digits)
    if (label === 'Start' && expected !== 'Start') {
      wrong = true
    } else {
      state = next
      if (state.running && state.digits === lesson.digits && expected === 'Start') {
        if (!alone) lastGuided = hints
        return change('done', false)
      }
      wrong = state.tab !== 'Timer' || !lesson.digits.startsWith(state.digits)
    }
    reveal = false
    if (wrong && !alone) { hints++; rescue() }
  }
  render()
  const nextButton = [...$('playground').querySelectorAll('button')].find(b => b.dataset.key === label)
  nextButton?.focus({ preventScroll:true })
}

function guide() {
  const plan = mode === 'play'
  const show = plan && (!alone || reveal)
  const key = plan && nextKey(state, lesson.digits)
  text('guide-label', aiCue ? t('AI rescue', 'AI की मदद', 'AI ची मदत') : t('Dikhao guide', 'दिखाओ की मदद', 'दिखाओचे मार्गदर्शन'))
  let cue = t('A safe place to practise', 'यहाँ अभ्यास कीजिए', 'इथे सराव करा')
  if (mode === 'teach') cue = t('Choose Timer, enter minutes and seconds, then press Start.', 'Timer दबाइए, मिनट और सेकंड भरिए, फिर Start दबाइए।', 'Timer निवडा, मिनिटे आणि सेकंद भरा, मग Start दाबा.')
  if (state.running) cue = t('Timer started', 'टाइमर शुरू हुआ', 'टाइमर सुरू झाला') + ' • ' + display(state.digits)
  if (plan) {
    cue = t('Try it yourself. Help is here if you need it.', 'खुद करके देखिए। ज़रूरत पर मदद लीजिए।', 'स्वतः करून पाहा. गरज पडल्यास मदत घ्या.')
    if (show) {
      const step = lesson.steps?.find(s => s.controls.includes(key) && s.controls.length === 1)
      const local = t("Tap ‘" + key + "’.", "‘" + key + "’ दबाइए।", "‘" + key + "’ दाबा.")
      cue = aiCue || (key === 'Backspace' ? t('That’s okay. Erase one digit with ⌫.', 'कोई बात नहीं। ⌫ से एक अंक मिटाइए।', 'हरकत नाही. ⌫ दाबून एक अंक पुसा.') :
        wrong ? local : say(step?.say) || local)
    }
  }
  text('cue', cue)
  return show ? key : null
}
function clock() {
  clearInterval(tick)
  const highlight = guide()
  const live = mode === 'teach' || mode === 'play'
  $('playground').setAttribute('aria-label', t('Practice Clock', 'अभ्यास की घड़ी', 'सरावाचे घड्याळ'))
  $('tabs').replaceChildren()
  $('face').replaceChildren()
  function key(parent, label) {
    const b = button(parent, label === 'Backspace' ? '⌫' : label, () => tap(label), highlight === label ? 'point' : '')
    b.dataset.key = label
    b.setAttribute('aria-label', label)
    b.disabled = !live || !controls(state).includes(label)
    return b
  }
  for (const tab of tabs) key('tabs', tab).setAttribute('aria-pressed', tab === state.tab)
  if (state.tab === 'Clock') {
    const dial = document.createElement('div')
    dial.className = 'dial'
    dial.setAttribute('aria-hidden', 'true')
    dial.append(document.createElement('i'))
    $('face').append(dial)
  } else {
    const d = document.createElement('div')
    d.className = 'display'
    d.textContent = state.tab === 'Timer' ? display(state.digits) : '00:00.00'
    $('face').append(d)
    if (mode === 'done') {
      d.setAttribute('role', 'timer')
      const countdown = () => {
        d.textContent = remaining(state.digits, Date.now() - startedAt)
        if (d.textContent === '00:00') {
          clearInterval(tick)
          text('cue', t('Time’s up. You can practise again.', 'समय पूरा हो गया। फिर से अभ्यास कर सकते हैं।', 'वेळ संपली. पुन्हा सराव करू शकता.'))
        }
      }
      tick = setInterval(countdown, 1000)
      countdown()
    }
    if (state.tab === 'Timer' && !state.running) {
      const pad = document.createElement('div')
      pad.id = 'pad'
      pad.className = 'pad'
      $('face').append(pad)
      for (const k of keys) key('pad', k)
      key('face', 'Start').classList.add('start')
    }
  }
  $('reset').hidden = mode === 'home'
  $('reset').onclick = home
  text('reset', t('Start over', 'फिर से शुरू करें', 'पुन्हा सुरू करा'))
}

function render() {
  document.documentElement.lang = locale
  document.body.dataset.mode = mode
  document.querySelectorAll('[data-lang]').forEach(b => {
    b.setAttribute('aria-pressed', b.dataset.lang === locale)
    b.disabled = mode === 'loading'
  })
  $('actions').replaceChildren()
  $('details').replaceChildren()
  text('note', '')
  text('scope', t('This browser exercise uses a practice clock. The Android app guides you over real apps.', 'यहाँ अभ्यास की घड़ी है। Android पर दिखाओ असली ऐप में रास्ता दिखाता है।', 'हा सरावासाठी बनवलेला टाइमर आहे. Android वर दिखाओ खऱ्या ॲपमध्ये मदत करते.'))
  $('watch').hidden = mode !== 'home'
  text('watch', t('Watch the Android demo', 'Android पर डेमो देखें', 'Android वर डेमो पाहा'))
  text('film-title', t('Saving a phone number with Dikhao', 'दिखाओ के साथ फ़ोन नंबर सहेजना', 'दिखाओसोबत फोन नंबर जतन करणे'))
  text('close', t('Close', 'बंद करें', 'बंद करा'))
  text('film-info', t(
    'Silent recording of the real app on an Android 15 emulator, partly sped up. Gemini leaves out a wrong tab. The learner is guided back from three wrong turns, then does it again without hints.',
    'Android 15 एम्युलेटर पर असली ऐप का बिना आवाज़ वाला वीडियो, कहीं-कहीं तेज़ किया हुआ। Gemini ने गलत टैब हटा दिया। सीखने वाला तीन बार रास्ता भटककर लौटा, फिर बिना मदद के काम दोहराया।',
    'Android 15 एम्युलेटरवरील खऱ्या ॲपचा मूक व्हिडिओ, काही ठिकाणी वेगवान. Gemini ने चुकीचा टॅब वगळला. शिकणारा तीनदा वाट चुकून परत आला आणि मग मदतीशिवाय काम पुन्हा केले.'))
  text('film-link', t('Open the video directly', 'वीडियो अलग से खोलें', 'व्हिडिओ स्वतंत्रपणे उघडा'))
  const teach = () => change('teach')
  const sampleRun = () => practise(sample)
  const playback = () => {
    lesson = example.plan
    state = example.demo
    change('review', false)
  }
  const recorded = t('Explore a recorded lesson', 'पहले से बना पाठ देखें', 'आधीचा धडा पाहा')
  const pick = t('Choose your own time', 'अपना समय चुनें', 'स्वतः वेळ निवडा')
  const trySample = t('Try a 2-minute sample', 'दो मिनट का नमूना आज़माएँ', 'दोन मिनिटांचा नमुना वापरा')
  const retry = t('Try it alone', 'खुद करके देखें', 'स्वतः करून पाहा')
  const redo = t('Show it again', 'फिर से दिखाएँ', 'पुन्हा दाखवा')
  const start = t('Start guided practice', 'साथ में करें', 'मार्गदर्शनासह सराव करा')
  const title = (phase, name, intro) => { text('phase', phase); text('title', name); text('intro', intro) }
  const trace = () => detail(t('Review the demonstration', 'दिखाए गए कदम देखें', 'दाखवलेल्या कृती पाहा'),
    state.events.filter(e => e.kind === 'tap').map(e => e.id + ' · ' + e.label).join('  →  '))
  switch (mode) {
    case 'home':
      title(t('Learn together', 'साथ सीखें', 'एकत्र शिकूया'),
        t('Show me once.\nLet me try.', 'एक बार दिखाओ।\nखुद करने दो।', 'एकदा दाखवा.\nमला करू द्या.'),
        t('Teach a timer in your own way. Dikhao turns your taps into a lesson and helps you find your way back if you get stuck.',
          'अपने तरीके से टाइमर लगाकर दिखाइए। दिखाओ उससे पाठ बनाएगा और अटकने पर रास्ता दिखाएगा।',
          'तुमच्या पद्धतीने टाइमर लावून दाखवा. दिखाओ त्यातून धडा तयार करेल आणि अडल्यास मदत करेल.'))
      if (available) {
        action(t('Teach a timer →', 'टाइमर सिखाएँ →', 'टाइमर शिकवा →'), teach)
        action(trySample, sampleRun, true)
        text('note', t('Teaching uses Gemini. The sample works without AI.', 'सिखाने में Gemini की मदद मिलती है। नमूना बिना AI के चलता है।', 'शिकवण्यासाठी Gemini वापरले जाते. नमुना AI शिवाय चालतो.'))
      } else {
        text('intro', t('See how Gemini learned a five-minute timer, then try it yourself. Take a wrong turn and follow the ring back.',
          'देखिए Gemini ने पाँच मिनट का टाइमर कैसे सीखा। फिर खुद कोशिश कीजिए। कहीं अटकें तो गोले को देखिए।',
          'Gemini ने पाच मिनिटांचा टाइमर कसा शिकला ते पाहा. मग स्वतः करून पाहा. अडल्यास वर्तुळाची मदत घ्या.'))
        if (example) action(recorded, playback)
        action(pick, teach, Boolean(example))
        text('note', t('Recorded example and offline practice. No live AI requests on this demo.', 'यह पहले से बना पाठ है। अभ्यास के दौरान AI को कुछ नहीं भेजते।', 'हा आधी तयार केलेला धडा आहे. सरावात AI कडे काहीही पाठवले जात नाही.'))
      }
      break
    case 'teach':
      title(t('Show once', 'दिखाइए', 'दाखवा'), t('Set any timer', 'टाइमर लगाइए', 'टाइमर लावा'),
        t('Try a detour through Stopwatch first. For five minutes, tap 5 then 00.', 'पहले Stopwatch भी खोलकर देखिए। पाँच मिनट के लिए 5 फिर 00 दबाइए।', 'आधी Stopwatch उघडून पाहा. पाच मिनिटांसाठी 5 मग 00 दाबा.'))
      if (Number(state.digits) % 100 >= 60) text('note', t('Seconds must be below 60. Use ⌫ to edit.', 'सेकंड 60 से कम रखें। ⌫ से बदलिए।', 'सेकंद 60 पेक्षा कमी ठेवा. ⌫ वापरा.'))
      break
    case 'local':
      title(provenance(), say(lesson.goal),
        t('Practise the time you chose using the clock’s own rules. No information was sent to AI.',
          'अपने चुने समय का अभ्यास कीजिए। जानकारी AI को नहीं भेजी गई है।',
          'निवडलेल्या वेळेचा सराव करा. AI कडे माहिती पाठवलेली नाही.'))
      trace()
      action(start, () => practise(lesson))
      action(pick, teach, true)
      break
    case 'consent':
      title(t('Review', 'जाँचें', 'तपासा'), display(state.digits),
        t('Send this exercise’s taps and clock labels to Gemini to create your lesson? It can also help with wrong turns during practice.',
          'पाठ बनाने के लिए इस अभ्यास के बटन और घड़ी के शब्द Gemini को भेजें? अभ्यास में अटकने पर भी इससे मदद मिलेगी।',
          'धडा बनवण्यासाठी या सरावातील बटणे आणि घड्याळावरील शब्द Gemini ला पाठवायचे? सरावात अडल्यासही मदत मिळेल.'))
      trace()
      action(t('Make my lesson', 'पाठ बनाएँ', 'धडा बनवा'), generate)
      action(redo, teach, true)
      text('note', t('Google may use free-tier requests to improve its services.', 'Google अपनी सेवा सुधारने के लिए यह जानकारी इस्तेमाल कर सकता है।', 'Google सेवा सुधारण्यासाठी ही माहिती वापरू शकते.'))
      break
    case 'loading':
      title('Gemini', t('Making your lesson…', 'पाठ बन रहा है…', 'धडा तयार होत आहे…'),
        t('Checking each step against what you showed.', 'हर कदम को आपके दिखाए काम से मिला रहे हैं।', 'प्रत्येक कृती तुम्ही दाखवलेल्या कामाशी तपासत आहोत.'))
      action(t('Cancel', 'रद्द करें', 'रद्द करा'), () => change('consent', false), true)
      break
    case 'review':
      title(provenance(), say(lesson.goal), lesson.recorded
        ? t('This is a saved Gemini response. The teacher opened Stopwatch first. See which taps were kept.',
          'यह Gemini का सहेजा हुआ उत्तर है। पहले Stopwatch खुला था। देखिए किन कदमों को रखा गया।',
          'हे Gemini चे जतन केलेले उत्तर आहे. आधी Stopwatch उघडले होते. कोणत्या कृती ठेवल्या ते पाहा.')
        : t('Open a step to see why it was kept.', 'कारण देखने के लिए कदम खोलिए।', 'कारण पाहण्यासाठी कृती उघडा.'))
      if (lesson.recorded) trace()
      lesson.steps.forEach((s, i) => detail((i + 1) + '. ' + say(s.say), say(s.why) + ' · ' + s.events.join(', ') + ' · ' + s.controls.join(' → ')))
      for (const x of lesson.ignored) {
        const names = x.events.map(id => state.events.find(e => e.id === id)?.label).filter(Boolean)
        detail([t('Left out', 'हटाया गया', 'वगळले'), ...names, x.events.join(', ')].join(' · '), say(x.reason))
      }
      action(start, () => practise(lesson))
      action(lesson.recorded ? pick : redo, teach, true)
      text('note', lesson.model + ' · ' + (lesson.ms / 1000).toFixed(1) + ' s')
      break
    case 'play':
      title(provenance() + ' • ' + display(lesson.digits),
        say(lesson.goal), alone ? t('No circles unless you ask.', 'माँगने पर ही गोला दिखेगा।', 'मागितल्यावरच वर्तुळ दिसेल.') :
          t('Follow the ring. Open Stopwatch to try a wrong turn.', 'गोले के अंदर दबाइए। रास्ता बदलने के लिए Stopwatch खोलिए।', 'वर्तुळात दाबा. वाट बदलून पाहण्यासाठी Stopwatch उघडा.'))
      if (alone) action(t('Give me a hint', 'मदद चाहिए', 'मदत हवी'), () => {
        if (!reveal) hints++
        reveal = true
        if (wrong) rescue()
        render()
      })
      break
    case 'done':
      title(display(lesson.digits) + ' ✓', alone && !hints ? t('You did it yourself!', 'आपने खुद कर लिया!', 'तुम्ही स्वतः केले!') :
        t('Timer started!', 'टाइमर शुरू हो गया!', 'टाइमर सुरू झाला!'),
        alone ? t('Hints used', 'मदद ली', 'मदत घेतली') + ' • ' + hints :
          t('Now try the same timer with the circles switched off.', 'अब यही टाइमर बिना गोले के लगाकर देखिए।', 'आता हाच टाइमर वर्तुळाशिवाय लावून पाहा.'))
      if (alone && !hints) action(available ? t('Teach another timer', 'दूसरा टाइमर सिखाएँ', 'दुसरा टाइमर शिकवा') : pick, teach)
      else action(retry, () => practise(lesson, true))
      action(start, () => practise(lesson), true)
      if (lastGuided != null) text('note', t('Guided corrections', 'साथ में रास्ता दिखाया', 'मार्गदर्शनासह दुरुस्त्या') + ' • ' + lastGuided)
      break
    default:
      title(t('Let’s try again', 'फिर कोशिश करें', 'पुन्हा प्रयत्न करूया'), t('No lesson created', 'पाठ नहीं बना', 'धडा तयार झाला नाही'),
        error || t('Please show a shorter task.', 'थोड़ा छोटा काम दिखाइए।', 'थोडे लहान काम दाखवा.'))
      if (mode === 'error') action(t('Try again', 'फिर कोशिश करें', 'पुन्हा प्रयत्न करा'), generate)
      action(trySample, sampleRun, true)
      if (example) action(recorded, playback, true)
      action(redo, teach, true)
  }
  clock()
}
const film = $('demo').querySelector('video')
$('watch').onclick = () => {
  $('demo').showModal()
  film.play().catch(() => { /* Native controls and a direct link remain available. */ })
}
$('demo').onclose = () => film.pause()
document.querySelectorAll('[data-lang]').forEach(b => {
  b.onclick = () => {
    cancel()
    locale = b.dataset.lang
    try { localStorage.setItem('dikhao-language', locale) } catch { /* Still usable without storage. */ }
    render()
  }
})
render()
// Only the server can report whether live lessons are configured. Keep key-free practice usable on failure.
fetch('/api/health', { cache: 'no-store', signal: AbortSignal.timeout?.(4000) })
  .then(r => r.ok ? r.json() : null)
  .then(status => {
    if (status?.configured && mode === 'home' && !$('actions').contains(document.activeElement)) {
      available = true
      render()
    }
  }).catch(() => {})
