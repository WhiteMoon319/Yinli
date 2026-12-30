// A compact axios-compatible layer over the asynchronous __yinli_http bridge
// (globalThis.__yinliRequestRaw, installed by runtime.js). It covers the API
// surface used by MusicFree plugins and LX sources: requests, instances,
// defaults, params serialization, response types, validateStatus, interceptors.

const DEFAULT_TIMEOUT = 15000

function isPlainObject(value) {
  if (value === null || typeof value !== 'object') return false
  const proto = Object.getPrototypeOf(value)
  return proto === Object.prototype || proto === null
}

function isBinary(value) {
  return (typeof Buffer !== 'undefined' && Buffer.isBuffer(value)) ||
    value instanceof Uint8Array || value instanceof ArrayBuffer ||
    (typeof ArrayBuffer !== 'undefined' && ArrayBuffer.isView && ArrayBuffer.isView(value))
}

function isURLSearchParamsLike(value) {
  return !!value && typeof value === 'object' && typeof value.append === 'function' &&
    typeof value.getAll === 'function' && typeof value.toString === 'function' &&
    value.constructor && value.constructor.name === 'URLSearchParams'
}

function encodeParam(value) {
  return encodeURIComponent(String(value)).replace(/%20/g, '+')
}

function appendParams(out, key, value) {
  if (value === null || value === undefined) return
  if (Array.isArray(value)) {
    for (const item of value) appendParams(out, key + '[]', item)
    return
  }
  if (value instanceof Date) {
    out.push(encodeParam(key) + '=' + encodeParam(value.toISOString()))
    return
  }
  if (typeof value === 'object') {
    for (const child of Object.keys(value)) appendParams(out, key + '[' + child + ']', value[child])
    return
  }
  out.push(encodeParam(key) + '=' + encodeParam(value))
}

export function serializeParams(params) {
  if (params === null || params === undefined) return ''
  if (typeof params === 'string') return params.replace(/^\?/, '')
  if (isURLSearchParamsLike(params)) return params.toString()
  const out = []
  if (Array.isArray(params)) {
    for (const item of params) if (item && item.length >= 2) appendParams(out, item[0], item[1])
  } else {
    for (const key of Object.keys(params)) appendParams(out, key, params[key])
  }
  return out.join('&')
}

function appendQuery(url, query) {
  if (!query) return url
  const hashIndex = url.indexOf('#')
  const hash = hashIndex >= 0 ? url.slice(hashIndex) : ''
  let base = hashIndex >= 0 ? url.slice(0, hashIndex) : url
  base += (base.indexOf('?') >= 0 ? '&' : '?') + query
  return base + hash
}

function combineURLs(baseURL, relativeURL) {
  if (!baseURL) return relativeURL
  if (!relativeURL) return baseURL
  return String(baseURL).replace(/\/+$/, '') + '/' + String(relativeURL).replace(/^\/+/, '')
}

function setHeader(headers, name, value) {
  if (value === undefined || value === null) return
  const lower = name.toLowerCase()
  for (const key of Object.keys(headers)) {
    if (key.toLowerCase() === lower) { headers[key] = String(value); return }
  }
  headers[name] = String(value)
}

function getHeader(headers, name) {
  const lower = String(name).toLowerCase()
  for (const key of Object.keys(headers)) {
    if (key.toLowerCase() === lower) return headers[key]
  }
  return undefined
}

function hasHeader(headers, name) {
  return getHeader(headers, name) !== undefined
}

function applyHeaderBag(target, bag) {
  if (!bag || typeof bag !== 'object') return
  for (const key of Object.keys(bag)) {
    if (key === 'common' || ['get', 'post', 'put', 'delete', 'head', 'options', 'patch'].includes(key)) continue
    setHeader(target, key, bag[key])
  }
}

