const ROUTE_REFRESH_MS = 30_000
const EARTH_RADIUS_M = 6_371_000

function distanceMeters(a, b) {
  const toRad = (degrees) => degrees * Math.PI / 180
  const dLat = toRad(b.latitude - a.latitude)
  const dLng = toRad(b.longitude - a.longitude)
  const lat1 = toRad(a.latitude)
  const lat2 = toRad(b.latitude)
  const h = Math.sin(dLat / 2) ** 2 +
    Math.cos(lat1) * Math.cos(lat2) * Math.sin(dLng / 2) ** 2
  return 2 * EARTH_RADIUS_M * Math.asin(Math.sqrt(h))
}

function seconds(duration = '0s') {
  return Number.parseFloat(String(duration).replace(/s$/, '')) || 0
}

function stableStepId(step) {
  const value = `${step.navigationInstruction?.maneuver || ''}:${step.endLocation?.latLng?.latitude || 0}:${step.endLocation?.latLng?.longitude || 0}`
  let hash = 0
  for (let index = 0; index < value.length; index += 1) hash = ((hash << 5) - hash + value.charCodeAt(index)) | 0
  return Math.abs(hash)
}

function routeMode(mode) {
  return mode === 'BICYCLE' ? 'BICYCLE' : 'TWO_WHEELER'
}

export class GoogleRoutes {
  constructor({ apiKey, fetchImpl = fetch, now = () => Date.now(), refreshMs = ROUTE_REFRESH_MS } = {}) {
    this.apiKey = apiKey
    this.fetch = fetchImpl
    this.now = now
    this.refreshMs = refreshMs
    this.cache = new Map()
  }

  async enrich(code, state) {
    if (!this.apiKey) throw new Error('GOOGLE_ROUTES_API_KEY is not configured')
    const cached = this.cache.get(code)
    const routeChanged = !cached || cached.destinationPlaceId !== state.destinationPlaceId || cached.mode !== state.mode
    if (routeChanged || this.now() - cached.createdAt >= this.refreshMs) {
      try {
        const route = await this.compute(state)
        this.cache.set(code, {
          route,
          createdAt: this.now(),
          destinationPlaceId: state.destinationPlaceId,
          mode: state.mode,
        })
      } catch (error) {
        if (!cached || routeChanged) throw error
      }
    }
    return this.applyRoute(state, this.cache.get(code).route)
  }

  async compute(state) {
    const response = await this.fetch('https://routes.googleapis.com/directions/v2:computeRoutes', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'X-Goog-Api-Key': this.apiKey,
        'X-Goog-FieldMask': [
          'routes.duration',
          'routes.distanceMeters',
          'routes.polyline.encodedPolyline',
          'routes.legs.steps.distanceMeters',
          'routes.legs.steps.staticDuration',
          'routes.legs.steps.endLocation',
          'routes.legs.steps.navigationInstruction',
        ].join(','),
      },
      body: JSON.stringify({
        origin: { location: { latLng: { latitude: state.latitude, longitude: state.longitude } } },
        destination: { placeId: state.destinationPlaceId },
        travelMode: routeMode(state.mode),
        polylineQuality: 'OVERVIEW',
        polylineEncoding: 'ENCODED_POLYLINE',
        languageCode: 'en-IN',
        units: 'METRIC',
      }),
    })
    const payload = await response.json()
    if (!response.ok) throw new Error(payload.error?.message || `Google Routes returned ${response.status}`)
    const route = payload.routes?.[0]
    if (!route?.polyline?.encodedPolyline || !route.legs?.[0]?.steps?.length) {
      throw new Error('Google returned no usable route')
    }
    return route
  }

  applyRoute(state, route) {
    const steps = route.legs[0].steps
    const position = { latitude: state.latitude, longitude: state.longitude }
    let stepIndex = 0
    let nearestDistance = Infinity
    for (let index = 0; index < steps.length; index += 1) {
      const end = steps[index].endLocation?.latLng
      if (!end) continue
      const distance = distanceMeters(position, end)
      if (distance < nearestDistance) {
        nearestDistance = distance
        stepIndex = index
      }
    }
    if (nearestDistance <= 35 && stepIndex < steps.length - 1) stepIndex += 1
    const step = steps[stepIndex]
    const end = step.endLocation?.latLng
    const distanceToTurnMeters = end ? distanceMeters(position, end) : Number(step.distanceMeters || 0)
    const tailDistance = steps.slice(stepIndex + 1).reduce((sum, item) => sum + Number(item.distanceMeters || 0), 0)
    const remainingDistanceMeters = distanceToTurnMeters + tailDistance
    const routeDistance = Math.max(1, Number(route.distanceMeters || remainingDistanceMeters))
    const remainingSeconds = seconds(route.duration) * Math.min(1, remainingDistanceMeters / routeDistance)
    return {
      ...state,
      stepId: stableStepId(step),
      instruction: step.navigationInstruction?.instructions || 'Continue on the route',
      maneuver: step.navigationInstruction?.maneuver || 'STRAIGHT',
      distanceToTurnMeters,
      remainingDistanceMeters,
      remainingSeconds,
      routePolyline: route.polyline.encodedPolyline,
      routeProvider: 'Google',
    }
  }
}

export function staticMapUrl(state, apiKey) {
  if (!apiKey) throw new Error('GOOGLE_MAPS_STATIC_API_KEY is not configured')
  if (!state.routePolyline) throw new Error('Route map is not ready')
  const params = new URLSearchParams({
    center: `${state.latitude},${state.longitude}`,
    zoom: '16',
    size: '432x340',
    scale: '1',
    maptype: 'roadmap',
    format: 'png32',
    language: 'en',
    region: 'IN',
    path: `color:0x1769e0ff|weight:8|enc:${state.routePolyline}`,
    key: apiKey,
  })
  return `https://maps.googleapis.com/maps/api/staticmap?${params}`
}
