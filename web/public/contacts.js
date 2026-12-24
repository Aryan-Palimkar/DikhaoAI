export const people = ['Asha', 'Ramesh', 'Sunita']
const digits = phone => phone.replace(/\D/g, '').length
const back = { label: 'Back', symbol: true }

export const contacts = {
  id: 'contacts', name: 'Practice Contacts', preset: { saved: true }, commits: ['Save'], aside: ['Favourites', 'Contacts', ...people],
  example: { Name: 'Meena', Phone: '55500 12345' },
  fresh: () => ({ view: 'list', person: '', name: '', phone: '', saved: false }),
  // Looking at somebody saved earlier is not a new contact. Only Save in this attempt counts.
  result: s => s.saved ? { saved: true } : null,
  look(s) {
    if (s.view === 'form') return { title: 'Create contact', texts: [s.name.trim() && 'Name is filled in', s.phone.trim() && 'Phone is filled in'].filter(Boolean),
      controls: [{ label: 'Cancel' }, { label: 'Name', role: 'field', filled: Boolean(s.name.trim()) }, { label: 'Phone', role: 'field', filled: Boolean(s.phone.trim()) },
        { label: 'Save', off: !s.name.trim() || digits(s.phone) < 5 }] }
    if (s.view === 'saved') return { title: '[private]', texts: ['Contact saved', 'Contact info'], controls: [back] }
    if (s.view === 'person') return { title: s.person, texts: ['Contact info', 'Saved last year'], controls: [back] }
    const tabs = ['Contacts', 'Favourites'].map((label, i) => ({ label, role: 'tab', on: (i === 1) === (s.view === 'favourites') }))
    return s.view === 'favourites' ? { title: 'Favourites', texts: ['No favourites yet'], controls: tabs }
      : { title: 'Contacts', texts: [], controls: [...people.map(label => ({ label, role: 'item' })), { label: 'Create contact' }, ...tabs] }
  },
  move(s, label) {
    if (label === 'Create contact') return { view: 'form', name: '', phone: '' }
    if (label === 'Save') return { view: 'saved', saved: true }
    if (people.includes(label)) return { view: 'person', person: label }
    const view = label === 'Favourites' ? 'favourites' : 'list'
    return view === s.view ? null : { view, name: '', phone: '' }
  },
  write(s, label, value) {
    const key = label === 'Name' ? 'name' : 'phone'
    const text = key === 'name' ? value.slice(0, 40) : value.replace(/[^\d+ -]/g, '').slice(0, 16)
    return text === s[key] ? null : { [key]: text }
  },
  wants: s => [s.view === 'list' ? 'Create contact' : s.view === 'favourites' ? 'Contacts' : s.view === 'person' ? 'Back'
    : !s.name.trim() ? 'Name' : digits(s.phone) < 5 ? 'Phone' : 'Save'],
  goal: () => ({ en: 'Save a new number', hi: 'नया नंबर सेव करें', mr: 'नवीन नंबर सेव्ह करा' }),
  cue(s, goal, want) {
    if (s.view === 'person') return { en: 'This is ' + s.person + '’s page. Go back with the arrow.', hi: 'यह ' + s.person + ' का पन्ना है। तीर दबाकर वापस जाइए।', mr: 'हे ' + s.person + ' चे पान आहे. बाण दाबून मागे जा.' }
    if (s.view === 'favourites') return { en: 'These are favourites. Tap ‘Contacts’.', hi: 'यह पसंदीदा लोगों का पन्ना है। ‘Contacts’ दबाइए।', mr: 'हे आवडत्या लोकांचे पान आहे. ‘Contacts’ दाबा.' }
    if (want === 'Name') return { en: 'Tap ‘Name’ and type a made-up name, such as Meena.', hi: '‘Name’ दबाइए और कोई बनावटी नाम लिखिए, जैसे Meena।', mr: '‘Name’ दाबा आणि एखादे काल्पनिक नाव लिहा, जसे Meena.' }
    if (want === 'Phone') return { en: 'Name complete? Tap ‘Phone’ and type a made-up number, such as 55500 12345.', hi: 'नाम पूरा हो गया? अब ‘Phone’ दबाइए और बनावटी नंबर लिखिए, जैसे 55500 12345।', mr: 'नाव पूर्ण झाले? आता ‘Phone’ दाबा आणि काल्पनिक नंबर लिहा, जसे 55500 12345.' }
    if (want === 'Save') return { en: 'Number complete? Tap ‘Save’.', hi: 'नंबर पूरा हो गया? अब ‘Save’ दबाइए।', mr: 'नंबर पूर्ण झाला? आता ‘Save’ दाबा.' }
  },
}
