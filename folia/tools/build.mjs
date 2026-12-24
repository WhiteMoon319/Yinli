// esbuild equivalent of Vite's two local image globs. No external assets at runtime.
import {build} from 'esbuild';
import {readFileSync,writeFileSync,readdirSync,rmSync} from 'node:fs';
import {resolve,dirname} from 'node:path';
rmSync('dist',{recursive:true,force:true});
const result=await build({entryPoints:['stage.ts'],outdir:'dist',bundle:true,minify:true,metafile:true,splitting:true,
 assetNames:'media-[hash]',loader:{'.png':'file','.fpx':'file'},target:'chrome110',format:'esm',jsx:'automatic',nodePaths:[resolve('node_modules')],legalComments:'eof',
 alias:{'@':resolve('../src')},chunkNames:'chunk-[hash]',logLimit:0,
 define:{'import.meta.env.BASE_URL':'"./"','import.meta.env.DEV':'false','process.env.NODE_ENV':'"production"'},
 plugins:[{name:'yinli',setup(b){
   b.onResolve({filter:/^\.\/nebbiaStrokes$/},()=>({path:resolve('strokeIndex.ts')}));
   b.onResolve({filter:/\.fpx\?url$/},({path,resolveDir})=>({path:resolve(resolveDir,path.slice(0,-4))}));
   b.onLoad({filter:/\/(avatar|emo)Images\.ts$/},({path})=>{
     const dir=path.endsWith('avatarImages.ts')?'avatar':'emo';
     const images=readdirSync(resolve(dirname(path),dir)).filter(f=>f.endsWith('.png')).sort().map(f=>`./${dir}/${f}`);
     return {loader:'ts',contents:readFileSync(path,'utf8').replace(/import\.meta\.glob<[\s\S]*?\);/,`{${images.map(f=>`'${f}':{default:require('${f}')}`).join(',')}};`)};
   });
   b.onResolve({filter:/(^react-i18next|\/(ttml|kitTheme|Tooltip|gpuActivity|surfaceShowing|useVideoLayerSettingsStore|useVisualizerAssetStore|useStatusMessageStore|monetPortraitImage|temperaLayerImages|i18n\/config|lucideIconResolver|motionSignals|fontStrokes|beatFxLive|drumHits|vocalEnvelope|useVisualizerSettingsStore|useAppViewStore|usePlayerChrome|VisualizerBackdrop|stageLayers|usePlayerBottomBarBottomPx|beatEffects|MachiCameraBar|registries\/tunings))$/},()=>({path:resolve('adapter.ts')}));
 }}]});
writeFileSync('meta.json',JSON.stringify(result.metafile));
