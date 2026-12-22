import { execFileSync, spawn } from 'node:child_process'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'

const __dirname = path.dirname(fileURLToPath(import.meta.url))
const rootDir = path.resolve(__dirname, '..')
const backendDir = path.join(rootDir, 'backend')
const frontendDir = path.join(rootDir, 'frontend')

const args = process.argv.slice(2)
const profileArg = args.find((a) => a.startsWith('--profile='))
const profile = profileArg ? profileArg.split('=')[1] : ''
const onlyArg = args.find((a) => a.startsWith('--only='))
const only = onlyArg ? onlyArg.split('=')[1] : ''

const isWin = process.platform === 'win32'
const COLORS = {
  reset: '\x1b[0m',
  cyan: '\x1b[36m',
  magenta: '\x1b[35m',
  yellow: '\x1b[33m',
}

function resolveJavaExecutable() {
  const propsPath = path.join(backendDir, 'gradle.properties')
  const binName = isWin ? 'java.exe' : 'java'

  if (fs.existsSync(propsPath)) {
    const content = fs.readFileSync(propsPath, 'utf8')
    const match = content.match(/^\s*org\.gradle\.java\.home\s*=\s*(.+)\s*$/m)
    if (match) {
      const configuredHome = match[1].trim().replace(/^["']|["']$/g, '')
      const candidate = path.join(configuredHome, 'bin', binName)
      if (fs.existsSync(candidate)) {
        return candidate
      }
    }
  }

  if (process.env.JAVA_HOME) {
    const candidate = path.join(process.env.JAVA_HOME, 'bin', binName)
    if (fs.existsSync(candidate)) {
      return candidate
    }
  }

  return binName
}

function attachPrefixedOutput(stream, label, color, target) {
  let buffer = ''
  stream.setEncoding('utf8')
  stream.on('data', (chunk) => {
    buffer += chunk
    const lines = buffer.split(/\r?\n/)
    buffer = lines.pop() ?? ''
    for (const line of lines) {
      target.write(`${color}[${label}]${COLORS.reset} ${line}\n`)
    }
  })
  stream.on('end', () => {
    if (buffer.length > 0) {
      target.write(`${color}[${label}]${COLORS.reset} ${buffer}\n`)
    }
  })
}

const children = []
let shuttingDown = false

function killChild(child) {
  if (!child || !child.pid || child.exitCode !== null) return
  try {
    if (isWin) {
      execFileSync('taskkill', ['/pid', String(child.pid), '/T', '/F'], {
        stdio: 'ignore',
        windowsHide: true,
      })
    } else {
      child.kill('SIGTERM')
    }
  } catch {
    // 이미 종료된 프로세스는 무시
  }
}

function shutdown(exitCode = 0) {
  if (shuttingDown) return
  shuttingDown = true
  process.stdout.write(`\n${COLORS.yellow}[DEV]${COLORS.reset} 서버를 종료하는 중...\n`)
  for (const child of children) {
    killChild(child)
  }
  process.exit(exitCode)
}

function startBackend() {
  const javaExe = resolveJavaExecutable()
  const wrapperJar = path.join(backendDir, 'gradle', 'wrapper', 'gradle-wrapper.jar')
  const javaArgs = [
    '-Xmx64m',
    '-Xms64m',
    '-Dfile.encoding=UTF-8',
    '-Dstdout.encoding=UTF-8',
    '-Dstderr.encoding=UTF-8',
    '-Dorg.gradle.appname=gradlew',
    '-jar',
    wrapperJar,
    'bootRun',
    '--console=plain',
  ]

  if (profile) {
    javaArgs.push(`--args=--spring.profiles.active=${profile}`)
  }

  const child = spawn(javaExe, javaArgs, {
    cwd: backendDir,
    shell: false,
    windowsHide: true,
    stdio: ['ignore', 'pipe', 'pipe'],
    env: {
      ...process.env,
      JAVA_TOOL_OPTIONS: '-Dfile.encoding=UTF-8',
    },
  })

  attachPrefixedOutput(child.stdout, 'BACK ', COLORS.cyan, process.stdout)
  attachPrefixedOutput(child.stderr, 'BACK ', COLORS.cyan, process.stderr)
  children.push(child)

  child.on('exit', (code) => {
    if (!shuttingDown && only === 'backend') {
      process.exit(code ?? 0)
    }
  })
}

function startFrontend() {
  const viteBin = path.join(frontendDir, 'node_modules', 'vite', 'bin', 'vite.js')
  if (!fs.existsSync(viteBin)) {
    process.stderr.write(
      `${COLORS.magenta}[FRONT]${COLORS.reset} frontend 의존성이 설치되어 있지 않습니다. 먼저 "npm run install:all"을 실행해 주세요.\n`
    )
    shutdown(1)
    return
  }

  const child = spawn(process.execPath, [viteBin], {
    cwd: frontendDir,
    shell: false,
    windowsHide: true,
    stdio: ['ignore', 'pipe', 'pipe'],
    env: {
      ...process.env,
      FORCE_COLOR: '1',
    },
  })

  attachPrefixedOutput(child.stdout, 'FRONT', COLORS.magenta, process.stdout)
  attachPrefixedOutput(child.stderr, 'FRONT', COLORS.magenta, process.stderr)
  children.push(child)

  child.on('exit', (code) => {
    if (!shuttingDown && only === 'frontend') {
      process.exit(code ?? 0)
    }
  })
}

process.on('SIGINT', () => shutdown(0))
process.on('SIGTERM', () => shutdown(0))

if (!only || only === 'backend') {
  startBackend()
}
if (!only || only === 'frontend') {
  startFrontend()
}
