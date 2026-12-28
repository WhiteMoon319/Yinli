// SPDX-License-Identifier: AGPL-3.0-only
// Yinli has a playback clock but no Folia library, audio analysis, custom fonts or icon packs.
export const beatImpact={get:()=>0}, downbeatImpact=beatImpact;
export const getBeatEffectStrength=()=>0, getBeatFxEvents=()=>[], getBeatFxHeard=()=>({time:0}),
    isBeatEffectPlaying=()=>false, isBeatFxReady=()=>false;
export const getDrumHits=()=>null, getVocalEnvelope=()=>null, VOCAL_FPS=100, DRUM_KICK=1,
    vocalEnvelopeEnergy=()=>0;
export const loadLucideIcons=async()=>{}, resolveLucideIconNames=()=>[], resolveLucideIconNode=()=>null,
    resolveLucideIcon=()=>null;
export const fontStrokesKeyOf=()=>null, getFontStrokes=()=>null, isModelChar=()=>false,
    registerFontStrokesConsumer=()=>()=>{}, subscribeFontStrokes=()=>()=>{};
export const getBeatFxLastBeat=()=>null, getBeatFxLastDownbeat=()=>null, getBeatFxRotationSign=()=>1, isBeatFxHearing=()=>false;
import { createContext } from 'react';
// Android mounts the shared backdrop beside the lyric host. The shell must not paint a second copy.
export const VisualizerBackdropContext=createContext({pointerArea:null});
export const FoliumStageLayerSlot=()=>null, VisualizerBackdropLayers=()=>null;
export const usePlayerChrome=()=>({pointer:{},backButton:null});
export const useReducedMotionFor=()=>matchMedia("(prefers-reduced-motion: reduce)").matches;
export const usePlayerSubtitleBottomPx=()=>"var(--subtitle-bottom,12px)",usePlayerSubtitleYieldsToDock=()=>false;
export const useAppViewStore=(select:any)=>select({view:'preview'});
const settings={lyricRenderQuality:{scale:1,antialias:'off'},smartBeatEnabled:false};
export const useVisualizerSettingsStore=Object.assign((select:any)=>select(settings),{getState:()=>settings,subscribe:()=>()=>{}});
const translation={t:(key:string)=>key==='ui.noLyrics'?'暂无歌词':''};
export const useTranslation=()=>translation;
export default function CameraBar(){return null}
export const useVideoLayerSettingsStore=useVisualizerSettingsStore,useVisualizerAssetStore=useVisualizerSettingsStore;
export const isGpuAnalysisActive=()=>false,useSurfaceShowing=()=>false,loadTemperaLayerImageBlobs=async()=>[];
export const SettingsKitThemeContext=createContext(null), Tooltip=({children}:any)=>children;
export const setStatusMessage=()=>{},isSupportedMonetPortraitFile=()=>false,buildStoredMonetPortraitImage=()=>null,saveMonetPortraitImage=async()=>{},clearMonetPortraitImage=async()=>{};
export const getLucideIconRevision=()=>0,subscribeLucideIcons=()=>()=>{},getLucideIconStatus=()=> 'missing';
export class TTMLParser {constructor(){throw Error('Expected timed lines from Android')}}
export const BEAT_EFFECT_IDS={},beatEffectPartId=(id:string)=>id,DRUM_HAT=4,DRUM_SNARE=2;
export const getBeatFxBeatPeriod=()=>0,getBeatFxFiredCounts=()=>({beats:0,downbeats:0}),getBeatFxIntensities=()=>({beat:0,downbeat:0}),getBeatFxTrackScale=()=>1;
export const normalizeFontStrokesWeight=(w:number)=>w,smartBeatActive=()=>false;
