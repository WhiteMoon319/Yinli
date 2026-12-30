// Node-style StringDecoder (UTF-8 streaming with incomplete sequence buffering).

import { Buffer } from 'buffer'

function utf8LengthOfLead(byte) {
  if (byte < 0x80) return 1
  if ((byte & 0xe0) === 0xc0) return 2
  if ((byte & 0xf0) === 0xe0) return 3
  if ((byte & 0xf8) === 0xf0) return 4
  return 0
}

export class StringDecoder {
  constructor(encoding) {
    const enc = String(encoding || 'utf8').toLowerCase().replace(/[-_]/g, '')
    this.encoding = enc === 'utf8' ? 'utf8' : enc
    this._pending = Buffer.alloc(0)
  }

  write(buf) {
    const data = Buffer.isBuffer(buf) ? buf : Buffer.from(buf)
    if (this.encoding !== 'utf8') return data.toString(this.encoding === 'binary' ? 'latin1' : this.encoding)
    const all = this._pending.length ? Buffer.concat([this._pending, data]) : data
    let end = all.length
    // Hold back an incomplete trailing UTF-8 sequence (at most 3 bytes).
    for (let back = 1; back <= 3 && back <= all.length; back++) {
      const byte = all[all.length - back]
      if ((byte & 0xc0) === 0x80) continue // continuation byte, keep looking for the lead
      const need = utf8LengthOfLead(byte)
      if (need > back) {
        end = all.length - back
      }
      break
    }
    this._pending = end < all.length ? Buffer.from(all.subarray(end)) : Buffer.alloc(0)
    return end > 0 ? all.subarray(0, end).toString('utf8') : ''
  }

  end(buf) {
    let text = ''
    if (buf !== undefined) text += this.write(buf)
    if (this._pending.length) {
      text += this._pending.toString('utf8')
      this._pending = Buffer.alloc(0)
    }
    return text
  }
}

export default { StringDecoder }
