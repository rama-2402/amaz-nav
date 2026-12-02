import test from 'node:test'
import assert from 'node:assert/strict'
import { SessionStore, validateNavigationState } from '../session-store.js'

const state = {
  revision: 1, stepId: 2, mode: 'MOTORCYCLE', instruction: 'Turn right',
  maneuver: 'TURN_RIGHT', distanceToTurnMeters: 180, remainingDistanceMeters: 6400,
  remainingSeconds: 800, headingDegrees: 370, speedKph: 42,
  latitude: 12.9237, longitude: 80.1275,
}

test('normalizes navigation state for the watch', () => {
  assert.equal(validateNavigationState(state).headingDegrees, 10)
})

test('expires inactive pairing sessions', () => {
  let now = 1000
  const store = new SessionStore({ ttlMs: 100, now: () => now })
  store.put('ABC123', state)
  assert.equal(store.get('abc123').revision, 1)
  now = 1101
  assert.equal(store.get('ABC123'), null)
})

test('accepts revision values used for thirty-second map refresh buckets', () => {
  const store = new SessionStore()
  store.put('MAP123', { ...state, revision: 61 })
  assert.equal(Math.floor(store.get('MAP123').revision / 30), 2)
})

test('stopped sessions tell the watch navigation ended', () => {
  const store = new SessionStore()
  store.put('STOP12', state)
  store.end('STOP12')
  assert.deepEqual(store.get('STOP12'), { active: false })
})
