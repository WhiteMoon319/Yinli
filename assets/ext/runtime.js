/*
 * Yinli extension runtime harness (QuickJS, assets/ext/runtime.js).
 *
 * Loaded once per source context after libs.js (and lxsearch.js for LX).
 * Implements:
 *   - CommonJS-ish plugin loading + require() over __yinliLibs
 *   - MusicFree (env, search, getMediaSource) and LX Music (globalThis.lx)
 *   - async HTTP via __yinli_http / __yinliHttpDone, timers via __yinli_timer
 *   - crypto via __yinli_crypto
 *   - the single entry point __yinli_entry(kind, reqId, payloadJson)
 *
 * Kotlin side: ExtRuntime.kt. Cross-language data is always JSON strings.
 */
(function () {
  'use strict'

  var G = globalThis
  var libs = G.__yinliLibs || null
  var BufferCtor = G.Buffer || (libs && libs.buffer && libs.buffer.Buffer) || null

  // ---------------------------------------------------------------------------
  // Logging / small utilities
  // ---------------------------------------------------------------------------

  function normalizeSpace(value, max) {
    var text = value === undefined || value === null ? '' : String(value)
    text = text.replace(/[\r\n\t]+/g, ' ').replace(/\s{2,}/g, ' ').trim()
    return max && text.length > max ? text.slice(0, max) : text
  }

  function errorText(error) {
    if (!error) return 'unknown error'
    if (typeof error === 'string') return normalizeSpace(error, 160)
    var name = error.name ? String(error.name) : 'Error'
    var message = error.message !== undefined ? String(error.message) : String(error)
    return normalizeSpace(name + ': ' + message, 180)
  }

  function shortError(error) {
    return normalizeSpace(errorText(error), 160)
  }

  function log(level, tag, message) {
    try {
      if (typeof G.__yinli_log === 'function') {
        G.__yinli_log(String(level || 'info'), String(tag || 'js'), normalizeSpace(message, 600))
      }
    } catch (e) { /* logging must never break a plugin */ }
  }

  function formatConsoleArg(value) {
    if (typeof value === 'string') return value
    if (value instanceof Error) return errorText(value)
    if (value === undefined) return 'undefined'
    if (value === null) return 'null'
    if (typeof value === 'number' || typeof value === 'boolean' || typeof value === 'bigint') return String(value)
    if (typeof value === 'function') return '[Function ' + (value.name || 'anonymous') + ']'
    try {
      var seen = []
      var json = JSON.stringify(value, function (key, val) {
        if (typeof val === 'object' && val !== null) {
          if (seen.indexOf(val) >= 0) return '[Circular]'
          seen.push(val)
        }
        return val
      })
      if (json && json.length > 500) json = json.slice(0, 500) + '…'
      return json === undefined ? String(value) : json
    } catch (e) {
      return '[object]'
    }
  }

  var consoleObject = {
    log: function () { log('info', 'js', Array.prototype.map.call(arguments, formatConsoleArg).join(' ')) },
    info: function () { log('info', 'js', Array.prototype.map.call(arguments, formatConsoleArg).join(' ')) },
    warn: function () { log('warn', 'js', Array.prototype.map.call(arguments, formatConsoleArg).join(' ')) },
    error: function () { log('error', 'js', Array.prototype.map.call(arguments, formatConsoleArg).join(' ')) },
    debug: function () { log('debug', 'js', Array.prototype.map.call(arguments, formatConsoleArg).join(' ')) },
    trace: function () { log('debug', 'js', Array.prototype.map.call(arguments, formatConsoleArg).join(' ')) },
    dir: function (value) { log('info', 'js', formatConsoleArg(value)) },
    assert: function (condition, message) { if (!condition) log('error', 'js', 'Assertion failed: ' + formatConsoleArg(message)) },
    time: function () {},
    timeEnd: function () {},
    group: function () {},
    groupEnd: function () {},
  }
  G.console = consoleObject

  // ---------------------------------------------------------------------------
  // Buffer / UTF-8 / TextEncoder / TextDecoder / base64
  // ---------------------------------------------------------------------------

  function requireBuffer() {
    if (!BufferCtor) throw new Error('Buffer 不可用（libs.js 未加载）')
    return BufferCtor
  }

  function toUint8Array(value) {
    var B = requireBuffer()
    if (B.isBuffer(value)) return value
    if (value instanceof Uint8Array) return value
    if (value instanceof ArrayBuffer) return new Uint8Array(value)
    if (ArrayBuffer.isView && ArrayBuffer.isView(value)) return new Uint8Array(value.buffer, value.byteOffset, value.byteLength)
    if (typeof value === 'string') return B.from(value, 'utf8')
    if (Array.isArray(value)) return new Uint8Array(value)
    throw new TypeError('expected string, Buffer, Uint8Array or ArrayBuffer')
  }

  function utf8Encode(value) {
    var str = String(value === undefined || value === null ? '' : value)
    var out = []
    for (var i = 0; i < str.length; i++) {
      var code = str.charCodeAt(i)
      if (code >= 0xd800 && code <= 0xdbff) {
        if (i + 1 < str.length) {
          var next = str.charCodeAt(i + 1)
          if (next >= 0xdc00 && next <= 0xdfff) {
            code = 0x10000 + ((code - 0xd800) << 10) + (next - 0xdc00)
            i++
          } else {
            code = 0xfffd
          }
        } else {
          code = 0xfffd
        }
      } else if (code >= 0xdc00 && code <= 0xdfff) {
        code = 0xfffd
      }
      if (code < 0x80) out.push(code)
      else if (code < 0x800) out.push(0xc0 | (code >> 6), 0x80 | (code & 0x3f))
      else if (code < 0x10000) out.push(0xe0 | (code >> 12), 0x80 | ((code >> 6) & 0x3f), 0x80 | (code & 0x3f))
      else out.push(0xf0 | (code >> 18), 0x80 | ((code >> 12) & 0x3f), 0x80 | ((code >> 6) & 0x3f), 0x80 | (code & 0x3f))
    }
    return new Uint8Array(out)
  }

  function utf8Decode(bytes) {
    var data = toUint8Array(bytes)
    var out = []
    var i = 0
    while (i < data.length) {
      var b = data[i]
      if (b < 0x80) { out.push(String.fromCharCode(b)); i++; continue }
      var need = 0
      var code = 0
      if ((b & 0xe0) === 0xc0) { need = 1; code = b & 0x1f }
      else if ((b & 0xf0) === 0xe0) { need = 2; code = b & 0x0f }
      else if ((b & 0xf8) === 0xf0) { need = 3; code = b & 0x07 }
      else { out.push('\ufffd'); i++; continue }
      if (i + need >= data.length) { out.push('\ufffd'); i++; continue }
      var valid = true
      for (var k = 1; k <= need; k++) {
        var c = data[i + k]
        if ((c & 0xc0) !== 0x80) { valid = false; break }
        code = (code << 6) | (c & 0x3f)
      }
      if (!valid) { out.push('\ufffd'); i++; continue }
      if (code > 0x10ffff || (code >= 0xd800 && code <= 0xdfff)) { out.push('\ufffd'); i += need + 1; continue }
      if (code < 0x10000) out.push(String.fromCharCode(code))
      else {
        code -= 0x10000
        out.push(String.fromCharCode(0xd800 + (code >> 10), 0xdc00 + (code & 0x3ff)))
      }
      i += need + 1
    }
    return out.join('')
  }

  if (typeof G.TextEncoder !== 'function') {
    G.TextEncoder = function TextEncoder() { this.encoding = 'utf-8' }
    G.TextEncoder.prototype.encode = function (input) { return utf8Encode(input) }
    G.TextEncoder.prototype.encodeInto = function (input, destination) {
      var bytes = utf8Encode(input)
      var count = Math.min(bytes.length, destination.length)
      destination.set(bytes.subarray(0, count))
      return { read: String(input).length, written: count }
    }
  }
  if (typeof G.TextDecoder !== 'function') {
    G.TextDecoder = function TextDecoder(label) {
      this.encoding = String(label || 'utf-8').toLowerCase()
      this.fatal = false
      this.ignoreBOM = false
    }
    G.TextDecoder.prototype.decode = function (input) {
      if (input === undefined || input === null) return ''
      return utf8Decode(input)
    }
  }

  function btoa(value) {
    var B = requireBuffer()
    var str = String(value)
    for (var i = 0; i < str.length; i++) {
      if (str.charCodeAt(i) > 0xff) throw new Error('btoa: character out of Latin1 range')
    }
    return B.from(str, 'latin1').toString('base64')
  }
  function atob(value) {
    var B = requireBuffer()
    return B.from(String(value).replace(/\s+/g, ''), 'base64').toString('latin1')
  }
  if (typeof G.btoa !== 'function') G.btoa = btoa
  if (typeof G.atob !== 'function') G.atob = atob

  // ---------------------------------------------------------------------------
  // Native bridges: HTTP, timers, crypto
  // ---------------------------------------------------------------------------

  var httpSeq = 1
  var httpPending = Object.create(null)

  G.__yinliRequestRaw = function (spec) {
    return new Promise(function (resolve) {
      var id = httpSeq++
      httpPending[id] = resolve
      try {
        if (typeof G.__yinli_http !== 'function') throw new Error('HTTP bridge unavailable')
        G.__yinli_http(id, JSON.stringify(spec || {}))
      } catch (e) {
        delete httpPending[id]
        resolve({ ok: false, error: 'bridge', status: 0, statusText: '', headers: {}, body: '', base64: false, url: spec && spec.url })
      }
    })
  }

  G.__yinliHttpDone = function (id, resultJson) {
    var key = String(id)
    var callback = httpPending[key]
    if (!callback) return
    delete httpPending[key]
    var result
    try { result = JSON.parse(resultJson || '{}') } catch (e) { result = { ok: false, error: 'invalid_response' } }
    try { callback(result) } catch (e) { log('error', 'http', shortError(e)) }
  }

  var timers = Object.create(null)
  var timerSeq = 1
  var timerCount = 0
  var MAX_TIMERS = 1024

  function timerDelay(value, interval) {
    var ms = Number(value)
    if (!isFinite(ms) || ms < 0) ms = 0
    if (ms > 120000) ms = 120000
    if (interval && ms < 10) ms = 10
    return Math.round(ms)
  }

  function scheduleTimer(id, delay) {
    try { G.__yinli_timer(id, delay) } catch (e) { log('error', 'timer', shortError(e)) }
  }

  G.__yinliTimerDone = function (id) {
    var key = String(id)
    var entry = timers[key]
    if (!entry) return
    if (entry.interval) {
      if (timers[key]) scheduleTimer(entry.id, entry.delay)
    } else {
      delete timers[key]
      timerCount--
    }
    try {
      if (typeof entry.fn === 'function') entry.fn.apply(G, entry.args || [])
    } catch (e) {
      log('error', 'timer', shortError(e))
    }
  }

  function makeTimeout(fn, delay, args, interval) {
    if (typeof fn !== 'function') throw new TypeError('callback must be a function')
    if (timerCount >= MAX_TIMERS) throw new Error('too many timers')
    var id = timerSeq++
    var ms = timerDelay(delay, interval)
    var entry = { id: id, fn: fn, args: args || [], delay: ms, interval: !!interval }
    timers[String(id)] = entry
    timerCount++
    scheduleTimer(id, ms)
    return id
  }

  function clearTimer(id) {
    if (id === undefined || id === null) return
    var key = String(id)
    if (timers[key]) {
      delete timers[key]
      timerCount--
    }
    try { G.__yinli_clearTimer(id) } catch (e) { /* ignore */ }
  }

  G.setTimeout = function (fn, delay) {
    return makeTimeout(fn, delay, Array.prototype.slice.call(arguments, 2), false)
  }
  G.setInterval = function (fn, delay) {
    return makeTimeout(fn, delay, Array.prototype.slice.call(arguments, 2), true)
  }
  G.clearTimeout = clearTimer
  G.clearInterval = clearTimer
  G.setImmediate = function (fn) {
    return makeTimeout(fn, 0, Array.prototype.slice.call(arguments, 1), false)
  }
  G.clearImmediate = clearTimer
  G.queueMicrotask = function (callback) {
    if (typeof callback !== 'function') throw new TypeError('callback must be a function')
    Promise.resolve().then(function () {
      try { callback() } catch (e) { log('error', 'microtask', shortError(e)) }
    })
  }

  G.__yinliCryptoNative = function (spec) {
    try {
      if (typeof G.__yinli_crypto !== 'function') return { ok: false, error: 'crypto bridge unavailable' }
      var raw = G.__yinli_crypto(JSON.stringify(spec || {}))
      var parsed = JSON.parse(raw)
      return parsed && typeof parsed === 'object' ? parsed : { ok: false, error: 'invalid crypto response' }
    } catch (e) {
      return { ok: false, error: shortError(e) }
    }
  }

  // ---------------------------------------------------------------------------
  // Globals that browser-ish libraries expect
  // ---------------------------------------------------------------------------

  if (!G.global) G.global = G
  if (!G.process) G.process = (libs && libs.process) || { env: {}, platform: 'android', version: '', versions: {}, nextTick: function (cb) { G.queueMicrotask(cb) } }
  if (!G.performance) G.performance = { now: function () { return Date.now() } }
  if (!G.self) G.self = G
  var urlModule = libs && libs.url
  if (typeof G.URL !== 'function' && urlModule && typeof urlModule.URL === 'function') G.URL = urlModule.URL
  if (typeof G.URLSearchParams !== 'function' && urlModule && typeof urlModule.URLSearchParams === 'function') G.URLSearchParams = urlModule.URLSearchParams

  // ---------------------------------------------------------------------------
  // CommonJS-ish require + plugin loading
  // ---------------------------------------------------------------------------

  var requireCache = Object.create(null)

  function requireModule(name) {
    var key = String(name)
    if (Object.prototype.hasOwnProperty.call(requireCache, key)) return requireCache[key]
    if (libs && Object.prototype.hasOwnProperty.call(libs, key)) {
      requireCache[key] = libs[key]
      return libs[key]
    }
    if (key.indexOf('node:') === 0) {
      var bare = key.slice(5)
      if (libs && Object.prototype.hasOwnProperty.call(libs, bare)) {
        requireCache[key] = libs[bare]
        return libs[bare]
      }
    }
    // A few harmless aliases seen in the wild.
    if (key === 'crypto-js') {
      if (libs && libs['crypto-js']) { requireCache[key] = libs['crypto-js']; return libs['crypto-js'] }
    }
    throw new Error("Cannot find module '" + key + "'")
  }
  G.require = requireModule
  G.__yinliRequire = requireModule

  function stripBom(text) {
    text = String(text === undefined || text === null ? '' : text)
    return text.charCodeAt(0) === 0xfeff ? text.slice(1) : text
  }

  function unwrapExports(exported) {
    if (exported && typeof exported === 'object') {
      if (exported.__esModule && exported.default !== undefined) return exported.default
      if (exported.default !== undefined && exported.default !== exported &&
          typeof exported.default === 'object') {
        var keys = Object.keys(exported)
        if (keys.length <= 2 && keys.every(function (k) { return k === 'default' || k === '__esModule' })) {
          return exported.default
        }
      }
    }
    return exported
  }

  function isValidMusicFreePlugin(value) {
    if (!value || (typeof value !== 'object' && typeof value !== 'function')) return false
    return typeof value.search === 'function' || typeof value.getMediaSource === 'function' || typeof value.platform === 'string'
  }

  var cjsGlobalMode = false

  function runMusicFreeScript(script) {
    var moduleObject = { exports: {}, id: 'plugin.js', filename: 'plugin.js', loaded: false, require: requireModule }
    var exportsObject = moduleObject.exports
    var factory = (0, eval)('(function(module, exports, require, __filename, __dirname){' + script + '\n})')
    factory.call(moduleObject.exports, moduleObject, exportsObject, requireModule, 'plugin.js', '/')
    moduleObject.loaded = true
    return unwrapExports(moduleObject.exports)
  }

  function runUnknownScript(script, lxHint) {
    if (lxHint) {
      ;(0, eval)(script)
      return { exported: undefined }
    }
    // Evaluate as CommonJS with module/exports as globals so both export styles work.
    var moduleObject = { exports: {}, id: 'plugin.js', filename: 'plugin.js', loaded: false, require: requireModule }
    G.module = moduleObject
    G.exports = moduleObject.exports
    G.__filename = 'plugin.js'
    G.__dirname = '/'
    cjsGlobalMode = true
    ;(0, eval)(script)
    return { exported: unwrapExports(moduleObject.exports) }
  }

  // ---------------------------------------------------------------------------
  // Plugin state / helpers
  // ---------------------------------------------------------------------------

  var plugin = {
    kind: null,              // 'mf' | 'lx'
    script: '',
    mfExports: null,
    lx: null,
    lxHandlers: Object.create(null),
    lxSources: null,
    lxPlatforms: [],
    lxPlatformInfo: Object.create(null),
    userVarValues: {},
  }

  var initedSent = false
  var initedData = null
  var initCtl = null

  function parseJsonValue(value, fallback) {
    if (value === undefined || value === null || value === '') return fallback
    if (typeof value !== 'string') return value
    try { return JSON.parse(value) } catch (e) { return fallback }
  }

  function parseDeclarations(value) {
    var parsed = parseJsonValue(value, [])
    return Array.isArray(parsed) ? parsed : []
  }

  function computeUserVarValues(declarations) {
    var values = {}
    if (!Array.isArray(declarations)) return values
    for (var i = 0; i < declarations.length && i < 64; i++) {
      var decl = declarations[i]
      if (!decl || typeof decl !== 'object') continue
      var key = decl.key !== undefined && decl.key !== null ? decl.key : decl.name
      if (key === undefined || key === null || key === '') continue
      var value = decl.default !== undefined ? decl.default : (decl.value !== undefined ? decl.value : '')
      values[String(key)] = value
    }
    return values
  }

  function setupEnv(declarations) {
    if (declarations && declarations.length) plugin.userVarValues = computeUserVarValues(declarations)
    G.env = {
      os: 'android',
      appVersion: 'Yinli',
      getUserVariables: function () { return Object.assign({}, plugin.userVarValues) },
    }
  }

  var LX_DEFAULT_UA = 'Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/69.0.3497.100 Safari/537.36'

  function parseLxHeader(script) {
    var head = String(script || '').slice(0, 12000)
    var block = /\/\*[\s\S]{0,8000}?\*\//.exec(head)
    var text = block ? block[0] : head
    function field(name) {
      var m = new RegExp('@' + name + '\\s+([^\\r\\n*]+)').exec(text)
      return m ? m[1].trim() : ''
    }
    return {
      name: field('name'), description: field('description'), version: field('version'),
      author: field('author'), homepage: field('homepage'),
    }
  }

  function clampText(value, max) {
    var text = value === undefined || value === null ? '' : String(value)
    text = text.trim()
    return text.length > max ? text.slice(0, max) : text
  }

  function uniqueList(list) {
    var seen = {}
    var out = []
    for (var i = 0; i < list.length; i++) {
      var item = list[i]
      if (typeof item !== 'string' || !item) continue
      if (seen[item]) continue
      seen[item] = true
      out.push(item)
    }
    return out
  }

  function buildLxMeta(sources, script, fallbackName) {
    var header = parseLxHeader(script)
    var platforms = []
    var qualities = []
    var actions = []
    var info = Object.create(null)
    var keys = Object.keys(sources || {})
    for (var i = 0; i < keys.length && platforms.length < 16; i++) {
      var platform = String(keys[i])
      if (platform === 'local') continue
      var source = sources[platform]
      if (!source || typeof source !== 'object') continue
      var qs = Array.isArray(source.qualitys) ? source.qualitys.filter(function (q) { return typeof q === 'string' && !!q }) : []
      var acts = Array.isArray(source.actions) ? source.actions.filter(function (a) { return typeof a === 'string' && !!a }) : []
      platforms.push(platform)
      info[platform] = {
        name: clampText(source.name, 80),
        type: clampText(source.type, 40),
        actions: acts.slice(0, 12),
        qualitys: uniqueList(qs).slice(0, 12),
      }
      for (var q = 0; q < qs.length; q++) qualities.push(qs[q])
      for (var a = 0; a < acts.length; a++) actions.push(acts[a])
    }
    if (platforms.length) {
      actions.push('musicUrl')
      actions.push('search')
    }
    var meta = {
      name: clampText(header.name || fallbackName || 'LX Music', 80),
      version: clampText(header.version, 40),
      author: clampText(header.author, 80),
      description: clampText(header.description, 400),
      homepage: clampText(header.homepage, 300),
      platforms: platforms,
      qualities: uniqueList(qualities).slice(0, 12),
      actions: uniqueList(actions).slice(0, 12),
      userVariables: '[]',
    }
    return { meta: meta, info: info, header: header }
  }

  function buildMfMeta(exp, fallbackName) {
    var platformName = clampText(exp && exp.platform !== undefined && exp.platform !== null ? exp.platform : (exp && exp.name) || fallbackName || 'MusicFree', 80)
    var actions = []
    if (exp && typeof exp.search === 'function') actions.push('search')
    if (exp && typeof exp.getMediaSource === 'function') actions.push('musicUrl')
    var declarations = exp && Array.isArray(exp.userVariables) ? exp.userVariables : []
    var userVariables = '[]'
    try {
      // Keep the declaration valid JSON: add entries only while they fit.
      var kept = []
      for (var di = 0; di < declarations.length && di < 64; di++) {
        var next = kept.concat([declarations[di]])
        if (JSON.stringify(next).length > 8192) break
        kept = next
      }
      userVariables = JSON.stringify(kept)
    } catch (e) { userVariables = '[]' }
    return {
      name: platformName,
      version: clampText(exp && exp.version, 40),
      author: clampText(exp && exp.author, 80),
      description: clampText(exp && exp.description, 400),
      homepage: clampText(exp && exp.homepage, 300),
      platforms: platformName ? [platformName] : [],
      qualities: [],
      actions: uniqueList(actions).slice(0, 12),
      userVariables: userVariables,
    }
  }

  // ---------------------------------------------------------------------------
  // LX global (globalThis.lx)
  // ---------------------------------------------------------------------------

  function lxInitedErrorMessage(data) {
    var raw = data && (data.message !== undefined ? data.message : (data.error !== undefined ? data.error : data.msg))
    if (raw !== undefined && raw !== null && String(raw).trim()) return clampText(raw, 150)
    return 'LX 初始化失败（status=false）'
  }

  function encodeFormLocal(form) {
    if (form === null || form === undefined) return ''
    if (typeof form === 'string') return form
    var parts = []
    var keys = Object.keys(form)
    for (var i = 0; i < keys.length; i++) {
      var key = keys[i]
      var value = form[key]
      if (value === undefined || value === null) continue
      if (Array.isArray(value)) {
        for (var j = 0; j < value.length; j++) parts.push(encodeURIComponent(key) + '=' + encodeURIComponent(String(value[j])))
      } else {
        parts.push(encodeURIComponent(key) + '=' + encodeURIComponent(String(value)))
      }
    }
    return parts.join('&')
  }

  function hasHeaderCaseInsensitive(headers, name) {
    var lower = name.toLowerCase()
    var keys = Object.keys(headers)
    for (var i = 0; i < keys.length; i++) if (keys[i].toLowerCase() === lower) return true
    return false
  }

  function setHeaderCaseInsensitive(headers, name, value) {
    if (hasHeaderCaseInsensitive(headers, name)) return
    headers[name] = value
  }

  function lxRequest(url, options, callback) {
    if (typeof options === 'function') { callback = options; options = {} }
    options = options || {}
    var cancelled = false
    var headers = Object.assign({}, options.headers || {})
    if (!hasHeaderCaseInsensitive(headers, 'User-Agent')) headers['User-Agent'] = LX_DEFAULT_UA
    var method = String(options.method || 'GET').toUpperCase()
    var spec = { url: String(url), method: method, headers: headers, redirect: options.redirect === true, timeoutMs: Number(options.timeout) > 0 ? Number(options.timeout) : 15000 }
    var body = options.body
    var form = options.form
    try {
      if (body !== undefined && body !== null) {
        if (BufferCtor && (BufferCtor.isBuffer(body) || body instanceof Uint8Array)) {
          spec.bodyB64 = requireBuffer().from(body).toString('base64')
        } else if (typeof body === 'string') {
          spec.body = body
        } else {
          spec.body = JSON.stringify(body)
          setHeaderCaseInsensitive(headers, 'Content-Type', 'application/json')
        }
      } else if (form !== undefined && form !== null) {
        spec.body = encodeFormLocal(form)
        setHeaderCaseInsensitive(headers, 'Content-Type', 'application/x-www-form-urlencoded')
      }
    } catch (e) {
      var buildError = e instanceof Error ? e : new Error(String(e))
      Promise.resolve().then(function () { if (typeof callback === 'function') callback(buildError, null, null) })
      return function () { cancelled = true }
    }
    var requestRaw = G.__yinliRequestRaw
    if (typeof requestRaw === 'function') {
      requestRaw(spec).then(function (res) {
        if (cancelled) return
        if (!res || res.ok !== true) {
          var kind = res && res.error ? String(res.error) : 'network'
          var message = kind === 'timeout' ? 'Response timeout' : (kind === 'cleartext' ? 'cleartext HTTP traffic is not permitted' : 'network error: ' + kind)
          var error = new Error(message)
          error.code = kind === 'timeout' ? 'ETIMEDOUT' : (kind === 'cleartext' ? 'ERR_CLEARTEXT_NOT_PERMITTED' : 'ENETWORK')
          if (typeof callback === 'function') {
            try { callback(error, null, null) } catch (e) { log('error', 'lx.request', shortError(e)) }
          }
          return
        }
        var raw = res.base64 ? requireBuffer().from(String(res.body || ''), 'base64').toString('utf8') : String(res.body || '')
        var parsedBody = raw
        if (raw) {
          try { parsedBody = JSON.parse(raw) } catch (e) { /* keep raw string */ }
        }
        var response = {
          statusCode: Number(res.status) || 0,
          statusMessage: String(res.statusText || ''),
          headers: res.headers || {},
          raw: raw,
          body: parsedBody,
          bytes: raw ? raw.length : 0,
        }
        if (typeof callback === 'function') {
          try { callback(null, response, raw) } catch (e) { log('error', 'lx.request', shortError(e)) }
        }
      }, function (err) {
        if (cancelled) return
        if (typeof callback === 'function') {
          try { callback(err instanceof Error ? err : new Error(String(err)), null, null) } catch (e) { log('error', 'lx.request', shortError(e)) }
        }
      })
    }
    return function cancel() { cancelled = true }
  }

  function lxUtilsCrypto() {
    var c = requireModule('crypto')
    return {
      md5: function (str) { return c.createHash('md5').update(str).digest('hex') },
      aesEncrypt: function (buffer, mode, key, iv) {
        var data = BufferCtor.isBuffer(buffer) ? buffer : requireBuffer().from(buffer)
        var cipher = c.createCipheriv(String(mode), key, iv)
        return BufferCtor.concat([cipher.update(data), cipher.final()])
      },
      aesDecrypt: function (buffer, mode, key, iv) {
        var data = BufferCtor.isBuffer(buffer) ? buffer : requireBuffer().from(buffer)
        var decipher = c.createDecipheriv(String(mode), key, iv)
        return BufferCtor.concat([decipher.update(data), decipher.final()])
      },
      rsaEncrypt: function (buffer, key) {
        var data = BufferCtor.isBuffer(buffer) ? buffer : requireBuffer().from(buffer)
        return c.publicEncrypt({ key: key, padding: c.constants.RSA_NO_PADDING }, data)
      },
      randomBytes: function (size) { return c.randomBytes(size) },
    }
  }

  function lxUtilsZlib() {
    var z = requireModule('zlib')
    return {
      inflate: function (buffer) {
        return Promise.resolve().then(function () { return BufferCtor.from(z.inflateSync(BufferCtor.from(buffer))) })
      },
      deflate: function (buffer) {
        return Promise.resolve().then(function () { return BufferCtor.from(z.deflateSync(BufferCtor.from(buffer))) })
      },
    }
  }

  function lxUtilsBuffer() {
    return {
      from: function (data, encoding) { return requireBuffer().from(data, encoding) },
      bufToString: function (buffer, format) {
        if (BufferCtor.isBuffer(buffer)) return buffer.toString(format || 'utf8')
        return requireBuffer().from(buffer).toString(format || 'utf8')
      },
    }
  }

  function setupLxGlobal(script) {
    var header = parseLxHeader(script)
    var currentScriptInfo = {
      name: header.name, description: header.description, version: header.version,
      author: header.author, homepage: header.homepage, rawScript: script,
    }
    plugin.lxHandlers = Object.create(null)
    var lx = {
    // Match the LX Music desktop custom-source API version. Sources such as
    // Flower send this value as a request header, and their backends may reject
    // a stale "1.0.0" API version.
    version: '2.0.0',
      env: 'desktop',
      currentScriptInfo: currentScriptInfo,
      EVENT_NAMES: { inited: 'inited', request: 'request', updateAlert: 'updateAlert' },
      on: function (eventName, handler) {
        var key = String(eventName)
        if (!plugin.lxHandlers[key]) plugin.lxHandlers[key] = []
        if (typeof handler === 'function') plugin.lxHandlers[key].push(handler)
        return lx
      },
      send: function (eventName, data) {
        var key = String(eventName)
        if (key === 'inited') {
          initedSent = true
          initedData = data && typeof data === 'object' ? data : {}
          Promise.resolve().then(flushLxInited)
          var handlers = plugin.lxHandlers[key] || []
          for (var i = 0; i < handlers.length; i++) {
            try { handlers[i].call(lx, initedData) } catch (e) { log('error', 'lx.inited', shortError(e)) }
          }
        } else {
          var list = plugin.lxHandlers[key] || []
          for (var j = 0; j < list.length; j++) {
            try { list[j].call(lx, data) } catch (e) { log('error', 'lx.event', shortError(e)) }
          }
        }
      },
      request: lxRequest,
      utils: {
        buffer: lxUtilsBuffer(),
        crypto: lxUtilsCrypto(),
        zlib: lxUtilsZlib(),
      },
    }
    plugin.lx = lx
    G.lx = lx
  }

  // ---------------------------------------------------------------------------
  // Duration / artist / id helpers
  // ---------------------------------------------------------------------------

  function parseIntervalMs(value) {
    if (typeof value === 'number') {
      if (!isFinite(value) || value <= 0) return 0
      return Math.round(value * 1000)
    }
    if (typeof value === 'string') {
      var text = value.trim()
      if (!text || text === '--/--') return 0
      var m = /^(\d{1,3}):(\d{1,2})(?:\.(\d+))?$/.exec(text)
      if (m) {
        var seconds = parseInt(m[1], 10) * 60 + parseInt(m[2], 10)
        var frac = m[3] ? Math.round(parseFloat('0.' + m[3]) * 1000) : 0
        return seconds * 1000 + frac
      }
      if (/^\d+(\.\d+)?$/.test(text)) return Math.round(parseFloat(text) * 1000)
      return 0
    }
    return 0
  }

  function durationMsFromItem(item) {
    if (!item || typeof item !== 'object') return 0
    var ms = 0
    if (item.interval !== undefined && item.interval !== null && item.interval !== '') ms = parseIntervalMs(item.interval)
    if (!ms && item._interval !== undefined && item._interval !== null && item._interval !== '') {
      var raw = Number(item._interval)
      if (isFinite(raw) && raw > 0) ms = Math.round(raw * 1000)
    }
    if (!ms && item.duration !== undefined && item.duration !== null && item.duration !== '') {
      var duration = Number(item.duration)
      if (isFinite(duration) && duration > 0) ms = duration <= 36000 ? Math.round(duration * 1000) : Math.round(duration)
    }
    return ms > 0 ? ms : 0
  }

  var ARTIST_SPLIT = /[\/、,，;&；|]+/

  function splitArtists(value) {
    var parts = []
    if (Array.isArray(value)) {
      for (var i = 0; i < value.length; i++) {
        var item = value[i]
        if (item === undefined || item === null) continue
        parts = parts.concat(String(item).split(ARTIST_SPLIT))
      }
    } else if (value !== undefined && value !== null) {
      parts = String(value).split(ARTIST_SPLIT)
    }
    var out = []
    for (var j = 0; j < parts.length; j++) {
      var name = normalizeSpace(parts[j], 120)
      if (name) out.push(name)
    }
    return out.slice(0, 20)
  }

  function fnv1a(text) {
    var hash = 0x811c9dc5
    for (var i = 0; i < text.length; i++) {
      hash ^= text.charCodeAt(i)
      hash = Math.imul ? Math.imul(hash, 0x01000193) : (hash * 0x01000193) | 0
    }
    return (hash >>> 0).toString(16)
  }

  function stableCandidateKey(title, artists) {
    return 'mf:' + fnv1a(String(title) + '\u0001' + (artists || []).join('/'))
  }

  var FORBIDDEN_REQUEST_HEADERS = {
    host: true, 'content-length': true, connection: true, upgrade: true,
    'proxy-connection': true, 'proxy-authorization': true, 'transfer-encoding': true,
    'keep-alive': true, te: true, trailer: true,
  }

  function sanitizeHeaders(headers, extraUserAgent) {
    var out = {}
    if (headers && typeof headers === 'object') {
      var keys = Object.keys(headers)
      var count = 0
      var total = 0
      for (var i = 0; i < keys.length && count < 16; i++) {
        var name = String(keys[i]).trim()
        if (!name || name.length > 64) continue
        var lower = name.toLowerCase()
        if (FORBIDDEN_REQUEST_HEADERS[lower] || /^proxy-/.test(lower)) continue
        var value = headers[keys[i]]
        if (value === undefined || value === null) continue
        if (Array.isArray(value)) value = value.join(', ')
        if (typeof value === 'object') continue
        value = String(value)
        if (value.length > 1024) continue
        if (total + name.length + value.length > 8192) break
        out[name] = value
        total += name.length + value.length
        count++
      }
    }
    if (extraUserAgent) {
      var hasUA = Object.keys(out).some(function (key) { return key.toLowerCase() === 'user-agent' })
      if (!hasUA) out['User-Agent'] = clampText(extraUserAgent, 512)
    }
    return out
  }

  function isHttpUrl(value) {
    if (typeof value !== 'string') return false
    var text = value.trim()
    if (!/^https?:\/\//i.test(text)) return false
    if (text.length > 4096) return false
    try {
      var parsed = new G.URL(text)
      return (parsed.protocol === 'http:' || parsed.protocol === 'https:') && !!parsed.hostname
    } catch (e) {
      return false
    }
  }

  function pickMediaSource(result) {
    if (typeof result === 'string') return { url: result.trim(), headers: {}, userAgent: '' }
    if (!result || typeof result !== 'object') return null
    var url = result.url
    var headers = result.headers
    var userAgent = result.userAgent !== undefined ? result.userAgent : result.useragent
    if ((url === undefined || url === null || url === '') && result.data && typeof result.data === 'object') {
      url = result.data.url
      if (headers === undefined) headers = result.data.headers
      if (!userAgent) userAgent = result.data.userAgent !== undefined ? result.data.userAgent : result.data.useragent
    }
    if (url === undefined || url === null) return null
    return { url: String(url).trim(), headers: sanitizeHeaders(headers, userAgent ? String(userAgent) : '') }
  }

  // ---------------------------------------------------------------------------
  // Initialization / inspection
  // ---------------------------------------------------------------------------

  function finishInit(ctl, ok, payload) {
    if (!ctl || ctl.settled) return
    ctl.settled = true
    if (ctl.timer !== null) {
      try { G.clearTimeout(ctl.timer) } catch (e) { /* ignore */ }
      ctl.timer = null
    }
    try { ctl.done(ok, payload || {}) } catch (e) { log('error', 'init', shortError(e)) }
  }

  function finishInitError(ctl, message) {
    finishInit(ctl, false, { error: clampText(message, 150) })
  }

  function armInitTimer(ctl, message) {
    if (ctl.timer !== null) return
    ctl.timer = G.setTimeout(function () {
      ctl.timer = null
      if (ctl.settled) return
      finishInitError(ctl, message || '初始化超时（未收到 LX inited）')
    }, 7000)
  }

  function flushLxInited() {
    var ctl = initCtl
    if (!ctl || ctl.settled) return
    if (ctl.requested === 'mf') return
    if (!initedData) { finishInitError(ctl, 'LX 初始化未返回 sources'); return }
    if (initedData.status === false) { finishInitError(ctl, lxInitedErrorMessage(initedData)); return }
    var sources = initedData.sources
    if (!sources || typeof sources !== 'object') { finishInitError(ctl, 'LX 初始化未声明 sources'); return }
    var built = buildLxMeta(sources, ctl.script, ctl.fallbackName)
    if (!built.meta.platforms.length) { finishInitError(ctl, 'LX 未声明可用平台'); return }
    plugin.kind = 'lx'
    plugin.lxSources = sources
    plugin.lxPlatformInfo = built.info
    plugin.lxPlatforms = built.meta.platforms
    finishInit(ctl, true, { ok: true, kind: 'lx', meta: built.meta, platforms: built.info })
  }

  function initMusicFree(exp, ctl, declarations) {
    plugin.kind = 'mf'
    plugin.mfExports = exp
    if ((!declarations || !declarations.length) && Array.isArray(exp.userVariables)) {
      plugin.userVarValues = computeUserVarValues(exp.userVariables)
    }
    var meta = buildMfMeta(exp, ctl.fallbackName)
    return meta
  }

  function handleInit(payload, done) {
    var requested = payload.kind === 'lx' ? 'lx' : (payload.kind === 'mf' ? 'mf' : 'auto')
    var script = stripBom(G.__yinliSource || payload.script || '')
    plugin.script = script
    var ctl = {
      requested: requested, script: script, fallbackName: clampText(payload.sourceName, 80),
      settled: false, timer: null, done: done,
    }
    initCtl = ctl
    var declarations = parseDeclarations(payload.userVariables)
    var lxHint = /globalThis\.lx|\blx\b|EVENT_NAMES|currentScriptInfo/.test(script)

    if (requested !== 'lx') setupEnv(declarations)
    if (requested !== 'mf') setupLxGlobal(script)

    if (requested === 'mf') {
      var exported
      try { exported = runMusicFreeScript(script) } catch (e) {
        finishInitError(ctl, '脚本执行失败: ' + shortError(e))
        return
      }
      if (!isValidMusicFreePlugin(exported)) {
        finishInitError(ctl, '插件未导出可用的 MusicFree 对象（module.exports）')
        return
      }
      var mfMeta = initMusicFree(exported, ctl, declarations)
      finishInit(ctl, true, { ok: true, kind: 'mf', meta: mfMeta })
      return
    }

    if (requested === 'lx') {
      try { (0, eval)(script) } catch (e) {
        finishInitError(ctl, '脚本执行失败: ' + shortError(e))
        return
      }
      armInitTimer(ctl, 'LX 初始化超时（未收到 inited）')
      return
    }

    // auto-detect: LX features win when an inited event arrives.
    var result
    try { result = runUnknownScript(script, lxHint) } catch (e) {
      finishInitError(ctl, '脚本执行失败: ' + shortError(e))
      return
    }
    if (initedSent) {
      armInitTimer(ctl, 'LX 初始化超时（未收到 inited）')
      return
    }
    if (result && isValidMusicFreePlugin(result.exported)) {
      var autoMeta = initMusicFree(result.exported, ctl, declarations)
      finishInit(ctl, true, { ok: true, kind: 'mf', meta: autoMeta })
      return
    }
    if (lxHint) {
      armInitTimer(ctl, 'LX 初始化超时（未收到 inited）')
      return
    }
    finishInitError(ctl, '无法识别音源类型（未找到 MusicFree 导出，也没有 LX inited）')
  }

  // ---------------------------------------------------------------------------
  // MusicFree search / resolve
  // ---------------------------------------------------------------------------

  function mfSearch(payload) {
    return Promise.resolve().then(function () {
      var exp = plugin.mfExports
      if (!exp || typeof exp.search !== 'function') return { items: [], end: true, error: '该插件不支持搜索' }
      var query = payload.query && typeof payload.query === 'object' ? payload.query : {}
      var keyword = normalizeSpace(payload.keyword !== undefined ? payload.keyword : (query.keyword || ((query.title || '') + ' ' + (query.artist || ''))), 300)
      if (!keyword) return { items: [], end: true, error: '搜索关键词为空' }
      var page = Math.max(1, Math.trunc(Number(payload.page) || 1))
      var limit = Math.max(1, Math.min(100, Math.trunc(Number(payload.limit) || 20)))
      return Promise.resolve().then(function () {
        return exp.search.call(exp, keyword, page, 'music')
      }).then(function (rawResult) {
        var data = []
        var end = true
        if (Array.isArray(rawResult)) {
          data = rawResult
          end = data.length < limit
        } else if (rawResult && typeof rawResult === 'object') {
          data = Array.isArray(rawResult.data) ? rawResult.data : []
          end = rawResult.isEnd !== undefined && rawResult.isEnd !== null ? !!rawResult.isEnd : data.length < limit
        }
        var seen = Object.create(null)
        var items = []
        for (var i = 0; i < data.length && items.length < 200; i++) {
          var item = data[i]
          if (!item || typeof item !== 'object') continue
          var title = normalizeSpace(item.title !== undefined && item.title !== null ? item.title : item.name, 300)
          if (!title) continue
          var artists = splitArtists(item.artists !== undefined ? item.artists : item.artist)
          var album = item.album
          if (album && typeof album === 'object') album = album.name !== undefined ? album.name : ''
          album = normalizeSpace(album, 300)
          var id = item.id !== undefined && item.id !== null && String(item.id) !== '' ? String(item.id) : ''
          var key = id || stableCandidateKey(title, artists)
          if (seen[key]) continue
          seen[key] = true
          var qualitys = []
          if (item.qualities && typeof item.qualities === 'object') {
            if (Array.isArray(item.qualities)) qualitys = item.qualities.filter(function (q) { return typeof q === 'string' && !!q })
            else qualitys = Object.keys(item.qualities)
          }
          var raw
          try { raw = JSON.stringify(item) } catch (e) { continue }
          if (!raw) raw = '{}'
          if (raw.length > 262144) continue
          items.push({
            key: key, title: title, artists: artists, album: album, ms: durationMsFromItem(item),
            platform: clampText(exp.platform || exp.name || 'musicfree', 60), raw: raw,
            qualitys: uniqueList(qualitys).slice(0, 12),
          })
        }
        return { items: items, end: !!end }
      })
    })
  }

  function mfResolve(payload) {
    return Promise.resolve().then(function () {
      var exp = plugin.mfExports
      if (!exp || typeof exp.getMediaSource !== 'function') return { error: '该插件不支持取址' }
      var song = parseJsonValue(payload.raw, null)
      if (!song || typeof song !== 'object') return { error: '候选数据无效' }
      var order = Array.isArray(payload.qualityOrder) ? payload.qualityOrder.slice(0, 4) : []
      if (!order.length) order = ['320k', '128k']
      var lastError = ''
      var index = 0
      function attempt() {
        if (index >= order.length) return Promise.resolve({ error: lastError || '未获取到可用播放链接' })
        var quality = String(order[index++])
        if (!quality) return attempt()
        return Promise.resolve().then(function () {
          return exp.getMediaSource.call(exp, song, quality)
        }).then(function (result) {
          var picked = pickMediaSource(result)
          if (picked && isHttpUrl(picked.url)) {
            return { url: picked.url, headers: picked.headers, quality: quality }
          }
          return attempt()
        }, function (error) {
          lastError = shortError(error)
          return attempt()
        })
      }
      return attempt()
    })
  }

  // ---------------------------------------------------------------------------
  // LX search / resolve
  // ---------------------------------------------------------------------------

  function withTimeout(promise, ms, label) {
    return new Promise(function (resolve, reject) {
      var settled = false
      var timer = G.setTimeout(function () {
        if (settled) return
        settled = true
        reject(new Error((label || 'platform') + ' timeout'))
      }, ms)
      Promise.resolve(promise).then(function (value) {
        if (settled) return
        settled = true
        G.clearTimeout(timer)
        resolve(value)
      }, function (error) {
        if (settled) return
        settled = true
        G.clearTimeout(timer)
        reject(error)
      })
    })
  }

  function lxPlatformRank(platform) {
    var order = ['tx', 'wy', 'kw', 'kg', 'mg']
    var i = order.indexOf(platform)
    return i < 0 ? 100 : i
  }

  function lxSearch(payload) {
    return Promise.resolve().then(function () {
      var keyword = normalizeSpace(payload.keyword !== undefined ? payload.keyword : (payload.query && payload.query.keyword), 300)
      if (!keyword) return { items: [], end: true, error: '搜索关键词为空' }
      var page = Math.max(1, Math.trunc(Number(payload.page) || 1))
      var limit = Math.max(1, Math.min(30, Math.trunc(Number(payload.limit) || 20)))
      var declared = plugin.lxPlatforms || []
      var requested = Array.isArray(payload.platforms) ? payload.platforms.filter(function (p) { return declared.indexOf(p) >= 0 && p !== 'local' }) : declared.filter(function (p) { return p !== 'local' })
      var wanted = uniqueList(requested)
      wanted.sort(function (a, b) { return lxPlatformRank(a) - lxPlatformRank(b) })
      if (!wanted.length) return { items: [], end: true, error: '未声明可搜索平台' }
      var lxSearchApi = G.__yinliLxSearch
      if (!lxSearchApi || typeof lxSearchApi.search !== 'function') return { items: [], end: true, error: 'LX 搜索组件不可用' }
      // Some LX sources advertise extra platforms (for example qs). Our
      // built-in catalogue search only covers these five; never let an
      // unsupported platform reject and consume the shared timeout budget.
      var searchable = Array.isArray(lxSearchApi.platforms) && lxSearchApi.platforms.length
        ? lxSearchApi.platforms : ['kw', 'kg', 'tx', 'wy', 'mg']
      wanted = wanted.filter(function (p) { return searchable.indexOf(p) >= 0 })
      if (!wanted.length) return { items: [], end: true, error: '未声明可搜索平台' }
      var timeoutMs = Number(payload.timeoutMs) > 0 ? Number(payload.timeoutMs) : 6000
      // Leave headroom for the Kotlin adapter deadline. Platforms run in
      // parallel; once one returns candidates we wait only a short grace window
      // for the others, so one slow/dead catalogue cannot hold back the rest.
      var budget = Math.max(700, Math.min(8000, timeoutMs - 350))
      var platformBudget = Math.min(budget, 4000)
      var graceMs = Math.min(600, budget)
      return new Promise(function (resolveSearch) {
        var settled = new Array(wanted.length)
        var settledCount = 0
        var finished = false
        var graceTimer = null
        function finish() {
          if (finished) return
          finished = true
          if (graceTimer !== null) {
            try { G.clearTimeout(graceTimer) } catch (e) { /* ignore */ }
            graceTimer = null
          }
          var seen = Object.create(null)
          var items = []
          var end = true
          var okCount = 0
          var firstError = ''
          for (var si = 0; si < settled.length; si++) {
            var entry = settled[si]
            if (!entry) continue
            var platform = entry.platform
            if (!entry.ok) {
              if (!firstError) firstError = platform + ' ' + shortError(entry.error)
              continue
            }
            okCount++
            var result = entry.result
            var list = result && Array.isArray(result.list) ? result.list : []
            var allPage = Number(result && result.allPage) || 1
            if (list.length >= limit || allPage > page) end = false
            for (var i = 0; i < list.length && items.length < 150; i++) {
              var info = list[i]
              if (!info || typeof info !== 'object') continue
              var title = normalizeSpace(info.name !== undefined && info.name !== null ? info.name : info.title, 300)
              if (!title) continue
              var uniqueId = info.songmid !== undefined && info.songmid !== null && String(info.songmid) !== '' ? info.songmid
                : (info.hash !== undefined && info.hash !== null && String(info.hash) !== '' ? info.hash
                  : (info.rid !== undefined && info.rid !== null && String(info.rid) !== '' ? info.rid
                    : (info.songId !== undefined && info.songId !== null && String(info.songId) !== '' ? info.songId
                      : (info.copyrightId !== undefined && info.copyrightId !== null && String(info.copyrightId) !== '' ? info.copyrightId
                        : (info.id !== undefined && info.id !== null && String(info.id) !== '' ? info.id : '')))))
              var key = platform + ':' + (String(uniqueId) !== '' ? String(uniqueId) : fnv1a(title + '\u0001' + String(info.singer || '')))
              if (seen[key]) continue
              seen[key] = true
              var raw
              try { raw = JSON.stringify(info) } catch (e) { continue }
              if (!raw || raw.length > 262144) continue
              var qualitys = []
              if (info._types && typeof info._types === 'object') qualitys = Object.keys(info._types)
              else if (Array.isArray(info.types)) {
                for (var t = 0; t < info.types.length; t++) {
                  if (info.types[t] && info.types[t].type) qualitys.push(info.types[t].type)
                }
              }
              if (!qualitys.length) {
                var platformInfo = plugin.lxPlatformInfo[platform]
                if (platformInfo && Array.isArray(platformInfo.qualitys)) qualitys = platformInfo.qualitys.slice()
              }
              items.push({
                key: key, title: title, artists: splitArtists(info.singer !== undefined ? info.singer : info.artist),
                album: normalizeSpace(info.albumName, 300), ms: durationMsFromItem(info),
                platform: platform, raw: raw, qualitys: uniqueList(qualitys).slice(0, 12),
              })
            }
          }
          resolveSearch({
            items: items, end: okCount === 0 ? true : end,
            error: okCount === 0 ? clampText('搜索失败: ' + (firstError || '全部平台失败'), 150) : '',
          })
        }
        function platformDone() {
          if (finished) return
          settledCount++
          if (settledCount >= wanted.length) { finish(); return }
          for (var k = 0; k < settled.length; k++) {
            var done = settled[k]
            if (done && done.ok && done.result && Array.isArray(done.result.list) && done.result.list.length > 0) {
              if (graceTimer === null) graceTimer = G.setTimeout(finish, graceMs)
              return
            }
          }
        }
        for (var pi = 0; pi < wanted.length; pi++) {
          (function (platform, index) {
            var task = Promise.resolve().then(function () { return lxSearchApi.search(platform, keyword, page, limit) })
            withTimeout(task, platformBudget, platform).then(function (result) {
              if (finished) return
              settled[index] = { platform: platform, ok: true, result: result }
              platformDone()
            }, function (error) {
              if (finished) return
              settled[index] = { platform: platform, ok: false, error: error }
              platformDone()
            })
          })(wanted[pi], pi)
        }
      })
    })
  }

  function lxResolve(payload) {
    return Promise.resolve().then(function () {
      var platform = String(payload.platform || '')
      if (!platform || platform === 'local' || !plugin.lxSources || !plugin.lxSources[platform]) {
        return { error: '平台未声明' }
      }
      var order = Array.isArray(payload.qualityOrder) ? payload.qualityOrder : []
      if (!order.length) return { error: '无可用音质' }
      var musicInfo = parseJsonValue(payload.raw, null)
      if (!musicInfo || typeof musicInfo !== 'object') return { error: '候选数据无效' }
      var handlers = (plugin.lx && plugin.lxHandlers && plugin.lxHandlers[plugin.lx.EVENT_NAMES.request]) || []
      if (!handlers.length) return { error: '音源未注册取址处理器' }
      var lastError = ''
      var qIndex = 0
      function attemptQuality() {
        if (qIndex >= order.length) return Promise.resolve({ error: lastError || '未获取到可用播放链接' })
        var type = String(order[qIndex++])
        if (!type) return attemptQuality()
        var event = { source: platform, action: 'musicUrl', info: { type: type, musicInfo: musicInfo } }
        var hIndex = 0
        function attemptHandler() {
          if (hIndex >= handlers.length) return attemptQuality()
          var handler = handlers[hIndex++]
          return Promise.resolve().then(function () {
            return handler.call(plugin.lx, event)
          }).then(function (result) {
            var picked = pickMediaSource(result)
          if (picked && isHttpUrl(picked.url)) return { url: picked.url, headers: picked.headers || {}, quality: type }
            return attemptHandler()
          }, function (error) {
            lastError = shortError(error)
            return attemptHandler()
          })
        }
        return attemptHandler()
      }
      return attemptQuality()
    })
  }

  // ---------------------------------------------------------------------------
  // Entry point
  // ---------------------------------------------------------------------------

  function finishCall(reqId, ok, payload) {
    var json = '{}'
    try { json = JSON.stringify(payload || {}) } catch (e) { json = '{"error":"payload serialization failed"}' }
    try {
      if (typeof G.__yinli_complete !== 'function') return
      G.__yinli_complete(reqId, ok ? 1 : 0, json)
    } catch (e) {
      log('error', 'complete', shortError(e))
    }
  }

  function handleSearch(payload, done) {
    var task
    if (plugin.kind === 'lx') task = lxSearch(payload)
    else if (plugin.kind === 'mf') task = mfSearch(payload)
    else task = Promise.reject(new Error('音源未初始化'))
    task.then(function (result) { done(true, result || { items: [], end: true }) },
      function (error) { done(false, { error: shortError(error), items: [], end: true }) })
  }

  function handleResolve(payload, done) {
    var task
    if (plugin.kind === 'lx') task = lxResolve(payload)
    else if (plugin.kind === 'mf') task = mfResolve(payload)
    else task = Promise.reject(new Error('音源未初始化'))
    task.then(function (result) { done(true, result || { error: '未获取到可用播放链接' }) },
      function (error) { done(false, { error: shortError(error) }) })
  }

  var handlers = {
    init: handleInit,
    search: handleSearch,
    resolve: handleResolve,
  }

  G.__yinli_entry = function (kind, reqId, payloadJson) {
    var payload = {}
    if (payloadJson) {
      try { payload = JSON.parse(payloadJson) } catch (e) { payload = {} }
    }
    var handler = handlers[String(kind)]
    if (typeof handler !== 'function') {
      finishCall(reqId, false, { error: 'unknown entry: ' + String(kind) })
      return
    }
    var settled = false
    function done(ok, data) {
      if (settled) return
      settled = true
      finishCall(reqId, ok, data)
    }
    try {
      handler(payload, done)
    } catch (e) {
      done(false, { error: shortError(e) })
    }
  }

  log('debug', 'runtime', 'harness ready (kind-dispatch)')
})()

//# sourceURL=yinli-runtime.js
