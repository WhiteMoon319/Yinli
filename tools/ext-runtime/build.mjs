// Build assets/ext/libs.js and assets/ext/lxsearch.js.
// Usage: node build.mjs [--libs] [--lx]

import { build } from 'esbuild'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
import fs from 'node:fs'

const root = path.dirname(fileURLToPath(import.meta.url))
const repo = path.resolve(root, '..', '..')
const assets = path.join(repo, 'assets', 'ext')
const wantAll = !process.argv.includes('--libs') && !process.argv.includes('--lx')
const wantLibs = wantAll || process.argv.includes('--libs')
const wantLx = wantAll || process.argv.includes('--lx')

const LIMITS = {
  'libs.js': 2.5 * 1024 * 1024,
  'lxsearch.js': 300 * 1024,
}

const banner = '/*! Yinli extension runtime bundle. Third-party notices and full license texts: assets/legal/ext-runtime/ (source: tools/ext-runtime/licenses/). */'

async function buildLibs() {
  const result = await build({
    absWorkingDir: root,
    entryPoints: [path.join(root, 'src', 'libs-entry.mjs')],
    outfile: path.join(assets, 'libs.js'),
    bundle: true,
    format: 'iife',
    platform: 'browser',
    target: ['es2020'],
    minify: true,
    legalComments: 'none',
    inject: [path.join(root, 'src', 'shims.mjs')],
    define: {
      'process.env.NODE_ENV': '"production"',
    },
    alias: {
      'node:buffer': 'buffer',
    },
    banner: { js: banner },
    metafile: true,
    logLevel: 'warning',
  })
  return result
}

async function buildLx() {
  return build({
    absWorkingDir: root,
    entryPoints: [path.join(root, 'lx-sdk', 'entry.js')],
    outfile: path.join(assets, 'lxsearch.js'),
    bundle: true,
    format: 'iife',
    platform: 'browser',
    target: ['es2020'],
    minify: true,
    legalComments: 'none',
    banner: { js: banner },
    metafile: true,
    logLevel: 'warning',
  })
}

function report(name, result) {
  const file = path.join(assets, name)
  const size = fs.statSync(file).size
  const limit = LIMITS[name]
  console.log(`[ext-runtime] ${name}: ${(size / 1024).toFixed(1)} KiB (limit ${(limit / 1024).toFixed(1)} KiB)`)
  if (result && result.metafile) {
    const inputs = Object.entries(result.metafile.inputs)
      .map(([input, info]) => [input, info.bytesInOutput])
      .sort((a, b) => b[1] - a[1])
      .slice(0, 8)
    for (const [input, bytes] of inputs) {
      if (bytes > 0) console.log(`    ${(bytes / 1024).toFixed(1).padStart(8)} KiB  ${input}`)
    }
  }
  if (size > limit) throw new Error(`${name} exceeds size budget: ${size} > ${limit}`)
}

fs.mkdirSync(assets, { recursive: true })

if (wantLibs) {
  const result = await buildLibs()
  report('libs.js', result)
}
if (wantLx) {
  const result = await buildLx()
  report('lxsearch.js', result)
}
console.log('[ext-runtime] done')
