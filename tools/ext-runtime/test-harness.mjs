// Node-only harness for assets/ext/runtime.js + libs.js + lxsearch.js.
//
// It emulates the Kotlin side (__yinli_entry / __yinli_http / __yinli_timer /
// __yinli_crypto / __yinli_complete) with Node built-ins and runs the real
// MusicFree / LX sample plugins against deterministic mock HTTP fixtures.
//
// Usage:
//   node test-harness.mjs            # mock fixtures (default, deterministic)
//   node test-harness.mjs --live     # additionally run real network smoke checks
//
// This is NOT the Android runtime: QuickJS quirks, real OkHttp, cleartext rules
// and the APK asset path are only exercised on a device. See TEST-NOTES.md.

import vm from 'node:vm'
import fs from 'node:fs'
import path from 'node:path'
import { fileURLToPath } from 'node:url'
import nodeCrypto from 'node:crypto'

const here = path.dirname(fileURLToPath(import.meta.url))
const repo = path.resolve(here, '..', '..')
const workspace = path.resolve(repo, '..')
const assets = path.join(repo, 'assets', 'ext')
const libsCode = fs.readFileSync(path.join(assets, 'libs.js'), 'utf8')
const runtimeCode = fs.readFileSync(path.join(assets, 'runtime.js'), 'utf8')
const lxsearchCode = fs.readFileSync(path.join(assets, 'lxsearch.js'), 'utf8')
const live = process.argv.includes('--live')

const results = []
let currentGroup = ''
function group(name) { currentGroup = name; console.log('\n== ' + name + ' ==') }
function check(name, condition, detail) {
  const ok = !!condition
  results.push({ group: currentGroup, name, ok, detail })
  console.log((ok ? '  PASS  ' : '  FAIL  ') + name + (ok || detail === undefined ? '' : ' :: ' + String(detail).slice(0, 300)))
}
function parseJson(text) {
  if (text === undefined || text === null || text === '') return undefined
  if (typeof text !== 'string') return text
  try { return JSON.parse(text) } catch (e) { return { __unparsed: String(text).slice(0, 200) } }
}

// ---------------------------------------------------------------------------
// Host fake of ExtCrypto (javax.crypto in Kotlin)
// ---------------------------------------------------------------------------

function nodeCryptoBridge(spec) {
  try {
    const op = String(spec.op || '')
    if (['md5', 'sha1', 'sha256', 'sha512'].includes(op)) {
      const digest = nodeCrypto.createHash(op).update(Buffer.from(spec.dataB64 || '', 'base64')).digest('hex')
      return { ok: true, hex: digest }
    }
    if (op === 'randomBytes') {
      return { ok: true, b64: nodeCrypto.randomBytes(Number(spec.n) || 0).toString('base64') }
    }
    if (op === 'aesEncrypt' || op === 'aesDecrypt') {
      const key = Buffer.from(spec.keyB64 || '', 'base64')
      const algorithm = 'aes-' + (key.length * 8) + '-' + String(spec.mode)
      const iv = spec.mode === 'cbc' ? Buffer.from(spec.ivB64 || '', 'base64') : null
      const cipher = op === 'aesEncrypt'
        ? nodeCrypto.createCipheriv(algorithm, key, iv)
        : nodeCrypto.createDecipheriv(algorithm, key, iv)
      if (spec.padding === false) cipher.setAutoPadding(false)
      const out = Buffer.concat([cipher.update(Buffer.from(spec.dataB64 || '', 'base64')), cipher.final()])
      return { ok: true, dataB64: out.toString('base64') }
    }
    if (op === 'rsaEncrypt') {
      const padding = spec.padding === 'pkcs1' ? nodeCrypto.constants.RSA_PKCS1_PADDING : nodeCrypto.constants.RSA_NO_PADDING
      let data = Buffer.from(spec.dataB64 || '', 'base64')
      if (spec.padding !== 'pkcs1') {
        const key = nodeCrypto.createPublicKey(spec.key)
        const size = key.asymmetricKeyDetails.modulusLength / 8
        if (data.length < size) data = Buffer.concat([Buffer.alloc(size - data.length), data])
      }
      return { ok: true, dataB64: nodeCrypto.publicEncrypt({ key: spec.key, padding }, data).toString('base64') }
    }
    return { ok: false, error: 'unsupported' }
  } catch (e) {
    return { ok: false, error: String(e && e.message || e) }
  }
}

// ---------------------------------------------------------------------------
// Mock HTTP transport
// ---------------------------------------------------------------------------

function makeMockTransport(routes) {
  const captured = []
  const transport = async (spec) => {
    captured.push(JSON.parse(JSON.stringify(spec)))
    for (const route of routes) {
      if (route.match(spec.url, spec)) {
        let out = await route.respond(spec, spec.url)
        if (out === undefined) out = { status: 404, body: 'not found' }
        if (typeof out.body === 'object' && out.body !== null && !Buffer.isBuffer(out.body)) {
          out = Object.assign({}, out, { body: JSON.stringify(out.body), headers: Object.assign({ 'content-type': 'application/json' }, out.headers || {}) })
        }
        return {
          ok: true,
          status: out.status === undefined ? 200 : out.status,
          statusText: out.statusText || '',
          headers: out.headers || {},
          body: out.body === undefined ? '' : String(out.body),
          base64: false,
          url: out.url || spec.url,
        }
      }
    }
    return { ok: false, status: 0, statusText: '', headers: {}, body: '', base64: false, url: spec.url, error: 'mock_miss' }
  }
  return { transport, captured }
}

async function liveTransport(spec) {
  const method = String(spec.method || 'GET').toUpperCase()
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), Number(spec.timeoutMs) || 8000)
  try {
    let body
    if (method !== 'GET' && method !== 'HEAD') {
      body = spec.bodyB64 ? Buffer.from(spec.bodyB64, 'base64') : (spec.body !== undefined ? spec.body : undefined)
    }
    const res = await fetch(spec.url, {
      method, headers: spec.headers || {}, body,
      redirect: spec.redirect === false ? 'manual' : 'follow', signal: controller.signal,
    })
    const buf = Buffer.from(await res.arrayBuffer())
    const headers = {}
    for (const [key, value] of res.headers) headers[key.toLowerCase()] = value
    return {
      ok: true, status: res.status, statusText: res.statusText, headers,
      body: spec.binary ? buf.toString('base64') : buf.toString('utf8'),
      base64: !!spec.binary, url: res.url,
    }
  } catch (e) {
    return { ok: false, status: 0, statusText: '', headers: {}, body: '', base64: false, url: spec.url, error: /abort|timeout/i.test(String(e)) ? 'timeout' : 'network' }
  } finally {
    clearTimeout(timer)
  }
}

// ---------------------------------------------------------------------------
// Harness session (emulates ExtSession + ExtHttp + ExtCrypto)
// ---------------------------------------------------------------------------

