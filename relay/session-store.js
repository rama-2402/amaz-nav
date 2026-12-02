const SESSION_TTL_MS = 30 * 60 * 1000

export class SessionStore {
  constructor({ ttlMs = SESSION_TTL_MS, now = () => Date.now() } = {}) {
    this.ttlMs = ttlMs
    this.now = now
    this.sessions = new Map()
  }

  put(code, state) {
    const normalizedCode = normalizeCode(code)
    const next = validateNavigationState(state)
    this.sessions.set(normalizedCode, { state: next, updatedAt: this.now() })
    return next
  }

  get(code) {
    const normalizedCode = normalizeCode(code)
    const record = this.sessions.get(normalizedCode)
    if (!record) return null
    if (this.now() - record.updatedAt > this.ttlMs) {
      this.sessions.delete(normalizedCode)
      return null
    }
    return record.state
  }

  end(code) {
    const normalizedCode = normalizeCode(code)
    this.sessions.set(normalizedCode, { state: { active: false }, updatedAt: this.now() })
  }
}

export function normalizeCode(code) {
  const value = String(code || '').trim().toUpperCase()
  if (!/^[A-Z0-9]{6}$/.test(value)) throw new Error('Pairing code must be six letters or numbers')
  return value
}

export function validateNavigationState(input) {
  const requiredNumbers = [
    'revision', 'stepId', 'distanceToTurnMeters', 'remainingDistanceMeters',
    'remainingSeconds', 'headingDegrees', 'speedKph', 'latitude', 'longitude',
  ]
  for (const field of requiredNumbers) {
    if (!Number.isFinite(input?.[field])) throw new Error(`${field} must be a number`)
  }
  if (!['MOTORCYCLE', 'BICYCLE'].includes(input.mode)) throw new Error('Unsupported travel mode')
  if (typeof input.instruction !== 'string' || !input.instruction.trim()) throw new Error('instruction is required')
  return {
    revision: input.revision,
    stepId: input.stepId,
    mode: input.mode,
    instruction: input.instruction.slice(0, 100),
    maneuver: String(input.maneuver || 'STRAIGHT'),
    distanceToTurnMeters: Math.max(0, input.distanceToTurnMeters),
    remainingDistanceMeters: Math.max(0, input.remainingDistanceMeters),
    remainingSeconds: Math.max(0, input.remainingSeconds),
    headingDegrees: ((input.headingDegrees % 360) + 360) % 360,
    speedKph: Math.max(0, input.speedKph),
    latitude: input.latitude,
    longitude: input.longitude,
    destinationPlaceId: String(input.destinationPlaceId || '').slice(0, 256),
    destinationName: String(input.destinationName || 'Destination').slice(0, 120),
    routePolyline: typeof input.routePolyline === 'string' ? input.routePolyline : '',
    routeProvider: input.routeProvider === 'Google' ? 'Google' : '',
  }
}
