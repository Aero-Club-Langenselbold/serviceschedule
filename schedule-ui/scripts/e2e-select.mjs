#!/usr/bin/env node
/**
 * Runs the e2e tests that what changed since the last complete run can affect.
 *
 *   pnpm test:e2e:full      every spec; when it passes, it becomes the new baseline
 *   pnpm test:e2e:changed   only the specs affected by changes since the baseline (no baseline: every spec)
 *   pnpm test:e2e:changed --list   only names the specs and why, runs nothing
 *
 * Further arguments go to Playwright (e.g. `--project=chromium`).
 *
 * The baseline (`.e2e-baseline/`, not in git) holds a hash of every file of the UI, a copy of the
 * locale files and the paths every spec visited (recorded by the fixture in e2e/support/test.ts
 * while E2E_RECORD_ROUTES is set). Changed files are traced through a dependency graph (imports,
 * auto-imported composables and stores, components, named middleware, i18n keys) up to the pages,
 * and pages to the specs that visited them. Anything that is used by every page (layouts, plugins,
 * global middleware, configuration, the mock API) means every spec.
 */
import { execFileSync, spawnSync } from 'node:child_process'
import { createHash } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, readdirSync, rmSync, statSync, writeFileSync, copyFileSync } from 'node:fs'
import { dirname, join, relative } from 'node:path'
import { fileURLToPath } from 'node:url'

const ROOT = join(dirname(fileURLToPath(import.meta.url)), '..')
const BASELINE = join(ROOT, '.e2e-baseline')
const ROUTES_TMP = join(ROOT, 'test-results', 'e2e-routes')
const LOCALES = ['i18n/locales/de-DE.ts', 'i18n/locales/en-US.ts']