function buildHeaders(defaults, config, method) {
  const out = {}
  const defaultHeaders = (defaults && defaults.headers) || {}
  applyHeaderBag(out, defaultHeaders.common)
  applyHeaderBag(out, defaultHeaders[method])
  const own = config.headers
  if (own && typeof own === 'object') {
    if (own.common) applyHeaderBag(out, own.common)
    if (own[method]) applyHeaderBag(out, own[method])
    applyHeaderBag(out, own)
  }
  return out
}

function mergeDefaults(base, extra) {
  const out = Object.assign({}, base || {}, extra || {})
  out.headers = Object.assign({}, (base && base.headers) || {}, (extra && extra.headers) || {})
  for (const key of ['common', 'get', 'post', 'put', 'delete', 'head', 'options', 'patch']) {
    const a = base && base.headers && base.headers[key]
    const b = extra && extra.headers && extra.headers[key]
    if (a || b) out.headers[key] = Object.assign({}, a || {}, b || {})
  }
  if ((base && base.params) || (extra && extra.params)) {
    out.params = Object.assign({}, (base && base.params) || {}, (extra && extra.params) || {})
  }
  return out
}

function makeDefaults() {
  return {
    method: 'get',
    timeout: 0,
    baseURL: '',
    headers: {
      common: { Accept: 'application/json, text/plain, */*' },
      get: {}, post: { 'Content-Type': 'application/json' },
      put: { 'Content-Type': 'application/json' }, patch: { 'Content-Type': 'application/json' },
      delete: {}, head: {}, options: {},
    },
    paramsSerializer: serializeParams,
    responseType: 'json',
    validateStatus: (status) => status >= 200 && status < 300,
    maxRedirects: 21,
  }
}

function makeError(message, code, config, response) {
  const error = new Error(message)
  error.isAxiosError = true
  error.code = code
  error.config = config
  if (response) error.response = response
  return error
}

function normalizeEncoding(value) {
  const enc = String(value || '').toLowerCase()
  if (enc === 'binary') return 'latin1'
  return enc || 'utf8'
}

function dataFromText(text, responseType) {
  if (responseType === 'text' || responseType === 'stream') return text
  const cleaned = text.charCodeAt(0) === 0xfeff ? text.slice(1) : text
  if (cleaned === '') return responseType === 'json' ? '' : cleaned
  if (responseType === 'json' || responseType === undefined || responseType === null || responseType === '') {
    try { return JSON.parse(cleaned) } catch (e) { return cleaned }
  }
  if (responseType === 'document') return cleaned
  return cleaned
}

