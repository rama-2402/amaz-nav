import http from 'node:http'
import fs from 'node:fs/promises'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import { SessionStore } from './session-store.js'

const port = Number(process.env.PORT || 8787)
const host = process.env.HOST || '0.0.0.0'
const store = new SessionStore()
const here = path.dirname(fileURLToPath(import.meta.url))
const demoMap = path.resolve(here, '../assets/bip-max/map-demo.png')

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

const server = http.createServer(async (request, response) => {
  try {
    const requestUrl = new URL(request.url || '/', baseUrl(request))
    if (request.method === 'GET' && requestUrl.pathname === '/health') {
      return json(response, 200, { ok: true })
    }

    const match = requestUrl.pathname.match(/^\/v1\/session\/([A-Za-z0-9]{6})\/(state|map\.png)$/)
    if (!match) return json(response, 404, { error: 'Not found' })
    const [, code, resource] = match

    if (request.method === 'POST' && resource === 'state') {
      const state = store.put(code, await readJson(request))
      return json(response, 200, { ok: true, revision: state.revision })
    }

    if (request.method === 'GET' && resource === 'state') {
      const state = store.get(code)
      if (!state) return json(response, 404, { error: 'Session not active' })
      return json(response, 200, {
        ...state,
        mapRevision: Math.floor(state.revision / 30),
        mapUrl: `${baseUrl(request)}/v1/session/${code.toUpperCase()}/map.png?revision=${Math.floor(state.revision / 30)}`,
      })
    }

    if (request.method === 'GET' && resource === 'map.png') {
      if (!store.get(code)) return json(response, 404, { error: 'Session not active' })
      const image = await fs.readFile(demoMap)
      response.writeHead(200, { 'Content-Type': 'image/png', 'Cache-Control': 'no-store' })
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
