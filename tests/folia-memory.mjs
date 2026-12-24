// Node 24. Compare the Android lookup implementation directly with the source data.
import assert from 'node:assert/strict';
import {readFileSync} from 'node:fs';
import {StrokeIndex, loadNebbiaStrokes, getNebbiaStrokeMedians} from '../folia/tools/strokeIndex.ts';

const reference = JSON.parse(readFileSync(new URL('../folia/data/nebbia-strokes.json',import.meta.url)));
const file = readFileSync(new URL('../src/main/assets/folia/nebbia-strokes.bin',import.meta.url));
const bytes = file.buffer.slice(file.byteOffset, file.byteOffset + file.byteLength);
assert.ok(file.includes(reference[' notice']));
assert.ok(file.includes('Modified on 2026-12-25 by Yinli'));
delete reference[' notice'];
assert.throws(()=>new StrokeIndex(bytes.slice(0,-1)));
assert.equal(getNebbiaStrokeMedians('字'),null);
let requests=0;
globalThis.fetch=async url=>{
    assert.equal(url,'./nebbia-strokes.bin');
    requests++;
    return {ok:true,arrayBuffer:async()=>bytes};
};
const [index, again]=await Promise.all([loadNebbiaStrokes(),loadNebbiaStrokes()]);
assert.equal(requests,1);
assert.strictEqual(index,again);
const chars=Object.keys(reference);
assert.equal(index.count,chars.length);
assert.equal(index.recent.size,0);
for(const ch of chars) assert.deepEqual(getNebbiaStrokeMedians(ch),reference[ch],ch);
assert.ok(index.recent.size<=128);
assert.deepEqual(getNebbiaStrokeMedians(chars[0]),reference[chars[0]]);
for(const ch of ['', ' ', '🌙', '字典', '字\uFE00']) assert.equal(getNebbiaStrokeMedians(ch),null);
console.log(`PASS ${chars.length} indexed characters, original stroke order and coordinates, at most 128 cached, ${bytes.byteLength} bytes`);
