import test from 'node:test'
import assert from 'node:assert/strict'
import { GoogleRoutes, staticMapUrl } from '../google-routes.js'

const input = {
  revision: 1,
  mode: 'MOTORCYCLE',
  latitude: 12.9237,
  longitude: 80.1275,
  destinationPlaceId: 'ChIJ-test',
  instruction: 'Calculating route…',
}

const routePayload = {
  routes: [{
    duration: '600s',
    distanceMeters: 5000,
    polyline: { encodedPolyline: 'abc_123' },
    legs: [{ steps: [{
      distanceMeters: 500,
      staticDuration: '60s',
      endLocation: { latLng: { latitude: 12.925, longitude: 80.13 } },
      navigationInstruction: { maneuver: 'TURN_RIGHT', instructions: 'Turn right' },
    }, {
      distanceMeters: 4500,
      endLocation: { latLng: { latitude: 13, longitude: 80.2 } },
      navigationInstruction: { maneuver: 'STRAIGHT', instructions: 'Continue' },
    }] }],
  }],
}

test('requests a Google two-wheeler route and produces watch guidance', async () => {
  let request
  const routes = new GoogleRoutes({
    apiKey: 'routes-key',
    fetchImpl: async (url, options) => {
      request = { url, options }
      return { ok: true, json: async () => routePayload }
    },
  })
  const result = await routes.enrich('ABC123', input)
  const body = JSON.parse(request.options.body)
  assert.equal(body.travelMode, 'TWO_WHEELER')
  assert.equal(body.destination.placeId, 'ChIJ-test')
  assert.equal(result.instruction, 'Turn right')
  assert.equal(result.routePolyline, 'abc_123')
  assert.equal(result.routeProvider, 'Google')
})

test('uses the bicycle travel mode when selected', async () => {
  let travelMode
  const routes = new GoogleRoutes({
    apiKey: 'routes-key',
    fetchImpl: async (_url, options) => {
      travelMode = JSON.parse(options.body).travelMode
      return { ok: true, json: async () => routePayload }
    },
  })
  await routes.enrich('BIKE12', { ...input, mode: 'BICYCLE' })
  assert.equal(travelMode, 'BICYCLE')
})

test('builds a key-protected static map request around the rider', () => {
  const url = new URL(staticMapUrl({ ...input, routePolyline: 'abc_123' }, 'map-key'))
  assert.equal(url.hostname, 'maps.googleapis.com')
  assert.equal(url.searchParams.get('center'), '12.9237,80.1275')
  assert.match(url.searchParams.get('path'), /enc:abc_123/)
  assert.equal(url.searchParams.get('key'), 'map-key')
  assert.equal(url.searchParams.get('format'), 'png32')
})
