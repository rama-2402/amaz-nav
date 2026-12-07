import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'

test('watch displays completed map transfers and acknowledges them after reopening', () => {
  const listeners = new Map()
  const queued = []
  const inbox = {
    on(event, callback) { listeners.set(event, callback) },
    getNextFile() { return queued.shift() },
  }
  let pageDefinition
  const source = readFileSync(new URL('../watch-app/page/index.js', import.meta.url), 'utf8')
    .replace(/^import[\s\S]*?from '[^']+'\r?\n/gm, '')
  runInNewContext(source, {
    TransferFile: class { getInbox() { return inbox } },
    Vibrator: class { stop() {} },
    BasePage: (definition) => definition,
    Page: (definition) => { pageDefinition = definition },
    prop: { MORE: 'MORE', TEXT: 'TEXT' },
    resetPageBrightTime() {},
    clearInterval() {},
    Date,
  })

  function makePage() {
    const mapUpdates = []
    const page = {
      ...pageDefinition,
      state: { ...pageDefinition.state },
      map: { setProperty(kind, value) { mapUpdates.push([kind, value]) } },
      status: { setProperty() {} },
    }
    page.onInit()
    return { page, mapUpdates }
  }

  const first = makePage()
  const file = { filePath: 'data://nav-map-1', params: { revision: 10 }, readyState: 'transferred', on() {} }
  queued.push(file)
  listeners.get('FILE')()
  assert.equal(first.page.state.mapRevision, 10)
  assert.equal(first.page.state.hasMap, true)
  assert.deepEqual(first.mapUpdates.map(([kind, value]) => [kind, value.src, value.alpha]),
    [['MORE', file.filePath, 255]])

  first.page.onDestroy()
  const second = makePage()
  const newer = { filePath: 'data://nav-map-2', params: { revision: 11 }, readyState: 'transferred', on() {} }
  queued.push(newer)
  listeners.get('NEWFILE')()
  assert.equal(second.page.state.mapRevision, 11)
  assert.equal(second.page.state.hasMap, true)
  assert.equal(second.mapUpdates[0][1].src, newer.filePath)
})
