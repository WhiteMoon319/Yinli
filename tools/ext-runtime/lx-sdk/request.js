// Minimal replacement for lx-music-desktop's request.js (needle based).
// All traffic goes through the harness async HTTP bridge (__yinliRequestRaw),
// so it works inside QuickJS on Android.

const DEFAULT_UA = 'Mozilla/5.0 (Windows NT 10.0; WOW64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/69.0.3497.100 Safari/537.36'

function encodeFormValue(value) {
  return encodeURIComponent(String(value)).replace(/%20/g, '+')
}

function encodeForm(form) {
  if (form === null || form === undefined) return ''
  if (typeof form === 'string') return form
  const parts = []
  for (const key of Object.keys(form)) {
    const value = form[key]
    if (value === undefined || value === null) continue
    if (Array.isArray(value)) {
      for (const item of value) parts.push(encodeFormValue(key) + '=' + encodeFormValue(item))
    } else {
      parts.push(encodeFormValue(key) + '=' + encodeFormValue(value))
    }
  }
  return parts.join('&')
}

function isBinaryBody(value) {
  return (typeof Buffer !== 'undefined' && Buffer.isBuffer(value)) ||
    value instanceof Uint8Array || value instanceof ArrayBuffer
}

function hasHeader(headers, name) {
  const lower = name.toLowerCase()
  return Object.keys(headers).some((key) => key.toLowerCase() === lower)
}

function setHeader(headers, name, value) {
  if (hasHeader(headers, name)) return
  headers[name] = value
}

function buildSpec(url, options) {
  const opts = options || {}
  const headers = Object.assign({ 'User-Agent': DEFAULT_UA }, opts.headers || {})
  const method = String(opts.method || 'get').toUpperCase()
  const spec = {
    url: String(url),
    method,
    headers,
    redirect: opts.redirect !== false,
    timeoutMs: Number(opts.timeout) > 0 ? Number(opts.timeout) : 8000,
  }
  let data = opts.body !== undefined ? opts.body : (opts.form !== undefined ? opts.form : opts.data)
  if (data !== undefined && data !== null && method !== 'GET' && method !== 'HEAD') {
    if (isBinaryBody(data)) {
      const buf = data instanceof ArrayBuffer ? Buffer.from(new Uint8Array(data)) : Buffer.from(data)
      spec.bodyB64 = buf.toString('base64')
    } else if (typeof data === 'string') {
      spec.body = data
    } else if (opts.form !== undefined && opts.body === undefined) {
      spec.body = encodeForm(data)
      setHeader(headers, 'Content-Type', 'application/x-www-form-urlencoded')
    } else {
      spec.body = JSON.stringify(data)
      setHeader(headers, 'Content-Type', 'application/json')
    }
  }
  return spec
}

/**
 * Execute one HTTP request. Returns the LX-style { promise, cancelHttp } object.
 * The promise resolves to { body, raw, statusCode, statusMessage, headers, url }.
 */
export function httpFetch(url, options = {}) {
  let cancelled = false
  const requestRaw = globalThis.__yinliRequestRaw
  const promise = new Promise((resolve, reject) => {
    if (typeof requestRaw !== 'function') {
      reject(new Error('HTTP bridge unavailable'))
      return
    }
    let spec
    try {
      spec = buildSpec(url, options)
    } catch (e) {
      reject(e)
      return
    }
    requestRaw(spec).then((res) => {
      if (cancelled) { reject(new Error('request canceled')); return }
      if (!res || res.ok !== true) {
        const error = new Error('network error: ' + ((res && res.error) || 'network'))
        error.code = (res && res.error === 'timeout') ? 'ETIMEDOUT' : 'ENETWORK'
        reject(error)
        return
      }
      const raw = res.base64
        ? Buffer.from(String(res.body || ''), 'base64').toString('utf8')
        : String(res.body || '')
      let body = raw
      if (raw) {
        try { body = JSON.parse(raw) } catch (e) { /* keep raw text */ }
      }
      resolve({
        body, raw,
        statusCode: Number(res.status) || 0,
        statusMessage: res.statusText || '',
        headers: res.headers || {},
        url: res.url || spec.url,
      })
    }).catch((e) => {
      reject(e instanceof Error ? e : new Error(String(e)))
    })
  })
  const wrapper = {
    promise,
    isCancelled: false,
    cancelHttp() {
      if (cancelled) return
      cancelled = true
      wrapper.isCancelled = true
    },
  }
  return wrapper
}

export function httpGet(url, options, callback) {
  if (typeof options === 'function') { callback = options; options = {} }
  const obj = httpFetch(url, Object.assign({}, options, { method: 'GET' }))
  obj.promise.then((res) => callback && callback(null, res, res.body), (err) => callback && callback(err, null, null))
  return obj
}

export function httpPost(url, data, options, callback) {
  if (typeof options === 'function') { callback = options; options = {} }
  const obj = httpFetch(url, Object.assign({}, options, { method: 'POST', body: data }))
  obj.promise.then((res) => callback && callback(null, res, res.body), (err) => callback && callback(err, null, null))
  return obj
}

export default { httpFetch, httpGet, httpPost }
