// Liveness and configuration only. No provider requests, secrets or quota usage.
export default function health(req, res) {
  res.setHeader('Cache-Control', 'no-store')
  if (req.method !== 'GET') return res.status(405).json({ error: 'use_get' })
  return res.status(200).json({ ok: true, configured: Boolean(process.env.GEMINI_API_KEY?.trim()) })
}
