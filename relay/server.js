import http from 'node:http'
import { timingSafeEqual } from 'node:crypto'
import { SessionStore } from './session-store.js'
import { GoogleRoutes, staticMapUrl } from './google-routes.js'

const port = Number(process.env.PORT || 8787)
const host = process.env.HOST || '0.0.0.0'
const store = new SessionStore()
const routes = new GoogleRoutes({ apiKey: process.env.GOOGLE_ROUTES_API_KEY })
const accessToken = process.env.RELAY_ACCESS_TOKEN || ''

function json(response, status, body) {
  response.writeHead(status, {
    'Content-Type': 'application/json; charset=utf-8',
    'Cache-Control': 'no-store',
  })
  response.end(JSON.stringify(body))
}

async function readJson(request) {
  const chunks = []
  let size = 0
  for await (const chunk of request) {
    size += chunk.length
    if (size > 64 * 1024) throw new Error('Request is too large')
    chunks.push(chunk)
  }
  return JSON.parse(Buffer.concat(chunks).toString('utf8'))
}

function baseUrl(request) {
  const proto = request.headers['x-forwarded-proto'] || 'http'
  return `${proto}://${request.headers.host}`
}

function authorized(request) {
  if (accessToken.length < 24) return false
  const bearer = String(request.headers.authorization || '').replace(/^Bearer\s+/i, '')
  const supplied = bearer
  const expectedBuffer = Buffer.from(accessToken)
  const suppliedBuffer = Buffer.from(supplied)
  return expectedBuffer.length === suppliedBuffer.length && timingSafeEqual(expectedBuffer, suppliedBuffer)
}

const server = http.createServer(async (request, response) => {
  try {
    const requestUrl = new URL(request.url || '/', baseUrl(request))
    if (request.method === 'GET' && requestUrl.pathname === '/health') {
      return json(response, 200, {
        ok: true,
        routesConfigured: Boolean(process.env.GOOGLE_ROUTES_API_KEY),
        mapsConfigured: Boolean(process.env.GOOGLE_MAPS_STATIC_API_KEY),
        accessTokenConfigured: accessToken.length >= 24,
      })
    }

    const match = requestUrl.pathname.match(/^\/v1\/session\/([A-Za-z0-9]{6})\/(state|map\.png)$/)
    if (!match) return json(response, 404, { error: 'Not found' })
    if (!authorized(request)) return json(response, 401, { error: 'Invalid relay access token' })
    const [, rawCode, resource] = match
    const code = rawCode.toUpperCase()

    if (request.method === 'DELETE' && resource === 'state') {
      store.end(code)
      routes.cache.delete(code)
      return json(response, 200, { ok: true })
    }

    if (request.method === 'POST' && resource === 'state') {
      const incoming = store.put(code, await readJson(request))
      if (!incoming.destinationPlaceId) return json(response, 400, { error: 'destinationPlaceId is required' })
      try {
        const enriched = await routes.enrich(code, incoming)
        const state = store.put(code, enriched)
        return json(response, 200, { ok: true, revision: state.revision })
      } catch (error) {
        const existing = store.get(code)
        if (existing?.routePolyline) return json(response, 202, { ok: true, warning: error.message })
        return json(response, 503, { error: error.message || String(error) })
      }
    }

    if (request.method === 'GET' && resource === 'state') {
      const state = store.get(code)
      if (!state) return json(response, 404, { error: 'Session not active' })
      if (state.active === false) return json(response, 200, { active: false })
      const mapRevision = Math.floor(state.revision / 30)
      return json(response, 200, {
        ...state,
        mapRevision,
        mapUrl: `${baseUrl(request)}/v1/session/${code}/map.png?revision=${mapRevision}`,
      })
    }

    if (request.method === 'GET' && resource === 'map.png') {
      const state = store.get(code)
      if (!state || state.active === false) return json(response, 404, { error: 'Session not active' })
      const googleResponse = await fetch(staticMapUrl(state, process.env.GOOGLE_MAPS_STATIC_API_KEY))
      if (!googleResponse.ok) {
        const detail = await googleResponse.text()
        return json(response, 502, { error: `Google Static Maps returned ${googleResponse.status}`, detail: detail.slice(0, 200) })
      }
      const image = Buffer.from(await googleResponse.arrayBuffer())
      response.writeHead(200, {
        'Content-Type': googleResponse.headers.get('content-type') || 'image/png',
        'Cache-Control': 'private, max-age=20',
      })
      return response.end(image)
    }

    return json(response, 405, { error: 'Method not allowed' })
  } catch (error) {
    return json(response, 400, { error: error.message || String(error) })
  }
})

server.listen(port, host, () => {
  console.log(`Bip Max Nav relay listening at http://${host}:${port}`)
})
