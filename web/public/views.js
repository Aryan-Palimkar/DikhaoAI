// Draws the pretend apps. Every button asks `key`, so what can be pressed is decided by the rules, not here.
import { display, keys, tabs } from './clock.js'
import { friends, pictures } from './chat.js'
import { people } from './contacts.js'
import { sizes } from './settings.js'

const paths = {
  back: 'M20 12H4m7-7-7 7 7 7', more: 'M12 5v.2M12 12v.2M12 19v.2', plus: 'M12 4v16M4 12h16', check: 'M4 12l5 5L20 6', right: 'M9 6l6 6-6 6',
  clock: 'M20 14a8 8 0 1 1-16 0a8 8 0 1 1 16 0 M10 2h4 M12 10v4l3 1 M18 7l1.5-1.5',
  contacts: 'M16 8a4 4 0 1 1-8 0a4 4 0 1 1 8 0 M4 21q0-7 8-7t8 7',
  chat: 'M4 5h16v11h-9l-5 4v-4H4Z',
  settings: 'M3 7h7m6 0h5M3 17h3m6 0h9M16 7a3 3 0 1 1-6 0a3 3 0 1 1 6 0M12 17a3 3 0 1 1-6 0a3 3 0 1 1 6 0',
  photo: 'M3 5h18v14H3Zm0 11 5-5 4 4 3-3 6 5M16 9v.2',
}
export function el(tag, name = '', ...inside) {
  const node = document.createElement(tag)
  if (name) node.className = name
  node.append(...inside)
  return node
}
export function icon(name) {
  const make = tag => document.createElementNS('http://www.w3.org/2000/svg', tag)
  const svg = make('svg'), path = make('path')
  svg.setAttribute('viewBox', '0 0 24 24')
  svg.setAttribute('aria-hidden', 'true')
  svg.setAttribute('class', 'icon')
  path.setAttribute('d', paths[name])
  svg.append(path)
  return svg
}
const face = name => { const f = el('span', 'face', name[0]); f.setAttribute('aria-hidden', 'true'); return f }
const picture = name => { const i = el('img'); i.src = '/pictures/' + name.toLowerCase() + '.svg'; i.alt = ''; return i }

function bar(key, title, back, end = key('More options', { name: 'round', inside: [icon('more')] })) {
  const h = el('h2', '', title)
  h.tabIndex = -1
  return el('div', 'bar', ...(back ? [key('Back', { name: 'round', inside: [icon('back')] })] : []), h, end)
}
const rowOf = (key, label, ...inside) => key(label, { name: 'row', inside })
const bottom = (key, list, on) => el('div', 'tabs', ...list.map(label => key(label, { pressed: label === on })))