class HarnessSession {
  constructor({ script = '', kind = 'auto', sourceName = '', userVariables = '[]', transport, verbose = false, name = 'test' }) {
    this.script = script
    this.kind = kind
    this.sourceName = sourceName
    this.userVariables = userVariables
    this.transport = transport
    this.verbose = verbose
    this.name = name
    this.closed = false
    this.logs = []
    this.timers = new Map()
    this.requests = new Map()
    this.nextReq = 1
    this.sandbox = {}
    this.ctx = vm.createContext(this.sandbox)
    const sandbox = this.sandbox

    sandbox.__yinli_complete = (id, ok, payload) => {
      const numeric = Number(id)
      const pending = this.requests.get(numeric)
      if (!pending) return
      this.requests.delete(numeric)
      pending.resolve({ id: numeric, ok: Number(ok) === 1 || ok === true, raw: payload, data: parseJson(payload) })
    }
    sandbox.__yinli_http = (id, specJson) => {
      const numeric = Number(id)
      let spec
      try { spec = JSON.parse(String(specJson || '{}')) } catch (e) { spec = { invalid: true } }
      Promise.resolve().then(() => this.transport(spec)).then((res) => {
        if (this.closed) return
        const done = this.globalFn('__yinliHttpDone')
        if (typeof done !== 'function') return
        try { done(numeric, JSON.stringify(res)) } catch (e) { this.logs.push({ level: 'host-error', message: 'http done: ' + e }) }
      }, (err) => {
        if (this.closed) return
        const done = this.globalFn('__yinliHttpDone')
        if (typeof done === 'function') done(numeric, JSON.stringify({ ok: false, error: 'network', status: 0, body: '', headers: {} }))
      })
    }
    sandbox.__yinli_timer = (id, ms) => {
      const key = String(id)
      if (this.timers.has(key)) clearTimeout(this.timers.get(key))
      const handle = setTimeout(() => {
        this.timers.delete(key)
        if (this.closed) return
        try { this.globalFn('__yinliTimerDone')(id) } catch (e) { this.logs.push({ level: 'host-error', message: 'timer done: ' + e }) }
      }, Math.max(0, Number(ms) || 0))
      this.timers.set(key, handle)
    }
    sandbox.__yinli_clearTimer = (id) => {
      const key = String(id)
      if (this.timers.has(key)) { clearTimeout(this.timers.get(key)); this.timers.delete(key) }
    }
    sandbox.__yinli_crypto = (specJson) => {
      let spec
      try { spec = JSON.parse(String(specJson || '{}')) } catch (e) { return JSON.stringify({ ok: false, error: 'invalid spec' }) }
      return JSON.stringify(nodeCryptoBridge(spec))
    }
    sandbox.__yinli_log = (level, tag, message) => {
      this.logs.push({ level: String(level), tag: String(tag), message: String(message) })
      if (this.verbose) console.log(`    [js ${level}] ${tag}: ${message}`)
    }

    sandbox.self = sandbox
    vm.runInContext(libsCode, this.ctx, { filename: 'libs.js' })
    vm.runInContext(runtimeCode, this.ctx, { filename: 'runtime.js' })
    if (kind !== 'mf') vm.runInContext(lxsearchCode, this.ctx, { filename: 'lxsearch.js' })
    this.sandbox.__yinliSource = script
  }

  globalFn(name) {
    return vm.runInContext('globalThis.' + name, this.ctx)
  }

  eval(code) {
    return vm.runInContext(code, this.ctx)
  }

  entry(kind, payload = {}, timeoutMs = 6000) {
    if (this.closed) return Promise.reject(new Error('session closed'))
    const id = this.nextReq++
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        if (this.requests.delete(id)) reject(new Error('host call timeout: ' + kind))
      }, timeoutMs)
      this.requests.set(id, {
        resolve: (value) => { clearTimeout(timer); resolve(value) },
        reject: (err) => { clearTimeout(timer); reject(err) },
      })
      try {
        this.globalFn('__yinli_entry')(kind, id, JSON.stringify(payload || {}))
      } catch (e) {
        this.requests.delete(id)
        clearTimeout(timer)
        reject(e)
      }
    })
  }

  async init(extra = {}, timeoutMs = 5000) {
    const payload = Object.assign({ kind: this.kind, sourceName: this.sourceName, userVariables: this.userVariables }, extra)
    return this.entry('init', payload, timeoutMs)
  }

  close() {
    this.closed = true
    for (const handle of this.timers.values()) clearTimeout(handle)
    this.timers.clear()
    for (const pending of this.requests.values()) pending.reject(new Error('session closed'))
    this.requests.clear()
  }
}

// ---------------------------------------------------------------------------
// Fixtures
// ---------------------------------------------------------------------------

const mfGdSearch = [
  { id: 'gd-1', name: '借口', artist: '周杰伦/方文山', album: '七里香', pic_id: 'p1', source: 'netease', duration: 260000 },
  { id: 'gd-2', name: '晴天', artist: '周杰伦', album: '叶惠美', pic_id: 'p2', source: 'netease' },
]

const lxFixtures = {
  kw: {
    TOTAL: '1', SHOW: '1',
    abslist: [{
      MUSICRID: 'MUSIC_94236',
      N_MINFO: 'level:128,bitrate:128,format:mp3,size:4.2M;level:320,bitrate:320,format:mp3,size:9.5M;level:2000,bitrate:2000,format:flac,size:30M',
      SONGNAME: '借口', ARTIST: '周杰伦&方文山', ALBUM: '七里香', ALBUMID: '5422', DURATION: '260',
    }],
  },
  kg: {
    status: 1, error_code: 0,
    data: {
      total: 1,
      lists: [{
        Audioid: '177171', FileHash: 'C516B1F655144394566ACD694404F495',
        FileSize: 4200000, HQFileSize: 9500000, SQFileSize: 30000000, ResFileSize: 0,
        Singers: [{ name: '周杰伦' }], OriSongName: '借口', Suffix: '',
        AlbumName: '七里香', AlbumID: '1', Duration: 260, Grp: [], MixSongID: '177171',
      }],
    },
  },
  tx: {
    code: 0,
    data: {
      song: {
        totalnum: 1,
        list: [{
          songmid: '002XWgfo0IKPOH', songid: 123456, strMediaMid: '002XWgfo0IKPOH',
          songname: '借口', singer: [{ name: '周杰伦' }], albumname: '七里香', albummid: '000Abc', interval: 260,
        }],
      },
    },
  },
  wy: {
    code: 200,
    result: {
      songCount: 1,
      songs: [{
        id: 2637446113, name: '借口', artists: [{ name: '周杰伦' }],
        album: { name: '七里香', picUrl: 'https://img.test/wy.jpg' }, duration: 260000,
      }],
    },
  },
  mg: {
    code: '000000',
    songResultData: {
      totalCount: '1',
      resultList: [[{
        songId: '1115764335', copyrightId: 'c1', name: '借口', singerList: [{ name: '周杰伦' }],
        album: '七里香', albumId: 'a1', duration: 260,
        audioFormats: [
          { formatType: 'PQ', isize: 4200000, asize: 4200000 },
          { formatType: 'HQ', isize: 9500000, asize: 9500000 },
          { formatType: 'SQ', isize: 30000000, asize: 30000000 },
        ],
        img3: 'https://img.test/mg.jpg', lrcUrl: '', mrcurl: '', trcUrl: '',
      }]],
    },
  },
}

