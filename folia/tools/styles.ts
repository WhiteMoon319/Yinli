// SPDX-License-Identifier: AGPL-3.0-only
import React from 'react';
import {createRoot} from 'react-dom/client';
import {motionValue} from 'framer-motion';
import {FirstFrameContext} from '../vendor/src/components/visualizer/styleTransition/firstFrame';
const loaders:Record<string,()=>Promise<any>>={
  cadenza:()=>import('../vendor/src/components/visualizer/cadenza/VisualizerCadenza'),
  cappella:()=>import('../vendor/src/components/visualizer/cappella/VisualizerCappella'),
  claddagh:()=>import('../vendor/src/components/visualizer/claddagh/VisualizerCladdagh'),
  classic:()=>import('../vendor/src/components/visualizer/classic/Visualizer'),
  diorama:()=>import('../vendor/src/components/visualizer/diorama/VisualizerDiorama'),
  fume:()=>import('../vendor/src/components/visualizer/fume/VisualizerFume'),
  hanabi:()=>import('../vendor/src/components/visualizer/hanabi/VisualizerHanabi'),
  machi:()=>import('../vendor/src/components/visualizer/machi/VisualizerMachi'),
  metaphor:()=>import('../vendor/src/components/visualizer/metaphor/VisualizerMetaphor'),
  monet:()=>import('../vendor/src/components/visualizer/monet/VisualizerMonet'),
  partita:()=>import('../vendor/src/components/visualizer/partita/VisualizerPartita'),
  pendolo:()=>import('../vendor/src/components/visualizer/pendolo/VisualizerPendolo'),
  still:()=>import('../vendor/src/components/visualizer/still/VisualizerStill'),
  tempera:()=>import('../vendor/src/components/visualizer/tempera/VisualizerTempera'),
  tilt:()=>import('../vendor/src/components/visualizer/tilt/VisualizerTilt'),
  tune:()=>import('../vendor/src/components/visualizer/tune/VisualizerTune'),
};
export async function mount(host:HTMLElement,data:any,clock:any,theme:any,speed:()=>number,ready:()=>void,fail:(e:any)=>void){
 const {style,title,artist,seed,duration}=data;
 const lines=style==='still'?data.lines.map((l:any)=>({...l,translation:[l.romanization,l.translation].filter(Boolean).join(' · ')})):data.lines;
 const {default:Renderer}=await loaders[style]();
 const extra:any={};
 if(style==='monet')extra.monetTuning={...(await import('../vendor/src/types')).DEFAULT_MONET_TUNING,portraitSource:data.coverUrl?'cover':'none'};
 if(style==='hanabi')extra.hanabiTuning=(await import('../vendor/src/components/visualizer/hanabi/types')).DEFAULT_HANABI_TUNING;
 if(style==='machi'){
   const m=await import('../vendor/src/components/visualizer/machi/types');
   extra.machiTuning={...m.DEFAULT_MACHI_TUNING,quality:{...m.DEFAULT_MACHI_QUALITY,...m.MACHI_QUALITY_PRESETS[window.innerWidth<500?"low":"balanced"]}};
 }
 if(style==='metaphor')extra.metaphorTuning=(await import('../vendor/src/components/visualizer/metaphor/types')).DEFAULT_METAPHOR_TUNING;
 if(style==='tune')Object.assign(extra,(await import('../vendor/src/components/visualizer/tune/tuning')).defaults);
 const root=createRoot(host,{onUncaughtError:fail}),currentTime=motionValue(clock.get()),zero=motionValue(0);
 const audioBands={bass:zero,lowMid:zero,mid:zero,vocal:zero,treble:zero,spectrum:motionValue(new Uint8Array(128))};
 const roman=lines.some((l:any)=>l.romanization),translated=lines.some((l:any)=>l.translation);
 const mode=roman?(translated?'both':'romanization'):(translated?'translation':'none');
 const layout=(mode==='both'?'romanization+translation':mode)+'|only';
 const props:any={...extra,coverUrl:data.coverUrl,isPreviewMode:true,subtitleContentMode:mode,subtitleOverlayOpacity:1,subtitleOverlayLayout:layout,currentTime,lines,theme,audioBands,audioPower:zero,seed,duration,songTitle:title,songArtist:artist,songAlbum:data.album??'',showText:true,lyricsFontScale:1,isPlayerChromeHidden:true,hideTranslationSubtitle:mode==='none',showSubtitleTranslation:translated,visualizerTunings:{},temperaLayerImageAssets:[]};
 let frame=0,prior=-2,paused=false,shown=false;
 let dirty=true;
 const resize=new ResizeObserver(()=>{dirty=true;requestFrame()});
 resize.observe(host);
 let claimed=false;
 const report={claim(){claimed=true},drawn(){
   if(shown)return;
   shown=true;
   requestAnimationFrame(()=>{
     if(['hanabi','tempera','metaphor','machi','tune'].includes(style)&&!host.querySelector('canvas'))fail('missing canvas');
     else ready();
   });
 }};
 function render(){
   const t=clock.get();currentTime.set(t);
   // Most frames stay inside a single lyric. Search only at a boundary or on a seek.
   if(!dirty && prior>=-1 && paused===!speed() && (prior<0 || t>=lines[prior].startTime)
       && (prior+1===lines.length || t<lines[prior+1].startTime))return;
   let lo=0,hi=lines.length;
   while(lo<hi){const mid=(lo+hi)>>>1;if(lines[mid].startTime<=t)lo=mid+1;else hi=mid}
   const index=lo-1;
   if(dirty||index!==prior||paused!==!speed()){
     dirty=false;
     if(style==='partita'){
       const offset=Math.min(100,host.clientWidth*.058);
       props.partitaTuning={staggerMin:offset*.35,staggerMax:offset,avoidOverlap:true};
     }
     if(style==='hanabi')props.lyricsFontScale=Math.min(1,Math.max(.65,host.clientHeight/340));
     if(style==='cappella')props.lyricsFontScale=host.clientHeight<260 ? .84 : 1;
     if(style==='classic'||style==='partita'){
       // The desktop minimum font assumes a much wider box. Constrain long, unbroken tokens too.
       const room=host.clientWidth;
       const longest=Math.max(1,...(lines[index]?.words??[]).map((w:any)=>Array.from(w.text).length));
       const scale=Math.min(1,Math.max(.46,room/640),Math.max(.34,room/(longest*51)));
       props.lyricsFontScale=scale;
       props.subtitleFontScale=Math.min(1,Math.max(.74,room/570))/scale;
     }
     prior=index;paused=!speed();root.render(React.createElement(FirstFrameContext.Provider,{value:report},React.createElement(Renderer,{...props,currentLineIndex:index,paused})));
   }
 }
 function tick(){
   render();
   // A paused document may commit after render() has begun skipping unchanged times.
   if(!shown&&!claimed&&host.firstElementChild)report.drawn();
   if(speed()||!shown)frame=requestAnimationFrame(tick);
 }
 function requestFrame(){cancelAnimationFrame(frame);frame=requestAnimationFrame(tick)}
 requestFrame();
 return {requestFrame,setPaused:requestFrame,destroy(){resize.disconnect();cancelAnimationFrame(frame);root.unmount()}};
}
