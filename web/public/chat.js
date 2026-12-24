export const friends = ['Asha', 'Ramesh', 'Sunita']
export const pictures = ['Flower', 'Boat', 'Hills', 'Tea']
const back = { label: 'Back', symbol: true }
const parent = { preview: 'gallery', gallery: 'chat', chat: 'chats' }

export const chat = {
  id: 'chat', name: 'Practice Chat', preset: { to: 'Sunita', once: true }, commits: ['Send'], aside: ['Calls', 'Chats'],
  fresh: () => ({ view: 'chats', person: '', picture: '', once: false, sent: false }),
  // Every chat already holds an old view-once photo. Only Send in this attempt counts.
  result: s => s.sent ? { to: s.person, once: s.once } : null,
  look(s) {
    if (s.view === 'chat') return { title: s.person, texts: ['Yesterday: you sent a view-once photo, opened', ...(s.sent ? ['Just now: you sent a ' + (s.once ? 'view-once photo' : 'photo')] : [])],
      controls: [back, { label: 'Photos' }] }
    if (s.view === 'gallery') return { title: 'Choose a photo', texts: ['To ' + s.person], controls: [back, ...pictures.map(label => ({ label, role: 'item', choice: 'own' }))] }
    if (s.view === 'preview') return { title: 'Photo', texts: ['To ' + s.person, 'View once is ' + (s.once ? 'on' : 'off')], controls: [back, { label: 'View once', role: 'switch', on: s.once }, { label: 'Send' }] }
    const tabs = ['Chats', 'Calls'].map((label, i) => ({ label, role: 'tab', on: (i === 1) === (s.view === 'calls') }))
    return s.view === 'calls' ? { title: 'Calls', texts: ['No calls yet'], controls: tabs }
      : { title: 'Chats', texts: [], controls: [...friends.map(label => ({ label, role: 'item', choice: 'person' })), ...tabs] }
  },
  move(s, label) {
    if (label === 'Back') return { view: parent[s.view] }
    if (label === 'Photos') return { view: 'gallery' }
    if (label === 'View once') return { once: !s.once }
    if (label === 'Send') return { view: 'chat', sent: true }
    if (friends.includes(label)) return { view: 'chat', person: label }
    if (pictures.includes(label)) return { view: 'preview', picture: label, once: false }
    return label.toLowerCase() === s.view ? null : { view: label.toLowerCase() }
  },
  wants(s, goal) {
    if (s.view === 'calls') return ['Chats']
    if (s.view === 'chats') return [goal.to]
    if (s.person !== goal.to) return ['Back']
    if (s.view === 'chat') return ['Photos']
    if (s.view === 'gallery') return pictures
    return [s.once === goal.once ? 'Send' : 'View once']
  },
  /** Send stays covered in any other chat, as in the Android app. */
  covered: (s, goal) => s.view === 'preview' && s.person !== goal.to ? 'Send' : null,
  /** The value that matters, for lessons whose words leave it out. */
  aim: ({ to, once }) => ({ en: 'To ' + to + (once ? ', with View once on.' : '.'), hi: to + ' को' + (once ? ', View once चालू करके।' : '।'), mr: to + ' यांना' + (once ? ', View once चालू करून.' : '.') }),
  goal: ({ to, once }) => once ? { en: 'Send ' + to + ' a photo that opens once', hi: to + ' को एक बार खुलने वाली फ़ोटो भेजें', mr: to + ' यांना एकदाच उघडणारा फोटो पाठवा' }
    : { en: 'Send ' + to + ' a photo', hi: to + ' को फ़ोटो भेजें', mr: to + ' यांना फोटो पाठवा' },
  cue(s, goal, want) {
    if (s.view === 'calls') return { en: 'These are calls. Tap ‘Chats’.', hi: 'यह कॉल का पन्ना है। ‘Chats’ दबाइए।', mr: 'हे कॉलचे पान आहे. ‘Chats’ दाबा.' }
    if (want === 'Back') return { en: 'This is ' + s.person + '’s chat, not ' + goal.to + '’s. Go back with the arrow.', hi: 'यह ' + s.person + ' की चैट है। ' + goal.to + ' की चैट के लिए तीर दबाकर वापस जाइए।', mr: 'ही ' + s.person + ' यांची चॅट आहे. ' + goal.to + ' यांच्या चॅटसाठी बाण दाबून मागे जा.' }
    if (s.view === 'gallery') return { en: 'Choose any photo you like.', hi: 'जो फ़ोटो भेजनी है, उसे चुनिए।', mr: 'जो फोटो पाठवायचा आहे तो निवडा.' }
    if (want === 'View once') return goal.once ? { en: 'Tap ‘View once’ so the photo opens only one time.', hi: '‘View once’ दबाइए, ताकि फ़ोटो एक ही बार खुले।', mr: '‘View once’ दाबा, म्हणजे फोटो एकदाच उघडेल.' }
      : { en: 'Tap ‘View once’ to turn it off.', hi: '‘View once’ दबाकर इसे बंद कीजिए।', mr: '‘View once’ दाबून ते बंद करा.' }
    if (want === 'Send') return { en: 'It is going to ' + s.person + '. Tap ‘Send’.', hi: 'यह ' + s.person + ' को जाएगी। ‘Send’ दबाइए।', mr: 'हा ' + s.person + ' यांना जाईल. ‘Send’ दाबा.' }
  },
}