function lxMockRoutes() {
  return [
    { match: (url) => /search\.kuwo\.cn\/r\.s/.test(url), respond: () => ({ body: lxFixtures.kw }) },
    { match: (url) => /songsearch\.kugou\.com\/song_search_v2/.test(url), respond: () => ({ body: lxFixtures.kg }) },
    { match: (url) => /c\.y\.qq\.com\/soso\/fcgi-bin\/client_search_cp/.test(url), respond: () => ({ body: lxFixtures.tx }) },
    { match: (url) => /music\.163\.com\/api\/v1\/search\/get/.test(url), respond: () => ({ body: lxFixtures.wy }) },
    { match: (url) => /jadeite\.migu\.cn\/music_search\/v3\/search\/searchAll/.test(url), respond: () => ({ body: lxFixtures.mg }) },
  ]
}

// ---------------------------------------------------------------------------
// Sample plugins
// ---------------------------------------------------------------------------

const mfGdScript = fs.readFileSync(path.join(workspace, 'research', 'mf-gd.js'), 'utf8')
const lxAllInOneScript = fs.readFileSync(path.join(workspace, 'research', 'lx-allinone.js'), 'utf8')

const mfSyntheticScript = `
const axios = require('axios');
const cheerio = require('cheerio');
const CryptoJS = require('crypto-js');
const he = require('he');
const qs = require('qs');
const bigInt = require('big-integer');
const dayjs = require('dayjs');
const pako = require('pako');
const crypto = require('crypto');
const urlModule = require('url');
const zlib = require('zlib');
const { StringDecoder } = require('string_decoder');

function fnv(text) {
  let h = 0x811c9dc5;
  for (let i = 0; i < text.length; i++) { h ^= text.charCodeAt(i); h = Math.imul(h, 0x01000193); }
  return (h >>> 0).toString(16);
}

module.exports = {
  platform: '测试音源',
  version: '1.0.0',
  author: 'harness',
  description: 'synthetic MusicFree plugin',
  homepage: 'https://example.test/plugin',
  supportedSearchType: ['music'],
  userVariables: [
    { key: 'token', name: 'Token', default: 'abc' },
    { key: 'mode', name: 'Mode', default: 'x' },
  ],
  async search(keyword, page, type) {
    if (type !== 'music') return { data: [], isEnd: true };
    const response = await axios.get('https://mock.test/search', {
      params: { q: keyword, page, tags: ['a', 'b'] },
      timeout: 1500,
      headers: { 'X-Test': 'yes' },
    });
    const $ = cheerio.load('<div class="x">A &amp; B</div>');
    const md5 = CryptoJS.MD5('abc').toString();
    const qsv = qs.stringify({ a: [1, 2] });
    const big = bigInt('100000000000000000000').add(1).toString();
    const year = dayjs.unix(0).format('YYYY');
    const zipped = zlib.inflateSync(zlib.deflateSync(Buffer.from('zlib-ok'))).toString();
    const hash = crypto.createHash('sha256').update('abc').digest('hex');
    const u = new urlModule.URL('https://mock.test/song/1?x=1');
    const decoder = new StringDecoder('utf8');
    const decoded = decoder.write(Buffer.from([0xe9, 0x9f])) + decoder.end(Buffer.from([0xb3]));
    const pakoRound = pako.inflate(pako.deflate('pako-ok'), { to: 'string' });
    const vars = env.getUserVariables();
    return {
      isEnd: page > 1,
      data: response.data.map(function (it, index) {
        return {
          id: it.id,
          title: he.decode(it.name) + '|' + $('.x').text(),
          artist: it.artist,
          album: it.album,
          duration: index === 0 ? 999 : (index === 1 ? 260 : 245000),
          interval: index === 0 ? '04:05' : undefined,
          qualities: { '128k': { size: 1 }, '320k': { size: 2 }, flac: { size: 3 } },
          artwork: 'https://img.test/x.jpg',
          _diag: {
            md5: md5, qsv: qsv, big: big, year: year, zipped: zipped, hash: hash,
            host: u.hostname, decoded: decoded, pako: pakoRound,
            vars: vars, envOs: env.os, envVersion: env.appVersion,
            axiosIsFn: typeof axios === 'function', axiosDefault: typeof axios.default,
            cheerioLoaded: $('.x').text(), heDecode: he.decode('X &amp; Y'),
            qsKeys: Object.keys(qs).sort().join(','), dayjsFn: typeof dayjs,
            bigIntFn: typeof bigInt, stringDecoder: typeof StringDecoder,
            fnv: fnv('abc'),
          },
        };
      }),
    };
  },
  async getMediaSource(song, quality) {
    if (quality === 'flac') throw new Error('no flac');
    if (quality === '320k') {
      return {
        url: 'https://audio.test/320.mp3',
        headers: { Referer: 'https://mock.test/', 'user-agent': 'keep-me' },
        userAgent: 'ignored-ua',
      };
    }
    return 'https://audio.test/128.mp3';
  },
};
`

const tsExportScript = `
"use strict";
Object.defineProperty(exports, "__esModule", { value: true });
exports.default = {
  platform: 'TS音源',
  version: '2.0.0',
  author: 'harness',
  async search(keyword, page) {
    return {
      data: [
        { id: 't1', title: 'TS Song', artist: 'A&B', duration: 200, qualities: { '128k': {} } },
        { name: 'No Id', artist: ['C', 'D'], duration: 3600000, qualities: { '128k': {} } },
      ],
      isEnd: true,
    };
  },
  async getMediaSource(song, quality) {
    return { data: { url: 'https://audio.test/ts-' + quality + '.mp3' } };
  },
};
`

