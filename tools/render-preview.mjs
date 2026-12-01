import fs from 'node:fs/promises'
import path from 'node:path'
import sharp from 'sharp'

const output = path.resolve('outputs/bip-max-nav-live-demo.png')
const map = await sharp(path.resolve('assets/bip-max/map-demo.png')).resize(432, 340).png().toBuffer()
const overlay = `
<svg xmlns="http://www.w3.org/2000/svg" width="432" height="514">
  <rect width="432" height="82" fill="#101a24"/>
  <text x="48" y="61" text-anchor="middle" font-family="Arial" font-size="57" fill="#56e39f">→</text>
  <text x="92" y="37" font-family="Arial" font-size="25" font-weight="700" fill="#ffffff">Turn right onto GST Road</text>
  <text x="92" y="67" font-family="Arial" font-size="21" fill="#aec1d2">180 m</text>
  <text x="414" y="66" text-anchor="end" font-family="Arial" font-size="15" font-weight="700" fill="#56e39f">ONLINE</text>
  <rect y="422" width="432" height="92" fill="#101a24"/>
  <text x="18" y="465" font-family="Arial" font-size="30" font-weight="700" fill="#ffffff">14 min</text>
  <text x="238" y="463" text-anchor="middle" font-family="Arial" font-size="24" fill="#aec1d2">6.4 km</text>
  <text x="414" y="463" text-anchor="end" font-family="Arial" font-size="22" font-weight="700" fill="#56e39f">46 km/h</text>
  <text x="216" y="486" text-anchor="middle" font-family="Arial" font-size="15" fill="#70879a">NAVIGATING • MAP UPDATED</text>
  <text x="216" y="507" text-anchor="middle" font-family="Arial" font-size="11" fill="#70879a">Beta route—obey signs • Powered by Google ©2026</text>
</svg>`

const arrow = await sharp(path.resolve('assets/bip-max/position-arrow.png')).resize(56, 56).png().toBuffer()
await fs.mkdir(path.dirname(output), { recursive: true })
await sharp({ create: { width: 432, height: 514, channels: 4, background: '#071019' } })
  .composite([
    { input: map, left: 0, top: 82 },
    { input: arrow, left: 188, top: 224 },
    { input: Buffer.from(overlay), left: 0, top: 0, blend: 'over' },
  ])
  .png()
  .toFile(output)

console.log(output)
