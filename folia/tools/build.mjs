// esbuild equivalent of Vite's two local image globs. No external assets at runtime.
import {build} from 'esbuild';
import {readFileSync,writeFileSync,readdirSync,rmSync} from 'node:fs';
import {resolve,dirname} from 'node:path';
rmSync('dist',{recursive:true,force:true});
const worker=await build({entryPoints:['../vendor/src/components/visualizer/monet/monetBackground.worker.ts'],bundle:true,minify:true,write:false,target:'chrome110',format:'iife'});
const result=await build({entryPoints:['stage.ts'],outdir:'dist',bundle:true,minify:true,metafile:true,splitting:true,
 assetNames:'media-[hash]',loader:{'.css':'empty','.png':'file','.fpx':'file'},target:'chrome110',format:'esm',jsx:'automatic',nodePaths:[resolve('node_modules')],legalComments:'eof',
 alias:{'@':resolve('../vendor/src')},chunkNames:'chunk-[hash]',logLimit:0,
 define:{'import.meta.env.BASE_URL':'"./"','import.meta.env.DEV':'false','process.env.NODE_ENV':'"production"'},
 plugins:[{name:'yinli',setup(b){
   // A paused Android seek may mount a word after the last clock event.
   b.onLoad({filter:/\/GlowWord\.tsx$/},({path})=>{
     const source=readFileSync(path,'utf8');
     const original="useState<'waiting' | 'active' | 'passed'>('waiting')";
     if(!source.includes(original))throw Error('Unknown word state initializer');
     return {loader:'tsx',contents:source.replace(original,`useState<'waiting' | 'active' | 'passed'>(()=>{
       const now=currentTime.get();
       return now<word.startTime-renderProfile.wordLookahead?'waiting':now>getGlowWordActiveEndTime(word,renderProfile)?'passed':'active';
     })`)};
   });
   // A newly mounted chunk has no previous clock change to reveal it on a paused seek.
   b.onLoad({filter:/\/PartitaChunk\.tsx$/},({path})=>{
     const src=readFileSync(path,'utf8');
     const original="useState<'waiting' | 'active' | 'passed'>('waiting')";
     if(!src.includes(original))throw Error('Unknown Partita chunk initializer');
     return {loader:'tsx',contents:src.replace(original,`useState<'waiting' | 'active' | 'passed'>(()=>{
       const t=currentTime.get();
       return t<chunkWords[0].startTime-renderProfile.wordLookahead?'waiting':
         t>getGlowWordActiveEndTime(chunkWords[chunkWords.length-1],renderProfile)?'passed':'active';
     })`)};
   });
   // Fume normally needs multiple playing frames to reach a new line. Paint paused seeks once.
   b.onLoad({filter:/\/fumeCameraStep\.ts$/},({path})=>{
     const src=readFileSync(path,'utf8'), marker='const retargetElapsed =';
     if(!src.includes(marker))throw Error('Unknown Fume camera');
     return {loader:'ts',contents:src.replace(marker,`if(input.paused){
       state.retarget.startedAt=time-state.retarget.duration;
       state.retarget.bridgeMode='none';
       Object.assign(state.camera,{x:targetCameraX,y:targetCameraY,scale:targetCameraScale,
         focusX:targetCameraX,focusY:targetCameraY,focusScale:targetCameraScale,velocityX:0,velocityY:0,velocityScale:0});
       return {overviewTextRestoreProgress:shouldShowOverview?1:0};
     }
     ${marker}`)};
   });
   b.onLoad({filter:/\/useFumeCanvasStage\.ts$/},({path})=>{
     const src=readFileSync(path,'utf8'), line='lineIndex: driver.getLineIndex(),', dispose='window.cancelAnimationFrame(frameId);';
     if(!src.includes(line)||!src.includes(dispose)||!src.includes('        draw();'))throw Error('Unknown Fume canvas');
     return {loader:'ts',contents:src.replace(line,`paused, lineIndex: paused ? -1 : driver.getLineIndex(),`)
       .replace('        draw();',`        draw();
        const off=paused ? currentTime.on('change',()=>{
          cancelAnimationFrame(frameId);frameId=requestAnimationFrame(draw);
        }) : undefined;`)
       .replace(dispose,`off?.();${dispose}`)};
   });
   b.onLoad({filter:/\/monetBackgroundPipeline\.ts$/},({path})=>{
     const src=readFileSync(path,'utf8');
     const original="new URL('./monetBackground.worker.ts', import.meta.url)";
     if(!src.includes(original))throw Error('Unrecognized worker entry');
     const script=JSON.stringify(worker.outputFiles[0].text);
     return {loader:'ts',contents:`const paintURL=URL.createObjectURL(new Blob([${script}],{type:'text/javascript'}));\n`+src.replace(original,'paintURL')};
   });
   b.onResolve({filter:/^\.\/nebbiaStrokes$/},()=>({path:resolve('strokeIndex.ts')}));
   b.onResolve({filter:/\.fpx\?url$/},({path,resolveDir})=>({path:resolve(resolveDir,path.slice(0,-4))}));
   b.onLoad({filter:/\/(avatar|emo)Images\.ts$/},({path})=>{
     const dir=path.endsWith('avatarImages.ts')?'avatar':'emo';
     const images=readdirSync(resolve(dirname(path),dir)).filter(f=>f.endsWith('.png')).sort().map(f=>`./${dir}/${f}`);
     return {loader:'ts',contents:readFileSync(path,'utf8').replace(/import\.meta\.glob<[\s\S]*?\);/,`{${images.map(f=>`'${f}':{default:require('${f}')}`).join(',')}};`)};
   });
   b.onResolve({filter:/(^react-i18next|\/(useReducedMotionFor|ttml|kitTheme|Tooltip|gpuActivity|surfaceShowing|useVideoLayerSettingsStore|useVisualizerAssetStore|useStatusMessageStore|monetPortraitImage|temperaLayerImages|i18n\/config|lucideIconResolver|motionSignals|fontStrokes|beatFxLive|drumHits|vocalEnvelope|useVisualizerSettingsStore|useAppViewStore|usePlayerChrome|VisualizerBackdrop|stageLayers|usePlayerBottomBarBottomPx|beatEffects|MachiCameraBar|registries\/tunings))$/},()=>({path:resolve('adapter.ts')}));
   // Resolve bare dependencies from the locked toolchain even inside a larger Node workspace.
   b.onResolve({filter:/^[^./]/},args=>{
     if(!args.importer.includes('/vendor/src/')||args.path.startsWith('@/'))return;
     return b.resolve(args.path,{resolveDir:resolve('.'),kind:args.kind});
   });
 }}]});
writeFileSync('meta.json',JSON.stringify(result.metafile));