const lxCustomScript = `
(function () {
  var sources = {
    kw: { name: '酷我音乐', type: 'music', actions: ['musicUrl'], qualitys: ['128k', '320k', 'flac'] },
    local: { name: '本地', type: 'local', actions: ['musicUrl'], qualitys: ['128k'] },
  };
  function callRequest(url, options) {
    return new Promise(function (resolve, reject) {
      lx.request(url, options, function (err, resp, raw) {
        if (err) reject(err); else resolve(resp);
      });
    });
  }
  lx.on(lx.EVENT_NAMES.request, async function (event) {
    if (event.action !== 'musicUrl') throw new Error('unsupported action');
    var type = event.info.type;
    var info = event.info.musicInfo;
    if (type === 'flac') throw new Error('flac unavailable');
    if (type === '128k') {
      return 'https://audio.test/' + event.source + '/128k.mp3?songmid=' + encodeURIComponent(info.songmid);
    }
    var md5 = lx.utils.crypto.md5('abc');
    var key = Buffer.from('0123456789abcdef');
    var enc = lx.utils.crypto.aesEncrypt(Buffer.from('hello'), 'aes-128-ecb', key, '');
    var dec = lx.utils.crypto.aesDecrypt(enc, 'aes-128-ecb', key, '');
    var z = await lx.utils.zlib.deflate(Buffer.from('zlib-lx'));
    var inf = await lx.utils.zlib.inflate(z);
    var resp = await callRequest('https://mock.test/lx-api', {
      method: 'POST',
      headers: { 'X-Test': 'yes' },
      body: { a: 1 },
      timeout: 2000,
    });
    var redir = await callRequest('https://mock.test/lx-redirect', { method: 'GET', timeout: 2000 });
    var bodyOk = resp.body && resp.body.ok ? 1 : 0;
    var redirOk = redir.statusCode === 302 && redir.headers.location === 'https://final.test/x' ? 1 : 0;
    var u = 'https://audio.test/' + event.source + '/' + type + '.mp3'
      + '?md5=' + md5
      + '&dec=' + lx.utils.buffer.bufToString(dec, 'utf8')
      + '&inflate=' + lx.utils.buffer.bufToString(inf, 'utf8')
      + '&songmid=' + encodeURIComponent(info.songmid)
      + '&type=' + encodeURIComponent(type)
      + '&body=' + bodyOk
      + '&redir=' + redirOk
      + '&status=' + resp.statusCode
      + '&ctype=' + encodeURIComponent(String(Object.keys(resp.headers || {}).join(',')));
    return { url: u };
  });
  lx.send(lx.EVENT_NAMES.inited, { status: true, sources: sources });
})();
`

const lxStatusFalseScript = `
(function () {
  lx.send(lx.EVENT_NAMES.inited, { status: false, message: 'missing login token' });
})();
`

// ---------------------------------------------------------------------------
// Test cases
// ---------------------------------------------------------------------------

async function testLibrarySurface() {
  group('library surface / globals (runtime.js + libs.js)')
  const { transport } = makeMockTransport([])
  const s = new HarnessSession({ script: 'module.exports={platform:"x"};', kind: 'mf', transport, name: 'libs' })
  try {
    check('Buffer global', s.eval('typeof Buffer') === 'function' && s.eval('Buffer.from("aGVsbG8=", "base64").toString()') === 'hello')
    check('atob/btoa', s.eval('btoa("hello")') === 'aGVsbG8=' && s.eval('atob("aGVsbG8=")') === 'hello')
    check('TextEncoder/TextDecoder', s.eval('new TextEncoder().encode("音").length') === 3 && s.eval('new TextDecoder().decode(new Uint8Array([0xe9,0x9f,0xb3]))') === '音')
    check('URL relative resolve', s.eval('new URL("/c", "https://example.com/a/b").href') === 'https://example.com/c')
    check('URLSearchParams', s.eval('new URL("https://e.test/p?a=1&b=x+y").searchParams.get("b")') === 'x y')
    check('URLSearchParams.toString', s.eval('new URLSearchParams({a:1,b:"x y"}).toString()') === 'a=1&b=x+y')
    check('process shim', s.eval('process.platform') === 'android' && s.eval('process.env && typeof process.env') === 'object' && s.eval('process.version') === '')
    check('require(cheerio)', s.eval('require("cheerio").load("<div><span class=\\"a\\">Hello</span></div>")(".a").text()') === 'Hello')
    check('require(he)', s.eval('require("he").decode("X &amp; Y")') === 'X & Y')
    check('require(qs)', s.eval('require("qs").stringify({a:[1,2]})').includes('a%5B0%5D=1'))
    check('require(big-integer)', s.eval('require("big-integer")("100000000000000000000").add(1).toString()') === '100000000000000000001')
    check('require(dayjs)', s.eval('require("dayjs").unix(0).format("YYYY")') === '1970')
    check('require(pako)', s.eval('require("pako").inflate(require("pako").deflate("pako-ok"), {to:"string"})') === 'pako-ok')
    check('require(zlib)', s.eval('require("zlib").inflateSync(require("zlib").deflateSync(Buffer.from("zlib-ok"))).toString()') === 'zlib-ok')
    check('require(crypto-js)', s.eval('require("crypto-js").MD5("abc").toString()') === '900150983cd24fb0d6963f7d28e17f72')
    check('crypto sha256', s.eval('require("crypto").createHash("sha256").update("abc").digest("hex")') === 'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad')
    check('crypto randomBytes', s.eval('require("crypto").randomBytes(16).length') === 16)
    check('crypto AES-CBC round trip', s.eval('(function(){var c=require("crypto");var k=Buffer.from("0123456789abcdef");var iv=Buffer.from("abcdef0123456789");var e=c.createCipheriv("aes-128-cbc",k,iv);var enc=Buffer.concat([e.update("hello world","utf8"),e.final()]);var d=c.createDecipheriv("aes-128-cbc",k,iv);return Buffer.concat([d.update(enc),d.final()]).toString("utf8");})()') === 'hello world')
    check('crypto AES-ECB round trip', s.eval('(function(){var c=require("crypto");var k=Buffer.from("e82ckenh8dichen8");var e=c.createCipheriv("aes-128-ecb",k,"");var enc=Buffer.concat([e.update("hello"),e.final()]);var d=c.createDecipheriv("aes-128-ecb",k,"");return Buffer.concat([d.update(enc),d.final()]).toString("utf8");})()') === 'hello')
    // RSA: generate a throwaway key in the host and verify the left-padded NoPadding path.
    const pair = nodeCrypto.generateKeyPairSync('rsa', { modulusLength: 1024 })
    s.sandbox.TEST_PUBLIC_KEY = pair.publicKey.export({ type: 'spki', format: 'pem' })
    const rsaB64 = s.eval('(function(){var c=require("crypto");var out=c.publicEncrypt({key:TEST_PUBLIC_KEY,padding:c.constants.RSA_NO_PADDING},Buffer.from("1234567890"));return out.toString("base64");})()')
    const plain = nodeCrypto.privateDecrypt({ key: pair.privateKey, padding: nodeCrypto.constants.RSA_NO_PADDING }, Buffer.from(rsaB64, 'base64'))
    check('crypto RSA_NO_PADDING (left padded)', plain.length === 128 && plain.subarray(118).toString() === '1234567890')
    const timerText = await s.eval('new Promise(function(resolve){ setTimeout(function(){ resolve("timer-ok"); }, 15); })')
    check('setTimeout bridge', timerText === 'timer-ok')
    const micro = await s.eval('Promise.resolve("micro-ok")')
    check('Promise microtask', micro === 'micro-ok')
    check('queueMicrotask', typeof s.eval('queueMicrotask') === 'function')
  } finally { s.close() }
}

