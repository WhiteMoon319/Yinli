// SPDX-License-Identifier: AGPL-3.0-only
// 2026-12-25: Yinli's indexed reader for Folia Nebbia. The original JSON stays in source.zip.
type Medians = [number, number][][];

// YNB1, NUL-terminated attribution, byte length, entry count, sorted (code point, offset)
// pairs, followed by the variable-length strokes. All multibyte fields are little endian.
export class StrokeIndex {
    private readonly view:DataView;
    private readonly start:number;
    private readonly count:number;
    private readonly recent = new Map<number, Medians>();

    constructor(data:ArrayBuffer) {
        const view = this.view = new DataView(data);
        const header = new Uint8Array(data).indexOf(0, 4) + 1;
        if (view.getUint32(0) !== 0x594e4231 || !header || view.getUint32(header, true) !== data.byteLength)
            throw Error('Invalid Nebbia stroke table');
        this.start = header + 8;
        this.count = view.getUint32(header + 4, true);
        if (this.start + this.count * 8 > data.byteLength) throw Error('Missing Nebbia index');
    }

    lookup(ch:string):Medians | null {
        const key = ch.codePointAt(0);
        if (key === undefined || ch.length !== (key > 0xffff ? 2 : 1)) return null;
        const cached = this.recent.get(key);
        if (cached) return cached;
        const v = this.view;
        let left = 0, right = this.count;
        while (left < right) {
            const mid = (left + right) >>> 1;
            const entry = this.start + mid * 8;
            const code = v.getUint32(entry, true);
            if (code < key) left = mid + 1;
            else if (code > key) right = mid;
            else {
                let pos = v.getUint32(entry + 4, true);
                const result:Medians = [];
                for (let strokes = v.getUint8(pos++); strokes > 0; strokes--) {
                    const line:[number, number][] = [];
                    for (let points = v.getUint8(pos++); points > 0; points--, pos += 4)
                        line.push([v.getUint16(pos, true), v.getUint16(pos + 2, true)]);
                    result.push(line);
                }
                // Layout can measure a character several times. Bound retained arrays even
                // across long lyrics and page reuse. Folia separately owns rendered glyphs.
                if (this.recent.size >= 128) this.recent.delete(this.recent.keys().next().value!);
                this.recent.set(key, result);
                return result;
            }
        }
        return null;
    }
}

let loading:Promise<StrokeIndex | null> | undefined;
let index:StrokeIndex | null = null;
export function loadNebbiaStrokes() {
    return loading ??= fetch('./nebbia-strokes.bin')
        .then(async response => response.ok ? index = new StrokeIndex(await response.arrayBuffer()) : null)
        .catch(() => null);
}
export const getNebbiaStrokeMedians = (ch:string) => index?.lookup(ch) ?? null;
