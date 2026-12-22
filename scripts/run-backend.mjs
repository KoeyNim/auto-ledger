import { spawn } from 'node:child_process'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const backendDir = path.resolve(__dirname, '..', 'backend')
const profile = process.argv[2]

const isWin = process.platform === 'win32'
const command = isWin ? 'gradlew.bat' : './gradlew'
const args = ['bootRun']

if (profile) {
  args.push(`--args=--spring.profiles.active=${profile}`)
}

const child = spawn(command, args, {
  cwd: backendDir,
  stdio: 'inherit',
  shell: isWin,
})

const terminate = () => {
  if (!child.pid) return
  if (isWin) {
    spawn('taskkill', ['/pid', String(child.pid), '/T', '/F'], { stdio: 'ignore' })
  } else {
    child.kill('SIGTERM')
  }
}

process.on('SIGINT', () => {
  terminate()
  process.exit(0)
})

process.on('SIGTERM', () => {
  terminate()
  process.exit(0)
})

child.on('exit', (code) => {
  process.exit(code ?? 0)
})