async function testMusicFreeGd() {
  group('MusicFree real sample: research/mf-gd.js (mock HTTP)')
  const mock = makeMockTransport([
    {
      match: (url) => /music-api\.gdstudio\.xyz/.test(url),
      respond: (spec, url) => {
        const type = new URL(url).searchParams.get('types')
        if (type === 'search') return { body: mfGdSearch }
        if (type === 'url') return { body: { url: 'https://audio.gd.test/song.mp3?sign=x' } }
        if (type === 'pic') return { body: { url: 'https://img.gd.test/pic.jpg' } }
        return { status: 404, body: {} }
      },
    },
  ])
  // inspect auto-detect
  const inspectSession = new HarnessSession({ script: mfGdScript, kind: 'auto', transport: mock.transport, name: 'mf-gd-inspect' })
  try {
    const r = await inspectSession.init()
    check('inspect auto ok', r.ok && r.data && r.data.ok === true, JSON.stringify(r.data))
    check('inspect auto kind=mf', r.data && r.data.kind === 'mf', r.data && r.data.kind)
    check('inspect meta name', r.data && r.data.meta && r.data.meta.name === 'GD音乐台', r.data && r.data.meta && r.data.meta.name)
    check('inspect meta actions', r.data && r.data.meta && r.data.meta.actions.includes('search') && r.data.meta.actions.includes('musicUrl'))
    check('inspect platforms', r.data && r.data.meta && JSON.stringify(r.data.meta.platforms) === JSON.stringify(['GD音乐台']))
  } finally { inspectSession.close() }

  const s = new HarnessSession({ script: mfGdScript, kind: 'mf', sourceName: 'GD音乐台', transport: mock.transport, verbose: process.argv.includes('--verbose'), name: 'mf-gd' })
  try {
    const init = await s.init({}, 5000)
    check('open mf ok', init.ok && init.data.ok === true, JSON.stringify(init.data))
    const search = await s.entry('search', {
      query: { title: '借口', artist: '周杰伦', album: '七里香', ms: 260000, qqMid: '', keyword: '借口 周杰伦' },
      keyword: '借口 周杰伦', page: 1, limit: 20, timeoutMs: 6000,
    }, 6000)
    check('mf-gd search ok', search.ok && search.data && Array.isArray(search.data.items), JSON.stringify(search.data))
    const items = (search.data && search.data.items) || []
    check('mf-gd search items', items.length === 2, 'n=' + items.length)
    check('mf-gd item fields', items[0] && items[0].key === 'gd-1' && items[0].title === '借口' &&
      JSON.stringify(items[0].artists) === JSON.stringify(['周杰伦', '方文山']) && items[0].album === '七里香',
      JSON.stringify(items[0]))
    check('mf-gd qualitys', items[0] && ['128k', '320k', 'flac'].every((q) => items[0].qualitys.includes(q)) && items[0].qualitys.includes('hires'))
    check('mf-gd raw JSON', (() => { try { return JSON.parse(items[0].raw).id === 'gd-1' } catch (e) { return false } })())
    const searchReq = mock.captured.find((spec) => /music-api\.gdstudio\.xyz/.test(spec.url) && /types=search/.test(spec.url))
    check('axios GET request', !!searchReq && searchReq.method === 'GET' && /name=/.test(searchReq.url), searchReq && searchReq.method)
    const resolve = items[0] ? await s.entry('resolve', { raw: items[0].raw, qualityOrder: ['320k', '192k', '128k'] }, 6000) : { ok: false, data: {} }
    check('mf-gd resolve ok', resolve.ok && resolve.data && resolve.data.url === 'https://audio.gd.test/song.mp3?sign=x', JSON.stringify(resolve.data))
    check('mf-gd resolve quality', resolve.data && resolve.data.quality === '320k')
  } finally { s.close() }
}

async function testMusicFreeSynthetic() {
  group('MusicFree synthetic plugin: normalization + libraries')
  const mock = makeMockTransport([
    {
      match: (url) => /mock\.test\/search/.test(url),
      respond: () => ({ body: [
        { id: 's1', name: 'Hello &amp; World', artist: '甲/乙、丙', album: '专辑一' },
        { id: 's2', name: 'Second', artist: '丁', album: '专辑二' },
        { name: 'No Id', artist: 'Z', album: '专辑三' },
      ] }),
    },
  ])
  const vars = JSON.stringify([{ key: 'token', name: 'Token', default: 'abc' }, { key: 'mode', name: 'Mode', default: 'x' }])
  const s = new HarnessSession({ script: mfSyntheticScript, kind: 'mf', sourceName: '测试音源', userVariables: vars, transport: mock.transport, verbose: false, name: 'mf-synth' })
  try {
    const init = await s.init({}, 5000)
    check('synthetic mf init', init.ok && init.data.kind === 'mf' && init.data.meta.name === '测试音源', JSON.stringify(init.data && init.data.error))
    const search = await s.entry('search', {
      query: { title: 'hello', artist: '', album: '', ms: 0, qqMid: '', keyword: 'hello' },
      keyword: 'hello', page: 1, limit: 20, timeoutMs: 6000,
    }, 6000)
    const items = (search.data && search.data.items) || []
    check('synthetic search ok', search.ok && items.length === 3, JSON.stringify(search.data && search.data.error))
    if (items.length === 3) {
      check('normalize title (he + cheerio)', items[0].title === 'Hello & World|A & B', items[0].title)
      check('split artists (/,、)', JSON.stringify(items[0].artists) === JSON.stringify(['甲', '乙', '丙']), JSON.stringify(items[0].artists))
      check('interval wins over duration', items[0].ms === 245000, items[0].ms)
      check('duration seconds -> ms (260 -> 260000)', items[1].ms === 260000, items[1].ms)
      check('duration milliseconds detected (245000 stays)', items[2].ms === 245000, items[2].ms)
      check('id key', items[0].key === 's1' && items[1].key === 's2', items[0].key + ',' + items[1].key)
      check('missing id stable hash', /^mf:[0-9a-f]+$/.test(items[2].key), items[2].key)
      check('qualitys keys', JSON.stringify(items[0].qualitys) === JSON.stringify(['128k', '320k', 'flac']), JSON.stringify(items[0].qualitys))
      check('isEnd false', search.data.end === false, search.data.end)
      const diag = JSON.parse(items[0].raw)._diag || {}
      check('crypto-js in plugin', diag.md5 === '900150983cd24fb0d6963f7d28e17f72', diag.md5)
      check('qs in plugin', String(diag.qsv).includes('a%5B0%5D=1'), diag.qsv)
      check('big-integer in plugin', diag.big === '100000000000000000001', diag.big)
      check('dayjs in plugin', diag.year === '1970', diag.year)
      check('zlib sync in plugin', diag.zipped === 'zlib-ok', diag.zipped)
      check('node crypto in plugin', diag.hash === 'ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad', diag.hash)
      check('url module in plugin', diag.host === 'mock.test', diag.host)
      check('string_decoder in plugin', diag.decoded === '音', diag.decoded)
      check('pako in plugin', diag.pako === 'pako-ok', diag.pako)
      check('env.getUserVariables defaults', diag.vars && diag.vars.token === 'abc' && diag.vars.mode === 'x', JSON.stringify(diag.vars))
      check('env os/appVersion', diag.envOs === 'android' && diag.envVersion === 'Yinli', diag.envOs + '/' + diag.envVersion)
      check('axios exported callable', diag.axiosIsFn === true, diag.axiosIsFn)
      check('cheerio/he/qs/qsl surface', diag.cheerioLoaded === 'A & B' && diag.heDecode === 'X & Y' && diag.qsKeys.includes('stringify'), JSON.stringify(diag))
      check('axios params serialization', mock.captured.some((spec) => /mock\.test\/search/.test(spec.url) && /tags%5B%5D=a/.test(spec.url)), mock.captured.map((x) => x.url).join(' | '))
      check('axios custom header', mock.captured.some((spec) => /mock\.test\/search/.test(spec.url) && Object.keys(spec.headers || {}).some((k) => k.toLowerCase() === 'x-test' && spec.headers[k] === 'yes')))
      // quality fallback: flac throws, 320k has headers + userAgent; existing UA must be preserved.
      const r320 = await s.entry('resolve', { raw: items[0].raw, qualityOrder: ['flac', '320k', '128k'] }, 6000)
      check('resolve fallback to 320k', r320.ok && r320.data.url === 'https://audio.test/320.mp3' && r320.data.quality === '320k', JSON.stringify(r320.data))
      const h = (r320.data && r320.data.headers) || {}
      const hKeys = Object.keys(h)
      const lowerKeys = hKeys.map((k) => k.toLowerCase())
      check('resolve headers sanitized', hKeys.length === 2 && lowerKeys.includes('referer') && lowerKeys.includes('user-agent'), JSON.stringify(h))
      check('existing UA preserved', h[hKeys.find((k) => k.toLowerCase() === 'user-agent')] === 'keep-me', JSON.stringify(h))
      const r128 = await s.entry('resolve', { raw: items[0].raw, qualityOrder: ['flac', '128k'] }, 6000)
      check('resolve string URL', r128.ok && r128.data.url === 'https://audio.test/128.mp3' && r128.data.quality === '128k', JSON.stringify(r128.data))
    }
  } finally { s.close() }
}

