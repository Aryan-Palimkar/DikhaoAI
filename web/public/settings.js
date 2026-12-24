export const sizes = ['Small', 'Normal', 'Large', 'Largest']
const pages = { settings: ['Sound', 'Display', 'Battery'], display: ['Brightness', 'Text size'] }
const parent = { sound: 'settings', display: 'settings', battery: 'settings', brightness: 'display', 'text size': 'display' }
const words = { sound: 'Ringtone volume: medium', battery: '80% left', brightness: 'Brightness: medium' }
const back = { label: 'Back', symbol: true }

export const settings = {
  id: 'settings', name: 'Practice Settings', preset: { size: 'Large' }, commits: ['Done'], aside: ['Sound', 'Battery', 'Brightness'],
  fresh: () => ({ view: 'settings', size: 1, done: false }),
  result: s => s.done ? { size: sizes[s.size] } : null,
  look(s) {
    const title = s.view[0].toUpperCase() + s.view.slice(1)
    if (s.view === 'text size') return { title, texts: ['Text size: ' + sizes[s.size], ...(s.done ? ['Saved'] : [])], controls: [back,
      { label: 'Make smaller', off: s.size === 0 || s.done }, { label: 'Make larger', off: s.size === 3 || s.done }, { label: 'Done', off: s.size === 1 || s.done }] }
    return { title, texts: words[s.view] ? [words[s.view]] : [], controls: [...(parent[s.view] ? [back] : []), ...(pages[s.view] ?? []).map(label => ({ label, role: 'item' }))] }
  },
  // Leaving without Done keeps the old size.
  move: (s, label) => label === 'Back' ? { view: parent[s.view], size: 1 } : label === 'Done' ? { done: true }
    : label === 'Make larger' ? { size: s.size + 1 } : label === 'Make smaller' ? { size: s.size - 1 } : { view: label.toLowerCase() },
  wants(s, goal) {
    if (s.view === 'settings') return ['Display']
    if (s.view === 'display') return ['Text size']
    if (s.view !== 'text size') return ['Back']
    const target = sizes.indexOf(goal.size)
    return [s.size < target ? 'Make larger' : s.size > target ? 'Make smaller' : 'Done']
  },
  /** The value that matters, for lessons whose words leave it out. */
  aim: ({ size }) => ({ en: 'Size: ' + size + '.', hi: 'आकार: ' + size + '।', mr: 'आकार: ' + size + '.' }),
  goal: ({ size }) => size === 'Small' ? { en: 'Make the text smaller', hi: 'अक्षर छोटे करें', mr: 'अक्षरे लहान करा' } : { en: 'Make the text bigger', hi: 'अक्षर बड़े करें', mr: 'अक्षरे मोठी करा' },
  cue(s, goal, want) {
    const page = { sound: ['sound', 'आवाज़', 'आवाजाचे'], battery: ['battery', 'बैटरी', 'बॅटरीचे'], brightness: ['brightness', 'रोशनी', 'प्रकाशाचे'] }[s.view]
    if (page) return { en: 'This is the ' + page[0] + ' page. Go back with the arrow.', hi: 'यह ' + page[1] + ' का पन्ना है। तीर दबाकर वापस जाइए।', mr: 'हे ' + page[2] + ' पान आहे. बाण दाबून मागे जा.' }
    if (want === 'Make larger') return { en: 'Tap ‘Make larger’ and watch the words grow.', hi: '‘Make larger’ दबाइए और अक्षर बड़े होते देखिए।', mr: '‘Make larger’ दाबा आणि अक्षरे मोठी होताना पाहा.' }
    if (want === 'Make smaller' && goal.size !== 'Small') return { en: 'That’s okay. Tap ‘Make smaller’ once.', hi: 'कोई बात नहीं। एक बार ‘Make smaller’ दबाइए।', mr: 'हरकत नाही. एकदा ‘Make smaller’ दाबा.' }
    if (want === 'Done') return { en: 'This size is right. Tap ‘Done’.', hi: 'यह आकार ठीक है। ‘Done’ दबाइए।', mr: 'हा आकार बरोबर आहे. ‘Done’ दाबा.' }
  },
}
