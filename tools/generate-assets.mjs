import fs from 'node:fs/promises'
import path from 'node:path'
import sharp from 'sharp'

const outputs = [
  path.resolve('assets/bip-max'),
  path.resolve('assets/bip-6-validation'),
  path.resolve('watch-app/assets/bip-max'),
  path.resolve('watch-app/assets/bip-6-validation'),
]
await Promise.all(outputs.map((output) => fs.mkdir(output, { recursive: true })))

const mapSvg = `
<svg xmlns="http://www.w3.org/2000/svg" width="432" height="340" viewBox="0 0 432 340">
  <rect width="432" height="340" fill="#dfe7dd"/>
  <path d="M0 48 C76 20 112 72 190 45 S330 5 432 46 L432 0 L0 0Z" fill="#c5dfc4"/>
  <path d="M-30 268 C58 228 142 272 215 241 S345 186 462 218" fill="none" stroke="#b8d8e5" stroke-width="28"/>
  <g fill="none" stroke="#ffffff" stroke-linecap="round">
    <path d="M-20 112 C82 91 137 138 238 113 S350 72 460 92" stroke-width="25"/>
    <path d="M180 -20 C190 55 205 102 210 164 S216 268 220 365" stroke-width="31"/>
    <path d="M284 -15 C271 62 291 120 320 174 S353 278 366 360" stroke-width="23"/>
    <path d="M-25 300 C62 276 104 283 179 298 S316 319 457 280" stroke-width="19"/>
  </g>
  <g fill="none" stroke="#bdc7c5" stroke-linecap="round">
    <path d="M-20 112 C82 91 137 138 238 113 S350 72 460 92" stroke-width="3"/>
    <path d="M180 -20 C190 55 205 102 210 164 S216 268 220 365" stroke-width="4"/>
    <path d="M284 -15 C271 62 291 120 320 174 S353 278 366 360" stroke-width="3"/>
  </g>
  <path d="M220 353 C218 304 217 256 216 213 C215 167 210 133 201 102 C192 71 186 37 180 -12"
        fill="none" stroke="#ffffff" stroke-width="16" stroke-linecap="round"/>
  <path d="M220 353 C218 304 217 256 216 213 C215 167 210 133 201 102 C192 71 186 37 180 -12"
        fill="none" stroke="#1687ff" stroke-width="9" stroke-linecap="round"/>
  <circle cx="216" cy="170" r="7" fill="#1687ff" stroke="#ffffff" stroke-width="3"/>
  <g font-family="Arial, sans-serif" fill="#60716d">
    <text x="210" y="104" font-size="15">GST Road</text>
    <text x="294" y="300" font-size="14">Tambaram</text>
    <text x="16" y="290" font-size="13">Adyar River</text>
  </g>
  <rect x="320" y="318" width="106" height="18" rx="4" fill="#ffffff" fill-opacity=".88"/>
  <text x="326" y="331" font-family="Arial, sans-serif" font-size="11" fill="#5f6f6c">DEMO MAP</text>
</svg>`

const arrowSvg = `
<svg xmlns="http://www.w3.org/2000/svg" width="56" height="56" viewBox="0 0 56 56">
  <defs><filter id="s"><feDropShadow dx="0" dy="2" stdDeviation="2" flood-opacity=".45"/></filter></defs>
  <path filter="url(#s)" d="M28 4 L48 47 L28 39 L8 47 Z" fill="#126df2" stroke="#ffffff" stroke-width="4" stroke-linejoin="round"/>
</svg>`

const iconSvg = `
<svg xmlns="http://www.w3.org/2000/svg" width="124" height="124" viewBox="0 0 96 96">
  <rect width="96" height="96" rx="24" fill="#0c1822"/>
  <path d="M16 70 C34 60 35 34 53 31 S73 43 82 17" fill="none" stroke="#56e39f" stroke-width="10" stroke-linecap="round"/>
  <path d="M49 16 L71 54 L49 46 L27 54 Z" fill="#1687ff" stroke="#ffffff" stroke-width="4" stroke-linejoin="round"/>
</svg>`

for (const output of outputs) {
  await sharp(Buffer.from(mapSvg)).png().toFile(path.join(output, 'map-demo.png'))
  await sharp(Buffer.from(arrowSvg)).png().toFile(path.join(output, 'position-arrow.png'))
  await sharp(Buffer.from(iconSvg)).png().toFile(path.join(output, 'icon.png'))
}

console.log(`Generated navigation assets in ${outputs.join(', ')}`)