async function testMusicFreeTsExports() {
  group('MusicFree TS exports.default + auto detection + {data:{url}}')
  const mock = makeMockTransport([])
  const s = new HarnessSession({ script: tsExportScript, kind: 'auto', transport: mock.transport, name: 'mf-ts' })
  try {
    const init = await s.init({}, 5000)
    check('ts exports auto detect', init.ok && init.data.kind === 'mf' && init.data.meta.name === 'TS音源', JSON.stringify(init.data && init.data.error))
    const search = await s.entry('search', { keyword: 'ts', page: 1, limit: 20, timeoutMs: 6000 }, 6000)
    const items = (search.data && search.data.items) || []
    check('ts search', search.ok && items.length === 2 && items[0].title === 'TS Song' && items[1].key.startsWith('mf:'), JSON.stringify(search.data && search.data.error))
    check('artist split ampersand', items[0] && JSON.stringify(items[0].artists) === JSON.stringify(['A', 'B']), items[0] && JSON.stringify(items[0].artists))
    check('duration 200s', items[0] && items[0].ms === 200000, items[0] && items[0].ms)
    check('duration 3600000ms', items[1] && items[1].ms === 3600000, items[1] && items[1].ms)
    const resolve = await s.entry('resolve', { raw: items[0].raw, qualityOrder: ['320k', '128k'] }, 6000)
    check('resolve {data:{url}}', resolve.ok && resolve.data.url === 'https://audio.test/ts-320k.mp3' && resolve.data.quality === '320k', JSON.stringify(resolve.data))
  } finally { s.close() }
}

async function testLxSearchDirect() {
  group('LX official search SDK through lxsearch.js (mock HTTP, 5 platforms)')
  const mock = makeMockTransport(lxMockRoutes())
  const s = new HarnessSession({ script: '', kind: 'lx', transport: mock.transport, name: 'lxsearch' })
  try {
    const results = {}
    for (const platform of ['kw', 'kg', 'tx', 'wy', 'mg']) {
      const r = await s.eval('globalThis.__yinliLxSearch.search(' + JSON.stringify(platform) + ', "借口 周杰伦", 1, 8)')
      results[platform] = r
    }
    const expected = {
      kw: { id: '94236', name: '借口', singer: '周杰伦、方文山', album: '七里香', interval: '04:20', quality: '320k' },
      kg: { id: '177171', name: '借口', singer: '周杰伦', album: '七里香', interval: '04:20', quality: '320k' },
      tx: { id: '002XWgfo0IKPOH', name: '借口', singer: '周杰伦', album: '七里香', interval: '04:20', quality: '320k' },
      wy: { id: '2637446113', name: '借口', singer: '周杰伦', album: '七里香', interval: '04:20', quality: '320k' },
      mg: { id: '1115764335', name: '借口', singer: '周杰伦', album: '七里香', interval: '04:20', quality: '320k' },
    }
    for (const platform of ['kw', 'kg', 'tx', 'wy', 'mg']) {
      const r = results[platform]
      const e = expected[platform]
      const item = r && r.list && r.list[0]
      check(platform + ' returns list', !!(r && Array.isArray(r.list) && r.list.length === 1), JSON.stringify(r).slice(0, 120))
      check(platform + ' musicInfo', !!(item && item.name === e.name && item.singer === e.singer && item.albumName === e.album &&
        String(item.songmid) === e.id && item.interval === e.interval && item.source === platform), item && JSON.stringify({ name: item.name, singer: item.singer, album: item.albumName, songmid: item.songmid, interval: item.interval, source: item.source }))
      check(platform + ' types', !!(item && Array.isArray(item.types) && item.types.some((t) => t.type === e.quality)), item && JSON.stringify(item.types))
      check(platform + ' total/allPage', !!(r && Number(r.total) >= 1 && Number(r.allPage) >= 1), r && JSON.stringify({ total: r.total, allPage: r.allPage }))
    }
    const bad = await s.eval('globalThis.__yinliLxSearch.search("nope", "x", 1, 8).then(function(){return "resolved"}, function(e){return "rejected:" + e.message})')
    check('unsupported platform rejects', String(bad).startsWith('rejected:'), bad)
  } finally { s.close() }
}