function runDispatch(config) {
  const defaults = config.__defaults || makeDefaults()
  const method = String(config.method || defaults.method || 'get').toLowerCase()
  const responseType = String(config.responseType || defaults.responseType || 'json').toLowerCase()
  let url = String(config.url || '')
  if (!url) return Promise.reject(makeError('Invalid URL', 'ERR_INVALID_URL', config))
  const baseURL = config.baseURL !== undefined ? config.baseURL : defaults.baseURL
  if (baseURL && !/^[a-zA-Z][a-zA-Z0-9+.-]*:\/\//.test(url)) url = combineURLs(baseURL, url)
  let params = config.params
  if (defaults.params || params) params = Object.assign({}, defaults.params || {}, (params && typeof params === 'object' && !Array.isArray(params) && !isURLSearchParamsLike(params)) ? params : {})
  if (config.params && (Array.isArray(config.params) || typeof config.params === 'string' || isURLSearchParamsLike(config.params))) params = config.params
  const serializer = config.paramsSerializer || defaults.paramsSerializer || serializeParams
  if (params !== undefined && params !== null) {
    let query = ''
    if (typeof serializer === 'function') query = serializer(params, config) || ''
    else if (serializer && typeof serializer.serialize === 'function') query = serializer.serialize(params, config) || ''
    url = appendQuery(url, String(query).replace(/^\?/, ''))
  }
  const headers = buildHeaders(defaults, config, method)
  const spec = {
    url, method: method.toUpperCase(), headers,
    redirect: config.maxRedirects === 0 || config.followRedirects === false ? false : true,
    timeoutMs: Number(config.timeout) > 0 ? Number(config.timeout) : DEFAULT_TIMEOUT,
  }
  const data = config.data
  if (data !== undefined && data !== null && method !== 'get' && method !== 'head') {
    if (isBinary(data)) {
      let buf
      if (data instanceof ArrayBuffer) buf = Buffer.from(new Uint8Array(data))
      else if (ArrayBuffer.isView(data)) buf = Buffer.from(data.buffer, data.byteOffset, data.byteLength)
      else buf = Buffer.from(data)
      spec.bodyB64 = buf.toString('base64')
      if (!hasHeader(headers, 'content-type')) setHeader(headers, 'Content-Type', 'application/octet-stream')
    } else if (isURLSearchParamsLike(data)) {
      spec.body = data.toString()
      if (!hasHeader(headers, 'content-type')) setHeader(headers, 'Content-Type', 'application/x-www-form-urlencoded')
    } else if (typeof data === 'string') {
      spec.body = data
    } else {
      try { spec.body = JSON.stringify(data) } catch (e) {
        return Promise.reject(makeError('Request data could not be serialized: ' + e.message, 'ERR_BAD_REQUEST', config))
      }
      if (!hasHeader(headers, 'content-type')) setHeader(headers, 'Content-Type', 'application/json')
    }
  }
  if (responseType === 'arraybuffer' || responseType === 'buffer' || responseType === 'blob') spec.binary = true
  const requestRaw = globalThis.__yinliRequestRaw
  if (typeof requestRaw !== 'function') {
    return Promise.reject(makeError('原生 HTTP 桥不可用', 'ERR_NETWORK', config))
  }
  return requestRaw(spec).then((res) => {
    if (!res || res.ok !== true) {
      const kind = res && res.error ? String(res.error) : 'network'
      if (kind === 'timeout') {
        throw makeError('timeout of ' + spec.timeoutMs + 'ms exceeded', 'ECONNABORTED', config)
      }
      if (kind === 'cleartext') {
        throw makeError('cleartext HTTP traffic is not permitted', 'ERR_CLEARTEXT_NOT_PERMITTED', config)
      }
      if (kind === 'too_large') {
        throw makeError('response exceeded the maximum supported size', 'ERR_BAD_RESPONSE', config)
      }
      if (kind === 'busy') {
        throw makeError('too many pending HTTP requests', 'ERR_BUSY', config)
      }
      throw makeError('Network Error (' + kind + ')', 'ERR_NETWORK', config)
    }
    const status = Number(res.status) || 0
    const responseHeaders = Object.assign({}, res.headers || {})
    let responseData
    if (responseType === 'arraybuffer' || responseType === 'buffer' || responseType === 'blob') {
      const buf = Buffer.from(String(res.body || ''), 'base64')
      if (responseType === 'arraybuffer') {
        responseData = buf.buffer.slice(buf.byteOffset, buf.byteOffset + buf.byteLength)
      } else if (responseType === 'blob') {
        responseData = typeof Blob !== 'undefined' ? new Blob([buf]) : buf
      } else {
        responseData = buf
      }
    } else {
      responseData = dataFromText(String(res.body || ''), responseType)
    }
    const response = {
      data: responseData, status, statusText: String(res.statusText || ''),
      headers: responseHeaders, config, request: {},
    }
    const validate = config.validateStatus !== undefined ? config.validateStatus : defaults.validateStatus
    if (validate === null || validate === undefined) return response
    const okStatus = typeof validate === 'function' ? validate(status) : (status >= 200 && status < 300)
    if (!okStatus) {
      const message = 'Request failed with status code ' + status
      const error = makeError(message, status >= 500 ? 'ERR_BAD_RESPONSE' : 'ERR_BAD_REQUEST', config, response)
      error.status = status
      throw error
    }
    return response
  })
}

function createInstance(instanceDefaults) {
  const defaults = instanceDefaults
  const requestInterceptors = []
  const responseInterceptors = []

  function run(config) {
    const merged = Object.assign({}, config)
    merged.__defaults = defaults
    if (config.params !== undefined && defaults.params && isPlainObject(config.params)) {
      merged.params = Object.assign({}, defaults.params, config.params)
    }
    let promise = Promise.resolve(merged)
    const req = requestInterceptors.filter(Boolean)
    for (let i = req.length - 1; i >= 0; i--) {
      promise = promise.then(req[i].fulfilled, req[i].rejected)
    }
    promise = promise.then(runDispatch, undefined)
    for (const interceptor of responseInterceptors.filter(Boolean)) {
      promise = promise.then(interceptor.fulfilled, interceptor.rejected)
    }
    return promise
  }

  function instance(configOrUrl, config) {
    let cfg
    if (typeof configOrUrl === 'string') {
      cfg = Object.assign({ url: configOrUrl }, config || {})
    } else {
      cfg = Object.assign({}, configOrUrl || {})
    }
    return run(cfg)
  }

  const methods = ['get', 'post', 'put', 'patch', 'head', 'options', 'delete']
  for (const method of methods) {
    instance[method] = function (url, data, config) {
      if (method === 'get' || method === 'head' || method === 'options') {
        // axios.get(url, config): the second argument is the request config.
        const cfg = data !== undefined && data !== null ? data : (config || {})
        return instance(Object.assign({}, cfg, { url, method }))
      }
      if (typeof data === 'object' && data !== null && config === undefined &&
          !isBinary(data) && !isURLSearchParamsLike(data) && !Array.isArray(data)) {
        // axios.post(url, config) is ambiguous; treat an object containing config keys as config.
        const configKeys = ['headers', 'params', 'timeout', 'responseType', 'validateStatus', 'baseURL', 'data', 'transformRequest']
        const looksLikeConfig = Object.keys(data).some((k) => configKeys.includes(k))
        if (looksLikeConfig) {
          return instance(Object.assign({}, data, { url, method }))
        }
      }
      return instance(Object.assign({}, config || {}, { url, method, data }))
    }
  }
  instance.del = instance.delete
  instance.request = function (config) { return instance(config || {}) }
  instance.defaults = defaults
  instance.interceptors = {
    request: {
      use(onFulfilled, onRejected) { requestInterceptors.push({ fulfilled: onFulfilled, rejected: onRejected }); return requestInterceptors.length - 1 },
      eject(id) { if (requestInterceptors[id]) requestInterceptors[id] = null },
      clear() { requestInterceptors.length = 0 },
    },
    response: {
      use(onFulfilled, onRejected) { responseInterceptors.push({ fulfilled: onFulfilled, rejected: onRejected }); return responseInterceptors.length - 1 },
      eject(id) { if (responseInterceptors[id]) responseInterceptors[id] = null },
      clear() { responseInterceptors.length = 0 },
    },
  }
  instance.create = function (extra) { return createInstance(mergeDefaults(defaults, extra || {})) }
  instance.all = function (promises) { return Promise.all(promises) }
  instance.spread = function (callback) { return function (array) { return callback.apply(null, array) } }
  instance.isAxiosError = function (payload) { return !!(payload && payload.isAxiosError) }
  instance.isCancel = function (value) { return !!(value && value.__CANCEL__) }
  instance.CancelToken = {
    source() {
      let cancel
      const token = new Promise((resolve, reject) => {
        cancel = (message) => {
          const error = new Error(message || 'canceled')
          error.__CANCEL__ = true
          reject(error)
        }
      })
      token.cancel = cancel
      return { token, cancel }
    },
  }
  instance.default = instance
  return instance
}

const axios = createInstance(makeDefaults())
axios.serializeParams = serializeParams
export default axios
export { axios }
