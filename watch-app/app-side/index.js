import { BaseSideService } from '@zeppos/zml/base-side'

const SETTINGS_KEY = 'nav.settings'

function getSettings() {
  try {
    return JSON.parse(settings.settingsStorage.getItem(SETTINGS_KEY) || '{}')
  } catch (_) {
    return {}
  }
}

function enqueueConvertedMap(path, revision, sendFile, onStatus, onDone) {
  const file = sendFile(path, { type: 'navigation-map', revision })
  file.on('change', (event) => {
    const data = event.data || event.date || {}
    if (data.readyState === 'transferred') {
      onStatus('Map sent to watch')
      onDone(true)
    } else if (data.readyState === 'error' || data.readyState === 'canceled') {
      onStatus('Map Bluetooth transfer failed')
      onDone(false)
    }
  })
}

function downloadAndSendMap(url, revision, accessToken, sendFile, onStatus, onDone) {
  const output = `data://download/nav-map-${revision}-${Date.now()}.png`
  onStatus('Downloading map')
  const task = network.downloader.downloadFile({
    url,
    timeout: 20000,
    filePath: output,
    headers: { Authorization: `Bearer ${accessToken}` },
  })
  task.onSuccess = async (event) => {
    try {
      if (event.statusCode !== 200) throw new Error(`Map HTTP ${event.statusCode}`)
      onStatus('Converting map')
      const converted = await image.convert({
        filePath: event.filePath,
      })
      onStatus('Sending map to watch')
      enqueueConvertedMap(converted.targetFilePath, revision, sendFile, onStatus, onDone)
    } catch (error) {
      onStatus(`Map conversion failed: ${String(error).slice(0, 32)}`)
      onDone(false)
    }
  }
  task.onFail = (event) => {
    onStatus(`Map download failed: ${event.code}`)
    onDone(false)
  }
}

AppSideService(BaseSideService({
  onInit() {
    this.mapInFlight = false
    this.mapStatus = 'Waiting for map'
    this.mapRetryAfter = 0
  },

  async onRequest(req, res) {
    if (req.method !== 'NAV_SYNC') return res('Unknown request')
    const config = getSettings()
    if (!config.relayUrl || !config.sessionCode || !config.accessToken) {
      return res(null, { error: 'Set relay URL, pairing code and token in Zepp' })
    }
    const sessionKey = `${config.relayUrl}:${config.sessionCode}`
    if (sessionKey !== this.sessionKey) {
      this.sessionKey = sessionKey
      this.mapInFlight = false
      this.mapStatus = 'Waiting for map'
      this.mapRetryAfter = 0
    }
      try {
        const response = await fetch({
          url: `${config.relayUrl.replace(/\/$/, '')}/v1/session/${encodeURIComponent(config.sessionCode)}/state`,
          method: 'GET',
          headers: { Accept: 'application/json', Authorization: `Bearer ${config.accessToken}` },
        })
        const payload = typeof response.body === 'string' ? JSON.parse(response.body) : response.body
        if (response.status >= 400) throw new Error(payload?.error || `Relay error ${response.status}`)
        if (payload.active === false) return res(null, { ended: true })
        if (this.mapInFlight && Date.now() - this.mapStartedAt > 45_000) this.mapInFlight = false
        const watchMapRevision = Number(req.params?.mapRevision ?? -1)
        if (payload.mapUrl && payload.mapRevision !== watchMapRevision &&
            !this.mapInFlight && Date.now() >= this.mapRetryAfter) {
          this.mapInFlight = true
          this.mapStartedAt = Date.now()
          const revision = payload.mapRevision
          try {
            downloadAndSendMap(payload.mapUrl, revision, config.accessToken,
              (path, params) => this.sendFile(path, params),
              (status) => { this.mapStatus = status },
              (success) => {
                this.mapInFlight = false
                this.mapRetryAfter = Date.now() + (success ? 30_000 : 10_000)
              })
          } catch (error) {
            this.mapInFlight = false
            this.mapRetryAfter = Date.now() + 10_000
            this.mapStatus = `Map request failed: ${String(error).slice(0, 30)}`
          }
        }
        return res(null, { state: payload, mapStatus: this.mapStatus })
      } catch (error) {
        return res(null, { error: error.message || String(error) })
      }
  },
}))
