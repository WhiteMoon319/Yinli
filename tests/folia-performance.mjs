// Run with Node 24. Exercise the Android entry module and Folia's actual RAF scheduler.
import assert from 'node:assert/strict';
const frames=new Map();
let key=0;
globalThis.document={getElementById:()=>({replaceChildren(){}})};
globalThis.window=globalThis;
const events=new Map();
globalThis.addEventListener=(name,handler)=>events.set(name,handler);
globalThis.requestAnimationFrame=cb=>{frames.set(++key,cb);return key};
globalThis.cancelAnimationFrame=id=>frames.delete(id);
await import('../build/folia/runtime/stage.js');
const stage=window.YinliStage;
assert.equal(stage.state,'idle');
assert.throws(()=>stage.select('lumiere'),/No timeline/);
function simulate(rate){
    stage.limit(rate);
    let updates=0;
    let handle;
    const render=()=>{updates++;handle=requestAnimationFrame(render)};
    handle=requestAnimationFrame(render);
    for(let i=0;i<120;i++){
        assert.equal(frames.size,1);
        const [[id,cb]]=frames;
        frames.delete(id);
        cb(1000+i*1000/120);
    }
    cancelAnimationFrame(handle);
    assert.equal(frames.size,0);
    assert.equal(updates,rate);
}
simulate(60);
simulate(30);
simulate(60);
// Substitute only the UI component so the production bridge, clock and mode selection
// can run in Node. On-device tests cover real WebGL and the native list.
const {registerHooks}=await import('node:module');
const {readFileSync}=await import('node:fs');
const entry=new URL('../build/folia/runtime/stage.js',import.meta.url);
const matches=[...readFileSync(entry,'utf8').matchAll(/import\("(\.\/chunk-[A-Z0-9]+\.js)"\)/g)];
const style=matches.map(m=>new URL(m[1],entry)).find(url=>readFileSync(url,'utf8').includes(' as mount'));
assert.ok(style);
let now=0;
globalThis.performance={now:()=>now};
const log=[], themes=[];
globalThis.testMount=(host,track,clock,theme,speed,ready)=>{
    log.push(['start',track.style,track.lines]);themes.push(theme);
    ready();
    return {destroy:()=>log.push(['destroy',track.style]),
        setPaused:paused=>log.push(['paused',paused,clock.get()]),
        requestFrame:()=>log.push(['seek',clock.get()])};
};
const hooks=registerHooks({load(url,context,next){
    if(url===style.href)return {format:'module',shortCircuit:true,source:'export const mount=globalThis.testMount'};
    return next(url,context);
}});
const lines=[{fullText:'test'}];
stage.clock(2000,1);
await stage.load({style:'classic',lines,seed:'test'});
assert.equal(stage.state,'ready');
await stage.select('partita');
assert.deepEqual(log.slice(0,3),[['start','classic',lines],['destroy','classic'],['start','partita',lines]]);
assert.strictEqual(log[2][2],lines);
now=100;
stage.clock(2100,0);
stage.clock(3600,0);
stage.clock(3600,1);
assert.deepEqual(log.slice(3),[['paused',true,2.1],['seek',3.6],['paused',false,3.6]]);
stage.stop();
assert.equal(stage.state,'idle');
assert.throws(()=>stage.select('sonnet'),/No timeline/);
const message=events.get('message');
const special=`\u2028\u2029 " ' </script> \\ \n 🌙`;
const data=JSON.stringify({style:'classic',lines:[{fullText:special}],seed:'test'});
message({source:window,data});
assert.equal(stage.state,'idle');
message({source:null,data});
await new Promise(resolve=>setImmediate(resolve));
assert.equal(stage.state,'ready');
assert.deepEqual(log.at(-1),['start','classic',[{fullText:special}]]);
message({source:null,data:'bad'});
assert.equal(stage.state,'ready');
stage.stop();
message({source:null,data:'bad'});
assert.equal(stage.state,'failed');
stage.stop();
const palette={base:'#0c263b',text:'#e9f5ff',sub:'#c3e1fa',light:'#7ac4ff'};
await stage.load({style:'classic',lines,palette});
await stage.select('partita');
for(const theme of themes.slice(-2))assert.deepEqual([theme.backgroundColor,theme.primaryColor,theme.secondaryColor,theme.accentColor],Object.values(palette));
await stage.load({style:'classic',lines,palette:{...palette,base:'red'}});
assert.equal(themes.at(-1).backgroundColor,'#101523');
await stage.load({style:'classic',lines,tone:'ice'});
assert.equal(themes.at(-1).backgroundColor,'#0c1626');
await stage.load({style:'classic',lines});
assert.equal(themes.at(-1).backgroundColor,'#101523');
stage.stop();
hooks.deregister();
console.log('PASS stage palette, style reuse, invalid input, fixed tone and reset');
console.log('PASS Folia frame limits 60 → 30 → 60 on 120 Hz, cancellation, style reuse, pause, seek and timeline messages');
