// Node-style crypto facade. All primitives go through the synchronous
// __yinli_crypto bridge implemented in ExtRuntime.kt (javax.crypto on Android,
// Node's crypto in test-harness.mjs). Algorithms are deliberately limited.

import { Buffer } from 'buffer'

export const constants = {
  RSA_NO_PADDING: 3,
  RSA_PKCS1_PADDING: 1,
  RSA_PKCS1_OAEP_PADDING: 4,
}

function bridge(spec) {
  const fn = globalThis.__yinliCryptoNative
  if (typeof fn !== 'function') throw new Error('crypto bridge unavailable')
  const result = fn(spec)
  if (!result || typeof result !== 'object') throw new Error('crypto bridge returned invalid data')
  if (!result.ok) throw new Error(result.error || 'crypto operation failed')
  return result
}

function toBuffer(data, encoding) {
  if (Buffer.isBuffer(data)) return data
  if (typeof data === 'string') return Buffer.from(data, encoding || 'utf8')
  if (data instanceof Uint8Array) return Buffer.from(data)
  if (data instanceof ArrayBuffer) return Buffer.from(new Uint8Array(data))
  if (Array.isArray(data)) return Buffer.from(data)
  if (data && data.type === 'Buffer' && Array.isArray(data.data)) return Buffer.from(data.data)
  throw new TypeError('The first argument must be a string, Buffer, ArrayBuffer, or Array-like object')
}

function normalizeEncoding(encoding) {
  const enc = String(encoding || 'utf8').toLowerCase()
  if (enc === 'binary') return 'latin1'
  if (enc === 'utf-8') return 'utf8'
  if (enc === 'base64url') return 'base64url'
  return enc
}

function outputToString(buffer, encoding) {
  const enc = normalizeEncoding(encoding)
  if (enc === 'utf8' || enc === 'utf-8' || enc === 'ascii') return buffer.toString('utf8')
  if (enc === 'hex' || enc === 'base64' || enc === 'base64url' || enc === 'latin1') return buffer.toString(enc)
  throw new TypeError('Unknown encoding: ' + encoding)
}

const HASH_NAMES = { md5: 'md5', sha1: 'sha1', sha256: 'sha256', sha512: 'sha512' }

class Hash {
  constructor(name) {
    this._name = name
    this._chunks = []
  }
  update(data, encoding) {
    this._chunks.push(toBuffer(data, encoding))
    return this
  }
  digest(encoding) {
    const data = Buffer.concat(this._chunks)
    const result = bridge({ op: this._name, dataB64: data.toString('base64') })
    const hex = result.hex
    if (!encoding) return Buffer.from(hex, 'hex')
    const enc = normalizeEncoding(encoding)
    if (enc === 'hex') return hex
    if (enc === 'base64') return Buffer.from(hex, 'hex').toString('base64')
    if (enc === 'base64url') return Buffer.from(hex, 'hex').toString('base64url')
    if (enc === 'latin1') return Buffer.from(hex, 'hex').toString('latin1')
    throw new TypeError('Unknown encoding: ' + encoding)
  }
}

export function createHash(algorithm) {
  const name = HASH_NAMES[String(algorithm).toLowerCase().replace('-', '')]
  if (!name) throw new Error('Digest method not supported: ' + algorithm)
  return new Hash(name)
}

const AES_MODES = { cbc: 'cbc', ecb: 'ecb' }

function parseAesAlgorithm(algorithm) {
  const m = /^aes-?(128|192|256)-(cbc|ecb)$/i.exec(String(algorithm))
  if (!m) throw new Error('Unsupported cipher algorithm: ' + algorithm)
  return { keyLength: parseInt(m[1], 10) / 8, mode: AES_MODES[m[2].toLowerCase()] }
}

