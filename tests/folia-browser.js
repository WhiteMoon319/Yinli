// The parent page supplies no real tracks, account data, WebView bridge or audio.
'use strict';
const modes = [
  'classic', 'still', 'tilt', 'cappella', 'cadenza', 'claddagh', 'diorama', 'fume',
  'monet', 'partita', 'pendolo', 'hanabi', 'machi', 'metaphor', 'tempera', 'tune',
  'nebbia', 'lumiere', 'sonnet',
];
const wait = ms => new Promise(resolve => setTimeout(resolve, ms));
const mount = document.getElementById('mount');
const output = document.getElementById('results');
const start = performance.now();
function log(...fields) {
  const seconds = Math.floor((performance.now() - start) / 1000);
  output.textContent += `${seconds}s ${fields.join(' ')}\n`;
}
function fixture(style, index) {
  const lines = Array.from({length: 120}, (_, i) => {
    const text = `测试行 ${i + 1}`;
    const startTime = i * 2, endTime = startTime + 1.9;
    return {id: String(i), fullText: text, startTime, endTime, sentenceTimed: true,
            words: [{text, startTime, endTime}]};
  });
  return {style, seed: `trial${index}`, title: `Test ${index}`, artist: 'Test', duration: 240, lines};
}
let frame, api;
function release() {
  if (api) {
    api.stop();
    if (api.state !== 'idle' || frame.contentDocument.getElementById('stage').childNodes.length) {
      throw Error('The old stage still has content');
    }
  }
  frame?.remove();
  frame = api = null;
}
async function fresh() {
  release();
  frame = document.createElement('iframe');
  frame.width = '320'; frame.height = '236'; frame.style.border = '0';
  frame.src = './index.html';
  const loaded = new Promise(resolve => { frame.onload = resolve; });
  mount.appendChild(frame);
  await loaded;
  api = frame.contentWindow.YinliStage;
  if (!api) throw Error('Missing stage API');
  api.limit(30);
  api.clock(0, 1);
}
function checkState() {
  if (api.state !== 'ready') throw Error(`${api.state} ${api.error.slice(0, 160)}`);
}
async function ready() {
  const begin = performance.now();
  while (api.state === 'loading' && performance.now() - begin < 30000) await wait(90);
  checkState();
  const host = frame.contentDocument.getElementById('stage');
  if (!host.children.length || !host.clientWidth || !host.clientHeight) throw Error('Empty stage');
  return `${Math.round(performance.now() - begin)}ms ${host.clientWidth}x${host.clientHeight}`;
}
async function run() {
  let failures = 0;
  log('Starting');
  for (const [i, style] of modes.entries()) {
    try {
      const reload = !api || i % 4 === 0 || i >= 16;
      if (reload) await fresh();
      api.clock(1900, 1);
      if (reload) void api.load(fixture(style, i));
      else void api.select(style);
      const stats = await ready();
      api.clock(3800, 0); await wait(200);
      api.clock(7200, 0); await wait(230);
      frame.width = '376'; frame.height = '192';
      api.clock(7200, 1); await wait(450);
      checkState();
      log('Ready', style, stats);
    } catch (e) {
      failures++;
      log('FAIL', style, e);
      release();
    }
    await wait(1000);
  }
  // Reuse one document across track changes and recreate it after twelve timelines.
  for (let i = 0; i < 18; i++) {
    if (i % 12 === 0) await fresh();
    else api.stop();
    api.clock(0, 1);
    const style = ['classic', 'tilt', 'still'][i % 3];
    void api.load(fixture(style, 50 + i));
    await ready();
    for (let s = 0; s < 10; s++) {
      api.clock(s * 1000, s === 3 || s === 4 ? 0 : 1);
      frame.width = s < 5 ? '320' : '375';
      frame.height = s < 5 ? '236' : '192';
      frame.style.visibility = s === 4 ? 'hidden' : 'visible';
      await wait(1000);
      checkState();
    }
    log('Cycle', i + 1, style);
  }
  release();
  if (failures) throw Error(`${failures} styles failed`);
  log('PASS', modes.length, 'styles and 18 timeline changes');
}
run().catch(error => {
  log('FAIL', error);
  frame?.remove();
});
