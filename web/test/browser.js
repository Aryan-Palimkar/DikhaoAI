// npm run browser checks the local site with no provider quota. --live opts into a real synthetic request.
import assert from 'node:assert/strict'
import { chromium } from 'playwright-core'

const base = process.env.DIKHAO_URL || 'http://127.0.0.1:3000/'
const browser = await chromium.launch({ channel: 'chrome' })
const errors = []
try {
  const page = await browser.newPage({ viewport: { width: 1280, height: 850 } })
  page.on('pageerror', error => errors.push(error.message))
  page.setDefaultTimeout(6500)
  const actions = page.locator('#actions button')
  const act = (n = 0) => actions.nth(n).click()
  const key = name => page.locator('[data-key="' + name + '"]').click()
  const phase = async name => page.locator('body[data-mode="' + name + '"]').waitFor()
  const point = async name => assert.equal(await page.locator('.point').getAttribute('data-key'), name)
  const lang = code => page.locator('[data-lang="' + code + '"]').click()
  const enter = async digit => {
    for (const k of ['Timer', digit, '00', 'Start']) await key(k)
  }
  const open = async () => {
    const status = page.waitForResponse(r => r.url().endsWith('/api/health')).catch(() => null)
    await page.goto(base, { waitUntil: 'networkidle', timeout: 20000 })
    await status
    await phase('home')
  }
  const practise = async digit => {
    await phase('play')
    await point('Timer')
    await key('Stopwatch')
    await point('Timer')
    await key('Timer')
    await key('6')
    await point('Backspace')
    await key('Start')
    await phase('play')
    await key('Backspace')
    await key(digit)
    await point('00')
    await key('00')
    await point('Start')
    await key('Start')
    await phase('done')
    await act()
    assert.equal(await page.locator('.point').count(), 0)
    await enter(digit)
    await phase('done')
    assert.match(await page.locator('#intro').innerText(), /• 0$/)
  }

  const posts = []
  // Kaspersky adds its own script to every page on some laptops. Nothing else may be sent.
  page.on('request', req => {
    const url = new URL(req.url())
    if (req.method() === 'POST' && !url.hostname.endsWith('.kaspersky-labs.com')) posts.push(url.pathname)
  })
  if (!process.argv.includes('--published')) {
    await page.route('**/api/health', route => route.fulfill({ json: { ok: true, configured: false } }))
  }
  await open()
  const film = page.locator('#demo video')
  await page.locator('#watch').click()
  await page.waitForFunction(() => {
    const v = document.querySelector('#demo video')
    return v.currentTime > 0 && v.videoWidth === 1280 && v.videoHeight === 720 && v.duration < 120
  }, null, { timeout: 20000 })
  await page.keyboard.press('Escape')
  await page.locator('#demo').waitFor({ state: 'hidden' })
  await page.waitForFunction(() => document.querySelector('#demo video').paused)
  assert.equal(await film.isVisible(), false)
  assert.equal(await page.locator('#watch').evaluate(b => b === document.activeElement), true)
  console.log('Android demo playback, pause and focus return passed')
  await act()
  await phase('review')
  assert.match(await page.locator('#phase').innerText(), /Recorded/)
  assert.match(await page.locator('#details').innerText(), /Stopwatch/)
  await act()
  await practise('5')
  await page.locator('#reset').click()
  for (const code of ['hi','mr','en']) {
    await page.setViewportSize({ width: 360, height: 752 })
    await lang(code)
    await page.locator('#watch').click()
    assert.equal(await page.locator('#demo').evaluate(d => d.scrollWidth <= d.clientWidth), true)
    await page.locator('#close').click()
    await act(1)
    await enter('3')
    await phase('local')
    await act()
    await key('Timer')
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true)
    await page.locator('#reset').click()
  }
  assert.deepEqual(posts, [])
  console.log('Recorded lesson, offline timer, wrong tab, wrong value, zero hints, 360px in three languages passed')

  if (!process.argv.includes('--published')) {
    await page.unroute('**/api/health')
    await page.route('**/api/health', route => route.fulfill({ json: { ok: true, configured: true } }))
    await page.route('**/api/lesson', route => route.fulfill({ status: 503, json: {} }))
    await open()
    await act()
    await enter('3')
    await phase('consent')
    assert.deepEqual(posts, [])
    await act()
    await phase('error')
    await act(1)
    await practise('2')
    assert.deepEqual(posts, ['/api/lesson'])
    console.log('Consent and offline fallback after a refused request passed')
  }

  if (process.argv.includes('--live')) {
    await page.unrouteAll()
    await open()
    await act()
    await key('Stopwatch')
    await enter('7')
    await phase('consent')
    await act()
    await page.locator('body[data-mode=review]').waitFor({ timeout: 55000 })
    assert.match(await page.locator('#details').innerText(), /Stopwatch/)
    await lang('mr')
    assert.match(await page.locator('h1').innerText(), /[\u0900-\u097f]/)
    await lang('en')
    await act()
    await key('Stopwatch')
    await page.getByText('AI rescue', { exact: true }).waitFor({ timeout: 12500 })
    await point('Timer')
    await enter('7')
    await phase('done')
    await act()
    await enter('7')
    await phase('done')
    assert.match(await page.locator('#intro').innerText(), /• 0$/)
    console.log('Live lesson, Marathi review, AI recovery and unassisted repeat passed')
  }
  assert.deepEqual(errors, [])
} finally {
  await browser.close()
}
