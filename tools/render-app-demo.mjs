import fs from 'node:fs/promises'
import path from 'node:path'
import sharp from 'sharp'

const output = path.resolve('outputs/amazfit-nav-app-demo.png')
const phone = await sharp(path.resolve('outputs/android-mobile-demo.png'))
  .resize({ width: 270, height: 600, fit: 'cover', position: 'top' })
  .png()
  .toBuffer()
const watch = await sharp(path.resolve('outputs/bip-max-nav-live-demo.png'))
  .resize(432, 514)
  .png()
  .toBuffer()

const labels = `
<svg xmlns="http://www.w3.org/2000/svg" width="1100" height="760">
  <text x="550" y="54" text-anchor="middle" font-family="Arial" font-size="34" font-weight="700" fill="#ffffff">Bip Max Nav — live app demo</text>
  <text x="235" y="94" text-anchor="middle" font-family="Arial" font-size="19" font-weight="700" fill="#56e39f">ANDROID COMPANION</text>
  <text x="776" y="124" text-anchor="middle" font-family="Arial" font-size="19" font-weight="700" fill="#56e39f">AMAZFIT BIP MAX</text>
  <path d="M405 370 C470 320 500 320 548 350" fill="none" stroke="#56e39f" stroke-width="3" stroke-dasharray="9 8"/>
  <path d="M540 339 L557 353 L536 359" fill="none" stroke="#56e39f" stroke-width="3"/>
  <text x="477" y="300" text-anchor="middle" font-family="Arial" font-size="16" fill="#aec1d2">Live GPS, route</text>
  <text x="477" y="322" text-anchor="middle" font-family="Arial" font-size="16" fill="#aec1d2">and map sync</text>
  <text x="550" y="724" text-anchor="middle" font-family="Arial" font-size="16" fill="#70879a">Phone selects the destination • Watch stays glanceable while riding</text>
</svg>`

await fs.mkdir(path.dirname(output), { recursive: true })
await sharp({ create: { width: 1100, height: 760, channels: 4, background: '#071019' } })
  .composite([
    { input: phone, left: 100, top: 110 },
    { input: watch, left: 560, top: 145 },
    { input: Buffer.from(labels), left: 0, top: 0 },
  ])
  .png()
  .toFile(output)

console.log(output)
