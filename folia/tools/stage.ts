// SPDX-License-Identifier: AGPL-3.0-only
// 2026-12-24: Yinli standalone Android host for Folia's original visualizers.

import {setGlobalVisualizerFrameRate} from '../src/utils/frameRateLimiter';

// Keep exactly one timeline. A style switch never needs a second Android serialization.
let track:any=null,frameLimit=0;
let stamp=0,anchor=0,speed=0,generation=0,instance:any=null;
const currentTime={get:()=>anchor+Math.max(0,performance.now()-stamp)*speed/1000};
const zero={get:()=>0},audioBands={bass:zero,lowMid:zero,mid:zero,vocal:zero,treble:zero,spectrum:{get:()=>[]}};
const host=document.getElementById('stage')!;
const api={
 state:'idle',error:'',
 limit(fps:30|60){
   if(frameLimit===fps)return;
   frameLimit=fps;
   // The desktop preferences list starts at 60. Its RAF scheduler accepts any positive Hz.
   setGlobalVisualizerFrameRate(fps as Parameters<typeof setGlobalVisualizerFrameRate>[0]);
 },
 select(style:string){
   if(!track)throw Error('No timeline');
   return api.load({...track,style});
 },
 clock(ms:number,rate:number){
   const changed=(speed>0)!==(rate>0);
   anchor=Math.max(0,ms)/1000;stamp=performance.now();speed=rate;
   if(instance && changed){
     if(instance.setPaused)instance.setPaused(!rate);else instance.setPlayback(!rate,false);
   }
   if(!rate&&!changed){instance?.requestFrame?.();instance?.renderOnce?.()}
 },
 stop(){generation++;track=null;api.state='idle';const old=instance;instance=null;old?.destroy();host.replaceChildren()},
 async load(data:any){
  api.stop();track=data;api.state='loading';api.error='';const token=generation;
  try{
   const {style,seed,lines,title,artist}=data;
   const theme={name:'Yinli',backgroundColor:'#101523',primaryColor:'#fff0d6',accentColor:'#ffc768',secondaryColor:'#b9c6f5',fontStyle:'serif',animationIntensity:'normal',wordColors:[],lyricsIcons:[]};
   const input={host,currentTime,audioBands,audioPower:zero,staticMode:false,antialias:false,renderScale:1,paused:speed===0,showText:true};
   // Start fetching Pixi alongside the selected program, never on text-only styles.
   const initialAnchor=anchor;
   let engine:any;
   if(style==='lumiere'){
    const [{LumierePixiRuntime},{compileLumiereProgram},{DEFAULT_LUMIERE_TUNING}]=await Promise.all([import('../src/components/visualizer/lumiere/createLumierePixiRuntime'),import('../src/components/visualizer/lumiere/lumiereProgram'),import('../src/types'),import('pixi.js')]);
    const program=compileLumiereProgram(lines,seed,{},{duration:data.duration,seamless:true});
    engine=await LumierePixiRuntime.create({...input,song:{seed,theme,program},tuning:{...DEFAULT_LUMIERE_TUNING,themeIcons:false},metadata:{title,artist}});
   }else if(style==='sonnet'){
    const [{SonnetPixiRuntime},{compileSonnetProgram},{DEFAULT_SONNET_TUNING}]=await Promise.all([import('../src/components/visualizer/sonnet/createSonnetPixiRuntime'),import('../src/components/visualizer/sonnet/sonnetProgram'),import('../src/types'),import('pixi.js')]);
    const program=compileSonnetProgram(lines,seed);
    engine=await SonnetPixiRuntime.create({...input,songSeed:seed,theme,program,tuning:DEFAULT_SONNET_TUNING,antialiasMode:'off',smartBeatEnabled:false,lyricsFontScale:1,transparentBackground:false,songTitle:title,songArtist:artist,modulation:{}});
   }else if(style==='nebbia'){
    const [{NebbiaRuntime},{DEFAULT_NEBBIA_TUNING}]=await Promise.all([import('../src/components/visualizer/nebbia/createNebbiaRuntime'),import('../src/components/visualizer/nebbia/types')]);
    engine=new NebbiaRuntime({host,scene:'night',glass:'rain',seeThrough:false,currentTime,vocal:zero,
      onFirstFrame(){if(token===generation&&api.state==='loading')api.state='ready'},onFailed(){if(token===generation)fail('WebGL')},onRestored(){}},theme,{...DEFAULT_NEBBIA_TUNING,doodle:0,credits:false},1);
    engine.setSong({seed,lines,title,artist});engine.setPlayback(!speed,false);
   }else {
    const {mount}=await import('./styles');
    engine=await mount(host,data,currentTime,theme,()=>speed,()=>{if(token===generation && api.state==='loading')api.state='ready'},(e:any)=>{if(token===generation)fail(e)});
    if(token!==generation){engine.destroy();return}
    instance=engine;return;
   }
   if(token!==generation){engine.destroy();return}
   instance=engine;
   if(style!=='nebbia'){
     // Both Pixi install() promises resolve after renderer.render(stage). A second draw and
     // two further RAFs here used to delay visibility, especially when throttled to 30 Hz.
     if(input.paused!==!speed)engine.setPaused(!speed);
     else if(!speed && initialAnchor!==anchor)engine.renderOnce();
     if(!host.querySelector('canvas'))throw Error('Missing stage canvas');
     if(api.state==='loading')api.state='ready';
   }
  }catch(e){if(token===generation)fail(e)}
 }
};
function fail(error:any){api.error=String(error?.stack??error).slice(0,600);api.state='failed'}
// Native WebView.postWebMessage has no Window sender. Keep the timeline out of JS source.
addEventListener('message', event=>{
 if(event.source!==null || typeof event.data!=='string' || api.state!=='idle')return;
 try { void api.load(JSON.parse(event.data)); } catch(e) { fail(e); }
});
addEventListener('error',event=>fail(event.error??event.message));
addEventListener('unhandledrejection',event=>fail(event.reason));
(window as any).YinliStage=api;
