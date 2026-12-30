// Node-compatible querystring module for the QuickJS harness.

function decode(input) {
  try { return decodeURIComponent(input) } catch (e) { return input }
}

export function escape(value) {
  return encodeURIComponent(String(value)).replace(/[!'()*]/g, (c) => '%' + c.charCodeAt(0).toString(16).toUpperCase())
}

export function unescape(value) {
  return decode(String(value).replace(/\+/g, ' '))
}

export function stringify(obj, sep, eq, options) {
  sep = sep || '&'
  eq = eq || '='
  const encode = options && typeof options.encodeURIComponent === 'function' ? options.encodeURIComponent : escape
  if (!obj || typeof obj !== 'object') return ''
  const out = []
  for (const key of Object.keys(obj)) {
    const value = obj[key]
    if (value === undefined || value === null) continue
    const list = Array.isArray(value) ? value : [value]
    for (const item of list) {
      let encoded
      if (typeof item === 'object') {
        try { encoded = encode(JSON.stringify(item)) } catch (e) { encoded = encode(String(item)) }
      } else {
        encoded = encode(String(item))
      }
      out.push(encode(key) + eq + encoded)
    }
  }
  return out.join(sep)
}

export function parse(str, sep, eq, options) {
  const out = {}
  if (typeof str !== 'string' || str.length === 0) return out
  sep = sep || '&'
  eq = eq || '='
  const maxKeys = options && options.maxKeys !== undefined ? options.maxKeys : 1000
  const decodeFn = options && typeof options.decodeURIComponent === 'function' ? options.decodeURIComponent : unescape
  let count = 0
  for (const part of str.split(sep)) {
    if (maxKeys > 0 && count >= maxKeys) break
    if (part === '') continue
    const idx = part.indexOf(eq)
    const key = idx < 0 ? decodeFn(part) : decodeFn(part.slice(0, idx))
    const value = idx < 0 ? '' : decodeFn(part.slice(idx + eq.length))
    count++
    if (Object.prototype.hasOwnProperty.call(out, key)) {
      if (Array.isArray(out[key])) out[key].push(value)
      else out[key] = [out[key], value]
    } else {
      out[key] = value
    }
  }
  return out
}

export default { escape, unescape, stringify, parse }
