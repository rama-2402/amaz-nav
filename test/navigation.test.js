import test from 'node:test'
import assert from 'node:assert/strict'
import { alertLevelForDistance, distanceMeters, formatDistance, maneuverSymbol, nextStepIndex, normalizeRoute } from '../watch-app/shared/navigation.js'

test('distance and display formatting are suitable for glance navigation', () => {
  const meters = distanceMeters({ lat: 0, lng: 0 }, { lat: 0, lng: 0.001 })
  assert.ok(meters > 110 && meters < 112)
  assert.equal(formatDistance(meters), '110 m')
  assert.equal(formatDistance(1530), '1.5 km')
})

test('step advances near its endpoint', () => {
  const steps = [{ end: { lat: 12, lng: 77 } }, { end: { lat: 13, lng: 78 } }]
  assert.equal(nextStepIndex(steps, 0, { lat: 12.0001, lng: 77 }), 1)
  assert.equal(nextStepIndex(steps, 0, { lat: 12.01, lng: 77 }), 0)
})

test('Google route response is reduced to watch-friendly steps', () => {
  const steps = normalizeRoute({ routes: [{ legs: [{ steps: [{
    distanceMeters: 42,
    endLocation: { latLng: { latitude: 1, longitude: 2 } },
    navigationInstruction: { maneuver: 'TURN_LEFT', instructions: 'Turn left' }
  }] }] }] })
  assert.equal(steps[0].instruction, 'Turn left')
  assert.equal(maneuverSymbol(steps[0].maneuver), '←')
})

test('motorcycle and cycling vibration thresholds differ', () => {
  assert.equal(alertLevelForDistance('MOTORCYCLE', 450), 'EARLY')
  assert.equal(alertLevelForDistance('MOTORCYCLE', 180), 'NEAR')
  assert.equal(alertLevelForDistance('MOTORCYCLE', 40), 'NOW')
  assert.equal(alertLevelForDistance('BICYCLE', 450), null)
  assert.equal(alertLevelForDistance('BICYCLE', 70), 'NEAR')
  assert.equal(alertLevelForDistance('BICYCLE', 15), 'NOW')
})
