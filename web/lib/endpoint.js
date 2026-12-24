import { randomUUID } from 'node:crypto'
import { AiUnavailable } from './ai.js'
import { BadRequest } from './contract.js'

// Counts per server instance, so it slows abuse rather than fully preventing it.
const recent = new Map()
function tooMany(who, limit, now = Date.now()) {
  if (recent.size > 5000) recent.clear()
  const hits = (recent.get(who) ?? []).filter((t) => now - t < 60_000)
  recent.set(who, [...hits, now])
  return hits.length >= limit
}

/** Status codes and rule names only. Anything in quotes came from a screen or an answer, so it is taken out. */
const why = (message) => message.replace(/"[^"]*"/g, '…').slice(0, 300)

/** Wraps one AI job as a web endpoint. Logs outcomes only, never what was on anyone's screen. */
export const endpoint = (name, job, perMinute) => async (req, res) => {
  res.setHeader('Cache-Control', 'no-store')
  const id = randomUUID().slice(0, 8)
  const send = (code, body) => res.status(code).json({ id, ...body })
  if (req.method !== 'POST') return send(405, { error: 'use_post' })
  const who = `${name} ${String(req.headers['x-forwarded-for'] ?? 'local').split(',')[0]}`
  if (tooMany(who, perMinute)) return send(429, { error: 'slow_down' })
  if (JSON.stringify(req.body ?? null).length > 40_000) return send(413, { error: 'too_big' })
  try {
    const { rejected, ...answer } = await job(req.body)
    console.log(JSON.stringify({ id, name, result: answer.status ?? answer.what, model: answer.model, ms: answer.ms, retries: rejected.length }))
    return send(200, answer)
  } catch (e) {
    if (e instanceof BadRequest) return send(400, { error: 'bad_request', detail: e.message })
    console.error(JSON.stringify({ id, name, error: e instanceof AiUnavailable ? why(e.message) : 'internal' }))
    return send(503, { error: 'ai_unavailable' })
  }
}
