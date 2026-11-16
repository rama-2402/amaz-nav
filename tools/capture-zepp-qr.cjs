const fs = require('node:fs')
const Module = require('node:module')

const originalLoad = Module._load
Module._load = function captureQrModule(request, parent, isMain) {
  const loaded = originalLoad.apply(this, arguments)
  if (request !== 'qrcode-terminal' || loaded.__amazNavCaptureWrapped) return loaded

  const originalGenerate = loaded.generate.bind(loaded)
  loaded.generate = function captureQrPayload(input, options, callback) {
    if (process.env.ZEPP_QR_URL_FILE) {
      fs.writeFileSync(process.env.ZEPP_QR_URL_FILE, String(input), 'utf8')
    }
    return originalGenerate(input, options, callback)
  }
  loaded.__amazNavCaptureWrapped = true
  return loaded
}
