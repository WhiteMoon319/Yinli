// SPDX-License-Identifier: AGPL-3.0-only
import React from 'react';
import {createRoot} from 'react-dom/client';
import {motionValue} from 'framer-motion';
const choices={
 fluid:()=>import('../vendor/src/components/visualizer/backgrounds/common/FluidBackground'),
 geometric:()=>import('../vendor/src/components/visualizer/backgrounds/common/GeometricBackground'),
 monet:()=>import('../vendor/src/components/visualizer/backgrounds/monet/MonetBackgroundLayer'),
 nomand:()=>import('../vendor/src/components/visualizer/backgrounds/nomand/NomandBackgroundLayer'),
 latent:()=>import('../vendor/src/components/visualizer/backgrounds/latent/LatentBackground'),
 sora:()=>import('../vendor/src/components/visualizer/backgrounds/sora/SoraBackground'),
};
// Isolate the backdrop's first-frame reports from the lyric renderer.
export async function backdrop(node:HTMLElement,data:any,theme:any,live:()=>boolean,paused:()=>boolean){
 let mode=data.background;
 if(mode==='auto')mode=data.style==='monet' && data.coverUrl?'monet':'fluid';
 if(['ascii','nomand','monet'].includes(mode)&&!data.coverUrl)mode='fluid';
 const loader=choices[mode==='ascii'?'nomand':mode as keyof typeof choices];
 if(!loader)return;
 let Layer=(await loader()).default;
 const Fluid=(await choices.fluid()).default;
 if(!live())return;
 const zero=motionValue(0);
 const props={theme,seed:data.seed,coverUrl:data.coverUrl,audioPower:zero,isDaylight:false,
   audioBands:{bass:zero,lowMid:zero,mid:zero,vocal:zero,treble:zero,spectrum:motionValue(new Uint8Array(128))},
   tuning:mode==='ascii'?{effect:'ascii'}:undefined};
 let closed=false;
 const root=createRoot(node,{onUncaughtError:e=>{console.warn('Backdrop',e);fallback()}});
 function fallback(){
   if(closed||!live()||Layer===Fluid)return;
   Layer=Fluid;node.dataset.mode='fluid';queueMicrotask(()=>{if(live()&&!closed)render()});
 }
 function render(){root.render(React.createElement(Layer as any,{...props,paused:paused(),staticMode:mode==='monet'&&paused()}))}
 // Keep the lyric scene live if an optional WebGL layer cannot acquire its own context.
 const lost=(event:Event)=>{
   if(event.target instanceof HTMLCanvasElement && node.contains(event.target))fallback();
 };
 node.addEventListener('webglcontextlost',lost,true);
 node.addEventListener('webglcontextcreationerror',lost,true);
 node.dataset.mode=mode;render();
 return {render,fallback,destroy(){closed=true;node.removeEventListener('webglcontextlost',lost,true);node.removeEventListener('webglcontextcreationerror',lost,true);root.unmount();delete node.dataset.mode}};
}
