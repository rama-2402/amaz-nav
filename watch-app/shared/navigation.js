const EARTH_RADIUS_M = 6371000

export function distanceMeters(a, b) {
  const toRad = (degrees) => degrees * Math.PI / 180
  const dLat = toRad(b.lat - a.lat)
  const dLng = toRad(b.lng - a.lng)
  const lat1 = toRad(a.lat)
  const lat2 = toRad(b.lat)
  const h = Math.sin(dLat / 2) ** 2 +
    Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLng / 2) ** 2
  return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(h))
}

export function formatDistance(meters) {
  if (!Number.isFinite(meters)) return '--'
  if (meters < 1000) return `${Math.max(0, Math.round(meters / 10) * 10)} m`
  return `${(meters / 1000).toFixed(meters < 10000 ? 1 : 0)} km`
}

export function normalizeRoute(route) {
  const legs = route && route.routes && route.routes[0] && route.routes[0].legs
  const steps = legs && legs[0] && legs[0].steps
  if (!Array.isArray(steps) || steps.length === 0) {
    throw new Error('Google returned no route steps')
  }
  return steps.map((step, index) => ({
    id: index,
    instruction: step.navigationInstruction?.instructions || (index === 0 ? 'Start' : 'Continue'),
    maneuver: step.navigationInstruction?.maneuver || 'STRAIGHT',
    distanceMeters: step.distanceMeters || 0,
    end: {
      lat: step.endLocation?.latLng?.latitude,
      lng: step.endLocation?.latLng?.longitude
    }
  })).filter((step) => Number.isFinite(step.end.lat) && Number.isFinite(step.end.lng))
}

export function nextStepIndex(steps, currentIndex, position, thresholdMeters = 35) {
  if (!steps.length || currentIndex >= steps.length - 1) return currentIndex
  return distanceMeters(position, steps[currentIndex].end) <= thresholdMeters
    ? currentIndex + 1
    : currentIndex
}

export function maneuverSymbol(maneuver = '') {
  if (maneuver.includes('LEFT')) return '←'
  if (maneuver.includes('RIGHT')) return '→'
  if (maneuver.includes('UTURN')) return '↶'
  if (maneuver.includes('ROUNDABOUT')) return '⟳'
  if (maneuver.includes('DESTINATION')) return '●'
  return '↑'
}

const ALERT_THRESHOLDS = {
  MOTORCYCLE: { EARLY: 500, NEAR: 200, NOW: 50 },
  BICYCLE: { EARLY: 200, NEAR: 75, NOW: 20 },
}

export function alertLevelForDistance(mode, meters) {
  if (!Number.isFinite(meters) || meters < 0) return null
  const thresholds = ALERT_THRESHOLDS[mode] || ALERT_THRESHOLDS.MOTORCYCLE
  if (meters <= thresholds.NOW) return 'NOW'
  if (meters <= thresholds.NEAR) return 'NEAR'
  if (meters <= thresholds.EARLY) return 'EARLY'
  return null
}

export function vibrationAlert(nav, lastAlert, now) {
  const level = alertLevelForDistance(nav.mode, nav.distanceToTurnMeters)
  if (!level || !Number.isFinite(nav.speedKph) || nav.speedKph < 5) return null
  const key = `${nav.stepId}:${level}`
  if (lastAlert?.key === key || (lastAlert && now - lastAlert.at < 60_000)) return null
  if (lastAlert?.position && distanceMeters(lastAlert.position, { lat: nav.latitude, lng: nav.longitude }) < 25) return null
  return { key, level, at: now, position: { lat: nav.latitude, lng: nav.longitude } }
}
