import { spawnSync } from 'node:child_process'
import path from 'node:path'

const command = process.argv[2]
if (!command) throw new Error('Expected a Zeus command')

const cli = path.resolve('node_modules/@zeppos/zeus-cli/bin/main.js')
const result = spawnSync(process.execPath, [cli, command, ...process.argv.slice(3)], {
  cwd: path.resolve('watch-app'),
  stdio: 'inherit',
})
process.exit(result.status ?? 1)