/** Used by every page: a change means every spec. */
const EVERYTHING = [
  /^app\.vue$/, /^app\.config\.ts$/, /^nuxt\.config\.ts$/, /^app-name\.ts$/, /^achievement-icons\.ts$/,
  /^package\.json$/, /^pnpm-lock\.yaml$/, /^pnpm-workspace\.yaml$/, /^tsconfig\.json$/,
  /^playwright\.config\.ts$/, /^e2e\/support\//, /^layouts\//, /^plugins\//, /^middleware\/[^/]+\.global\.ts$/,
  /^assets\//, /^i18n\/(?!locales\/)/, /^public\/(?!help\/)/, /^scripts\/e2e-select\.mjs$/,
]
/** Never part of an e2e run. */
const NOTHING = [
  /^tests\//, /^vitest\.config\.ts$/, /^playwright\.help\.config\.ts$/, /^help\/screenshots\//,
  /^README\.md$/, /^\.gitignore$/, /^\.env/, /^package-lock\.json$/, /^scripts\//,
]
/** The help texts are loaded by the help pages and the panel only. */
const HELP_ONLY = [/^help\/(de|en)\//, /^public\/help\//]
const HELP_SPEC = 'e2e/help.spec.ts'
/** Source files traced through the graph. */
const SOURCE = /^(pages|components|composables|stores|middleware|types|help|utils)\/.*\.(vue|ts)$/

const args = process.argv.slice(2)
const mode = args.shift()
const list = args.includes('--list')
const passThrough = args.filter(a => a !== '--list')

const git = (...a) => execFileSync('git', a, { cwd: ROOT, encoding: 'utf8', maxBuffer: 64 * 1024 * 1024 })

function snapshot() {
  const files = git('ls-files', '-co', '--exclude-standard', '.').split('\n').filter(Boolean)
  const hashes = {}
  for (const file of files) {
    const path = join(ROOT, file)
    if (existsSync(path)) hashes[file] = createHash('sha1').update(readFileSync(path)).digest('hex')
  }
  return hashes
}

function playwright(extra, env = {}) {
  const result = spawnSync('pnpm', ['exec', 'playwright', 'test', ...extra], {
    cwd: ROOT, stdio: 'inherit', env: { ...process.env, ...env },
  })
  return result.status ?? 1
}

function full() {
  const files = snapshot()
  rmSync(ROUTES_TMP, { recursive: true, force: true })
  const status = playwright(passThrough, { E2E_RECORD_ROUTES: ROUTES_TMP })
  if (status !== 0) {
    console.log('\nNot every test passed: the baseline stays as it was.')
    return status
  }
  if (passThrough.some(a => !a.startsWith('-') || a.startsWith('--project') || a.startsWith('--grep') || a.startsWith('-g'))) {
    console.log('\nOnly part of the suite ran: the baseline stays as it was.')
    return status
  }
  const routes = {}
  for (const name of existsSync(ROUTES_TMP) ? readdirSync(ROUTES_TMP) : []) {
    for (const line of readFileSync(join(ROUTES_TMP, name), 'utf8').split('\n').filter(Boolean)) {
      const { spec, path } = JSON.parse(line)
      ;(routes[spec] ??= new Set()).add(path)
    }
  }
  rmSync(BASELINE, { recursive: true, force: true })
  mkdirSync(join(BASELINE, 'locales'), { recursive: true })
  for (const locale of LOCALES) copyFileSync(join(ROOT, locale), join(BASELINE, 'locales', locale.split('/').pop()))
  writeFileSync(join(BASELINE, 'files.json'), JSON.stringify(files))
  writeFileSync(join(BASELINE, 'routes.json'), JSON.stringify(
    Object.fromEntries(Object.entries(routes).map(([spec, paths]) => [spec, [...paths].sort()])), null, 1))
  writeFileSync(join(BASELINE, 'info.json'), JSON.stringify({
    at: new Date().toISOString(), commit: git('rev-parse', '--short', 'HEAD').trim(),
  }))
  console.log(`\nBaseline stored (${Object.keys(files).length} files, ${Object.keys(routes).length} specs with their pages).`)
  return 0
}

// ---------------------------------------------------------------------------------------------
// Locale files: which keys changed

/** Flattens a locale file into key path → text of its value, line by line (the files are plain object literals). */
function localeKeys(source) {
  const keys = new Map()
  const stack = []
  let last = null
  let started = false
  for (const raw of source.split('\n')) {
    const line = raw.trim()
    if (!started) { if (/return\s*\{$/.test(line)) started = true; continue }
    const entry = line.match(/^['"]?([\w$-]+)['"]?\s*:\s*(.*)$/)
    if (entry && entry[2] === '{') { stack.push(entry[1]); last = null; continue }
    if (entry) {
      last = [...stack, entry[1]].join('.')
      keys.set(last, entry[2])
      continue
    }
    if (/^\}\)?,?;?$/.test(line)) { if (stack.length === 0) break; stack.pop(); last = null; continue }
    if (line && last) keys.set(last, keys.get(last) + '\n' + line)
  }
  if (stack.length) throw new Error('unbalanced locale file')
  return keys
}

function changedLocaleKeys(locale) {
  const before = join(BASELINE, 'locales', locale.split('/').pop())
  const now = join(ROOT, locale)
  if (!existsSync(before) || !existsSync(now)) return null
  try {
    const a = localeKeys(readFileSync(before, 'utf8'))
    const b = localeKeys(readFileSync(now, 'utf8'))
    const changed = new Set()
    for (const [key, value] of a) if (b.get(key) !== value) changed.add(key)
    for (const key of b.keys()) if (!a.has(key)) changed.add(key)
    return changed
  } catch {
    return null
  }
}

// ---------------------------------------------------------------------------------------------
// Dependency graph of the sources

/** The declarations of .nuxt/ are only as fresh as the last `nuxt prepare`, so they are made anew first. */
let prepared = false
function generated(name) {
  if (!prepared) {
    execFileSync('pnpm', ['exec', 'nuxt', 'prepare'], { cwd: ROOT, stdio: 'ignore' })
    prepared = true
  }
  return readFileSync(join(ROOT, '.nuxt', name), 'utf8')
}

function normalize(path) {
  for (const candidate of [path, `${path}.ts`, `${path}.vue`, `${path}/index.ts`]) {
    const full = join(ROOT, candidate)
    if (existsSync(full) && statSync(full).isFile()) return candidate
  }
  return path
}

function buildGraph(sources) {
  // auto-imported names → file
  const autoImports = new Map()
  for (const m of generated('imports.d.ts').matchAll(/export \{ ([^}]+) \} from '\.\.\/([^']+)'/g)) {
    if (m[2].startsWith('node_modules')) continue
    const file = normalize(m[2])
    for (const name of m[1].split(',').map(s => s.trim().split(/\s+as\s+/).pop())) autoImports.set(name, file)
  }
  // component names → file
  const components = new Map()
  for (const m of generated('components.d.ts').matchAll(/export const (Lazy)?(\w+): .*?import\("\.\.\/([^"]+)"\)/g)) {
    if (!m[3].startsWith('node_modules')) components.set(m[2], m[3])
  }
  const middleware = new Map(sources.filter(f => /^middleware\/[^.]+\.ts$/.test(f))
    .map(f => [f.slice('middleware/'.length, -3), f]))

  const autoPattern = autoImports.size ? new RegExp(`\\b(${[...autoImports.keys()].join('|')})\\b`, 'g') : null
  const dependents = new Map() // file → files that use it
  const use = (user, used) => {
    if (user === used) return
    if (!dependents.has(used)) dependents.set(used, new Set())
    dependents.get(used).add(user)
  }
  for (const file of sources) {
    const text = readFileSync(join(ROOT, file), 'utf8')
    for (const m of text.matchAll(/(?:from|import)\s*\(?\s*['"]([^'"]+)['"]/g)) {
      const spec = m[1]
      let target = null
      if (spec.startsWith('~/') || spec.startsWith('@/')) target = spec.slice(2)
      else if (spec.startsWith('.')) target = relative(ROOT, join(ROOT, dirname(file), spec))
      if (target) use(file, normalize(target))
    }
    if (autoPattern) for (const m of text.matchAll(autoPattern)) use(file, autoImports.get(m[1]))
    for (const m of text.matchAll(/<(?:Lazy)?([A-Z][\w]*|[a-z][\w]*(?:-[\w]+)+)[\s/>]/g)) {
      const name = m[1].includes('-') ? m[1].split('-').map(p => p[0].toUpperCase() + p.slice(1)).join('').replace(/^Lazy/, '') : m[1]
      const target = components.get(name)
      if (target) use(file, target)
    }
    for (const m of text.matchAll(/['"]([a-z][\w-]*)['"]/g)) {
      const target = middleware.get(m[1])
      if (target && file.startsWith('pages/')) use(file, target)
    }
  }
  return dependents
}

// ---------------------------------------------------------------------------------------------
// Pages and the specs that visited them

function routeOf(page) {
  const parts = page.replace(/^pages\//, '').replace(/\.vue$/, '').split('/')
  if (parts.at(-1) === 'index') parts.pop()
  const pattern = parts.map(p => p.startsWith('[...') ? '.*' : p.startsWith('[') ? '[^/]+' : p.replace(/[.*+?^${}()|\\]/g, '\\$&')).join('/')
  const dynamic = parts.filter(p => p.startsWith('[')).length
  return { page, regex: new RegExp(`^/${pattern}/?$`), dynamic }
}

function pageOfPath(path, routes) {
  const matches = routes.filter(r => r.regex.test(path)).sort((a, b) => a.dynamic - b.dynamic)
  return matches[0]?.page
}

function changed() {
  const allSpecs = readdirSync(join(ROOT, 'e2e')).filter(f => f.endsWith('.spec.ts')).map(f => `e2e/${f}`).sort()
  if (!existsSync(join(BASELINE, 'files.json'))) {
    console.log('No complete run recorded yet: running every spec (pnpm test:e2e:full).')
    return list ? 0 : full()
  }
  const before = JSON.parse(readFileSync(join(BASELINE, 'files.json'), 'utf8'))
  const visited = JSON.parse(readFileSync(join(BASELINE, 'routes.json'), 'utf8'))
  const info = JSON.parse(readFileSync(join(BASELINE, 'info.json'), 'utf8'))
  const now = snapshot()
  const changedFiles = [...new Set([...Object.keys(before), ...Object.keys(now)])]
    .filter(f => before[f] !== now[f]).sort()

  const reasons = new Map() // spec → reason
  const add = (spec, reason) => { if (!reasons.has(spec)) reasons.set(spec, reason) }
  let everything = null
  const notCovered = new Set()
  const traced = new Set()
  const sources = Object.keys(now).filter(f => SOURCE.test(f) && !f.startsWith('help/de/') && !f.startsWith('help/en/'))
  /** Also scanned for what they use, so a change that reaches them means every spec. */
  const roots = Object.keys(now).filter(f => /^(app\.vue|layouts\/.*\.vue|plugins\/.*\.ts)$/.test(f))

  for (const file of changedFiles) {
    if (/^e2e\/.*\.spec\.ts$/.test(file)) { if (now[file]) add(file, 'spec changed'); continue }
    if (NOTHING.some(r => r.test(file))) continue
    if (HELP_ONLY.some(r => r.test(file))) { add(HELP_SPEC, file); continue }
    if (EVERYTHING.some(r => r.test(file))) { everything ??= file; continue }
    if (LOCALES.includes(file)) {
      const keys = changedLocaleKeys(file)
      if (keys === null) { everything ??= `${file} (could not compare)`; continue }
      for (const key of keys) {
        const prefixes = key.split('.').map((_, i, parts) => parts.slice(0, i + 1).join('.') + '.')
        let used = false
        for (const source of sources) {
          const text = readFileSync(join(ROOT, source), 'utf8')
          if (text.includes(key) || prefixes.slice(0, -1).some(p => text.includes(`${p}\${`) || text.includes(`'${p}' +`))) {
            traced.add(source); used = true
          }
        }
        if (Object.keys(now).some(f => HELP_ONLY[0].test(f) && readFileSync(join(ROOT, f), 'utf8').includes(`{{t:${key}}}`))) {
          add(HELP_SPEC, `i18n ${key}`); used = true
        }
        if (!used) notCovered.add(`i18n ${key}`)
      }
      continue
    }
    if (SOURCE.test(file)) { traced.add(file); continue }
    everything ??= `${file} (unknown kind of file)`
  }

  if (!everything && traced.size) {
    const dependents = buildGraph([...sources, ...roots])
    const routes = sources.filter(f => f.startsWith('pages/') && f.endsWith('.vue')).map(routeOf)
    const specsOfPage = new Map()
    for (const [spec, paths] of Object.entries(visited)) {
      for (const path of paths) {
        const page = pageOfPath(path, routes)
        if (page) (specsOfPage.get(page) ?? specsOfPage.set(page, new Set()).get(page)).add(spec)
      }
    }
    for (const start of traced) {
      const seen = new Set([start])
      const queue = [start]
      while (queue.length) {
        const file = queue.shift()
        if (EVERYTHING.some(r => r.test(file))) { everything ??= `${start} (used by ${file})`; break }
        for (const user of dependents.get(file) ?? []) if (!seen.has(user)) { seen.add(user); queue.push(user) }
      }
      const pages = [...seen].filter(f => f.startsWith('pages/'))
      let covered = false
      for (const page of pages) {
        for (const spec of specsOfPage.get(page) ?? []) {
          if (allSpecs.includes(spec)) { add(spec, `${start} → ${page}`); covered = true }
        }
      }
      if (!covered && now[start]) notCovered.add(start)
    }
  }

  console.log(`Changes since the complete run of ${info.at} (${info.commit}): ${changedFiles.length} files.`)
  if (everything) {
    console.log(`Every spec: ${everything}`)
  } else {
    for (const [spec, reason] of [...reasons].sort()) console.log(`  ${spec}  ← ${reason}`)
    if (notCovered.size) console.log(`No e2e test reaches: ${[...notCovered].join(', ')}`)
  }
  if (list) return 0
  if (everything) return playwright(passThrough)
  if (reasons.size === 0) { console.log('Nothing to run.'); return 0 }
  return playwright([...[...reasons.keys()].sort(), ...passThrough])
}

if (mode === 'full') process.exit(full())
else if (mode === 'changed') process.exit(changed())
else {
  console.error('usage: e2e-select.mjs full|changed [--list] [playwright arguments]')
  process.exit(2)
}