const draw = {
  clock(s, key) {
    const page = el('div', 'page middle')
    if (s.tab === 'Clock') {
      const dial = el('div', 'dial', el('i'))
      dial.setAttribute('aria-hidden', 'true')
      page.append(dial)
    } else page.append(el('div', 'display', s.tab === 'Timer' ? display(s.digits) : '00:00.00'))
    if (s.tab === 'Timer' && !s.running) page.append(el('div', 'pad', ...keys.map(k => key(k, { text: k === 'Backspace' ? '⌫' : k }))), key('Start', { name: 'main' }))
    return [bar(key, s.tab), bottom(key, tabs, s.tab), page]
  },
  contacts(s, key, field) {
    if (s.view === 'form') return [bar(key, 'New contact', false, key('Cancel', { name: 'plain' })),
      el('div', 'page', field('Name', s.name, 'text'), field('Phone', s.phone, 'tel'), key('Save', { name: 'main' }))]
    if (s.view === 'person' || s.view === 'saved') {
      const name = s.view === 'saved' ? s.name.trim() : s.person
      return [bar(key, 'Contact', true), el('div', 'page middle', face(name), el('strong', 'large', name), el('span', '', s.view === 'saved' ? s.phone : '55501 00000'),
        ...(s.view === 'saved' ? [el('span', 'saved', icon('check'), 'Contact saved')] : []))]
    }
    const favourites = s.view === 'favourites'
    return [bar(key, favourites ? 'Favourites' : 'Contacts'), el('div', 'page', ...(favourites ? [el('p', 'empty', 'No favourites yet')]
      : [key('Create contact', { name: 'main', inside: [icon('plus'), 'Create contact'] }), ...people.map(p => rowOf(key, p, face(p), p))])), bottom(key, ['Contacts', 'Favourites'], favourites ? 'Favourites' : 'Contacts')]
  },
  chat(s, key) {
    if (s.view === 'chat') {
      const old = el('div', 'bubble mine', el('span', 'once', '1'), el('span', '', 'Photo · Opened', el('small', '', 'Yesterday')))
      const sent = () => el('div', 'bubble mine new', el('span', 'once', s.once ? '1' : '✓'), el('span', '', s.once ? 'View once photo' : 'Photo', el('small', '', 'Sent just now')))
      return [bar(key, s.person, true), el('div', 'page talk', el('div', 'bubble', 'Hello! How are you?'), old, ...(s.sent ? [sent()] : [])),
        el('div', 'foot', key('Photos', { name: 'main', inside: [icon('photo'), 'Photos'] }))]
    }
    if (s.view === 'gallery') {
      const grid = el('div', 'grid', ...pictures.map(p => key(p, { name: 'shot', inside: [picture(p)] })))
      grid.dataset.group = ''
      return [bar(key, 'Choose a photo', true), el('div', 'page', grid)]
    }
    if (s.view === 'preview') return [bar(key, 'To ' + s.person, true), el('div', 'page middle', el('div', 'big', picture(s.picture))),
      el('div', 'foot pair', key('View once', { name: 'toggle', pressed: s.once, inside: [el('span', 'once', '1'), 'View once'] }), key('Send', { name: 'main' }))]
    const calls = s.view === 'calls'
    return [bar(key, calls ? 'Calls' : 'Chats'), el('div', 'page', ...(calls ? [el('p', 'empty', 'No calls yet')]
      : friends.map(p => rowOf(key, p, face(p), el('span', '', p, el('small', '', 'Photo · Yesterday')))))), bottom(key, ['Chats', 'Calls'], calls ? 'Calls' : 'Chats')]
  },
  settings(s, key) {
    if (s.view === 'text size') return [bar(key, 'Text size', true), el('div', 'page', el('p', 'reading size' + s.size, 'Good morning. Tea at five?'), el('p', 'middle', sizes[s.size]),
      el('div', 'pair', key('Make smaller', { name: 'soft' }), key('Make larger', { name: 'soft' })), key('Done', { name: 'main' }), ...(s.done ? [el('span', 'saved', icon('check'), 'Saved')] : []))]
    const lists = { settings: ['Sound', 'Display', 'Battery'], display: ['Brightness', 'Text size'] }
    const words = { sound: 'Ringtone volume: medium', battery: '80% left', brightness: 'Brightness: medium' }
    return [bar(key, s.view[0].toUpperCase() + s.view.slice(1), s.view !== 'settings'),
      el('div', 'page', ...(lists[s.view]?.map(l => rowOf(key, l, el('span', '', l), icon('right'))) ?? [el('p', 'empty', words[s.view])]))]
  },
}

/** The whole phone screen, with a small message on top when one has opened. */
export function screen(app, state, key, field) {
  const parts = draw[app.id](state, key, field)
  if (!state.popup) return parts
  const words = state.popup === 1 ? ['Some buttons have moved. Would you like a short tour?', 'Show me', 'Not now'] : ['The menu is now at the top.', 'Got it']
  return [...parts, el('div', 'cover', el('div', 'tip', el('p', '', words[0]), ...words.slice(1).map(l => key(l, { name: 'soft' }))))]
}
