import { createWidget, widget, prop, align } from '@zos/ui'
import TransferFile from '@zos/ble/TransferFile'
import { setPageBrightTime, resetPageBrightTime } from '@zos/display'
import { home } from '@zos/router'
import {
  Vibrator,
  VIBRATOR_SCENE_SHORT_MIDDLE,
  VIBRATOR_SCENE_NOTIFICATION,
  VIBRATOR_SCENE_STRONG_REMINDER,
} from '@zos/sensor'
import { BasePage } from '@zeppos/zml/base-page'
import { vibrationAlert, formatDistance, maneuverSymbol } from '../shared/navigation'

const SCREEN_WIDTH = 432
const MAP_TOP = 82
const MAP_HEIGHT = 340
const POLL_INTERVAL_MS = 3000

const transferFile = new TransferFile()
const inbox = transferFile.getInbox()
const vibrator = new Vibrator()
let activeMapPage = null
let inboxSubscribed = false

Page(BasePage({
  state: {
    connected: false,
    syncing: false,
    lastRevision: -1,
    mapRevision: -1,
    lastAlert: null,
    mode: 'MOTORCYCLE',
  },

  onInit() {
    activeMapPage = this
    if (!inboxSubscribed) {
      const receiveMap = () => activeMapPage?.acceptNextMap()
      inbox.on('NEWFILE', receiveMap)
      inbox.on('FILE', receiveMap)
      inboxSubscribed = true
    }
  },

  build() {
    createWidget(widget.FILL_RECT, { x: 0, y: 0, w: SCREEN_WIDTH, h: 514, color: 0x071019 })
    createWidget(widget.FILL_RECT, { x: 0, y: 0, w: SCREEN_WIDTH, h: MAP_TOP, color: 0x101a24 })
    this.maneuver = createWidget(widget.TEXT, {
      x: 14, y: 4, w: 72, h: 70, text: '↑', text_size: 58,
      color: 0x56e39f, align_h: align.CENTER_H, align_v: align.CENTER_V,
    })
    this.instruction = createWidget(widget.TEXT, {
      x: 92, y: 8, w: 326, h: 38, text: 'Waiting for route', text_size: 26,
      color: 0xffffff, align_v: align.CENTER_V,
    })
    this.turnDistance = createWidget(widget.TEXT, {
      x: 92, y: 45, w: 220, h: 28, text: '--', text_size: 22, color: 0xaec1d2,
    })
    this.connection = createWidget(widget.TEXT, {
      x: 312, y: 47, w: 104, h: 24, text: 'OFFLINE', text_size: 16,
      color: 0xffb35c, align_h: align.RIGHT,
    })
    this.map = createWidget(widget.IMG, {
      x: 0, y: MAP_TOP, w: SCREEN_WIDTH, h: MAP_HEIGHT,
      src: 'map-demo.png', auto_scale: true, auto_scale_obj_fit: true, alpha: 0,
    })
    this.positionArrow = createWidget(widget.IMG, {
      x: 188, y: MAP_TOP + 142, w: 56, h: 56,
      src: 'position-arrow.png', center_x: 28, center_y: 28, angle: 0, alpha: 0,
    })
    createWidget(widget.FILL_RECT, { x: 0, y: 422, w: SCREEN_WIDTH, h: 92, color: 0x101a24 })
    this.eta = createWidget(widget.TEXT, {
      x: 18, y: 433, w: 145, h: 35, text: '-- min', text_size: 30, color: 0xffffff,
    })
    this.remaining = createWidget(widget.TEXT, {
      x: 165, y: 436, w: 145, h: 30, text: '-- km', text_size: 24,
      color: 0xaec1d2, align_h: align.CENTER_H,
    })
    this.speed = createWidget(widget.TEXT, {
      x: 310, y: 433, w: 104, h: 35, text: '0 km/h', text_size: 22,
      color: 0x56e39f, align_h: align.RIGHT,
    })
    this.status = createWidget(widget.TEXT, {
      x: 18, y: 470, w: 396, h: 22, text: 'Open companion app to begin', text_size: 16,
      color: 0x70879a, align_h: align.CENTER_H,
    })
    createWidget(widget.TEXT, {
      x: 18, y: 494, w: 396, h: 16, text: 'Beta route—obey signs • Powered by Google ©2026', text_size: 11,
      color: 0x70879a, align_h: align.CENTER_H,
    })
    this.syncNow()
    this.pollTimer = setInterval(() => this.syncNow(), POLL_INTERVAL_MS)
  },

  syncNow() {
    if (this.state.syncing) return
    this.state.syncing = true
    this.request({ method: 'NAV_SYNC', params: {
      lastRevision: this.state.lastRevision,
      mapRevision: this.state.mapRevision,
    } })
      .then((payload) => {
        this.state.syncing = false
        if (!payload || payload.error) {
          this.setConnection(false, payload?.error || 'Relay unavailable')
          return
        }
        if (payload.ended) {
          home()
          return
        }
        const mapStatus = payload.mapStatus || 'Waiting for map'
        if (this.state.mapReceiveStatus?.startsWith('Receiving map') &&
            Date.now() - this.state.mapReceiveStartedAt > 45_000) {
          this.state.mapReceiveStatus = 'Map receive timed out'
        }
        const receiveStatus = this.state.mapReceiveStatus
        const watchError = receiveStatus === 'Map display failed' ||
          receiveStatus === 'Map transfer failed' || receiveStatus === 'Map receive timed out'
        const receiving = receiveStatus?.startsWith('Receiving map')
        this.setConnection(true, watchError || receiving ? receiveStatus :
          (this.state.hasMap && mapStatus === 'Map sent to watch' ? 'Map updated' : mapStatus))
        if (!this.state.screenKeptOn) {
          setPageBrightTime({ brightTime: 86_400_000 })
          this.state.screenKeptOn = true
        }
        if (payload.state) this.renderNavigationState(payload.state)
      })
      .catch(() => {
        this.state.syncing = false
        this.setConnection(false, 'Check Zepp connection')
      })
  },

  renderNavigationState(nav) {
    this.state.lastRevision = nav.revision
    this.state.mode = nav.mode || 'MOTORCYCLE'
    this.maneuver.setProperty(prop.TEXT, maneuverSymbol(nav.maneuver))
    this.instruction.setProperty(prop.TEXT, nav.instruction || 'Continue')
    this.turnDistance.setProperty(prop.TEXT, formatDistance(nav.distanceToTurnMeters))
    this.positionArrow.setProperty(prop.MORE, { alpha: 255, angle: Math.round(nav.headingDegrees || 0) })
    this.eta.setProperty(prop.TEXT, `${Math.max(1, Math.ceil((nav.remainingSeconds || 0) / 60))} min`)
    this.remaining.setProperty(prop.TEXT, formatDistance(nav.remainingDistanceMeters))
    this.speed.setProperty(prop.TEXT, `${Math.round(nav.speedKph || 0)} km/h`)
    this.maybeVibrate(nav)
  },

  maybeVibrate(nav) {
    const alert = vibrationAlert(nav, this.state.lastAlert, Date.now())
    if (!alert) return
    this.state.lastAlert = alert
    const modes = {
      EARLY: VIBRATOR_SCENE_SHORT_MIDDLE,
      NEAR: VIBRATOR_SCENE_NOTIFICATION,
      NOW: VIBRATOR_SCENE_STRONG_REMINDER,
    }
    vibrator.start({ mode: modes[alert.level] })
  },

  acceptNextMap() {
    const file = inbox.getNextFile()
    if (!file) return
    this.state.mapReceiveStatus = 'Receiving map…'
    this.state.mapReceiveStartedAt = Date.now()
    this.status.setProperty(prop.TEXT, this.state.mapReceiveStatus)
    file.on('progress', (event) => {
      if (activeMapPage !== this) return
      const data = event.data || event.date || {}
      const percent = data.fileSize ? Math.round((data.loadedSize / data.fileSize) * 100) : 0
      this.state.mapReceiveStatus = `Receiving map ${percent}%`
      this.status.setProperty(prop.TEXT, this.state.mapReceiveStatus)
    })
    const finishMap = (readyState) => {
      if (activeMapPage !== this) return
      if (readyState === 'transferred') {
        try {
          this.map.setProperty(prop.MORE, { src: file.filePath, alpha: 255 })
          this.state.hasMap = true
          const revision = Number(file.params?.revision)
          if (Number.isFinite(revision)) this.state.mapRevision = revision
          this.state.mapReceiveStatus = 'Map updated'
        } catch (_) {
          this.state.mapReceiveStatus = 'Map display failed'
        }
      } else if (readyState === 'error' || readyState === 'canceled') {
        this.state.mapReceiveStatus = 'Map transfer failed'
      }
      this.status.setProperty(prop.TEXT, this.state.mapReceiveStatus)
    }
    file.on('change', (event) => {
      const data = event.data || event.date || {}
      finishMap(data.readyState)
    })
    finishMap(file.readyState)
  },

  setConnection(connected, message) {
    this.state.connected = connected
    this.connection.setProperty(prop.TEXT, connected ? 'ONLINE' : 'OFFLINE')
    this.connection.setProperty(prop.MORE, { color: connected ? 0x56e39f : 0xffb35c })
    this.status.setProperty(prop.TEXT, message)
  },

  onDestroy() {
    if (activeMapPage === this) activeMapPage = null
    if (this.pollTimer) clearInterval(this.pollTimer)
    if (this.state.screenKeptOn) resetPageBrightTime()
    vibrator.stop()
  },
}))
