// SPDX-License-Identifier: AGPL-3.0-only
import React from 'react';
import {createRoot} from 'react-dom/client';
import {motionValue} from 'framer-motion';
import {FirstFrameContext} from '../src/components/visualizer/styleTransition/firstFrame';
const loaders:Record<string,()=>Promise<any>>={
  cadenza:()=>import('../src/components/visualizer/cadenza/VisualizerCadenza'),
  cappella:()=>import('../src/components/visualizer/cappella/VisualizerCappella'),
  claddagh:()=>import('../src/components/visualizer/claddagh/VisualizerCladdagh'),
  classic:()=>import('../src/components/visualizer/classic/Visualizer'),
  diorama:()=>import('../src/components/visualizer/diorama/VisualizerDiorama'),
  fume:()=>import('../src/components/visualizer/fume/VisualizerFume'),
  hanabi:()=>import('../src/components/visualizer/hanabi/VisualizerHanabi'),
  machi:()=>import('../src/components/visualizer/machi/VisualizerMachi'),
  metaphor:()=>import('../src/components/visualizer/metaphor/VisualizerMetaphor'),
  monet:()=>import('../src/components/visualizer/monet/VisualizerMonet'),
  partita:()=>import('../src/components/visualizer/partita/VisualizerPartita'),
  pendolo:()=>import('../src/components/visualizer/pendolo/VisualizerPendolo'),
  still:()=>import('../src/components/visualizer/still/VisualizerStill'),
  tempera:()=>import('../src/components/visualizer/tempera/VisualizerTempera'),
  tilt:()=>import('../src/components/visualizer/tilt/VisualizerTilt'),
  tune:()=>import('../src/components/visualizer/tune/VisualizerTune'),
};
export async function mount(host:HTMLElement,data:any,clock:any,theme:any,speed:()=>number,ready:()=>void,fail:(e:any)=>void){
 const {style,lines,title,artist,seed,duration}=data;
 const {default:Renderer}=await loaders[style]();
 const extra:any={};
 if(style==='monet')extra.monetTuning={...(await import('../src/types')).DEFAULT_MONET_TUNING,portraitSource:'none'};
 if(style==='hanabi')extra.hanabiTuning=(await import('../src/components/visualizer/hanabi/types')).DEFAULT_HANABI_TUNING;
 if(style==='machi')extra.machiTuning=(await import('../src/components/visualizer/machi/types')).DEFAULT_MACHI_TUNING;
 if(style==='metaphor')extra.metaphorTuning=(await import('../src/components/visualizer/metaphor/types')).DEFAULT_METAPHOR_TUNING;
 if(style==='tune')Object.assign(extra,(await import('../src/components/visualizer/tune/tuning')).defaults);
 const root=createRoot(host,{onUncaughtError:fail}),currentTime=motionValue(clock.get()),zero=motionValue(0);
 const audioBands={bass:zero,lowMid:zero,mid:zero,vocal:zero,treble:zero,spectrum:motionValue(new Uint8Array(128))};
 const props={...extra,currentTime,lines,theme,audioBands,audioPower:zero,seed,duration,songTitle:title,songArtist:artist,songAlbum:'',showText:true,lyricsFontScale:1,isPlayerChromeHidden:true,hideTranslationSubtitle:true,showSubtitleTranslation:false,visualizerTunings:{},temperaLayerImageAssets:[]};
 let frame=0,prior=-2,paused=false,shown=false;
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
   if(prior>=-1 && paused===!speed() && (prior<0 || t>=lines[prior].startTime)
       && (prior+1===lines.length || t<lines[prior+1].startTime))return;
   let lo=0,hi=lines.length;
   while(lo<hi){const mid=(lo+hi)>>>1;if(lines[mid].startTime<=t)lo=mid+1;else hi=mid}
   const index=lo-1;
   if(index!==prior||paused!==!speed()){
     prior=index;paused=!speed();root.render(React.createElement(FirstFrameContext.Provider,{value:report},React.createElement(Renderer,{...props,currentLineIndex:index,paused})));
   }
   if(!shown&&!claimed&&host.firstElementChild)report.drawn();
 }
 function tick(){render();if(speed()||!shown)frame=requestAnimationFrame(tick)}
 function requestFrame(){cancelAnimationFrame(frame);frame=requestAnimationFrame(tick)}
 requestFrame();
 return {requestFrame,setPaused:requestFrame,destroy(){cancelAnimationFrame(frame);root.unmount()}};
}