async function testLxCustom() {
  group('LX custom plugin: init/search/resolve + lx.request + utils')
  const mock = makeMockTransport([
    ...lxMockRoutes(),
    {
      match: (url) => /mock\.test\/lx-api/.test(url),
      respond: (spec) => ({
        body: { ok: true, method: spec.method, posted: JSON.parse(spec.body || '{}') },
        headers: { 'content-type': 'application/json' },
      }),
    },
    {
      match: (url) => /mock\.test\/lx-redirect/.test(url),
      respond: () => ({ status: 302, body: '', headers: { location: 'https://final.test/x' } }),
    },
  ])
  const s = new HarnessSession({ script: lxCustomScript, kind: 'auto', transport: mock.transport, name: 'lx-custom' })
  try {
    const init = await s.init({}, 5000)
    check('lx init auto ok', init.ok && init.data.ok === true && init.data.kind === 'lx', JSON.stringify(init.data))
    check('lx meta name header', init.data && init.data.meta.name === 'LX Music', init.data && init.data.meta.name)
    check('lx platforms excludes local', init.data && JSON.stringify(init.data.meta.platforms) === JSON.stringify(['kw']), init.data && JSON.stringify(init.data.meta.platforms))
    check('lx qualities', init.data && JSON.stringify(init.data.meta.qualities) === JSON.stringify(['128k', '320k', 'flac']), init.data && JSON.stringify(init.data.meta.qualities))
    check('lx actions', init.data && init.data.meta.actions.includes('musicUrl') && init.data.meta.actions.includes('search'))
    check('lx platforms info', init.data && init.data.platforms && init.data.platforms.kw && init.data.platforms.kw.qualitys.includes('flac'))

    const search = await s.entry('search', {
      query: { title: '借口', artist: '周杰伦', album: '七里香', ms: 260000, qqMid: '', keyword: '借口 周杰伦' },
      keyword: '借口 周杰伦', page: 1, limit: 8, timeoutMs: 6000, platforms: ['kw'],
    }, 6000)
    const items = (search.data && search.data.items) || []
    check('lx search ok', search.ok && items.length === 1, JSON.stringify(search.data))
    check('lx candidate', items[0] && items[0].key === 'kw:94236' && items[0].platform === 'kw' && items[0].title === '借口' &&
      JSON.stringify(items[0].artists) === JSON.stringify(['周杰伦', '方文山']) && items[0].ms === 260000, items[0] && JSON.stringify(items[0]))
    check('lx candidate qualitys from _types', items[0] && ['128k', '320k', 'flac'].every((q) => items[0].qualitys.includes(q)), items[0] && JSON.stringify(items[0].qualitys))

    const resolve = await s.entry('resolve', {
      platform: 'kw', raw: items[0].raw, qualityOrder: ['flac', '320k', '128k'],
    }, 6000)
    check('lx resolve ok', resolve.ok && resolve.data && typeof resolve.data.url === 'string' && resolve.data.quality === '320k', JSON.stringify(resolve.data))
    if (resolve.data && resolve.data.url) {
      const u = new URL(resolve.data.url)
      check('lx resolve songmid from musicInfo', u.searchParams.get('songmid') === '94236', u.searchParams.get('songmid'))
      check('lx.utils md5', u.searchParams.get('md5') === '900150983cd24fb0d6963f7d28e17f72', u.searchParams.get('md5'))
      check('lx.utils aes decrypt', u.searchParams.get('dec') === 'hello', u.searchParams.get('dec'))
      check('lx.utils zlib inflate', u.searchParams.get('inflate') === 'zlib-lx', u.searchParams.get('inflate'))
      check('lx.request body JSON', u.searchParams.get('body') === '1' && u.searchParams.get('status') === '200', u.searchParams.get('body') + '/' + u.searchParams.get('status'))
      check('lx.request 3xx passthrough', u.searchParams.get('redir') === '1', u.searchParams.get('redir'))
      check('lx resolve headers empty', Object.keys(resolve.data.headers || {}).length === 0)
      const apiReq = mock.captured.find((spec) => /mock\.test\/lx-api/.test(spec.url))
      check('lx.request method/headers/body', !!apiReq && apiReq.method === 'POST' && apiReq.body === '{"a":1}' && apiReq.headers['X-Test'] === 'yes', apiReq && JSON.stringify({ m: apiReq.method, b: apiReq.body }))
      check('lx.request redirect=false', !!apiReq && apiReq.redirect === false, apiReq && String(apiReq.redirect))
    }
    const resolve128 = await s.entry('resolve', { platform: 'kw', raw: items[0].raw, qualityOrder: ['128k'] }, 6000)
    check('lx resolve 128k string', resolve128.ok && resolve128.data.quality === '128k' && resolve128.data.url.startsWith('https://audio.test/kw/128k.mp3?songmid=94236'), JSON.stringify(resolve128.data))
    const undeclared = await s.entry('resolve', { platform: 'tx', raw: items[0].raw, qualityOrder: ['128k'] }, 6000)
    check('lx resolve rejects undeclared platform', undeclared.ok && undeclared.data && undeclared.data.error === '平台未声明', JSON.stringify(undeclared.data))
  } finally { s.close() }
}

async function testLxAllInOne() {
  group('LX real sample: research/lx-allinone.js (init + merged 5-platform search)')
  const mock = makeMockTransport(lxMockRoutes())
  const inspect = new HarnessSession({ script: lxAllInOneScript, kind: 'auto', transport: mock.transport, name: 'allinone-inspect' })
  try {
    const r = await inspect.init({}, 5000)
    check('allinone inspect auto ok', r.ok && r.data && r.data.kind === 'lx', JSON.stringify(r.data && r.data.error))
    const platforms = (r.data && r.data.meta && r.data.meta.platforms) || []
    check('allinone declares 5 platforms', ['kw', 'kg', 'tx', 'wy', 'mg'].every((p) => platforms.includes(p)), JSON.stringify(platforms))
    check('allinone actions/qualities', r.data && r.data.meta.actions.includes('musicUrl') && r.data.meta.qualities.length > 0, JSON.stringify(r.data && r.data.meta))
  } finally { inspect.close() }

  const s = new HarnessSession({ script: lxAllInOneScript, kind: 'lx', sourceName: '仓库音源整合', transport: mock.transport, name: 'allinone' })
  try {
    const init = await s.init({}, 5000)
    check('allinone open ok', init.ok && init.data.kind === 'lx', JSON.stringify(init.data && init.data.error))
    const platforms = (init.data && init.data.meta && init.data.meta.platforms) || ['tx', 'wy', 'kw', 'kg', 'mg']
    const search = await s.entry('search', {
      query: { title: '借口', artist: '周杰伦', album: '七里香', ms: 260000, qqMid: '', keyword: '借口 周杰伦' },
      keyword: '借口 周杰伦', page: 1, limit: 8, timeoutMs: 6000, platforms,
    }, 6000)
    const items = (search.data && search.data.items) || []
    check('allinone search ok', search.ok && search.data.error === '', JSON.stringify(search.data && search.data.error))
    check('allinone merged 5 platforms', items.length === 5, 'n=' + items.length)
    const keys = items.map((it) => it.key).sort()
    const expectedKeys = ['kg:177171', 'kw:94236', 'mg:1115764335', 'tx:002XWgfo0IKPOH', 'wy:2637446113'].sort()
    check('allinone merged keys', JSON.stringify(keys) === JSON.stringify(expectedKeys), JSON.stringify(keys))
    check('allinone platform order tx,wy,kw,kg,mg', JSON.stringify(items.map((it) => it.platform)) === JSON.stringify(['tx', 'wy', 'kw', 'kg', 'mg']), JSON.stringify(items.map((it) => it.platform)))
    check('allinone raw is musicInfo', items.every((it) => { try { return !!JSON.parse(it.raw).songmid } catch (e) { return false } }))
    check('allinone items qualitys', items.every((it) => Array.isArray(it.qualitys) && it.qualitys.length > 0), JSON.stringify(items.map((it) => it.qualitys)))
  } finally { s.close() }
}

