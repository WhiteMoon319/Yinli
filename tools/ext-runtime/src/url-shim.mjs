// Minimal WHATWG-compatible URL / URLSearchParams for the QuickJS harness.
// The host (Android QuickJS or Node in tests) may already provide them; runtime.js
// prefers the built-ins when present, but `require('url')` always uses these.

const SPECIAL_PORTS = { http: '80', https: '443', ws: '80', wss: '443', ftp: '21', file: '' }

function percentDecode(input) {
  try {
    return decodeURIComponent(input)
  } catch (e) {
    // WHATWG's decoder is forgiving: decode valid sequences and keep invalid ones.
    return input.replace(/(%[0-9a-fA-F]{2})+/g, (seq) => {
      try { return decodeURIComponent(seq) } catch (_) { return seq }
    })
  }
}

function encodeComponent(input) {
  return encodeURIComponent(String(input))
    .replace(/[!'()~]/g, (c) => '%' + c.charCodeAt(0).toString(16).toUpperCase())
    .replace(/%20/g, '+')
}

export class URLSearchParams {
  constructor(init) {
    this._list = []
    if (init === undefined || init === null) return
    if (init instanceof URLSearchParams) {
      this._list = init._list.map((p) => [p[0], p[1]])
      return
    }
    if (typeof init === 'string') {
      this._parse(init)
      return
    }
    if (Array.isArray(init) || (typeof init === 'object' && typeof init[Symbol.iterator] === 'function')) {
      for (const pair of init) {
        if (!pair || pair.length < 2 || pair[0] === undefined) continue
        this._list.push([String(pair[0]), String(pair[1])])
      }
      return
    }
    if (typeof init === 'object') {
      for (const key of Object.keys(init)) {
        const value = init[key]
        if (value === undefined) continue
        if (Array.isArray(value)) {
          for (const item of value) this._list.push([String(key), String(item)])
        } else {
          this._list.push([String(key), String(value)])
        }
      }
      return
    }
    this._parse(String(init))
  }

  _parse(text) {
    const raw = text.startsWith('?') ? text.slice(1) : text
    if (!raw) return
    for (const part of raw.split('&')) {
      if (part === '') continue
      const eq = part.indexOf('=')
      const name = eq < 0 ? part : part.slice(0, eq)
      const value = eq < 0 ? '' : part.slice(eq + 1)
      this._list.push([percentDecode(name.replace(/\+/g, ' ')), percentDecode(value.replace(/\+/g, ' '))])
    }
  }

  get size() { return this._list.length }
  append(name, value) { this._list.push([String(name), String(value)]) }
  delete(name, value) {
    const n = String(name)
    if (value === undefined) {
      this._list = this._list.filter((p) => p[0] !== n)
    } else {
      const v = String(value)
      this._list = this._list.filter((p) => !(p[0] === n && p[1] === v))
    }
  }
  get(name) {
    const n = String(name)
    for (const p of this._list) if (p[0] === n) return p[1]
    return null
  }
  getAll(name) {
    const n = String(name)
    const out = []
    for (const p of this._list) if (p[0] === n) out.push(p[1])
    return out
  }
  has(name, value) {
    const n = String(name)
    if (value === undefined) return this._list.some((p) => p[0] === n)
    const v = String(value)
    return this._list.some((p) => p[0] === n && p[1] === v)
  }
  set(name, value) {
    const n = String(name)
    const v = String(value)
    let index = -1
    const next = []
    for (const p of this._list) {
      if (p[0] !== n) { next.push(p); continue }
      if (index < 0) { index = next.length; next.push([n, v]) }
    }
    if (index < 0) next.push([n, v])
    this._list = next
  }
  sort() {
    this._list.sort((a, b) => (a[0] < b[0] ? -1 : a[0] > b[0] ? 1 : 0))
  }
  forEach(callback, thisArg) {
    for (let i = 0; i < this._list.length; i++) {
      callback.call(thisArg, this._list[i][1], this._list[i][0], this)
    }
  }
  keys() { return this._list.map((p) => p[0])[Symbol.iterator]() }
  values() { return this._list.map((p) => p[1])[Symbol.iterator]() }
  entries() { return this._list.map((p) => [p[0], p[1]])[Symbol.iterator]() }
  [Symbol.iterator]() { return this.entries() }
  toString() {
    return this._list.map((p) => encodeComponent(p[0]) + '=' + encodeComponent(p[1])).join('&')
  }
}

function stripHash(input) {
  const i = input.indexOf('#')
  return i < 0 ? { body: input, hash: '' } : { body: input.slice(0, i), hash: input.slice(i) }
}

function normalizePath(path) {
  if (!path) return '/'
  let input = path.replace(/\\/g, '/')
  let leading = input.startsWith('/')
  let trailing = input.endsWith('/')
  const parts = input.split('/')
  const out = []
  for (const part of parts) {
    if (part === '' || part === '.') continue
    if (part === '..') {
      if (out.length) out.pop()
      continue
    }
    out.push(part)
  }
  let result = (leading ? '/' : '') + out.join('/')
  if (trailing && result && !result.endsWith('/')) result += '/'
  if (!result) result = '/'
  return result
}

function parseAuthority(authority, protocol) {
  let userinfo = ''
  let hostport = authority
  const at = authority.lastIndexOf('@')
  if (at >= 0) {
    userinfo = authority.slice(0, at)
    hostport = authority.slice(at + 1)
  }
  let username = ''
  let password = ''
  if (userinfo) {
    const colon = userinfo.indexOf(':')
    username = colon < 0 ? userinfo : userinfo.slice(0, colon)
    password = colon < 0 ? '' : userinfo.slice(colon + 1)
  }
  let hostname = ''
  let port = ''
  if (hostport.startsWith('[')) {
    const end = hostport.indexOf(']')
    if (end < 0) throw new TypeError('Invalid URL')
    hostname = hostport.slice(0, end + 1)
    const rest = hostport.slice(end + 1)
    if (rest.startsWith(':')) port = rest.slice(1)
  } else {
    const colon = hostport.lastIndexOf(':')
    if (colon >= 0) {
      hostname = hostport.slice(0, colon)
      port = hostport.slice(colon + 1)
    } else {
      hostname = hostport
    }
  }
  hostname = percentDecode(hostname).toLowerCase()
  if (!hostname) throw new TypeError('Invalid URL')
  let portNumber = ''
  if (port !== '') {
    if (!/^\d+$/.test(port)) throw new TypeError('Invalid URL port')
    portNumber = String(parseInt(port, 10))
    if (String(SPECIAL_PORTS[protocol]) === portNumber) portNumber = ''
  }
  return {
    username: percentDecode(username), password: percentDecode(password),
    hostname, port: portNumber,
    host: hostname + (portNumber ? ':' + portNumber : ''),
  }
}

function resolveReference(base, ref) {
  // Returns the absolute URL string for ref against base (both string).
  const schemeMatch = /^([a-zA-Z][a-zA-Z0-9+.-]*):/.exec(ref)
  if (schemeMatch) {
    const protocol = schemeMatch[1].toLowerCase()
    if (!/^([a-zA-Z][a-zA-Z0-9+.-]*):\/\//.test(ref)) return ref
    return protocol + ':' + ref.slice(schemeMatch[0].length)
  }
  const baseHashless = stripHash(base).body
  if (ref.startsWith('//')) return base.slice(0, base.indexOf(':') + 1) + ref
  if (ref.startsWith('#')) return baseHashless + ref
  const refParts = stripHash(ref)
  const refBody = refParts.body
  if (refBody === '') return baseHashless + refParts.hash
  if (refBody.startsWith('?')) {
    const baseNoQuery = baseHashless.split('?')[0]
    return baseNoQuery + refBody + refParts.hash
  }
  // Remove query/hash from base and split authority from path.
  const baseNoHash = baseHashless
  const baseSchemeEnd = baseNoHash.indexOf('://')
  let origin = ''
  let basePath = '/'
  if (baseSchemeEnd >= 0) {
    const after = baseNoHash.slice(baseSchemeEnd + 3)
    const slash = after.indexOf('/')
    if (slash < 0) {
      origin = baseNoHash
      basePath = '/'
    } else {
      origin = baseNoHash.slice(0, baseSchemeEnd + 3 + slash)
      basePath = after.slice(slash)
      const q = basePath.indexOf('?')
      if (q >= 0) basePath = basePath.slice(0, q)
    }
  } else {
    const cut = baseNoHash.indexOf('?')
    const path = cut < 0 ? baseNoHash : baseNoHash.slice(0, cut)
    origin = ''
    basePath = path
  }
  let refPath = refBody
  let query = ''
  const q = refPath.indexOf('?')
  if (q >= 0) {
    query = refPath.slice(q)
    refPath = refPath.slice(0, q)
  }
  let newPath
  if (refPath.startsWith('/')) {
    newPath = normalizePath(refPath)
  } else {
    const dir = basePath.slice(0, basePath.lastIndexOf('/') + 1)
    newPath = normalizePath(dir + refPath)
  }
  return origin + newPath + query + refParts.hash
}

export class URL {
  constructor(input, base) {
    if (input instanceof URL) input = input.href
    if (input === undefined || input === null) throw new TypeError('Invalid URL')
    let text = String(input).trim()
    if (base !== undefined && base !== null) {
      const baseText = base instanceof URL ? base.href : String(base)
      if (!/^([a-zA-Z][a-zA-Z0-9+.-]*):/.test(text)) text = resolveReference(baseText, text)
    }
    const m = /^([a-zA-Z][a-zA-Z0-9+.-]*):(.*)$/s.exec(text)
    if (!m) throw new TypeError('Invalid URL: ' + text)
    const protocol = m[1].toLowerCase()
    let rest = m[2]
    this.protocol = protocol + ':'
    this._search = ''
    this._sp = null
    this._hash = ''
    this._username = ''
    this._password = ''
    this._host = ''
    this._hostname = ''
    this._port = ''
    this.pathname = ''
    const hashless = stripHash(rest)
    this._hash = hashless.hash
    let body = hashless.body
    let search = ''
    const q = body.indexOf('?')
    if (q >= 0) {
      search = body.slice(q)
      body = body.slice(0, q)
    }
    this._search = search === '?' ? '' : search
    if (body.startsWith('//')) {
      const after = body.slice(2)
      const slash = after.indexOf('/')
      const authority = slash < 0 ? after : after.slice(0, slash)
      const path = slash < 0 ? '' : after.slice(slash)
      const auth = parseAuthority(authority, protocol)
      this._username = auth.username
      this._password = auth.password
      this._hostname = auth.hostname
      this._port = auth.port
      this._host = auth.host
      this.pathname = path || '/'
    } else {
      this.pathname = body || ''
    }
  }

  static canParse(input, base) {
    try { new URL(input, base); return true } catch (e) { return false }
  }
  static parse(input, base) {
    try { return new URL(input, base) } catch (e) { return null }
  }

  get username() { return this._username }
  set username(v) { this._username = String(v) }
  get password() { return this._password }
  set password(v) { this._password = String(v) }
  get host() { return this._host }
  set host(v) {
    const auth = parseAuthority(String(v), this.protocol.slice(0, -1))
    this._hostname = auth.hostname
    this._port = auth.port
    this._host = auth.host
  }
  get hostname() { return this._hostname }
  set hostname(v) { this._hostname = String(v).toLowerCase(); this._syncHost() }
  get port() { return this._port }
  set port(v) { this._port = v === '' || v === null || v === undefined ? '' : String(v); this._syncHost() }
  _syncHost() { this._host = this._hostname + (this._port ? ':' + this._port : '') }
  get origin() {
    const proto = this.protocol.slice(0, -1)
    if (proto === 'http' || proto === 'https' || proto === 'ws' || proto === 'wss' || proto === 'ftp') {
      return this.protocol + '//' + this._host
    }
    return 'null'
  }
  get pathname() { return this._pathname }
  set pathname(v) {
    let p = String(v)
    const proto = this.protocol.slice(0, -1)
    if (p && !p.startsWith('/') && this._host && proto !== 'file' && proto !== 'mailto' && proto !== 'data') p = '/' + p
    this._pathname = p
  }
  get search() {
    if (this._sp) {
      const s = this._sp.toString()
      return s ? '?' + s : ''
    }
    return this._search === '?' ? '' : this._search
  }
  set search(v) {
    let s = v === undefined || v === null ? '' : String(v)
    if (s === '?') s = ''
    if (s && !s.startsWith('?')) s = '?' + s
    this._search = s
    this._sp = null
  }
  get searchParams() {
    if (!this._sp) this._sp = new URLSearchParams(this._search)
    return this._sp
  }
  get hash() { return this._hash === '#' ? '' : this._hash }
  set hash(v) {
    let h = v === undefined || v === null ? '' : String(v)
    if (h && !h.startsWith('#')) h = '#' + h
    this._hash = h === '#' ? '' : h
  }
  get href() {
    let auth = ''
    if (this._host) {
      if (this._username || this._password) {
        auth = encodeURIComponent(this._username) + (this._password ? ':' + encodeURIComponent(this._password) : '') + '@'
      }
      auth += this._host
    }
    const path = this.pathname || (this._host ? '/' : '')
    return this.protocol + (this._host ? '//' : '') + auth + path + this.search + this.hash
  }
  set href(v) {
    const next = new URL(String(v))
    this.protocol = next.protocol
    this._username = next._username
    this._password = next._password
    this._hostname = next._hostname
    this._port = next._port
    this._host = next._host
    this.pathname = next.pathname
    this._search = next._search
    this._sp = next._sp
    this._hash = next._hash
  }
  toString() { return this.href }
  toJSON() { return this.href }
}

export function parse(urlString, parseQueryString, slashesDenoteHost) {
  const str = String(urlString)
  let parsed
  try {
    parsed = new URL(str, slashesDenoteHost && !/^[a-zA-Z][a-zA-Z0-9+.-]*:/.test(str) ? 'http://' + str : undefined)
  } catch (e) {
    return {}
  }
  const out = {
    protocol: parsed.protocol,
    slashes: parsed.protocol === 'http:' || parsed.protocol === 'https:' || parsed.protocol === 'ftp:' || parsed.protocol === 'file:',
    auth: parsed.username || parsed.password ? parsed.username + (parsed.password ? ':' + parsed.password : '') : null,
    host: parsed.host || null,
    port: parsed.port || null,
    hostname: parsed.hostname || null,
    hash: parsed.hash || null,
    search: parsed.search || null,
    query: parsed.search || null,
    pathname: parsed.pathname || null,
    path: (parsed.pathname || '') + (parsed.search || ''),
    href: parsed.href,
  }
  if (parseQueryString) {
    out.query = {}
    for (const [k, v] of parsed.searchParams.entries()) {
      if (Object.prototype.hasOwnProperty.call(out.query, k)) {
        if (Array.isArray(out.query[k])) out.query[k].push(v)
        else out.query[k] = [out.query[k], v]
      } else {
        out.query[k] = v
      }
    }
  }
  return out
}

export function format(urlObject) {
  if (urlObject instanceof URL) return urlObject.href
  if (typeof urlObject === 'string') return urlObject
  if (!urlObject || typeof urlObject !== 'object') throw new TypeError('Invalid URL object')
  if (urlObject.href && !urlObject.protocol) return urlObject.href
  let protocol = urlObject.protocol ? String(urlObject.protocol) : ''
  if (protocol && !protocol.endsWith(':')) protocol += ':'
  let host = urlObject.host || ''
  if (!host) {
    host = urlObject.hostname || ''
    if (urlObject.port) host += ':' + urlObject.port
  }
  let auth = urlObject.auth || ''
  if (!auth && (urlObject.username || urlObject.password)) {
    auth = encodeURIComponent(urlObject.username || '') + (urlObject.password ? ':' + encodeURIComponent(urlObject.password) : '')
  }
  let pathname = urlObject.pathname || ''
  if (pathname && !pathname.startsWith('/') && host) pathname = '/' + pathname
  let search = urlObject.search || ''
  if (!search && urlObject.query) {
    if (typeof urlObject.query === 'string') {
      search = urlObject.query.startsWith('?') ? urlObject.query : '?' + urlObject.query
    } else if (typeof urlObject.query === 'object') {
      const usp = new URLSearchParams()
      for (const key of Object.keys(urlObject.query)) {
        const v = urlObject.query[key]
        if (Array.isArray(v)) v.forEach((item) => usp.append(key, item))
        else if (v !== undefined && v !== null) usp.append(key, v)
      }
      const s = usp.toString()
      search = s ? '?' + s : ''
    }
  }
  let hash = urlObject.hash || ''
  if (hash && !hash.startsWith('#')) hash = '#' + hash
  return protocol + (host ? '//' : '') + (auth ? auth + '@' : '') + host + pathname + search + hash
}

export function resolve(from, to) {
  return new URL(to, new URL(from).href).href
}

export function resolveObject(from, to) {
  return parse(resolve(from, to))
}

export function fileURLToPath(input) {
  const u = input instanceof URL ? input : new URL(input)
  if (u.protocol !== 'file:') throw new TypeError('The URL must be of scheme file')
  return percentDecode(u.pathname)
}

export function pathToFileURL(filepath) {
  const path = String(filepath).replace(/\\/g, '/')
  return new URL('file://' + (path.startsWith('/') ? '' : '/') + path.split('/').map(encodeURIComponent).join('/'))
}

export default {
  URL, URLSearchParams, parse, format, resolve, resolveObject, fileURLToPath, pathToFileURL,
}