class Cipheriv {
  constructor(algorithm, key, iv, decrypt) {
    const spec = parseAesAlgorithm(algorithm)
    this._mode = spec.mode
    this._decrypt = decrypt
    this._key = toBuffer(key)
    if (this._key.length !== spec.keyLength) {
      throw new RangeError('Invalid key length for ' + algorithm)
    }
    this._iv = Buffer.alloc(0)
    if (spec.mode === 'cbc') {
      if (iv === undefined || iv === null) throw new TypeError('Missing IV for AES-CBC')
      this._iv = toBuffer(iv)
      if (this._iv.length !== 16) throw new RangeError('Invalid IV length: expected 16 bytes')
    }
    this._autoPadding = true
    this._chunks = []
    this._finalized = false
  }
  update(data, inputEncoding, outputEncoding) {
    if (this._finalized) throw new Error('Cipher already finalized')
    let outEncoding = outputEncoding
    let inEncoding = inputEncoding
    if (outEncoding === undefined && typeof data !== 'string' && typeof inputEncoding === 'string') {
      outEncoding = inputEncoding
      inEncoding = undefined
    }
    this._chunks.push(toBuffer(data, inEncoding))
    return outEncoding ? '' : Buffer.alloc(0)
  }
  final(outputEncoding) {
    if (this._finalized) throw new Error('Cipher already finalized')
    this._finalized = true
    const data = Buffer.concat(this._chunks)
    const spec = {
      op: this._decrypt ? 'aesDecrypt' : 'aesEncrypt',
      mode: this._mode,
      keyB64: this._key.toString('base64'),
      dataB64: data.toString('base64'),
      padding: this._autoPadding,
    }
    if (this._mode === 'cbc') spec.ivB64 = this._iv.toString('base64')
    const result = bridge(spec)
    const out = Buffer.from(result.dataB64, 'base64')
    return outputEncoding ? outputToString(out, outputEncoding) : out
  }
  setAutoPadding(value) {
    this._autoPadding = value !== false
    return this
  }
}

export function createCipheriv(algorithm, key, iv) {
  return new Cipheriv(algorithm, key, iv, false)
}

export function createDecipheriv(algorithm, key, iv) {
  return new Cipheriv(algorithm, key, iv, true)
}

export function randomBytes(size, callback) {
  const n = Number(size)
  if (!Number.isInteger(n) || n < 0 || n > 1024 * 1024) throw new RangeError('Invalid randomBytes size')
  const result = bridge({ op: 'randomBytes', n })
  const out = Buffer.from(result.b64, 'base64')
  if (typeof callback === 'function') {
    Promise.resolve().then(() => callback(null, out))
    return undefined
  }
  return out
}

export function publicEncrypt(keyOrOptions, buffer) {
  let key = keyOrOptions
  let padding = constants.RSA_PKCS1_PADDING
  if (keyOrOptions && typeof keyOrOptions === 'object' && !Buffer.isBuffer(keyOrOptions)) {
    key = keyOrOptions.key
    if (keyOrOptions.padding !== undefined) padding = keyOrOptions.padding
  }
  if (key && typeof key === 'object' && !Buffer.isBuffer(key) && !(key instanceof Uint8Array)) {
    // Accept a PEM-like wrapper object defensively.
    if (typeof key.toPEM === 'function') key = key.toPEM()
    else if (typeof key.export === 'function') key = key.export({ type: 'spki', format: 'pem' })
  }
  if (Buffer.isBuffer(key) || key instanceof Uint8Array) key = Buffer.from(key).toString('utf8')
  if (typeof key !== 'string') throw new TypeError('publicEncrypt requires a PEM public key')
  let paddingName
  if (padding === constants.RSA_NO_PADDING) paddingName = 'none'
  else if (padding === constants.RSA_PKCS1_PADDING) paddingName = 'pkcs1'
  else throw new Error('Unsupported RSA padding: ' + padding)
  const data = toBuffer(buffer)
  const result = bridge({ op: 'rsaEncrypt', key, dataB64: data.toString('base64'), padding: paddingName })
  return Buffer.from(result.dataB64, 'base64')
}

export default {
  constants, createHash, createCipheriv, createDecipheriv, randomBytes, publicEncrypt,
}
