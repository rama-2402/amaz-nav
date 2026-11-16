import fs from 'node:fs/promises'
import path from 'node:path'
import { createRequire } from 'node:module'
import sharp from 'sharp'

const [, , inputPath, outputPath] = process.argv
if (!inputPath || !outputPath) throw new Error('Usage: node tools/render-qr.mjs <url-file> <png-file>')

const require = createRequire(import.meta.url)
const QRCode = require('qrcode-terminal/vendor/QRCode')
const QRErrorCorrectLevel = require('qrcode-terminal/vendor/QRCode/QRErrorCorrectLevel')
const payload = (await fs.readFile(inputPath, 'utf8')).trim()

const qr = new QRCode(-1, QRErrorCorrectLevel.L)
qr.addData(payload)
qr.make()

const quiet = 4
const scale = 10
const count = qr.getModuleCount()
const size = (count + quiet * 2) * scale
const cells = []
for (let row = 0; row < count; row += 1) {
  for (let col = 0; col < count; col += 1) {
    if (qr.modules[row][col]) {
      cells.push(`<rect x="${(col + quiet) * scale}" y="${(row + quiet) * scale}" width="${scale}" height="${scale}"/>`)
    }
  }
}
const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="${size}" height="${size}" viewBox="0 0 ${size} ${size}"><rect width="100%" height="100%" fill="white"/><g fill="black">${cells.join('')}</g></svg>`

await fs.mkdir(path.dirname(path.resolve(outputPath)), { recursive: true })
await sharp(Buffer.from(svg)).png().toFile(outputPath)
console.log(path.resolve(outputPath))
