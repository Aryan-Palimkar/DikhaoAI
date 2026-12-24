export const tabs = ['Clock', 'Timer', 'Stopwatch']
export const keys = ['1','2','3','4','5','6','7','8','9','00','0','Backspace']
export const display = digits => digits.padStart(4, '0').replace(/(\d\d)(\d\d)/, '$1:$2')
const seconds = digits => Math.floor(Number(digits) / 100) * 60 + Number(digits) % 100
const valid = digits => Number(digits) > 0 && Number(digits) % 100 < 60

export function remaining(digits, elapsedMs) {
  const left = Math.max(0, seconds(digits) - Math.floor(Math.max(0, elapsedMs) / 1000))
  return display(String(Math.floor(left / 60) * 100 + left % 60))
}

export const clock = {
  id: 'clock', name: 'Practice Clock', preset: { digits: '200' }, commits: ['Start'], aside: ['Backspace', 'Stopwatch', 'Clock'],
  fresh: () => ({ tab: 'Clock', digits: '', running: false }),
  result: s => s.running ? { digits: s.digits } : null,
  look: s => ({
    title: s.tab,
    texts: s.tab !== 'Timer' ? [] : [display(s.digits) + (s.running ? ' countdown started' : ' (minutes:seconds)')],
    controls: [...tabs.map(label => ({ label, role: 'tab', on: label === s.tab })),
      ...(s.tab !== 'Timer' || s.running ? [] : [...keys.map(label => ({ label, role: 'key' })), { label: 'Start', off: !valid(s.digits) }])],
  }),
  move(s, label) {
    if (tabs.includes(label)) return label === s.tab ? null : { tab: label }
    if (label === 'Start') return { running: true }
    const digits = label === 'Backspace' ? s.digits.slice(0, -1) : (s.digits + label).replace(/^0+/, '')
    return digits.length > 4 || digits === s.digits ? null : { digits }
  },
  wants(s, { digits }) {
    if (s.tab !== 'Timer') return ['Timer']
    if (!digits.startsWith(s.digits)) return ['Backspace']
    const rest = digits.slice(s.digits.length)
    return [!rest ? 'Start' : rest.startsWith('00') ? '00' : rest[0]]
  },
  // 5, 0, 0 is as good as 5, 00.
  fine: (s, { digits }) => s.tab === 'Timer' && digits.startsWith(s.digits),
  goal: ({ digits }) => digits === '200' ? { en: 'Start a two-minute timer', hi: 'दो मिनट का टाइमर लगाएँ', mr: 'दोन मिनिटांचा टाइमर लावा' }
    : { en: 'Start a ' + display(digits) + ' timer', hi: display(digits) + ' का टाइमर लगाएँ', mr: display(digits) + ' चा टाइमर लावा' },
  cue(s, goal, want) {
    if (s.tab === 'Stopwatch') return { en: 'This is the stopwatch. Tap ‘Timer’.', hi: 'यह स्टॉपवॉच है। ‘Timer’ दबाइए।', mr: 'हे स्टॉपवॉच आहे. ‘Timer’ दाबा.' }
    if (want === 'Backspace') return { en: 'That’s okay. Erase one digit with ⌫.', hi: 'कोई बात नहीं। ⌫ से एक अंक मिटाइए।', mr: 'हरकत नाही. ⌫ दाबून एक अंक पुसा.' }
    if (want === 'Start') return { en: 'The time is ready. Tap ‘Start’.', hi: 'समय भर गया है। ‘Start’ दबाइए।', mr: 'वेळ भरली आहे. ‘Start’ दाबा.' }
  },
}
