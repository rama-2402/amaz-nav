import { BaseSideService } from '@zeppos/zml/base-side'

const SETTINGS_KEY = 'nav.settings'

function getSettings() {
  try {
    return JSON.parse(settings.settingsStorage.getItem(SETTINGS_KEY) || '{}')
  } catch (_) {
    return {}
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
    if (!config.relayUrl || !config.sessionCode || !config.accessToken) {
      return res(null, { error: 'Set relay URL, pairing code and token in Zepp' })
    }
    const sessionKey = `${config.relayUrl}:${config.sessionCode}`
    if (sessionKey !== this.sessionKey) {
      this.sessionKey = sessionKey
      this.lastMapRevision = -1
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
        if (payload.mapUrl && payload.mapRevision !== this.lastMapRevision) {
          this.lastMapRevision = payload.mapRevision
          downloadAndSendMap(payload.mapUrl, payload.mapRevision, config.accessToken)
        }
        return res(null, { state: payload })
      } catch (error) {
        return res(null, { error: error.message || String(error) })
      }
  },
}))
