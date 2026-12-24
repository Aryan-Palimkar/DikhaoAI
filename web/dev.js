// Runs the site and API locally without the Vercel tools: npm run dev
import { existsSync } from 'node:fs'
import { readFile } from 'node:fs/promises'
import { createServer } from 'node:http'
import { extname, join, normalize } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = fileURLToPath(new URL('.', import.meta.url))
if (existsSync(join(root, '.env.local'))) process.loadEnvFile(join(root, '.env.local'))
const jobs = { '/api/health': (await import('./api/health.js')).default, '/api/lesson': (await import('./api/lesson.js')).default, '/api/rescue': (await import('./api/rescue.js')).default }
const types = { '.html': 'text/html', '.css': 'text/css', '.js': 'text/javascript', '.svg': 'image/svg+xml', '.png': 'image/png', '.mp4': 'video/mp4', '.woff2': 'font/woff2' }

// The same safety headers as the hosted site, so that a blocked script or style shows up here first.
const safety = JSON.parse(await readFile(join(root, 'vercel.json'), 'utf8')).headers[0].headers

createServer(async (req, res) => {
  for (const { key, value } of safety) res.setHeader(key, value)
  res.status = (code) => ((res.statusCode = code), res)
  res.json = (body) => res.setHeader('content-type', 'application/json').end(JSON.stringify(body))
  const path = new URL(req.url, 'http://x').pathname
  if (Object.hasOwn(jobs, path)) {
    let raw = ''
    for await (const chunk of req) if ((raw += chunk).length > 60_000) return res.status(413).end()
    try { req.body = raw ? JSON.parse(raw) : null } catch { return res.status(400).json({ error: 'bad_json' }) }
    return jobs[path](req, res)
  }
  const file = join(root, 'public', normalize(path.endsWith('/') ? `${path}index.html` : path))
  if (!file.startsWith(join(root, 'public'))) return res.status(404).end()
  try {
    const data = await readFile(file)
    res.setHeader('content-type', types[extname(file)] ?? 'application/octet-stream').end(data)
  } catch { res.status(404).end('Not found') }
}).listen(process.env.PORT ?? 3000, '127.0.0.1', () => console.log('http://localhost:' + (process.env.PORT ?? 3000)))
