import { BaseSideService } from '@zeppos/zml/base-side'

const SETTINGS_KEY = 'nav.settings'
const SIMULATION_START = Date.now()

function getSettings() {
  try {
    return JSON.parse(settings.settingsStorage.getItem(SETTINGS_KEY) || '{}')
  } catch (_) {
    return {}
  }
}

function simulatedState() {
  const elapsed = Math.floor((Date.now() - SIMULATION_START) / 1000)
  const segment = elapsed % 90
  const config = getSettings()
  return {
    revision: elapsed,
    stepId: Math.floor(elapsed / 90),
    mode: config.mode || 'MOTORCYCLE',
    instruction: segment < 70 ? 'Turn right onto GST Road' : 'Continue straight',
    maneuver: segment < 70 ? 'TURN_RIGHT' : 'STRAIGHT',
    distanceToTurnMeters: Math.max(12, 500 - segment * 6),
    remainingDistanceMeters: Math.max(1200, 8400 - elapsed * 15),
    remainingSeconds: Math.max(240, 900 - elapsed),
    headingDegrees: (elapsed * 3) % 360,
    speedKph: config.mode === 'BICYCLE' ? 22 : 46,
    latitude: 12.9237,
    longitude: 80.1275,
  }
}

function enqueueConvertedMap(path, revision) {
  const outbox = transferFile.getOutbox()
  const file = outbox.enqueueFile(path, { type: 'navigation-map', revision })
  file.on('change', (event) => {
    const data = event.data || event.date || {}
    console.log(`map transfer: ${data.readyState}`)
  })
}

function downloadAndSendMap(url, revision, accessToken) {
  const output = `data://download/nav-map-${revision}.png`
  const task = network.downloader.downloadFile({
    url,
    timeout: 20000,
    filePath: output,
    headers: { Authorization: `Bearer ${accessToken}` },
  })
  task.onSuccess = async (event) => {
    try {
      const converted = await image.convert({
        filePath: event.filePath,
        targetFilePath: `data://download/nav-map-${revision}.png_converted`,
      })
      enqueueConvertedMap(converted.targetFilePath, revision)
    } catch (error) {
      console.log(`map conversion failed: ${error}`)
    }
  }
  task.onFail = (event) => console.log(`map download failed: ${event.code} ${event.message}`)
}

AppSideService(BaseSideService({
  onInit() {
    this.lastMapRevision = -1
  },

  async onRequest(req, res) {
    if (req.method !== 'NAV_SYNC') return res('Unknown request')
    const config = getSettings()
    if (config.relayUrl && config.sessionCode && config.accessToken) {
      try {
        const response = await fetch({
          url: `${config.relayUrl.replace(/\/$/, '')}/v1/session/${encodeURIComponent(config.sessionCode)}/state`,
          method: 'GET',
          headers: { Accept: 'application/json', Authorization: `Bearer ${config.accessToken}` },
        })
        const payload = typeof response.body === 'string' ? JSON.parse(response.body) : response.body
        if (response.status >= 400) throw new Error(payload?.error || `Relay error ${response.status}`)
        if (payload.mapUrl && payload.mapRevision !== this.lastMapRevision) {
          this.lastMapRevision = payload.mapRevision
          downloadAndSendMap(payload.mapUrl, payload.mapRevision, config.accessToken)
        }
        return res(null, { state: payload, simulated: false })
      } catch (error) {
        return res(null, { error: error.message || String(error) })
      }
    }
    return res(null, { state: simulatedState(), simulated: true })
  },
}))
