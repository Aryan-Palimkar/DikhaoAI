// npm run browser checks the local site without using the AI. --live asks the real AI for one lesson per app named, for example --live=chat,contacts --rescue=chat
import assert from 'node:assert/strict'
import { chromium } from 'playwright-core'

const base = process.env.DIKHAO_URL || 'http://127.0.0.1:3000/'
const shots = process.env.DIKHAO_SHOTS
const asked = process.argv.find(a => a.startsWith('--live'))
const browser = await chromium.launch({ channel: process.env.DIKHAO_BROWSER || 'chrome' })
const errors = []
try {
  const page = await browser.newPage({ viewport: { width: 1280, height: 850 } })
  page.on('pageerror', error => errors.push(error.message))
  page.on('console', m => { if (/Content Security Policy/.test(m.text()) && !/kaspersky/i.test(m.text())) errors.push(m.text()) })
  page.setDefaultTimeout(6500)
  const act = (n = 0) => page.locator('#actions > *').nth(n).click()
  const button = name => page.locator('#screen [data-key="' + name + '"]')
  const key = name => button(name).click()
  const phase = async name => page.locator('body[data-mode="' + name + '"]').waitFor()
  const point = async name => {
    const ring = page.locator('.point')
    assert.equal(await ring.count(), 1)
    assert.equal(await ring.evaluate(b => b.dataset.key ?? 'group'), name)
  }
  const none = async () => assert.equal(await page.locator('.point').count(), 0)
  const cue = () => page.locator('#cue').innerText()
  const lang = code => page.locator('[data-lang="' + code + '"]').click()
  const scores = () => page.locator('.score dd').allInnerTexts()
  const snap = name => shots && page.waitForTimeout(300).then(() => page.screenshot({ path: shots + '/' + name + '.png', fullPage: true }))
  const fits = async () => assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true)
  const card = (id, n) => page.locator('.card[data-task="' + id + '"] button').nth(n).click()
  const open = async () => {
    const status = page.waitForResponse(r => r.url().endsWith('/api/health')).catch(() => null)
    await page.goto(base, { waitUntil: 'networkidle', timeout: 20000 })
    await status
    await phase('home')
  }
  /** A step is a button, or [field, text]. */
  const steps = async (...list) => { for (const s of list) Array.isArray(s) ? await button(s[0]).fill(s[1]) : await key(s) }
  const right = {
    clock: ['Timer', '2', '00', 'Start'],
    contacts: ['Create contact', ['Name', 'Meena'], ['Phone', '55500 12345'], 'Save'],
    chat: ['Sunita', 'Photos', 'Boat', 'View once', 'Send'],
    settings: ['Display', 'Text size', 'Make larger', 'Done'],
  }

  const posts = []
  // Kaspersky adds its own script to every page on some laptops. Nothing else may be sent.
  page.on('request', req => {
    const url = new URL(req.url())
    if (req.method() === 'POST' && !url.hostname.endsWith('.kaspersky-labs.com')) posts.push(url.pathname)
  })
  if (!process.argv.includes('--published')) await page.route('**/api/health', route => route.fulfill({ json: { ok: true, configured: false } }))
  await open()
  await snap('home-desktop')
  assert.match(await page.locator('#actions a').getAttribute('href'), /releases\/latest\/download\/dikhao\.apk$/)
  await page.locator('#watch').click()
  await page.waitForFunction(() => {
    const v = document.querySelector('#demo video')
    return v.currentTime > 0 && v.videoWidth === 1280 && v.videoHeight === 720 && v.duration < 120
  }, null, { timeout: 20000 })
  await page.keyboard.press('Escape')
  await page.locator('#demo').waitFor({ state: 'hidden' })
  await page.waitForFunction(() => document.querySelector('#demo video').paused)
  assert.equal(await page.locator('#watch').evaluate(b => b === document.activeElement), true)
  console.log('Android film, pause and focus return passed')

  /** Every preset: wrong turns, back, finish, then alone. Expected: wrong turns together, and the ring after each press. */
  const guided = {
    async clock() {
      await point('Timer'); await key('Stopwatch'); assert.match(await cue(), /‘Timer’/); await point('Timer'); await snap('clock-wrong-' + size)
      await steps('Timer', '6'); await point('Backspace'); await key('Start'); await phase('play'); await point('Backspace')
      await steps('Backspace', '2'); await point('00'); await key('00'); await point('Start'); await key('Start')
      return '3'
    },
    async contacts() {
      await key('Asha'); await phase('play'); await point('Back'); await snap('contacts-wrong-' + size)
      await key('Back'); await point('Create contact'); await key('Create contact'); await point('Name')
      await button('Name').pressSequentially('Meena'); await point('Phone')
      assert.equal(await button('Name').inputValue(), 'Meena')
      await page.keyboard.press('Enter'); await page.keyboard.type('55500 12345'); await point('Save'); await snap('contacts-form-' + size)
      await key('Save')
      return '1'
    },
    async chat() {
      await steps('Asha', 'Photos', 'Tea', 'View once'); await phase('play'); await point('Back')
      assert.equal(await button('Send').isDisabled(), true); await snap('chat-covered-' + size)
      await steps('Back', 'Back', 'Back', 'Sunita'); await phase('play'); await point('Photos')
      await key('Photos'); await point('group'); await snap('chat-gallery-' + size)
      await key('Boat'); await point('View once'); await key('Send'); await phase('play'); await point('View once'); await snap('chat-held-' + size)
      await key('View once'); await point('Send'); await key('Send')
      return null
    },
    async settings() {
      await key('Sound'); await point('Back'); await steps('Back', 'Display', 'Text size', 'Make larger', 'More options')
      await point('Not now'); await snap('settings-tip-' + size)
      await key('Not now'); await point('Done'); await key('Make larger'); await point('Make smaller'); await key('Done'); await phase('play')
      await key('Make smaller'); await point('Done'); await snap('settings-size-' + size); await key('Done')
      return '4'
    },
  }
  let size = 'desktop'
  for (const [width, height, code] of [[1280, 850, 'en'], [360, 740, 'hi'], [360, 740, 'mr']]) {
    size = width + '-' + code
    await page.setViewportSize({ width, height })
    await open()
    await lang(code)
    await snap('home-' + size)
    await fits()
    await act()
    await phase('pick')
    await snap('pick-' + size)
    await fits()
    await page.locator('#links button').last().click()
    for (const id of Object.keys(right)) {
      // One tap from the first screen to the ring.
      await page.locator('#screen [data-task="' + id + '"]').click()
      await phase('play')
      assert.match(await page.locator('#phase').innerText(), { en: /Ready-made sample/, hi: /नमूना/, mr: /नमुना/ }[code])
      await snap(id + '-start-' + size)
      const expected = code === 'en' ? await guided[id]() : (await steps(...right[id]), '0')
      await phase('done')
      if (expected) assert.deepEqual(await scores(), [expected])
      await snap(id + '-done-' + size)
      await act()
      await none()
      if (id === 'chat') assert.match(await page.locator('#story').innerText(), /Sunita/)
      await snap(id + '-solo-' + size)
      await fits()
      await act()
      assert.equal(await page.locator('.point').count(), 1)
      await steps(...right[id])
      await phase('done')
      assert.equal((await scores()).slice(1).join(), '0,1')
      await act()
      await steps(...right[id])
      await phase('done')
      assert.equal((await scores()).slice(1).join(), '0,0')
      await snap(id + '-alone-' + size)
      await page.locator('#reset').click()
      await phase('pick')
      // Teaching without a live AI still gives practice, and says so.
      await card(id, 1)
      await phase('teach')
      await steps(...right[id])
      await phase('local')
      assert.match(await page.locator('#phase').innerText(), { en: /without AI/, hi: /बिना AI/, mr: /AI शिवाय/ }[code])
      await act()
      await phase('play')
      await page.locator('#reset').click()
      await page.locator('#links button').last().click()
      await phase('home')
    }
    await act()
    await page.locator('#recorded').click()
    await phase('review')
    assert.match(await page.locator('#details').innerText(), /Stopwatch/)
    await fits()
    console.log('Every task guided, with a hint, alone and taught without AI passed at ' + size)
  }
  assert.deepEqual(posts, [])

  await page.setViewportSize({ width: 1280, height: 850 })
  await page.emulateMedia({ colorScheme: 'dark', reducedMotion: 'reduce' })
  await open()
  await lang('en')
  await snap('home-dark')
  // Keyboard only: choose the photo task and make the first press.
  await page.locator('#screen [data-task=chat]').focus()
  await page.keyboard.press('Enter')
  await button('Sunita').focus()
  await page.keyboard.press('Enter')
  await point('Photos')
  assert.equal(await page.evaluate(() => document.querySelector('#screen').contains(document.activeElement)), true)
  await snap('chat-dark')
  await page.emulateMedia({ colorScheme: 'light', reducedMotion: null })

  if (!process.argv.includes('--published')) {
    await page.unroute('**/api/health')
    await page.route('**/api/health', route => route.fulfill({ json: { ok: true, configured: true } }))
    await page.route('**/api/lesson', route => route.fulfill({ status: 503, json: {} }))
    await open()
    await act()
    await card('contacts', 1)
    await steps(...right.contacts)
    await phase('consent')
    await snap('consent')
    assert.deepEqual(posts, [])
    await act()
    await phase('error')
    await snap('busy')
    await act(1)
    await phase('play')
    assert.match(await page.locator('#phase').innerText(), /without AI/)
    await steps(...right.contacts)
    await phase('done')
    assert.deepEqual(posts, ['/api/lesson'])
    console.log('Consent, and practice without AI after a refused request, passed')
  }

  if (asked) {
    await page.unrouteAll()
    const slip = { clock: ['Stopwatch'], contacts: ['Asha', 'Back'], chat: ['Asha', 'Back'], settings: ['Sound', 'Back'] }
    for (const id of (asked.split('=')[1] ?? 'clock').split(',')) {
      await open()
      await lang('en')
      await act()
      await page.waitForTimeout(300)
      await card(id, 1)
      await steps(...slip[id], ...right[id])
      await phase('consent')
      const answer = page.waitForResponse(r => r.url().endsWith('/api/lesson'), { timeout: 55000 })
      await act()
      const lesson = await answer.then(r => r.json())
      console.log(id, 'lesson:', lesson.status ?? lesson.error, lesson.model, lesson.ms + ' ms')
      await page.locator('body:is([data-mode=review],[data-mode=error])').waitFor({ timeout: 5000 })
      await snap('live-' + id)
      if (await page.locator('body').getAttribute('data-mode') === 'error') { console.log(id, 'not used:', await page.locator('#intro').innerText(), JSON.stringify(lesson.steps?.map(s => s.events))); continue }
      console.log(await page.locator('#details').innerText())
      await lang('mr')
      assert.match(await page.locator('h1').innerText(), /[ऀ-ॿ]/)
      await lang('en')
      await act()
      if (process.argv.find(a => a.startsWith('--rescue='))?.includes(id)) {
        const help = page.waitForResponse(r => r.url().endsWith('/api/rescue'), { timeout: 12000 })
        await key('More options')
        const r = await help.then(x => x.json())
        console.log(id, 'rescue:', r.what ?? r.error, r.say, r.model, r.ms + ' ms')
        await page.locator('.point').waitFor()
        await point('Not now')
        await snap('live-rescue-' + id)
        await key('Not now')
      }
      await steps(...right[id])
      await phase('done')
      await act()
      await none()
      await steps(...right[id])
      await phase('done')
      assert.equal((await scores()).slice(1).join(), '0,0')
      console.log(id, 'live lesson practised, then done alone')
    }
  }
  assert.deepEqual(errors, [])
} finally {
  await browser.close()
}