async function testInspectErrors() {
  group('inspect error handling')
  const mock = makeMockTransport([])
  {
    const s = new HarnessSession({ script: 'throw new Error("boom")', kind: 'auto', transport: mock.transport, name: 'bad' })
    try {
      const r = await s.init({}, 5000)
      check('throw -> short error', !r.ok && typeof r.data.error === 'string' && r.data.error.length <= 160 && r.data.error.includes('boom'), JSON.stringify(r.data))
      check('error has no stack', !/\n\s+at /.test(String(r.data.error)))
    } finally { s.close() }
  }
  {
    const s = new HarnessSession({ script: 'lx.send(lx.EVENT_NAMES.inited, {status:false, message:"missing login token"});', kind: 'auto', transport: mock.transport, name: 'lx-false' })
    try {
      const r = await s.init({}, 5000)
      check('LX status:false -> error', !r.ok && r.data.error.includes('missing login token'), JSON.stringify(r.data))
    } finally { s.close() }
  }
  {
    const s = new HarnessSession({ script: 'function (', kind: 'auto', transport: mock.transport, name: 'syntax' })
    try {
      const r = await s.init({}, 5000)
      check('syntax error -> short error', !r.ok && typeof r.data.error === 'string' && r.data.error.length <= 160, JSON.stringify(r.data))
    } finally { s.close() }
  }
  {
    const s = new HarnessSession({ script: 'var x = 1;', kind: 'auto', transport: mock.transport, name: 'unknown' })
    try {
      const r = await s.init({}, 5000)
      check('unknown script -> error', !r.ok && r.data.error.length <= 160, JSON.stringify(r.data))
    } finally { s.close() }
  }
}

async function testLxTimeoutTimer() {
  group('LX init timer + missing inited')
  const mock = makeMockTransport([])
  const s = new HarnessSession({ script: '(function(){ lx.on(lx.EVENT_NAMES.request, function(){ return Promise.resolve("x"); }); })();', kind: 'lx', transport: mock.transport, name: 'lx-timeout' })
  try {
    const started = Date.now()
    const r = await s.init({}, 5000)
    const elapsed = Date.now() - started
    check('never inited -> JS timer error', !r.ok && /超时/.test(String(r.data.error)), JSON.stringify(r.data))
    check('init timeout around 3.8s', elapsed >= 3000 && elapsed < 4800, elapsed + 'ms')
  } finally { s.close() }
}

async function testLive() {
  group('live network smoke (best effort; requires internet)')
  const s = new HarnessSession({ script: '', kind: 'lx', transport: liveTransport, name: 'lx-live' })
  try {
    for (const platform of ['kw', 'kg', 'tx', 'wy', 'mg']) {
      const started = Date.now()
      try {
        const r = await s.eval('globalThis.__yinliLxSearch.search(' + JSON.stringify(platform) + ', "借口 周杰伦", 1, 5)')
        const item = r && r.list && r.list[0]
        check('live ' + platform + ' search', !!(item && item.name), `${(Date.now() - started)}ms n=${r && r.list && r.list.length} first=${item && item.name}`)
      } catch (e) {
        check('live ' + platform + ' search', false, String(e && e.message || e))
      }
    }
  } finally { s.close() }

  const mf = new HarnessSession({ script: mfGdScript, kind: 'mf', sourceName: 'GD音乐台', transport: liveTransport, name: 'mf-live' })
  try {
    const init = await mf.init({}, 5000)
    console.log('  INFO  live mf-gd init ok=' + !!(init.ok && init.data.kind === 'mf'))
    if (init.ok) {
      // The upstream GD API measured ~15s from this machine, while the plugin itself
      // sets a 10s axios timeout, so this live check is informational only.
      try {
        const search = await mf.entry('search', {
          query: { title: '借口', artist: '周杰伦', album: '', ms: 0, qqMid: '', keyword: '借口 周杰伦' },
          keyword: '借口 周杰伦', page: 1, limit: 10, timeoutMs: 8000,
        }, 13000)
        const items = (search.data && search.data.items) || []
        console.log('  INFO  live mf-gd search ok=' + search.ok + ' n=' + items.length + ' err=' + (search.data && search.data.error))
        if (items.length) {
          const resolve = await mf.entry('resolve', { raw: items[0].raw, qualityOrder: ['320k', '128k'] }, 13000)
          console.log('  INFO  live mf-gd resolve ok=' + resolve.ok + ' hasUrl=' + !!(resolve.data && resolve.data.url))
        }
      } catch (e) {
        console.log('  INFO  live mf-gd search skipped: ' + String(e && e.message || e))
      }
    }
  } finally { mf.close() }
}

// ---------------------------------------------------------------------------
// Runner
// ---------------------------------------------------------------------------

try {
  await testLibrarySurface()
  await testMusicFreeGd()
  await testMusicFreeSynthetic()
  await testMusicFreeTsExports()
  await testLxSearchDirect()
  await testLxCustom()
  await testLxAllInOne()
  await testInspectErrors()
  await testLxTimeoutTimer()
  if (live) await testLive()
} catch (e) {
  console.error('\nUNCAUGHT TEST HARNESS ERROR:', e && e.stack || e)
  results.push({ group: 'harness', name: 'uncaught', ok: false, detail: String(e) })
}

const passed = results.filter((r) => r.ok).length
const failed = results.filter((r) => !r.ok)
console.log('\n============================================')
console.log(`RESULT: ${passed} passed, ${failed.length} failed, ${results.length} total`)
if (failed.length) {
  for (const f of failed) console.log(`  FAIL [${f.group}] ${f.name}${f.detail === undefined ? '' : ' :: ' + String(f.detail).slice(0, 240)}`)
}
console.log('============================================')
process.exit(failed.length ? 1 : 0)
