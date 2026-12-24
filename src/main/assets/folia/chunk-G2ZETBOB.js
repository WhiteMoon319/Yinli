import{a as me,b as hr,d as W}from"./chunk-5KBZNL2Q.js";import{b as en}from"./chunk-QOTLIJWR.js";import{i as Ne,j as ft}from"./chunk-BKAKSKLC.js";import{b as fn,c as bn}from"./chunk-EFWXYYAV.js";import{f as tn}from"./chunk-YKDTDXEY.js";import{d as rn}from"./chunk-C4DUCS7G.js";import{aa as Ie,b as lt,ba as ie,c as cr,g as se,h as nn,i as Be,j as _e,k as on,l as ht,m as ct,n as ur,o as sn,p as ut,q as an,r as mt,s as ln,u as hn,v as cn,w as je,x as un,y as mn}from"./chunk-HH6X7Z6O.js";import"./chunk-H54HKLXU.js";import{c as Qr}from"./chunk-TDP3TBQ2.js";import{c as Zr}from"./chunk-SDSWTKA7.js";import"./chunk-OOJM4CTU.js";var De="icon:",Pe=s=>s.startsWith(De),bt={"\u2764":"Heart","\u2665":"Heart","\u{1F497}":"Heart","\u2B50":"Star","\u2605":"Star","\u2606":"Star","\u{1F319}":"Moon","\u2600":"Sun","\u{1F31E}":"Sun","\u{1F3B5}":"Music","\u266A":"Music2","\u{1F3B6}":"Music","\u{1F338}":"Flower","\u273F":"Flower2","\u{1F337}":"Flower2","\u2728":"Sparkles","\u2601":"Cloud","\u{1F327}":"CloudRain","\u2602":"Umbrella","\u2614":"Umbrella","\u{1F431}":"Cat","\u{1F60A}":"Smile","\u{1F642}":"Smile","\u2744":"Snowflake","\u{1F343}":"Leaf","\u{1F33F}":"Leaf","\u{1FAB6}":"Feather"},pn=["Heart","Star","Moon","Music","Flower","Sparkles","CloudRain","Umbrella","Smile","Leaf"],dn=s=>{let e=new Set;for(let t of s)for(let r of t.fullText.replace(/[️‍]/g,""))bt[r]&&e.add(bt[r]);return[...e]},os=s=>{let e=s.replace(/[️‍]/g,"");return bt[e]?De+bt[e]:e},ss=(s,e,t)=>{let r=[],o=0;for(let l of e)r.push(o),o+=l.length;let n=l=>{let a=0;for(;a+1<r.length&&r[a+1]<=l;)a+=1;return a},i=[];for(let l of en(s)){if(!l.segment.trim())continue;let a=n(l.index),h=n(l.index+l.segment.length-1),c=[];for(let u=a;u<=h;u+=1)t[u].ch.trim()&&(Pe(t[u].ch)?(c.length&&i.push(c),i.push([u]),c=[]):c.push(u));c.length&&i.push(c)}return i},yn=(s,e,t,r)=>{let o=me(String(e));return s.map((n,i)=>{let l=Zr(n),a=l.map(b=>({ch:os(b.char),t:b.startTime,d:Math.max(0,b.endTime-b.startTime)})),h=ss(n,l.map(b=>b.char),a),c=Math.max(n.startTime,Qr(n)),u=s[i+1]?.startTime??1/0,m=W(o+Math.imul(i+1,977)+31>>>0),f=a[a.length-1];if(f&&r.length&&!a.some(b=>Pe(b.ch))&&m()<t){let b=f.t+f.d;a.push({ch:" ",t:b,d:0},{ch:De+r[Math.floor(m()*r.length)],t:b+.08,d:1.1}),h.push([a.length-1])}return{chars:a,words:h,t:n.startTime,end:c,next:u}})};var is=s=>{let e=typeof Intl<"u"&&"Segmenter"in Intl?new Intl.Segmenter(void 0,{granularity:"grapheme"}):null;return e?[...e.segment(s)].map(t=>t.segment):[...s]},as=(s,e)=>{let t=[],r=0;for(let l of e)t.push(r),r+=l.length;let o=[],n=typeof Intl<"u"&&"Segmenter"in Intl?new Intl.Segmenter(void 0,{granularity:"word"}):null,i=n?[...n.segment(s)].map(l=>({at:l.index,text:l.segment})):[...s.matchAll(/\S+/g)].map(l=>({at:l.index??0,text:l[0]}));for(let l of i){if(!l.text.trim())continue;let a=t.flatMap((h,c)=>h>=l.at&&h<l.at+l.text.length&&e[c].trim()?[c]:[]);a.length&&o.push(a)}return o},xn=(s,e,t)=>{let r=is(s),o=r.map((i,l)=>({ch:i,t:e+l*.1,d:.5})),n=o[o.length-1];return{chars:o,words:as(s,r),t:e,end:n?n.t+n.d:e,next:1/0,credits:t}},vn=(s,e,t)=>{let r=e?.trim();if(!s.length||!r)return s;let o=Math.max(...s.map(a=>a.end))+2.5,n=s.map((a,h)=>h===s.length-1?{...a,next:Math.min(a.next,o)}:a),i=xn(r,o,"title");n.push(i);let l=t?.trim();return l&&n.push(xn(l,i.end+.2,"artist")),n};var L={edge:.6,beads:.35,drip:.25,refract:1,glint:1,fieldDrops:.5,wind:0,endBead:1,endBeadMin:48,beadHold:4,breathSpread:1.2,breathHold:1,breathFade:8,breathThick:.7,bumpRate:1,bumpFall:.5},q=.5,Ye=4,A=(s,e=0,t=1)=>Math.max(e,Math.min(t,s)),N=s=>s*s*(3-2*s);var de=[1.5,3,5,8],ls=[11,8,5.5,3.6],hs=.18,cs=.35,us=3,gn=2.5,ms=6,$e=1/480,pt=class{u=de.map(()=>[0,0]);v=de.map(()=>[0,0]);last=-1;step(e,t,r){let o=this.last;if(this.last=e,t||o<0||e<=o)return;let n=Math.max(o,e-.1);for(;n<e;){let i=Math.min($e,e-n),l=r(n-$e),a=r(n),h=r(n+$e);for(let c=0;c<2;c+=1){let u=-us*cs*(h[c]-2*a[c]+l[c])/($e*$e);de.forEach((m,f)=>{let b=ls[f]*Math.PI*2,p=u-2*hs*b*this.v[f][c]-b*b*this.u[f][c];this.v[f][c]+=p*i,this.u[f][c]+=this.v[f][c]*i})}n+=i}}offset(e){let t=0;for(;t<de.length-2&&e>de[t+1];)t+=1;let r=A((e-de[t])/(de[t+1]-de[t])),o=A((e-gn)/(ms-gn)),n=(this.u[t][0]+(this.u[t+1][0]-this.u[t][0])*r)*o,i=(this.u[t][1]+(this.u[t+1][1]-this.u[t][1])*r)*o,l=A((Math.abs(i)-Math.abs(n)*.5)/Math.max(e,1)*.12,-.25,.35);return[n,i,l]}};var fs=.6,bs=.3,Je=(s,e)=>-s*L.wind*e,dt=class{drops=[];trails=[];smears=[];fieldDrops=[];bumps=[];nextBump=0;rng=W(777);now=0;H=0;lastTrigger=-1/0;spring=new pt;bump=1;buildField(e,t){let r=W(4242),o=Math.round(e*t/2200*L.fieldDrops);this.fieldDrops=[];for(let n=0;n<o;n+=1){let l=r()<.12?40+r()*34:14+r()**1.4*22,a=r()*.25,h=r()*e,c=t*(1-r()**1.25);this.fieldDrops.push({x:h,y:c,hx:h,hy:c,w:l*(1+a*.5),h:l*(1+a),phase:r()*6.28,fall:null,smear:null})}this.trails.length=0,this.smears.length=0,this.H=t}beginFrame(e,t,r=!0){this.now=e,this.drops.length=0,this.spring.step(e,t,o=>this.shakeAt(o)),!(t||!r||this.bump<=0||L.bumpRate<=0)&&e>this.nextBump&&(this.nextBump>0&&this.trigger(e,.5+this.rng()*.7),this.nextBump=e+(3+this.rng()*9)/L.bumpRate)}trigger(e,t){for(this.bumps.push({t:e,a:t});this.bumps.length&&e-this.bumps[0].t>3;)this.bumps.shift();let r=A((e-this.lastTrigger)/7.5);this.lastTrigger=e;for(let o of this.fieldDrops)if(!(o.fall||o.w<26)&&this.rng()<L.bumpFall*t*r*(o.w-24)/45){o.smear&&o.smear.end===null&&(o.smear.end=e),o.smear=null;let n={x:o.x,y0:o.y-o.h*.05,y1:o.y,w:o.w,end:null,seed:this.rng()*100};o.fall={t0:e+this.rng()*.12,y0:o.y,len:(30+this.rng()*150)*o.w/50,dur:1+this.rng()*2.2,trail:n},this.trails.push(n)}}shake(){return this.shakeAt(this.now)}jolt(){let e=0;for(let t of this.bumps){let r=this.now-t.t;r>=0&&(e+=t.a*Math.exp(-r*6))}return e*this.bump}shakeAt(e){let t=0,r=0;for(let o of this.bumps){let n=e-o.t;if(n<0)continue;let i=o.a*this.bump;r+=i*7*Math.exp(-n*4.5)*Math.sin(n*Math.PI*2*3.8),t+=i*2*Math.exp(-n*5.5)*Math.sin(n*Math.PI*2*2.7+1.2)*(1-Math.exp(-n*60))}return[t,r]}wobble(e){let t=0;for(let r of this.bumps){let o=this.now-r.t;o>=0&&(t+=r.a*this.bump*.07*Math.exp(-o*3.2)*Math.sin(o*Math.PI*2*7+e))}return t}put(e,t,r,o,n=1,i=1){if(r<.5||o<=.01)return;let[l,a,h]=this.spring.offset(r),c=this.wobble(e*.05+t*.03)-h,u=r*8*n*(1+c),m=r*8*i*(1-c);this.drops.push(e+l,t+a,u,m,u/100,Math.min(1,o))}fieldInstances(e,t){e.length=0;for(let r of this.fieldDrops){let o=r.x,n=r.y,i=0;if(r.fall){let u=r.fall,m=u.trail,f=A((this.now-u.t0)/u.dur);n=u.y0+u.len*(f-Math.sin(f*6*Math.PI)/(6*Math.PI)),o=m.x+Math.sin(n*.07+m.seed)*1.4+Math.sin(n*.021+m.seed*2)*2.2+Je(n-m.y0,t),i=.4*(1-Math.cos(f*6*Math.PI))*(f<1?1:0),m.y1=n,f>=1&&(m.end=this.now,r.fall=null,n-r.h/8>this.H?(r.x=r.hx,r.y=r.hy):(r.x=o,r.y=n))}let[l,a,h]=this.spring.offset(r.w/8);r.fall||this.trackSmear(r,l,a);let c=this.wobble(r.phase)-h;e.push(o+l,n+a,r.w*(1+c),r.h*(1-c+i),r.w/100,1)}return e}trackSmear(e,t,r){let o=Math.hypot(t,r),n=e.smear;if(o<bs){n&&n.end===null&&(n.end=this.now);return}if(n?.gone&&(n=null),!n){if(o<fs)return;n={x:e.x,y:e.y,w:e.w,ax:0,ay:0,bx:0,by:0,end:null},e.smear=n,this.smears.push(n)}n.end=null,r<n.ay&&(n.ax=t,n.ay=r),r>n.by&&(n.bx=t,n.by=r)}};var wn="./media-QVKH4ZYL.png";var Ae=(s,e,t)=>{let r=s.createShader(e);return s.shaderSource(r,t),s.compileShader(r),r},fe=(s,e,t,r)=>{let o=s.createProgram();s.attachShader(o,e),s.attachShader(o,t);for(let[n,i]of Object.entries(r))s.bindAttribLocation(o,i,n);return s.linkProgram(o),o},An=(s,e)=>{if(s.getProgramParameter(e,s.LINK_STATUS))return;let t=(s.getAttachedShaders(e)??[]).map(r=>s.getShaderInfoLog(r)).filter(Boolean).join(`
`);throw new Error(`Nebbia program: ${s.getProgramInfoLog(e)}${t?`
${t}`:""}`)};var Y=(s,e)=>{let t=s.createTexture();return s.activeTexture(s.TEXTURE0+e),s.bindTexture(s.TEXTURE_2D,t),s.texParameteri(s.TEXTURE_2D,s.TEXTURE_MIN_FILTER,s.LINEAR),s.texParameteri(s.TEXTURE_2D,s.TEXTURE_MAG_FILTER,s.LINEAR),s.texParameteri(s.TEXTURE_2D,s.TEXTURE_WRAP_S,s.CLAMP_TO_EDGE),s.texParameteri(s.TEXTURE_2D,s.TEXTURE_WRAP_T,s.CLAMP_TO_EDGE),{t,unit:e}};var Qe=[{b:.0012,y0:.03,y1:.63,fog:!1},{b:.03,y0:0,y1:.66,fog:!0},{b:.09,y0:-.06,y1:.73,fog:!0}],Mn=[.02,.035],ds=.5,mr=.15,fr=.2,ys=(s,e,t,r)=>{let o=Math.floor(s/t*r),n=Math.min(r,Math.ceil(e/t*r)-o),i=(o%r+r)%r,l=Math.min(Math.max(n,0),r-i),a=n<=0?[]:n>l?[[i,l],[0,n-l]]:[[i,n]];return{x0:o*t/r,runs:a}},Sn=["uFillB","uFillLayer","uFillX0","uFillGeo","uFillSize"],yt=class{constructor(e,t){this.gl=e;Qe.forEach((r,o)=>Mn.forEach((n,i)=>{let l=Y(e,t+o*2+i);e.texParameteri(e.TEXTURE_2D,e.TEXTURE_WRAP_S,e.REPEAT),this.caches.push({tex:l,fb:e.createFramebuffer(),level:o,layer:i,w:1,h:1,lo:0,hi:0,valid:!1})}))}gl;caches=[];span=1;aspect=1;bindSamplers(e){let{gl:t}=this;t.useProgram(e),this.caches.forEach((r,o)=>t.uniform1i(t.getUniformLocation(e,`uBld${o}`),r.tex.unit))}invalidate(){for(let e of this.caches)e.valid=!1}resize(e,t,r){let{gl:o}=this;this.aspect=e/t,this.span=this.aspect+2*mr+fr;let n=o.getParameter(o.MAX_TEXTURE_SIZE);for(let i of this.caches){let l=Qe[i.level],a=Math.min(l.fog?r:t*ds,n/this.span);i.w=Math.max(1,Math.ceil(this.span*a)),i.h=Math.max(1,Math.ceil((l.y1-l.y0)*a)),o.activeTexture(o.TEXTURE0+i.tex.unit),o.bindTexture(o.TEXTURE_2D,i.tex.t),o.texImage2D(o.TEXTURE_2D,0,o.RGBA8,i.w,i.h,0,o.RGBA,o.UNSIGNED_BYTE,null),o.bindFramebuffer(o.FRAMEBUFFER,i.fb),o.framebufferTexture2D(o.FRAMEBUFFER,o.COLOR_ATTACHMENT0,o.TEXTURE_2D,i.tex.t,0),i.valid=!1}o.bindFramebuffer(o.FRAMEBUFFER,null)}update(e,t,r){let{gl:o}=this,n=-1,i=!1;for(let a of this.caches){let h=e*Mn[a.layer],c=h-mr,u=h+this.aspect+mr;if(a.valid&&c>=a.lo&&u<=a.hi)continue;let m=a.valid&&c>=a.lo&&u-a.hi<this.span/2;if(!m&&n>=0&&n!==a.level){a.valid=!1;continue}if(i||(o.useProgram(t),o.enable(o.SCISSOR_TEST),i=!0),m){let f=u+fr/4;this.fill(a,a.hi,f,r),a.hi=f,a.lo=f-this.span}else n=a.level,a.lo=c-fr/4,a.hi=a.lo+this.span,this.fill(a,a.lo,a.hi,r),a.valid=!0}i&&(o.disable(o.SCISSOR_TEST),o.bindFramebuffer(o.FRAMEBUFFER,null));let l=Qe.map((a,h)=>this.caches[h*2].valid&&this.caches[h*2+1].valid?1:0);return{on:[l[0],l[1],l[2]],geo:Qe.flatMap(a=>[a.y0,a.y1,this.span])}}fill(e,t,r,o){let{gl:n}=this,i=Qe[e.level],{x0:l,runs:a}=ys(t,r,this.span,e.w);if(a.length){n.activeTexture(n.TEXTURE0+e.tex.unit),n.bindTexture(n.TEXTURE_2D,null),n.bindFramebuffer(n.FRAMEBUFFER,e.fb),n.viewport(0,0,e.w,e.h),n.uniform1f(o.uFillB,i.b),n.uniform1f(o.uFillLayer,e.layer),n.uniform1f(o.uFillX0,l),n.uniform3f(o.uFillGeo,i.y0,i.y1,this.span),n.uniform2f(o.uFillSize,e.w,e.h);for(let[h,c]of a)n.scissor(h,0,c,e.h),n.drawArrays(n.TRIANGLE_STRIP,0,4);n.bindTexture(n.TEXTURE_2D,e.tex.t)}}};var xs=4,xt=class{constructor(e,t,r,o=null){this.gl=e;this.ok=r;this.layers=[{tex:Y(e,t),fb:r?e.createFramebuffer():null,div:Ye,b:.03,w:1,h:1},{tex:Y(e,t+1),fb:r?e.createFramebuffer():null,div:Ye*2,b:.09,w:1,h:1}],r&&o!==null&&this.layers.push({tex:Y(e,o),fb:e.createFramebuffer(),div:xs,b:.006,w:1,h:1})}gl;ok;layers;resize(e,t){let{gl:r}=this;if(this.ok){for(let o of this.layers)o.w=Math.max(1,Math.ceil(e/o.div)),o.h=Math.max(1,Math.ceil(t/o.div)),r.activeTexture(r.TEXTURE0+o.tex.unit),r.bindTexture(r.TEXTURE_2D,o.tex.t),r.texImage2D(r.TEXTURE_2D,0,r.RGBA16F,o.w,o.h,0,r.RGBA,r.HALF_FLOAT,null),r.bindFramebuffer(r.FRAMEBUFFER,o.fb),r.framebufferTexture2D(r.FRAMEBUFFER,r.COLOR_ATTACHMENT0,r.TEXTURE_2D,o.tex.t,0);r.bindFramebuffer(r.FRAMEBUFFER,null)}}draw(e){let{gl:t}=this;if(this.ok){for(let r of this.layers)t.bindFramebuffer(t.FRAMEBUFFER,r.fb),t.viewport(0,0,r.w,r.h),t.uniform1f(e,r.b),t.drawArrays(t.TRIANGLE_STRIP,0,4);t.bindFramebuffer(t.FRAMEBUFFER,null)}}};var vt=class{constructor(e,t){this.gl=e;this.tex=Y(e,t),this.fb=e.createFramebuffer()}gl;tex;fb;w=1;h=1;ok=!1;dirty=!1;resize(e,t){let{gl:r}=this,o=r.getParameter(r.MAX_TEXTURE_SIZE);this.w=e,this.h=t,this.ok=e<=o&&t<=o,this.ok&&(r.activeTexture(r.TEXTURE0+this.tex.unit),r.bindTexture(r.TEXTURE_2D,this.tex.t),r.texImage2D(r.TEXTURE_2D,0,r.RGBA8,e,t,0,r.RGBA,r.UNSIGNED_BYTE,null),r.bindFramebuffer(r.FRAMEBUFFER,this.fb),r.framebufferTexture2D(r.FRAMEBUFFER,r.COLOR_ATTACHMENT0,r.TEXTURE_2D,this.tex.t,0),r.bindFramebuffer(r.FRAMEBUFFER,null),this.dirty=!0)}update(e){let{gl:t}=this;return this.ok&&this.dirty&&(t.activeTexture(t.TEXTURE0+this.tex.unit),t.bindTexture(t.TEXTURE_2D,null),t.useProgram(e),t.bindFramebuffer(t.FRAMEBUFFER,this.fb),t.viewport(0,0,this.w,this.h),t.drawArrays(t.TRIANGLE_STRIP,0,4),t.bindFramebuffer(t.FRAMEBUFFER,null),t.bindTexture(t.TEXTURE_2D,this.tex.t),this.dirty=!1),this.ok}};var Me=(s,e,t,r)=>{let o=t[r],n=t[r+1],i=t[r+2]-o,l=t[r+3]-n,a=i*i+l*l,h=a>0?Math.max(0,Math.min(1,((s-o)*i+(e-n)*l)/a)):0;return Math.hypot(s-o-i*h,e-n-l*h)},gt=class{data=new Float32Array(6*4096);count=0;a=1;b=0;c=0;d=1;e=0;f=0;k=1;path=[];clear(){this.count=0,this.path.length=0}setTransform(e,t,r,o,n,i){this.a=e,this.b=t,this.c=r,this.d=o,this.e=n,this.f=i,this.k=Math.hypot(e,t)}moveTo(e,t){this.path.length&&this.path.push(NaN,NaN),this.lineTo(e,t)}lineTo(e,t){this.path.push(this.a*e+this.c*t+this.e,this.b*e+this.d*t+this.f)}stroke(e,t){let r=this.path,o=e*this.k;for(let n=2;n<r.length;n+=2)Number.isNaN(r[n])||Number.isNaN(r[n-2])||this.push(r[n-2],r[n-1],r[n],r[n+1],o,t);r.length=0}strokeProfile(e,t,r,o){let n=this.path,i=e.length-1;for(let l=2,a=1;l<n.length;l+=2,a+=1){if(Number.isNaN(n[l])||Number.isNaN(n[l-2]))continue;let h=Math.max(r,t*(e[Math.min(a-1,i)]+e[Math.min(a,i)])*.5);this.push(n[l-2],n[l-1],n[l],n[l+1],h*this.k,o)}n.length=0}push(e,t,r,o,n,i){if((this.count+1)*6>this.data.length){let h=new Float32Array(this.data.length*2);h.set(this.data),this.data=h}let l=this.count*6,a=this.data;a[l]=e,a[l+1]=t,a[l+2]=r,a[l+3]=o,a[l+4]=n,a[l+5]=i,this.count+=1}};var kn=`#version 300 es
in vec2 aCorner; in vec4 aSeg; in vec2 aParam;
uniform vec2 uView;
out vec2 vP; flat out vec4 vSeg; flat out vec2 vParam;
void main() {
  vec2 a = aSeg.xy, b = aSeg.zw, d = b - a;
  float l = length(d);
  vec2 t = l > 1e-5 ? d / l : vec2(1.0, 0.0), n = vec2(-t.y, t.x);
  // \u6700\u5BBD\u90A3\u5C42\u7684\u534A\u5BBD\u518D\u7559 1 \u50CF\u7D20\u6297\u952F\u9F7F
  float R = aParam.x * 0.65 + 1.0;
  vec2 p = (a + b) * 0.5 + t * aCorner.x * (l * 0.5 + R) + n * aCorner.y * R;
  vP = p; vSeg = aSeg; vParam = aParam;
  gl_Position = vec4(p / uView * 2.0 - 1.0, 0.0, 1.0);
}`,Fn=`#version 300 es
precision highp float;
in vec2 vP; flat in vec4 vSeg; flat in vec2 vParam;
out vec4 o;
// \u534A\u5BBD r \u7684\u7EBF\u79BB\u50CF\u7D20\u4E2D\u5FC3 d \u65F6\u7684\u8986\u76D6\u5EA6\uFF081 \u50CF\u7D20\u7EBF\u6027\u8FC7\u6E21\uFF0C\u63A5\u8FD1\u753B\u5E03\u7684\u6297\u952F\u9F7F\uFF09
float cover(float r, float d) { return clamp(r + 0.5 - d, 0.0, 1.0); }
// \u753B\u5E03\u7684\u989C\u8272\u662F 8 \u4F4D\uFF1A\u5148\u91CF\u5316\u518D\u4E58\u8986\u76D6\u5EA6
float level(float x) { return floor(x * 255.0 + 0.5) / 255.0; }
void main() {
  vec2 a = vSeg.xy, ba = vSeg.zw - a, pa = vP - a;
  float h = clamp(dot(pa, ba) / max(dot(ba, ba), 1e-6), 0.0, 1.0);
  float d = length(pa - ba * h), w = vParam.x * 0.5, v = vParam.y;
  // \u4E09\u5C42\u6309\u753B\u5E03\u7684 lighten \u4E00\u5C42\u5C42\u53E0\uFF1A\u6BCF\u5C42\u90FD\u6BD4\u4E0B\u9762\u4EAE\uFF0C\u8986\u76D6\u5EA6 a \u7684\u50CF\u7D20\u662F m + a \xD7 (\u8FD9\u5C42 \u2212 m)
  float m = level(v * 0.38) * cover(w * 1.3, d);
  m += cover(w, d) * (level(v * 0.72) - m);
  m += cover(w * 0.62, d) * (level(v) - m);
  o = vec4(m, 0.0, 0.0, 1.0);
}`,wt=class{constructor(e,t){this.gl=e;this.tex=Y(e,t),this.fb=e.createFramebuffer(),this.vao=e.createVertexArray(),e.bindVertexArray(this.vao),e.bindBuffer(e.ARRAY_BUFFER,e.createBuffer()),e.bufferData(e.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,-1,1,1,1]),e.STATIC_DRAW),e.enableVertexAttribArray(0),e.vertexAttribPointer(0,2,e.FLOAT,!1,0,0),this.buf=e.createBuffer(),e.bindBuffer(e.ARRAY_BUFFER,this.buf);let r=24;e.enableVertexAttribArray(1),e.vertexAttribPointer(1,4,e.FLOAT,!1,r,0),e.vertexAttribDivisor(1,1),e.enableVertexAttribArray(2),e.vertexAttribPointer(2,2,e.FLOAT,!1,r,16),e.vertexAttribDivisor(2,1),e.bindVertexArray(null)}gl;tex;prog=null;vao;buf;uView=null;fb;w=1;h=1;attach(e){this.prog=e,this.uView=this.gl.getUniformLocation(e,"uView")}resize(e,t){let{gl:r}=this;this.w=Math.max(1,Math.round(e*q)),this.h=Math.max(1,Math.round(t*q)),r.activeTexture(r.TEXTURE0+this.tex.unit),r.bindTexture(r.TEXTURE_2D,this.tex.t),r.texImage2D(r.TEXTURE_2D,0,r.R8,this.w,this.h,0,r.RED,r.UNSIGNED_BYTE,null),r.bindFramebuffer(r.FRAMEBUFFER,this.fb),r.framebufferTexture2D(r.FRAMEBUFFER,r.COLOR_ATTACHMENT0,r.TEXTURE_2D,this.tex.t,0),r.bindFramebuffer(r.FRAMEBUFFER,null)}draw(e){let{gl:t}=this;t.bindFramebuffer(t.FRAMEBUFFER,this.fb),t.viewport(0,0,this.w,this.h),t.clearColor(0,0,0,0),t.clear(t.COLOR_BUFFER_BIT),e.count&&this.prog&&(t.useProgram(this.prog),t.bindVertexArray(this.vao),t.bindBuffer(t.ARRAY_BUFFER,this.buf),t.bufferData(t.ARRAY_BUFFER,e.data.subarray(0,e.count*6),t.DYNAMIC_DRAW),t.uniform2f(this.uView,this.w,this.h),t.enable(t.BLEND),t.blendEquation(t.MAX),t.drawArraysInstanced(t.TRIANGLE_STRIP,0,4,e.count),t.blendEquation(t.FUNC_ADD),t.disable(t.BLEND),t.bindVertexArray(null)),t.bindFramebuffer(t.FRAMEBUFFER,null)}};var Tn=`
uniform float uBubbles;
// \u8DDF\u62CD\u5192\u7684\u6BCF\u6392\uFF1Ax\u3001\u5192\u51FA\u7684\u65F6\u523B\u3001\u5927\u5C0F\uFF080 \u662F\u7A7A\u683C\uFF09\u3001\u79CD\u5B50
uniform vec4 uBurst[12];
uniform int uBurstN;
// 1 \u65F6\u821E\u6F6E\u8E0F\u62CD\u7684\u6C14\u6CE1\u4E00\u9879\u5F00\u7740\uFF1A\u4E0D\u5192\u968F\u673A\u7684\u5927\u6CE1
uniform float uBeatRows;
// \u4E00\u9897\u6CE1\uFF08d \u662F\u5230\u6CE1\u5FC3\u7684\u504F\u79FB\uFF0Cy \u671D\u4E0B\uFF09\uFF1Argb \u52A0\u4E0A\u53BB\u7684\u5149\uFF0Ca \u6CE1\u91CC\u538B\u6697\u591A\u5C11
vec4 aqBubble(vec2 d, float rad, float b) {
  float l = length(d), aa = max(b, 0.0005);
  float keep = rad * rad / (rad * rad + b * b * 4.0);
  float disc = smoothstep(rad + aa, rad - aa, l);
  float up = 0.5 + 0.5 * clamp(-d.y / max(l, 1e-5), -1.0, 1.0);
  float fres = pow(clamp(l / rad, 0.0, 1.0), 5.0) * disc * (0.35 + 0.65 * up);
  float spec = glowPt(d + vec2(rad * 0.36, rad * 0.4), rad * 0.15, b, 0.0);
  float spec2 = glowPt(d - vec2(rad * 0.32, rad * 0.42), rad * 0.1, b, 0.0) * 0.3;
  float caus = glowPt(d - vec2(0.0, rad * 0.5), rad * 0.32, b, 0.0) * 0.14;
  vec4 big = vec4(vec3(fres * 0.9 * keep + spec * 1.3 + spec2 + caus), disc * 0.14 * keep);
  vec4 tiny = vec4(vec3(glowPt(d, rad * 0.6, b, 0.0) * 1.3 + spec * 1.2), 0.0);
  return mix(tiny, big, smoothstep(0.0018, 0.0034, rad));
}
vec3 aqBubbles(vec3 col, vec2 q, float b, vec3 bc) {
  float t = uTime;
  float drift = sceneryOn(SCN_RAIN_SLANT) ? 0.1 : 0.0;
  float fade = smoothstep(0.93, 0.8, q.y);
  float qx = q.x + (0.92 - q.y) * drift;
  // \u7EC6\u6CE1\uFF1A\u6BCF\u80A1\u4ECE\u4E00\u4E2A\u6CC9\u773C\u5192\u51FA\uFF0C\u8D8A\u5F80\u4E0A\u8D8A\u6563\u3001\u6CE1\u8D8A\u5927\u4E00\u70B9
  if (sceneryOn(SCN_RAIN)) {
    float cw = 0.055, cx = floor(qx / cw);
    for (float k = -1.0; k <= 1.0; k++) {
      float n = cx + k;
      if (h1(n * 2.3 + 1.0) > uBubbles * 0.9) continue;
      float src = (n + 0.5) * cw + (h1(n + 3.0) - 0.5) * cw * 0.5;
      float sp = 0.14 + 0.1 * h1(n + 7.0), ch = 0.014 + 0.01 * h1(n + 5.0);
      float rise = clamp((0.92 - q.y) / 0.9, 0.0, 1.0);
      float sw = 0.003 + 0.016 * rise, swe = sqrt(sw * sw + b * b);
      float sx = qx - src;
      col += bc * exp(-sx * sx / (swe * swe)) * 0.03 * fade * (sw / swe + 0.3);
      if (b > 0.02) continue;
      float v = q.y + t * sp, iy = floor(v / ch);
      for (float j = -1.0; j <= 1.0; j++) {
        float m = iy + j, hb = h1(m * 1.31 + n * 17.0);
        if (hb > 0.85) continue;
        // \u6BCF\u9897\u5728\u683C\u5B50\u91CC\u4E0A\u4E0B\u9519\u4E00\u70B9\u3001\u5DE6\u53F3\u6563\u5F00\uFF0C\u4E0D\u6392\u6210\u4E00\u4E32\u73E0\u5B50
        float y = (m + 0.2 + 0.6 * h1(m * 2.7 + n)) * ch - t * sp;
        float up = clamp((0.92 - y) / 0.9, 0.0, 1.0);
        float rad = 0.0012 + 0.003 * hb * hb * hb + 0.0012 * up;
        vec2 c = vec2(src + sin(m * 2.1 + t * 6.0) * (0.0015 + 0.006 * up) + (h1(m + n) - 0.5) * (0.006 + 0.03 * up), y);
        vec4 bub = aqBubble(vec2(qx, q.y) - c, rad, b);
        col = col * (1.0 - bub.a * fade) + bc * bub.rgb * fade * (0.6 + 0.4 * h1(m * 5.0 + n));
      }
    }
  }
  // \u5927\u6CE1\uFF1A\u5C11\u3001\u6162\uFF0C\u4E0A\u4E0B\u7565\u6241\uFF0C\u8FB9\u7F18\u4E00\u8FB9\u6D6E\u4E00\u8FB9\u8F7B\u8F7B\u6643
  if (sceneryOn(SCN_CARS) && uBeatRows < 0.5) {
    float bw = 0.13, bx = floor(qx / bw);
    for (float k = -1.0; k <= 1.0; k++) {
      float n = bx + k;
      float sp = 0.07 + 0.04 * h1(n + 41.0), ch = 0.42;
      float iy = floor((q.y + t * sp) / ch);
      for (float j = -1.0; j <= 0.0; j++) {
        float m = iy + j;
        if (h1(m * 3.7 + n * 11.0) > min(1.1 * uBubbles, 0.85)) continue;
        float rad = 0.008 + 0.016 * pow(h1(m + n * 5.0), 1.5);
        vec2 c = vec2((n + 0.2 + 0.6 * h1(m * 7.0 + n)) * bw + sin(t * 1.3 + m) * 0.02, (m + 0.5) * ch - t * sp);
        vec2 d = vec2(qx, q.y) - c;
        // \u6309\u65B9\u5411\u7F29\u653E\u504F\u79FB\uFF0C\u8F6E\u5ED3\u5C31\u6643\uFF1Asin(3\u03B8 + \u03C6)\u3001sin(2\u03B8 - \u03C6') \u7528\u65B9\u5411\u7684\u4F59\u5F26\u6B63\u5F26\u5C55\u5F00\uFF0C\u4E0D\u7528 atan
        vec2 u = d / max(length(d), 1e-5);
        float c2 = u.x * u.x - u.y * u.y, s2 = 2.0 * u.x * u.y;
        float c3 = u.x * (4.0 * u.x * u.x - 3.0), s3 = u.y * (3.0 - 4.0 * u.y * u.y);
        float f1 = t * 4.0 + m, f2 = t * 3.0;
        float shape = 1.0 + 0.03 * (s3 * cos(f1) + c3 * sin(f1)) + 0.02 * (s2 * cos(f2) - c2 * sin(f2));
        vec4 bub = aqBubble(vec2(d.x, d.y * 1.18) / shape, rad, b);
        col = col * (1.0 - bub.a * fade) + bc * (bub.rgb + glowPt(d, rad * 1.4, b, 0.0) * 0.04) * fade;
      }
    }
  }
  // \u8DDF\u62CD\u5192\u7684\u4E00\u6392\u6392\u5927\u6CE1\uFF1A\u4E00\u6392\u516D\u9897\uFF0C\u5192\u51FA\u65F6\u4ECE\u5C0F\u6DA8\u5230\u5168\u5927\uFF0C\u5148\u51B2\u4E00\u4E0B\u518D\u6162\u6162\u6D6E\uFF1B\u79BB\u8FD9\u4E00\u6392\u8FDC\u7684\u50CF\u7D20\u76F4\u63A5\u8DF3\u8FC7\u3002
  // \u6BCF\u9897\u5E26\u4E00\u5708\u5149\u6655\uFF0C\u96FE\u540E\u9762\u7CCA\u5F00\u4E5F\u662F\u4E00\u6392\u4EAE\u70B9\uFF0C\u770B\u5F97\u51FA\u8DDF\u62CD
  for (int i = 0; i < 12; i++) {
    if (i >= uBurstN) break;
    vec4 B = uBurst[i];
    float a = t - B.y;
    if (B.z <= 0.0 || a < 0.0) continue;
    float y0 = 0.9 - 0.2 * a - 0.28 * (1.0 - exp(-a * 3.0));
    if (abs(q.y - y0) > 0.08 + b * 3.0) continue;
    float grow = smoothstep(0.0, 0.15, a) * (0.55 + 0.45 * B.z);
    for (float k = 0.0; k < 6.0; k++) {
      float h = h1(B.w + k * 7.3), h2 = h1(B.w * 1.7 + k * 3.1);
      float rad = (0.008 + 0.012 * h) * grow;
      vec2 c = vec2(B.x + (k - 2.5) * 0.05 + (h2 - 0.5) * 0.02 + sin(a * 3.0 + k * 1.7) * 0.004 * a, y0 + (h - 0.5) * 0.04);
      vec2 d = vec2(qx, q.y) - c;
      vec4 bub = aqBubble(vec2(d.x, d.y * 1.18), rad, b);
      col = col * (1.0 - bub.a * fade) + bc * (bub.rgb + glowPt(d, rad * 2.0 + 0.004, b, 0.0) * 0.22) * fade;
    }
  }
  return col;
}
`;var Ln=`
// \u6BCF\u53EA\uFF1Axy \u4F4D\u7F6E\uFF08scene \u5750\u6807\uFF09\u3001z \u4F1E\u76D6\u534A\u5F84\u3001w \u6536\u7F29\uFF080 \u8212\u5F20\uFF0C1 \u6536\u5F97\u6700\u7D27\uFF09\uFF1B\u989C\u8272 rgb\uFF08\u5DF2\u6309\u8FDC\u8FD1\u8C03\u6697\uFF09\uFF0Ca \u89E6\u624B\u6CE2\u7684\u76F8\u4F4D
uniform vec4 uJelly[24], uJellyC[24];
uniform int uJellyN;
vec3 jellies(vec2 q, float b) {
  vec3 c = vec3(0.0);
  float sharp = 1.0 - clamp(b * 25.0, 0.0, 1.0);
  bool fine = b < 0.004;
  for (int i = 0; i < 24; i++) {
    if (i >= uJellyN) break;
    vec4 J = uJelly[i];
    float size = J.z, pulse = J.w;
    vec2 d = q - J.xy;
    if (abs(d.x) > size * 2.2 + b * 3.0 || d.y < -size * 1.6 - b * 3.0 || d.y > size * 5.0 + b * 3.0) continue;
    vec3 jc = uJellyC[i].rgb * uNeon;
    float ph = uJellyC[i].a;
    // \u4F1E\u76D6\uFF1A\u6536\u7F29\u65F6\u53D8\u7A84\u53D8\u9AD8\uFF1B\u4E0B\u6CBF\u5F80\u4E24\u8FB9\u5782\u3001\u5E26\u4E00\u5708\u6CE2\u7EB9
    float wx = size * (1.0 - 0.18 * pulse), hy = size * 0.72 * (1.0 + 0.14 * pulse);
    vec2 p = vec2(d.x / wx, d.y / hy);
    float soft = b / size + 0.04;
    // \u4E0B\u6CBF\u90A3\u4E00\u6BB5 r \u6DA8\u5F97\u5FEB\uFF08\xF70.3\uFF09\uFF0C\u6A21\u7CCA\u65F6\u6309 soft \u653E\u7F13\uFF0C\u4E0D\u7136\u96FE\u540E\u9762\u4F1E\u88D9\u4E0B\u6CBF\u8FD8\u662F\u4E00\u9053\u786C\u8FB9\uFF1B\u6CE2\u7EB9\u4E5F\u8DDF\u7740\u7CCA\u6389
    float edge = 0.05 + 0.3 * p.x * p.x + 0.04 * cos(p.x * 14.0 + ph * 0.5) * sharp;
    float r = max(length(vec2(p.x, min(p.y, 0.0))), (p.y - edge) / (0.3 + soft) + 1.0);
    float fill = smoothstep(1.0 + soft, 1.0 - soft, r);
    float rr = (r - 0.9) / (0.09 + soft);
    float rim = exp(-rr * rr);
    vec2 pc = p + vec2(0.0, 0.4);
    float lobe = length(pc) - 0.26 - 0.07 * cos(4.0 * atan(pc.y, pc.x));
    float gon = exp(-lobe * lobe / (0.004 + soft * soft)) * (0.4 + 0.6 * sharp);
    c += jc * (fill * (0.16 + 0.55 * rim + 0.45 * gon) + glowPt(d + vec2(0.0, size * 0.25), size * 0.9, b, 0.0) * 0.18);
    if (d.y <= 0.0) continue;
    // \u4F1E\u4E0B\u4E00\u9053\u62D6\u5C3E\u5149\uFF1A\u6A21\u7CCA\u65F6\u9760\u5B83\u8BA4\u51FA\u662F\u6C34\u6BCD
    float we = sqrt(pow(wx * 0.55, 2.0) + b * b);
    c += jc * exp(-d.x * d.x / (we * we)) * pow(max(1.0 - d.y / (size * 3.5), 0.0), 2.0) * 0.12 * smoothstep(0.0, size * 0.3, d.y);
    if (!fine) continue;
    // \u89E6\u624B\uFF1A\u4F1E\u88D9\u4E0B\u6CBF\u5782\u4E0B\u51E0\u6839\u7EC6\u4E1D\uFF0C\u987A\u7740\u5F80\u4E0B\u4F20\u7684\u6CE2\u98D8
    float w = 0.0012 + size * 0.012;
    we = sqrt(w * w + b * b);
    for (float k = 0.0; k < 6.0; k++) {
      float len = size * (2.6 + 1.6 * h1(float(i) * 13.0 + k));
      float s = d.y / len;
      if (s > 1.05) continue;
      float tx = (k / 5.0 - 0.5) * 1.5 * wx * (1.0 - 0.35 * min(s, 1.0));
      float dx = d.x - tx - sin(d.y / size * 2.6 - ph * 0.9 + k * 1.3) * size * 0.28 * min(s, 1.0);
      c += jc * (w / we) * exp(-dx * dx / (we * we)) * pow(max(1.0 - s, 0.0), 1.5) * smoothstep(hy * 0.1, hy * 0.35, d.y) * 0.8;
    }
    // \u4E2D\u95F4\u7684\u53E3\u8155\uFF1A\u7C97\u4E00\u70B9\u3001\u77ED\u4E00\u70B9\u7684\u4E00\u6761\u98D8\u5E26
    float s = d.y / (size * 1.7);
    if (s < 1.0) {
      float wa = size * 0.14 * (1.0 - s * 0.6), wae = sqrt(wa * wa + b * b);
      float dx = d.x - sin(d.y / size * 3.5 - ph + 1.0) * size * 0.12 * s;
      c += jc * (wa / wae) * exp(-dx * dx / (wae * wae)) * (1.0 - s) * 0.35 * smoothstep(0.0, 0.01, d.y);
    }
  }
  return c;
}
`;var At=`
float hash(vec2 p) { p = fract(p * vec2(123.34, 456.21)); p += dot(p, p + 45.32); return fract(p.x * p.y); }
// \u683C\u5B50\u7F16\u53F7 \u2192 0..1 \u7684\u4F2A\u968F\u673A\u6570\uFF08Dave Hoskins \u7684 hash11\uFF09\u3002\u539F\u6765\u7528 fract(sin(n) \xD7 43758)\uFF0Csin \u7684\u7CBE\u5EA6\u5404\u5BB6\u9A71\u52A8\u4E0D\u4E00\u6837\u3001
// \u7F16\u53F7\u968F\u884C\u9A76\u8D8A\u6765\u8D8A\u5927\u65F6\u5E73\u53F0\u95F4\u4F1A\u5BF9\u4E0D\u4E0A\uFF1B\u7EAF\u7B97\u672F\u7684\u5206\u5E03\u4E00\u6837\uFF08\u5747\u5300\u3001\u76F8\u90BB\u7F16\u53F7\u4E0D\u76F8\u5173\uFF09\uFF0C\u53EA\u662F\u6BCF\u683C\u5177\u4F53\u7684\u503C\u6362\u4E86
float h1(float n) { n = fract(n * 0.1031); n *= n + 33.33; n *= n + n; return fract(n); }
float vnoise(vec2 p) {
  vec2 i = floor(p), f = fract(p); f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash(i), hash(i + vec2(1, 0)), f.x), mix(hash(i + vec2(0, 1)), hash(i + vec2(1, 1)), f.x), f.y);
}
vec3 pick(float h) { return h < 0.34 ? uLa : (h < 0.67 ? uLb : uLc); }
// \u9AD8\u65AF\u5149\u70B9\uFF1Ar \u5149\u70B9\u534A\u5F84\uFF0Cb \u6A21\u7CCA\u534A\u5F84\uFF0Cstreak \u6A2A\u5411\u62D6\u5F71\u534A\u957F\uFF1B\u6A21\u7CCA\u8D8A\u5927\u8D8A\u6697\u3001\u8D8A\u6563
float glowPt(vec2 d, float r, float b, float streak) {
  d.x = sign(d.x) * max(abs(d.x) - streak, 0.0);
  float s2 = r * r + b * b;
  return (r * r / s2) * exp(-dot(d, d) / s2 * 1.6);
}
// \u8F6F\u8FB9\u77E9\u5F62\uFF1Asize \u534A\u5BBD\u9AD8\uFF0Csoft \u6A21\u7CCA\u534A\u5F84
float softBox(vec2 d, vec2 size, float soft) {
  vec2 q = abs(d) - size;
  float sd = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0);
  float k = min(size.x, size.y);
  return (1.0 - smoothstep(-soft * 0.5, soft, sd)) * k / (k + soft * 0.6);
}
// \u534A\u5F84 r\u3001\u6A21\u7CCA b \u7684 glowPt \u7EB5\u5411\u7167\u5F97\u5230\u591A\u8FDC\uFF1A\u518D\u8FDC\u6307\u6570\u9879 < 1e-6\uFF0C\u4E58\u4E0A\u6700\u5927\u7684\u500D\u6570\uFF08\u9713\u8679 2.8 \xD7 uNeon 2\uFF09\u4E5F\u8FDC\u4E0D\u5230 8 \u4F4D\u8F93\u51FA\u7684\u4E00\u7EA7\u3002
// \u4E0B\u9762\u5404\u7EC4\u706F\u7EB5\u5411\u7167\u4E0D\u5230\u5F53\u524D\u8FD9\u4E00\u884C\u5C31\u6574\u7EC4\u8DF3\u8FC7\uFF0C\u753B\u9762\u4E0D\u53D8
float reach(float r, float b) { return 3.0 * sqrt(r * r + b * b); }
const float HZ = 0.6, ROAD = 0.7;
const float WIND = 0.6;   // \u8F66\u901F 1 \u65F6\uFF0C\u96E8\u76F8\u5BF9\u8F66\u8EAB\u6BCF\u5F80\u4E0B 1 \u5C31\u5F80\u540E 0.6\uFF08\u548C JS \u91CC\u7684 WIND_DRIFT \u5BF9\u5E94\uFF09
const vec3 SODIUM = vec3(1.0, 0.68, 0.32);
// uScenery \u7684\u4F4D\uFF1A\u7A97\u5916\u753B\u54EA\u51E0\u6837\uFF08\u8BBE\u7F6E\u91CC\u7684\u5F00\u5173\uFF0CnebbiaFrameUniforms.ts\uFF09\u3002\u805A\u5149\u706F\u4E0D\u5360\u4F4D\uFF0C\u5173\u6389\u65F6 uSpotI \u4E3A 0
const int SCN_BUILDINGS = 1, SCN_LIGHTS = 2, SCN_CARS = 4, SCN_ROAD = 8, SCN_RAIN = 16, SCN_RAIN_SLANT = 32;
bool sceneryOn(int bit) { return (uScenery & bit) != 0; }
`;var Mt=`
// \u805A\u5149\u706F\u5149\u67F1\uFF1A\u4ECE\u697C\u5E95\u7684\u5149\u6E90\u5C04\u5411\u73BB\u7483\u4E0A\u7684\u5149\u6591\uFF0C\u8D8A\u8FD1\u8D8A\u5BBD\u8D8A\u4EAE\uFF1Bb \u662F\u6A21\u7CCA\u534A\u5F84\uFF08\u96FE\u540E\u9762\u770B\u5149\u67F1\u66F4\u6563\uFF09
float beamFrom(vec2 src, vec2 q, float b) {
  vec2 d = uSpotTgt - src;
  float L = length(d);
  if (uSpotI <= 0.0 || L < 1e-3) return 0.0;
  d /= L;
  vec2 rel = q - src;
  float along = dot(rel, d);
  // \u5230\u300C\u5149\u6E90\u2014\u5149\u6591\u300D\u8FD9\u6761\u7EBF\u6BB5\u7684\u8DDD\u79BB\uFF0C\u4E0D\u662F\u5230\u65E0\u9650\u957F\u4E2D\u8F74\u7EBF\u7684\uFF1A\u672B\u7AEF\u662F\u4EE5\u5149\u6591\u4E3A\u5706\u5FC3\u7684\u5706\u5934\u3002
  // \u539F\u6765\u6309\u4E2D\u8F74\u7EBF\u7B97\u3001\u518D\u6CBF\u5149\u67F1\u65B9\u5411\u5E73\u5207\uFF0C\u672B\u7AEF\u662F\u4E00\u9053\u548C\u5149\u67F1\u4E00\u6837\u5BBD\u7684\u5E73\u53E3\uFF1B\u4E24\u76CF\u706F\u4ECE\u4E0D\u540C\u89D2\u5EA6\u6253\u5230\u540C\u4E00\u5904\uFF0C
  // \u4E24\u4E2A\u5E73\u53E3\u7684\u89D2\u9732\u5728\u5149\u6591\u4E24\u4FA7\uFF0C\u770B\u7740\u50CF\u4E2A X
  float perp = length(rel - d * clamp(along, 0.0, L));
  float k = clamp(along / L, 0.0, 1.0);
  float w = mix(0.004, uSpotR * 0.9, k) + b;
  float body = exp(-perp * perp / (w * w)) * smoothstep(-0.01, 0.04, along) * (0.25 + 0.75 * k * k);
  // \u5149\u6E90\u672C\u8EAB\uFF1A\u697C\u5E95\u4E00\u9897\u5F88\u4EAE\u7684\u706F
  float lamp = exp(-dot(rel, rel) / (0.00004 + b * b * 0.25)) * 2.5 / (1.0 + b * 50.0);
  return (body * 0.7 + lamp) * uSpotI;
}
// \u5DE6\u53F3\u4E24\u76CF\uFF0C\u5149\u6E90\u5DE6\u53F3\u5BF9\u79F0\uFF0C\u6253\u5230\u540C\u4E00\u4E2A\u5B57\u4E0A
float spotBeam(vec2 q, float b) { return beamFrom(uSpotSrc, q, b) + beamFrom(uSpotSrc2, q, b); }
`;var Rn=`${At}${Mt}${Ln}${Tn}
// \u300C\u821E\u6F6E\u8E0F\u62CD\u300D\u7684\u6C34\u8349\u4E00\u9879\uFF08nebbiaWeedSway.ts\uFF09\uFF1A\u5F39\u7C27\u73B0\u5728\u30010.05\u30010.1\u30010.15 \u79D2\u524D\u7684\u4F4D\u7F6E\uFF1B\u6839\u53D6\u73B0\u5728\u3001\u68A2\u53D6 0.15 \u79D2\u524D\uFF0C
// \u4ECE\u6839\u5F80\u68A2\u4F20
uniform vec4 uSway;
// \u6C34\u8349\u81EA\u5DF1\u7684\u6446\u52A8\u7559\u591A\u5C11\uFF1A1 \u7167\u5E38\uFF0C\u821E\u6F6E\u8E0F\u62CD\u7684\u6C34\u8349\u4E00\u9879\u5F00\u7740\u65F6 0\uFF08\u53EA\u8DDF\u62CD\u8D70\uFF09\uFF0C\u5207\u6362\u65F6\u6162\u6162\u8FC7\u6E21\uFF08nebbiaAquarium.ts\uFF09
uniform float uWeedIdle;
float weedKick(float s) {
  float f = clamp(s, 0.0, 1.0) * 3.0;
  return f < 1.0 ? mix(uSway.x, uSway.y, f) : f < 2.0 ? mix(uSway.y, uSway.z, f - 1.0) : mix(uSway.z, uSway.w, f - 2.0);
}
vec3 scene(vec2 q, float b) {
  float t = uTime, sharp = 1.0 - clamp(b * 25.0, 0.0, 1.0);
  vec3 deep = uSky0 * 0.55;
  vec3 col = mix(mix(uSky1, uLa, 0.3) * 1.25 + 0.02, deep, smoothstep(0.0, 0.95, q.y));
  vec3 lightC = mix(uLa, vec3(1.0), 0.45);
  // \u6C34\u9762\u7167\u4E0B\u6765\u7684\u5149\u675F\uFF0C\u8D8A\u5F80\u4E0B\u8D8A\u6DE1\uFF1B\u6700\u4E0A\u9762\u4E00\u5C42\u6C34\u9762\u7684\u7CBC\u5149
  float rx = q.x + q.y * 0.35;
  float rays = pow(0.5 + 0.5 * sin(rx * 9.0 + t * 0.3 + sin(rx * 3.1 - t * 0.2) * 1.5), 6.0)
             + 0.6 * pow(0.5 + 0.5 * sin(rx * 17.0 - t * 0.45), 8.0);
  col += lightC * mix(0.25, rays, sharp * 0.6 + 0.4) * (1.0 - smoothstep(0.0, 0.85, q.y)) * 0.13;
  col += lightC * 0.8 * exp(-q.y * 14.0) * (0.25 + 0.15 * sin(q.x * 30.0 + t * 1.3 + sin(q.x * 7.0)) * sharp);
  // \u6C99\u5E95\u548C\u7126\u6563\uFF08\u300C\u9A6C\u8DEF\u300D\uFF09
  if (sceneryOn(SCN_ROAD)) {
    float floorY = 0.89 + 0.015 * sin(q.x * 3.0);
    float caus = pow(abs(sin(q.x * 23.0 + sin(q.y * 40.0 + t) * 1.2 + t * 0.6) * sin(q.x * 17.0 - t * 0.5 + q.y * 30.0)), 3.0);
    col = mix(col, deep * 1.3 + 0.03 + lightC * caus * 0.12 * sharp, smoothstep(floorY - 0.01 - b, floorY + 0.01 + b, q.y));
  }
  // \u7901\u77F3\uFF08\u300C\u697C\u7FA4\u300D\uFF09\uFF1A\u9876\u4E0A\u88AB\u6C34\u9762\u7684\u5149\u7167\u4EAE\u3001\u5E26\u4E00\u70B9\u7126\u6563\uFF0C\u5F80\u4E0B\u6E10\u6697\uFF0C\u8868\u9762\u6709\u5751\u6D3C\u7684\u7EB9\u7406\uFF1B\u6BD4\u540E\u9762\u7684\u6C34\u4EAE\u4E00\u70B9\u624D\u770B\u5F97\u51FA\u662F\u77F3\u5934
  if (sceneryOn(SCN_BUILDINGS)) {
    float rockY = 0.8 + 0.07 * vnoise(vec2(q.x * 3.5, 1.0)) + 0.02 * vnoise(vec2(q.x * 14.0, 3.0));
    float under = max(q.y - rockY, 0.0);
    float tex = 0.75 + 0.5 * mix(0.5, vnoise(q * vec2(26.0, 34.0)) * 0.65 + vnoise(q * vec2(70.0, 90.0)) * 0.35, sharp);
    vec3 rock = mix(deep * 1.6 + lightC * 0.07, deep * 0.75, smoothstep(0.0, 0.09, under)) * tex;
    float rc = pow(abs(sin(q.x * 31.0 + t * 0.5 + sin(q.y * 50.0 - t * 0.7)) * sin(q.x * 19.0 - t * 0.4 + q.y * 37.0)), 4.0);
    rock += lightC * (0.16 * exp(-under * 70.0) + rc * 0.07 * sharp * (1.0 - smoothstep(0.0, 0.05, under)));
    col = mix(col, rock, smoothstep(rockY - b - 0.003, rockY + b + 0.003, q.y) * 0.95);
    // \u77F3\u810A\u524D\u9762\u4E00\u5757\u5757\u5706\u77F3\u5934\uFF1A\u6309\u692D\u7403\u7684\u6CD5\u7EBF\u7B97\u53D7\u5149\uFF08\u5149\u4ECE\u6C34\u9762\u5F80\u4E0B\u6253\uFF09\uFF0C\u9876\u4E0A\u4EAE\u3001\u5E95\u4E0B\u6697\uFF0C\u8FB9\u7F18\u88AB\u566A\u58F0\u5543\u5F97\u4E0D\u5706
    float rw = 0.17, rcx = floor(q.x / rw);
    for (float k = -1.0; k <= 1.0; k++) {
      float n = rcx + k, h = h1(n * 4.1 + 2.0);
      if (h > 0.7) continue;
      float rx = 0.06 + 0.05 * h1(n + 9.0), ry = rx * (0.55 + 0.3 * h1(n * 2.7));
      vec2 c = vec2((n + 0.3 + 0.4 * h1(n * 5.3)) * rw, 0.95);
      vec2 d = (q - c) / vec2(rx, ry);
      float edge = 0.12 * (vnoise(vec2(atan(d.y, d.x) * 2.5, n * 3.0)) - 0.5);
      float e = length(d) + edge, soft = (b + 0.003) / ry;
      float cover = smoothstep(1.0 + soft, 1.0 - soft, e);
      if (cover <= 0.0) continue;
      vec3 nrm = normalize(vec3(d * 0.9, sqrt(max(1.0 - dot(d, d), 0.04))));
      float lit = max(dot(nrm, normalize(vec3(-0.35, -1.0, 0.7))), 0.0);
      vec3 stone = (deep * 1.8 + lightC * 0.08) * (0.4 + 1.0 * lit) * tex + lightC * pow(lit, 6.0) * 0.16 * sharp;
      col = mix(col, stone, cover * 0.97);
    }
  }
  // \u6C34\u8349\uFF08\u300C\u697C\u7FA4\u300D\uFF09\u548C\u957F\u5728\u4E0A\u9762\u7684\u4E00\u4E32\u4E32\u8367\u5149\u7C92\u5B50\uFF08\u300C\u5149\u6591\u300D\uFF09\uFF1A\u6C34\u8349\u4ECE\u6839\u5230\u68A2\u4F20\u4E00\u9053\u6CE2\uFF0C\u6446\u5F97\u5FEB\u4E00\u70B9\uFF0C
  // \u300C\u821E\u6F6E\u8E0F\u62CD\u300D\u65F6\u518D\u8DDF\u62CD\u5F80\u4E00\u8FB9\u63A8\uFF08weedKick\uFF09\uFF1B\u7C92\u5B50\u8DDF\u7740\u8349\u8EAB\u4E00\u8D77\u6446\uFF0C\u8D8A\u5F80\u68A2\u8D8A\u4EAE\uFF0C\u5404\u81EA\u4E00\u95EA\u4E00\u95EA
  bool weeds = sceneryOn(SCN_BUILDINGS), glow = sceneryOn(SCN_LIGHTS);
  if (weeds || glow) {
    float cw = 0.06, cx = floor(q.x / cw);
    for (float k = -1.0; k <= 1.0; k++) {
      float n = cx + k, h = h1(n * 1.7 + 5.0);
      if (h > 0.45) continue;
      float top = 0.55 + 0.25 * h1(n + 2.0), base = 0.92, len = base - top;
      float sway = t * (3.6 + 1.8 * h) + h * 20.0, bend = 0.07 * (0.7 + 0.6 * h);
      if (weeds) {
        float s = clamp((base - q.y) / len, 0.0, 1.0);
        float x0 = (n + 0.5) * cw + sin(q.y * 11.0 + sway) * 0.025 * uWeedIdle * s + weedKick(s) * bend * s * s;
        float w = 0.003 * (1.0 - s * 0.6), we = sqrt(w * w + b * b), dx = q.x - x0;
        float a = (w / we) * exp(-dx * dx / (we * we)) * smoothstep(top - b, top + 0.02 + b, q.y) * step(q.y, base) * 0.5;
        col = mix(col, mix(deep, vec3(0.02, 0.08, 0.05), 0.6), a);
      }
      // \u8349\u68A2\u4E0A\u9762\u79BB\u7C92\u5B50\u592A\u8FDC\uFF08\u96FE\u7684\u9884\u6E32\u67D3\u8981\u7B97\u4E0A\u5149\u6655\u7CCA\u5F00\u7684\u8303\u56F4\uFF09\u5C31\u8DF3\u8FC7
      if (!glow || q.y < top - 0.05 - b * 3.0) continue;
      float s = clamp((base - q.y) / len, 0.0, 1.0);
      float N = 11.0, gap = len / (N - 1.0);
      // \u96FE\u540E\u9762\uFF08\u9884\u6E32\u67D3\uFF09\u7C92\u5B50\u7CCA\u6210\u4E00\u6761\uFF1A\u6309\u8FDE\u7EED\u7684\u4E00\u6761\u5149\u5E26\u7B97\uFF0C\u4E0D\u4E00\u9897\u9897\u7B97\uFF0C\u514D\u5F97\u5149\u6655\u6BD4\u95F4\u8DDD\u5BBD\u65F6\u6F0F\u7B97\u51FA\u65AD\u5C42
      if (b > 0.012) {
        float xs = (n + 0.5) * cw + sin(q.y * 11.0 + sway) * 0.025 * uWeedIdle * s + weedKick(s) * bend * s * s, dx = q.x - xs;
        float fj = s * (N - 1.0), ja = floor(fj);
        vec3 pc = mix(mix(pick(h1(n * 3.0 + ja)), pick(h1(n * 3.0 + ja + 1.0)), fj - ja), vec3(1.0), 0.25);
        float line = 0.0;
        for (float r3 = 0.0; r3 < 3.0; r3++) {
          float r = r3 < 0.5 ? 0.0018 + 0.0018 * s : r3 < 1.5 ? (0.0018 + 0.0018 * s) * 4.0 : 0.009 + 0.008 * s;
          float wgt = r3 < 0.5 ? 1.6 : r3 < 1.5 ? 0.25 : 0.4;
          // \u4E00\u9897 glowPt \u6CBF\u7AD6\u76F4\u65B9\u5411\u79EF\u5206\uFF0C\u518D\u9664\u4EE5\u95F4\u8DDD\uFF1A\u4E00\u4E32\u7C92\u5B50\u7684\u5E73\u5747\u4EAE\u5EA6
          float s2 = r * r + b * b;
          line += wgt * (r * r / s2) * exp(-dx * dx / s2 * 1.6) * sqrt(3.1416 * s2 / 1.6) / gap;
        }
        float e = 0.009 + b;
        line *= smoothstep(top - e, top + e, q.y) * smoothstep(base + e, base - e, q.y);
        col += pc * line * 0.7 * (0.35 + 0.65 * s) * uNeon;
        continue;
      }
      // \u6E05\u6670\u7684\u753B\u9762\u4E00\u9897\u9897\u7B97\uFF1A\u6700\u8FD1\u7684\u4E00\u9897\u524D\u540E\u5404\u4E24\u9897\uFF08\u5149\u6655\u6BD4\u95F4\u8DDD\u5BBD\uFF09\uFF0C\u8D85\u51FA\u4E24\u5934\u7684\u4E0D\u7B97\uFF0C\u4E0D\u4F1A\u628A\u68A2\u4E0A\u90A3\u9897\u7B97\u4E24\u904D
      float j0 = floor(s * (N - 1.0) + 0.5);
      for (float dj = -2.0; dj <= 2.0; dj++) {
        float j = j0 + dj, sj = j / (N - 1.0);
        if (j < 0.0 || j > N - 1.0) continue;
        float py = base - sj * len;
        vec2 pp = vec2((n + 0.5) * cw + sin(py * 11.0 + sway) * 0.025 * uWeedIdle * sj + weedKick(sj) * bend * sj * sj, py);
        float tw = 0.45 + 0.55 * pow(0.5 + 0.5 * sin(t * (2.5 + h1(n * 9.0 + j) * 3.0) + j * 1.7 + h * 30.0), 2.0);
        float pr = 0.0018 + 0.0018 * sj;
        vec3 pc = mix(pick(h1(n * 3.0 + j)), vec3(1.0), 0.25);
        // \u6BCF\u9897\u5E26\u4E00\u5708\u5927\u5149\u6655\uFF1A\u96FE\u540E\u9762\u7EC6\u5C0F\u7684\u4EAE\u70B9\u7CCA\u6CA1\u4E86\uFF0C\u5149\u6655\u7CCA\u5F00\u8FD8\u662F\u4E00\u56E2\u56E2\u5F69\u8272\u7684\u5149
        vec2 d = q - pp;
        col += pc * (glowPt(d, pr, b, 0.0) * 1.6 + glowPt(d, pr * 4.0, b, 0.0) * 0.25 + glowPt(d, 0.009 + 0.008 * sj, b, 0.0) * 0.4) * tw * (0.35 + 0.65 * sj) * uNeon;
      }
    }
  }
  col += jellies(q, b);
  col = aqBubbles(col, q, b, mix(lightC, vec3(1.0), 0.4));
  // \u805A\u5149\u706F\uFF1A\u4ECE\u6C34\u9762\u4E0A\u65B9\u6253\u5230\u6B63\u5728\u5199\u7684\u5B57\u4E0A
  col += lightC * spotBeam(q, b) * 0.8;
  return col;
}
`;var Bn=`${At}// \u8DEF\u706F\u548C\u62DB\u724C\uFF08\u5012\u5F71\u4E5F\u7528\u5B83\uFF09
vec3 lampsSigns(vec2 q, float b, float t) {
  vec3 c = vec3(0.0);
  // \u62DB\u724C\u3001\u5E97\u9762\uFF1A\u8FD1\uFF0C\u79FB\u52A8\u5FEB\uFF0C\u5E26\u6A2A\u5411\u62D6\u5F71
  float xs = q.x + t * 0.42, cw = 0.34, streak = 0.012 * uBus;
  float cs = floor(xs / cw);
  // \u62DB\u724C\u7684\u706F\u5728 0.46\u20130.56 \u9AD8\u3001\u5E97\u9762\u5728 0.645\uFF08\u5012\u5F71\u8C03\u7528\u65F6 q\u3001b \u4E0D\u4E00\u6837\uFF0C\u5404\u81EA\u5224\u65AD\uFF09
  bool sg = abs(q.y - 0.51) < 0.05 + reach(0.016, b + 0.002), sh = abs(q.y - 0.645) < reach(0.026, b + 0.003);
  if (sg || sh) for (float k = -1.0; k <= 1.0; k++) {
    float n = cs + k;
    // \u62DB\u724C\u3001\u5E97\u9762\u7684\u706F\uFF1A\u90FD\u753B\u6210\u5706\u7684\u6563\u666F\u5149\u6591\uFF08\u8FDC\u5904\u7684\u706F\u5931\u7126\u540E\u662F\u5706\u7684\uFF09\uFF0C\u4E0D\u753B\u65B9\u5757
    if (sg) {
      vec2 cen = vec2((n + 0.2 + 0.6 * h1(n)) * cw, 0.46 + 0.1 * h1(n + 17.0));
      if (h1(n + 33.0) < 0.75) c += pick(h1(n + 2.0)) * glowPt(vec2(xs, q.y) - cen, 0.006 + 0.01 * h1(n + 5.0), b + 0.002, streak) * 1.6;
    }
    // \u5E97\u9762\uFF1A\u5E95\u5C42\u4E00\u4E24\u56E2\u6696\u5149
    vec2 shop = vec2((n + 0.5) * cw, 0.645);
    if (sh && h1(n + 41.0) < 0.6) c += mix(SODIUM, pick(h1(n + 8.0)), 0.3) * glowPt(vec2(xs, q.y) - shop, 0.016 + 0.01 * h1(n + 3.0), b + 0.003, streak) * 0.9;
  }
  // \u8DEF\u706F\uFF1A\u4E2D\u666F\uFF0C\u706F\u5934 + \u96E8\u91CC\u7684\u5927\u5149\u6655\uFF080.36 \u9AD8\uFF0C\u5149\u6655\u534A\u5F84 0.07\uFF09
  float xl = q.x + t * 0.22, lw = 0.55;
  float cl = floor(xl / lw);
  if (abs(q.y - 0.36) < reach(0.07, b)) for (float k = -1.0; k <= 1.0; k++) {
    vec2 d = vec2(xl - (cl + k + 0.5) * lw, q.y - 0.36);
    c += SODIUM * (glowPt(d, 0.007, b, 0.004 * uBus) * 2.6 + glowPt(d, 0.07, b, 0.0) * 0.3);
  }
  return c;
}
// \u4E00\u5C42\u697C\u7FA4\uFF08layer 0 = \u8FDC\uFF0C1 = \u8FD1\uFF09\u3002\u8FD4\u56DE rgb = \u989C\u8272\uFF0Ca = \u8986\u76D6\u5EA6\u3002
// \u6BCF\u683C\u4E00\u680B\uFF1A\u5BBD\u5EA6\u3001\u9AD8\u5EA6\u968F\u673A\uFF0C\u4E00\u534A\u5E26\u6536\u5206\u7684\u9876\u5C42\uFF0C\u5C11\u6570\u9876\u4E0A\u6709\u5929\u7EBF\uFF1B\u7ACB\u9762\u4E0B\u4EAE\u4E0A\u6697\uFF08\u88AB\u8857\u706F\u7167\uFF09\u3001\u4E00\u4FA7\u6709\u4E00\u9053\u8FB9\u5149\uFF1B
// \u7A97\u662F\u5C0F\u683C\u5B50\uFF0C\u6BCF\u680B\u4EAE\u706F\u6BD4\u4F8B\u4E0D\u540C\uFF0C\u6709\u7684\u6574\u5C42\u5168\u9ED1\uFF0C\u4EAE\u7740\u7684\u7A97\u5206\u6696\u767D\u3001\u51B7\u767D\u548C\u4E3B\u9898\u8272\uFF0C\u4EAE\u5EA6\u4E0D\u4E00\u3002
vec4 building(vec2 q, float b, float t, float layer) {
  float near = layer;
  float x = q.x + t * mix(0.02, 0.035, near) + layer * 7.7;
  float cw = mix(0.065, 0.12, near), aa = max(b, 0.0012);
  float c0 = floor(x / cw);
  vec4 res = vec4(0.0);
  // \u6BCF\u680B\u697C\uFF08\u8FDE\u6536\u5206\u9876\u5C42\u3001\u5929\u7EBF\uFF09\u90FD\u843D\u5728\u81EA\u5DF1\u90A3\u4E00\u683C\u91CC\uFF0C\u5DE6\u53F3\u90BB\u5C45\u53EA\u5728\u79BB\u683C\u8FB9\u4E0D\u5230\u6A21\u7CCA\u534A\u5F84\uFF08\u518D\u52A0\u5929\u7EBF\u5BBD\uFF09\u65F6\u624D\u78B0\u5F97\u5230\u8FD9\u4E2A\u50CF\u7D20\uFF1A
  // \u79BB\u5F97\u66F4\u8FDC\u65F6\u90BB\u5C45\u7684\u8986\u76D6\u5EA6\u5FC5\u7136\u662F 0\uFF0C\u8DF3\u8FC7\uFF0C\u753B\u9762\u4E0D\u53D8\u3002\u6E05\u6670\u7A97\u5916\u6A21\u7CCA\u534A\u5F84\u5F88\u5C0F\uFF0C\u5927\u90E8\u5206\u50CF\u7D20\u53EA\u7528\u7B97\u672C\u683C\u4E00\u680B
  float fx = x - c0 * cw, nbReach = aa + 0.0013;
  for (float k = -1.0; k <= 1.0; k++) {
    if ((k < 0.0 && fx > nbReach) || (k > 0.0 && cw - fx > nbReach)) continue;
    float n = c0 + k + layer * 100.0;
    float w = cw * (0.72 + 0.26 * h1(n));
    float left = (c0 + k) * cw + (cw - w) * h1(n + 1.0);
    float lx = x - left;
    float hgt = mix(0.07, 0.11, near) + mix(0.16, 0.27, near) * pow(h1(n + 2.0), 1.5);
    float base = HZ + near * 0.015;
    float top = base - hgt;
    // \u6536\u5206\u7684\u9876\u5C42
    bool tier = h1(n + 3.0) < 0.5;
    float tw = w * (0.5 + 0.25 * h1(n + 4.0)), tl = (w - tw) * 0.5, th = hgt * (0.12 + 0.15 * h1(n + 5.0));
    float body = smoothstep(-aa, aa, lx) * smoothstep(-aa, aa, w - lx) * smoothstep(-aa, aa, q.y - top);
    float up = tier ? smoothstep(-aa, aa, lx - tl) * smoothstep(-aa, aa, tl + tw - lx) * smoothstep(-aa, aa, q.y - (top - th)) : 0.0;
    float roof = tier ? top - th : top;
    // \u5929\u7EBF
    float ant = h1(n + 6.0) < 0.3 ? smoothstep(0.0012 + aa, 0.0, abs(lx - w * 0.5)) * smoothstep(-aa, aa, q.y - (roof - 0.04 - 0.03 * h1(n + 7.0))) : 0.0;
    float cov = max(max(body, up), ant);
    if (cov <= 0.0) continue;
    // \u7ACB\u9762\uFF1A\u6697\u8272\uFF0C\u6309\u697C\u7565\u6709\u5DEE\u522B\uFF1B\u8D8A\u5F80\u4E0B\u8D8A\u88AB\u8857\u9762\u7684\u706F\u7167\u4EAE\uFF1B\u5DE6\u4FA7\u4E00\u9053\u7EC6\u8FB9\u5149
    vec3 fac = mix(uSky0, vec3(0.015, 0.018, 0.025), 0.55) * (0.7 + 0.6 * h1(n + 8.0));
    float lowLit = pow(clamp((q.y - roof) / (base - roof), 0.0, 1.0), 2.5);
    fac += mix(SODIUM, uLa, 0.5) * 0.1 * lowLit * (1.0 - 0.75 * uDay);
    fac += mix(uSky1, uLb, 0.3) * 0.12 * smoothstep(0.003 + aa, 0.0, lx) * body;
    // \u767D\u5929\uFF1A\u7ACB\u9762\u88AB\u9634\u5929\u7684\u5929\u5149\u7167\u6210\u4E2D\u7070\uFF08\u6309\u697C\u7565\u6709\u6DF1\u6D45\uFF09\uFF0C\u591C\u91CC\u7684\u6697\u8F6E\u5ED3\u548C\u8857\u706F\u7167\u5230\u7684\u90A3\u622A\u6DE1\u4E0B\u53BB
    fac = mix(fac, mix(uSky0, uSky1, 0.45) * (0.78 + 0.2 * h1(n + 8.0)), uDay * 0.85);
    // \u7A97\u683C
    float fh = mix(0.0075, 0.012, near), wc = mix(0.0055, 0.0085, near);
    vec2 g = vec2((lx - wc * 0.6) / wc, (q.y - roof - fh * 0.8) / fh);
    vec2 id = floor(g), f = fract(g);
    float dens = 0.15 + 0.5 * h1(n + 9.0);
    float floorOn = step(0.18, hash(vec2(id.y, n)));
    float on = step(hash(id + n * 3.7), dens) * floorOn;
    // \u7A97\u533A\u8FB9\u754C\u8DDF\u7740\u6A21\u7CCA\u534A\u5F84\u53D8\u8F6F\uFF0C\u7CCA\u5F00\u65F6\u4E0D\u51FA\u786C\u8FB9
    float inside = smoothstep(-aa, aa, lx - wc * 0.6) * smoothstep(-aa, aa, w - wc * 0.6 - lx) * smoothstep(-aa, aa, q.y - roof - fh * 0.8) * smoothstep(-aa, aa, base - fh - q.y);
    float pane = smoothstep(0.32, 0.22, abs(f.x - 0.5)) * smoothstep(0.3, 0.2, abs(f.y - 0.5));
    // \u88AB\u96FE\u7CCA\u5F00\u65F6\u7A97\u683C\u53D8\u6210\u5E73\u5747\u4EAE\u5EA6\uFF0C\u4E0D\u95EA
    float blurMix = clamp(b / (wc * 0.8), 0.0, 1.0);
    float win = mix(pane * on, 0.3 * dens * 0.82, blurMix) * inside * max(body, up);
    // \u767D\u5929\u7A97\u91CC\u7684\u706F\u57FA\u672C\u5173\u6389\uFF0C\u53EA\u5269\u6697\u4E0B\u6765\u7684\u73BB\u7483
    win *= mix(1.0, 0.3, uDay);
    float hc = hash(id + n * 1.3);
    vec3 wcol = hc < 0.5 ? vec3(1.0, 0.78, 0.5) : (hc < 0.8 ? vec3(0.78, 0.88, 1.0) : pick(hash(id + 5.0)));
    // \u7CCA\u5F00\u65F6\u6BCF\u683C\u7684\u989C\u8272\u3001\u4EAE\u5EA6\u4E5F\u6362\u6210\u5E73\u5747\u503C\uFF0C\u5426\u5219\u4F1A\u51FA\u73B0\u9A6C\u8D5B\u514B
    wcol = mix(wcol * (0.55 + 0.6 * hash(id + 2.9)), vec3(0.95, 0.82, 0.66) * 0.85, blurMix);
    vec3 bc = fac + wcol * win * mix(0.7, 1.0, near);
    // \u8FDC\u5C42\u88AB\u5927\u6C14\u51B2\u6DE1\uFF0C\u5F80\u5929\u8272\u9760
    bc = mix(bc, mix(uSky0, uSky1, 0.7), mix(0.45, 0.12, near));
    res = vec4(mix(res.rgb, bc, cov), max(res.a, cov));
  }
  return res;
}
// \u4ECE\u697C\u7FA4\u7F13\u5B58\u53D6\u4E00\u5C42\uFF08\u9884\u4E58\u989C\u8272\uFF09\uFF1A\u6A2A\u5411\u6309\u8FD9\u5C42\u7684\u901F\u5EA6\uFF08building \u91CC\u7684 0.02\u30010.035\uFF09\u5E73\u79FB\uFF0C\u73AF\u5F62\u53D6\u6837
vec4 bldAt(sampler2D s, vec2 q, float t, float speed, vec3 g) {
  // \u6CA1\u6709 mipmap\uFF1B\u5728\u5206\u652F\u91CC\u53D6\u6837\uFF0C\u7528 textureLod \u4E0D\u4F9D\u8D56\u5BFC\u6570
  return textureLod(s, vec2((q.x + t * speed) / g.z, (q.y - g.x) / (g.y - g.x)), 0.0);
}
// \u4E3B\u9898\u8272\u9713\u8679\uFF08\u7167\u96E8\u6E56\u7684\u8FDC\u5904\u706F\u5149\uFF09\uFF1A\u697C\u7FA4\u4E4B\u95F4\u5BC6\u5BC6\u7684\u5F69\u8272\u5C0F\u6563\u666F\uFF0C\u5076\u5C14\u4E00\u5927\u56E2\u9713\u8679\u5E26\u4E00\u5708\u5F88\u5927\u7684\u5149\u6655\u3002
// \u989C\u8272\u53D6\u8FD9\u9996\u6B4C\u7684\u4E09\u4E2A\u706F\u5149\u8272\uFF1B\u79FB\u52A8\u901F\u5EA6\u4ECB\u4E8E\u697C\u7FA4\u548C\u8DEF\u706F\u4E4B\u95F4\u3002\u5012\u5F71\u4E5F\u7528\u5B83\u3002
vec3 neonLights(vec2 q, float b, float t) {
  vec3 c = vec3(0.0);
  float bb = b + 0.003;   // \u6563\u666F\u672C\u8EAB\u5C31\u662F\u865A\u7684
  // \u5C0F\u6563\u666F\uFF1A\u4E24\u6392\u683C\u5B50\uFF0C\u6BCF\u683C\u6700\u591A\u4E00\u9897\uFF0C\u843D\u5728\u697C\u7FA4\u90A3\u4E00\u6BB5\u9AD8\u5EA6\u91CC\uFF080.38\u20130.58\uFF09
  if (abs(q.y - (HZ - 0.12)) < 0.1 + reach(0.012, bb)) for (float row = 0.0; row < 2.0; row++) {
    float x = q.x + t * (0.06 + row * 0.03) + row * 7.3, cw = 0.045 - row * 0.012;
    float c0 = floor(x / cw);
    for (float k = -1.0; k <= 1.0; k++) {
      float n = c0 + k + row * 300.0;
      if (h1(n + 11.0) > 0.85) continue;
      vec2 cen = vec2((c0 + k + 0.15 + 0.7 * h1(n)) * cw, HZ - 0.02 - 0.2 * pow(h1(n + 3.0), 1.6));
      float r = 0.004 + 0.008 * pow(h1(n + 6.0), 3.0);
      c += pick(h1(n + 9.0)) * glowPt(vec2(x, q.y) - cen, r, bb, 0.0) * (1.0 + 1.8 * h1(n + 13.0));
    }
  }
  // \u5927\u9713\u8679\uFF1A\u7A00\u758F\uFF0C\u4E00\u4E2A\u4EAE\u6838 + \u4E00\u5708\u5F88\u5927\u7684\u540C\u8272\u5149\u6655\uFF08\u96E8\u6E56\u5DE6\u8FB9\u90A3\u76CF\u6D0B\u7EA2\u706F\uFF09
  float xb = q.x + t * 0.1, bw = 0.75, cb = floor(xb / bw);
  if (abs(q.y - (HZ - 0.14)) < 0.06 + reach(0.13, b)) for (float k = -1.0; k <= 1.0; k++) {
    float n = cb + k + 500.0;
    vec2 d = vec2(xb - (cb + k + 0.2 + 0.6 * h1(n)) * bw, q.y - (HZ - 0.08 - 0.12 * h1(n + 2.0)));
    vec3 lc = pick(h1(n + 4.0));
    c += lc * (glowPt(d, 0.014, bb, 0.0) * 2.0 + glowPt(d, 0.13, b, 0.0) * 0.4);
  }
  return c;
}
${Mt}
// \u96EA\u591C\u7684\u5730\u9762\uFF1A\u4E00\u5C42\u54D1\u5149\u7684\u79EF\u96EA\uFF0C\u4E0D\u662F\u955C\u9762\u3002\u4F4E\u9891\u8D77\u4F0F\u52A0\u7EC6\u9897\u7C92\uFF0C\u706F\u5149\u53EA\u5728\u96EA\u4E0A\u644A\u6210\u8F6F\u8F6F\u7684\u4E00\u56E2\u4EAE\uFF0C\u4E0D\u62C9\u7AD6\u76F4\u5149\u67F1\u3002
// uSnowLight \u662F\u8FD9\u4E00\u4E3B\u9898\u4E0B\u7684\u5B9E\u9645\u96EA\u5730\u4EAE\u5EA6\uFF08\u6DF1\u8272 0..0.33\u3001\u6D45\u8272 0.67..1\uFF09\uFF1A\u4F4E\u65F6\u53EA\u5269\u5F88\u6697\u7684\u5E95\u8272\uFF0C\u9AD8\u65F6\u96EA\u9762\u53D1\u4EAE\uFF1B\u5E95\u8272\u6574\u4F53\u538B\u5F97\u6BD4\u539F\u6765\u7684\u4EAE\u96EA\u4F4E\u4E00\u622A\u3002
vec3 snowGround(vec2 q, float b, float t) {
  float n = vnoise(vec2(q.x * 5.0 + t * 0.03, q.y * 16.0));
  float grain = vnoise(vec2(q.x * 90.0, q.y * 260.0));
  vec3 base = mix(vec3(0.26, 0.32, 0.44), vec3(0.52, 0.60, 0.74), smoothstep(ROAD, 1.02, q.y));
  return base * (0.86 + 0.2 * n + 0.07 * grain) * (0.75 + 0.25 * min(uSnowLight, 1.0));
}
float snowDisc(vec2 d, float r, float aa) { return 1.0 - smoothstep(r - aa, r + aa, length(d)); }
// \u8DEF\u8FB9\u4E00\u4E2A\u96EA\u4EBA\uFF1A\u4E09\u4E2A\u96EA\u7403\u645E\u8D77\u6765\uFF0C\u7164\u7403\u773C\u775B\u3001\u80E1\u841D\u535C\u9F3B\u5B50\u3001\u6811\u679D\u624B\u81C2\u3001\u4E3B\u9898\u8272\u56F4\u5DFE\uFF1B\u8DDF\u7740\u8857\u666F\u5F80\u540E\u9000\uFF0C\u9694\u7740\u4E00\u6BB5\u8DEF\u4E00\u4E2A\u3002
// \u8FD4\u56DE\u9884\u4E58\u989C\u8272\u548C\u8986\u76D6\u5EA6\uFF0C\u548C\u697C\u7FA4\u7F13\u5B58\u4E00\u6837\u7531\u8C03\u7528\u65B9\u6DF7\u8FDB\u53BB\u3002
vec4 snowman(vec2 q, float b, float t) {
  float aa = max(b, 0.0016);
  float x = q.x + t * 0.22, cw = 1.9, c0 = floor(x / cw);
  vec4 res = vec4(0.0);
  for (float k = -1.0; k <= 1.0; k++) {
    float n = c0 + k;
    if (h1(n + 77.0) < 0.4) continue;   // \u9694\u4E00\u6BB5\u8DEF\u624D\u6709\u4E00\u4E2A
    float sx = (n + 0.35 + 0.3 * h1(n + 3.0)) * cw;
    float dx = x - sx;
    if (abs(dx) > reach(0.11, aa)) continue;
    vec2 d = vec2(dx, q.y - 0.94);
    if (abs(d.y) > reach(0.2, aa)) continue;
    float lo = snowDisc(d - vec2(0.0, -0.05), 0.050, aa);
    float mid = snowDisc(d - vec2(0.0, -0.12), 0.037, aa);
    float head = snowDisc(d - vec2(0.0, -0.175), 0.027, aa);
    float body = max(max(lo, mid), head);
    if (body <= 0.0) continue;
    // \u96EA\u7403\uFF1A\u4E0A\u4EAE\u4E0B\u6697\uFF0C\u5E26\u4E00\u70B9\u84DD\uFF1B\u96EA\u5730\u88AB\u538B\u6697\u65F6\u96EA\u4EBA\u4E5F\u8DDF\u7740\u6697\u4E00\u70B9\uFF0C\u4E0D\u81F3\u4E8E\u4ECE\u5730\u4E0A\u8DF3\u51FA\u6765
    vec3 snow = vec3(0.90, 0.94, 1.0) * (0.82 + 0.18 * smoothstep(0.06, -0.04, d.y)) * (0.85 + 0.15 * min(uSnowLight, 1.0));
    // \u624B\u81C2\uFF08\u4E24\u6839\u67AF\u679D\uFF09\u3001\u56F4\u5DFE\u3001\u773C\u775B\u3001\u80E1\u841D\u535C\u9F3B\u5B50
    float arms = softBox(d - vec2(-0.058, -0.135), vec2(0.035, 0.0022), aa) + softBox(d - vec2(0.058, -0.135), vec2(0.035, 0.0022), aa);
    float scarf = softBox(d - vec2(0.0, -0.155), vec2(0.030, 0.0055), aa);
    float eyes = snowDisc(d - vec2(-0.009, -0.179), 0.0032, aa) + snowDisc(d - vec2(0.009, -0.179), 0.0032, aa);
    float nose = softBox(d - vec2(0.015, -0.173), vec2(0.013, 0.003), aa);
    vec3 col = mix(snow, vec3(0.16, 0.12, 0.09), clamp(arms, 0.0, 1.0));
    col = mix(col, mix(uLa, SODIUM, 0.2), clamp(scarf, 0.0, 1.0));
    col = mix(col, vec3(0.03, 0.04, 0.06), clamp(eyes, 0.0, 1.0));
    col = mix(col, vec3(1.0, 0.52, 0.14), clamp(nose, 0.0, 1.0));
    res = vec4(mix(res.rgb, col, body), max(res.a, body));
  }
  return res;
}
// \u516C\u4EA4\u8F66\u4FA7\u7A97\u5916\u7684\u8857\u666F\uFF1A\u8FDC\u5904\u697C\u7FA4\u6162\u3001\u8DEF\u706F\u4E2D\u901F\u3001\u62DB\u724C\u548C\u8F66\u706F\u5FEB\u3002\u6DF1\u8272\u4E3B\u9898\u662F\u7EC6\u96E8\u90FD\u5E02\u7684\u591C\u666F\uFF0C
// \u6D45\u8272\u4E3B\u9898\uFF08uDay = 1\uFF09\u662F\u767D\u5929\u7684\u7EC6\u96E8\u90FD\u5E02\uFF1A\u9634\u5929\u7684\u7070\u5929\u7A7A\u3001\u7ACB\u9762\u88AB\u5929\u5149\u7167\u4EAE\uFF0C\u9713\u8679\u3001\u62DB\u724C\u548C\u805A\u5149\u706F\u538B\u6697\uFF0C\u9713\u8679\u5B8C\u5168\u5173\u6389\u3002
vec3 scene(vec2 q, float b) {
  float t = uTime * uBus;
  // \u767D\u5929\uFF1A\u706F\u5149\u90FD\u538B\u6697\uFF1B\u9713\u8679\uFF08\u697C\u7FA4\u95F4\u7684\u5F69\u8272\u6563\u666F\u3001\u5929\u8FB9\u7684\u8F89\u5149\u548C\u5B83\u4EEC\u7684\u5012\u5F71\uFF09\u6574\u5757\u5173\u6389\uFF0C\u6D45\u8272\u6A21\u5F0F\u4E0B\u4E0D\u95EA
  float dayDim = mix(1.0, 0.22, uDay);
  float neonAmt = uNeon * (1.0 - uDay);
  vec3 col = mix(uSky0, uSky1, smoothstep(0.0, HZ, q.y));
  col += mix(uLa, SODIUM, 0.4) * 0.14 * exp(-abs(q.y - HZ + 0.12) * 6.0) * dayDim * (1.0 - uDay);
  // \u697C\u7FA4\uFF1A\u8FDC\u8FD1\u4E24\u5C42\uFF0C\u8FDC\u5C42\u77EE\u3001\u6DE1\u3001\u7A97\u5C0F\uFF1B\u8FD1\u5C42\u9AD8\u3001\u7EC6\u8282\u591A
  float aa = max(b, 0.0015), c0;
  // \u697C\u7FA4\u8D70\u7F13\u5B58\uFF08nebbiaBuildingCache.ts\uFF09\u3002\u6C34\u73E0\u900F\u955C\uFF08b = 0.006\uFF09\u6298\u5C04\u5F97\u8FDC\uFF0C\u4F1A\u53D6\u5230\u7F13\u5B58\u8303\u56F4\u5916\u9762\uFF0C\u7167\u65E7\u73B0\u7B97\uFF08\u53EA\u5360\u51E0\u9897\u6C34\u73E0\u7684\u9762\u79EF\uFF09\uFF1B
  // \u7F13\u5B58\u8FD8\u6CA1\u753B\u597D\u7684\u90A3\u6863\u4E5F\u73B0\u7B97
  bool bldOn = sceneryOn(SCN_BUILDINGS);
  bool cached = b < 0.002 ? uBldOn.x : (b > 0.05 ? uBldOn.z : (b > 0.02 ? uBldOn.y : false));
  if (bldOn && cached) {
    vec4 bf, bn;
    if (b > 0.05) { bf = bldAt(uBld4, q, t, 0.02, uBldGeo[2]); bn = bldAt(uBld5, q, t, 0.035, uBldGeo[2]); }
    else if (b > 0.02) { bf = bldAt(uBld2, q, t, 0.02, uBldGeo[1]); bn = bldAt(uBld3, q, t, 0.035, uBldGeo[1]); }
    else { bf = bldAt(uBld0, q, t, 0.02, uBldGeo[0]); bn = bldAt(uBld1, q, t, 0.035, uBldGeo[0]); }
    col = col * (1.0 - bf.a) + bf.rgb;
    col = col * (1.0 - bn.a) + bn.rgb;
  } else if (bldOn) {
    vec4 bf = building(q, b, t, 0.0);
    col = mix(col, bf.rgb, bf.a);
    vec4 bn = building(q, b, t, 1.0);
    col = mix(col, bn.rgb, bn.a);
  }
  // \u4E3B\u9898\u8272\u9713\u8679\u538B\u5728\u697C\u7FA4\u524D\u9762\uFF1B\u5929\u8FB9\u518D\u94FA\u4E00\u5C42\u5F88\u5BBD\u7684\u4E3B\u9898\u8272\u8F89\u5149
  bool lightsOn = sceneryOn(SCN_LIGHTS);
  if (lightsOn) {
    col += (neonLights(q, b, t) + uLa * 0.12 * exp(-abs(q.y - HZ + 0.1) * 5.0)) * neonAmt;
    col += lampsSigns(q, b, t) * dayDim;
  }
  // \u5730\u9762\uFF1A\u96EA\u591C\u662F\u54D1\u5149\u7684\u79EF\u96EA\uFF08\u8DEF\u8FB9\u6709\u96EA\u4EBA\uFF09\uFF0C\u96E8\u591C\u624D\u662F\u6E7F\u8DEF\u9762\u548C\u955C\u9762\u5012\u5F71\uFF08\u8DEF\u9762\u5173\u6389\u65F6\u8F66\u706F\u4E5F\u6CA1\u6709\u5012\u5F71\uFF09
  float road = sceneryOn(SCN_ROAD) ? smoothstep(ROAD - aa, ROAD + aa, q.y) : 0.0;
  if (uSnowNight > 0.5) {
    col = mix(col, snowGround(q, b, t), road * 0.92);
    if (road > 0.0 && lightsOn) {
      // \u706F\u5149\u5728\u96EA\u4E0A\u644A\u6210\u4E00\u5C0F\u7247\u67D4\u5149\uFF0C\u4E0D\u62C9\u5012\u5F71\uFF1A\u5927\u5E45\u6A21\u7CCA\u3001\u53EA\u5728\u96EA\u9762\u4E0A\u52A0\u8272\uFF1B\u5F3A\u5EA6\u8DDF\u96EA\u5730\u5149\u7167\u4E00\u8D77\u8C03
      col += lampsSigns(vec2(q.x, 0.36), b + 0.05, t) * road * 0.5 * uSnowLight;
      col += neonLights(vec2(q.x, HZ - 0.12), b + 0.05, t) * road * 0.3 * neonAmt * uSnowLight;
    }
    // \u96EA\u4EBA\u7ACB\u5728\u96EA\u5730\u4E0A\uFF08\u8DEF\u9762\u5173\u6389\u5C31\u4E0D\u753B\uFF09
    if (road > 0.0) {
      vec4 sm = snowman(q, b, t);
      col = col * (1.0 - sm.a) + sm.rgb;
    }
  } else {
    col = mix(col, uSky0 * 0.5, road * 0.85);
    // \u5012\u5F71\u90FD\u4E58 road\uFF0C\u8DEF\u9762\u4EE5\u4E0A\u6070\u597D\u662F 0\uFF1A\u76F4\u63A5\u8DF3\u8FC7\uFF0C\u753B\u9762\u4E0D\u53D8\uFF0C\u7701\u6389\u5C4F\u4E0A\u5927\u534A\u50CF\u7D20\u7684\u4E24\u6574\u5957\u62DB\u724C\u3001\u9713\u8679\u8BA1\u7B97
    if (road > 0.0 && lightsOn) {
      vec2 qr = vec2(q.x, ROAD - (q.y - ROAD) * 0.55);
      col += lampsSigns(qr, b + 0.012, t) * road * 0.35;
      // \u9713\u8679\u5012\u5F71\uFF1A\u7EB5\u5411\u538B\u5F97\u66F4\u6241\uFF0C\u6240\u4EE5\u5728\u6E7F\u8DEF\u9762\u4E0A\u62C9\u6210\u7AD6\u76F4\u7684\u5149\u67F1\uFF08\u96E8\u6E56\u7684\u5012\u5F71\u505A\u6CD5\uFF09
      vec2 qn = vec2(q.x, HZ - (q.y - ROAD) * 0.22);
      col += neonLights(qn, b + 0.008, t) * road * 0.45 * neonAmt;
    }
  }
  // \u8F66\u706F\uFF1A\u540C\u5411\u8F66\u9053\u5C3E\u706F\uFF08\u7EA2\uFF09\uFF0C\u5BF9\u5411\u8F66\u9053\u524D\u706F\uFF08\u767D\uFF09\uFF0C\u5FEB\u901F\u63A0\u8FC7\u62D6\u51FA\u957F\u5F71
  if (sceneryOn(SCN_CARS)) for (float lane = 0.0; lane < 2.0; lane++) {
    float sp = lane < 0.5 ? 0.55 : -1.1, ly = lane < 0.5 ? 0.76 : 0.83, ww = 0.9;
    float xc = q.x + t * sp, cc = floor(xc / ww);
    vec3 lc = (lane < 0.5 ? vec3(1.0, 0.18, 0.12) : vec3(1.0, 0.95, 0.85)) * mix(1.0, 0.6, uDay);
    // \u8F66\u706F\u548C\u5B83\u5728\u8DEF\u9762\u4E0A\u7684\u5012\u5F71\u7EB5\u5411\u90FD\u7167\u4E0D\u5230\u8FD9\u4E00\u884C\uFF08\u5012\u5F71\u4E58 road\uFF0C\u8DEF\u9762\u4EE5\u4E0A\u672C\u6765\u5C31\u662F 0\uFF09\u5C31\u8DF3\u8FC7\u8FD9\u6761\u8F66\u9053
    bool hd = abs(q.y - ly) < reach(0.004, b), rf = road > 0.0 && abs((q.y - ly) * 3.0 - 0.03) < reach(0.02, b * 2.0);
    if (!hd && !rf) continue;
    for (float k = -1.0; k <= 1.0; k++) {
      float n = cc + k + lane * 50.0;
      if (h1(n) > 0.6) continue;
      float cx = (cc + k + 0.2 + 0.6 * h1(n + 4.0)) * ww;
      float st = abs(sp) * 0.03 * uBus;
      if (hd) {
        c0 = glowPt(vec2(xc - cx + 0.035, q.y - ly), 0.004, b, st) + glowPt(vec2(xc - cx - 0.035, q.y - ly), 0.004, b, st);
        col += lc * c0 * 2.2;
      }
      if (rf) {
        // \u96EA\u5730\u4E0A\u662F\u5316\u5F00\u7684\u67D4\u5149\u6591\uFF0C\u4E0D\u662F\u6E7F\u8DEF\u9762\u88AB\u62C9\u957F\u7684\u955C\u9762\u706F\u5F71
        if (uSnowNight > 0.5) col += lc * glowPt(vec2(xc - cx, (q.y - ly) * 1.6 - 0.02), 0.022, b + 0.012, st) * road * 0.22 * uSnowLight;
        else col += lc * glowPt(vec2(xc - cx, (q.y - ly) * 3.0 - 0.03), 0.02, b * 2.0, st) * road * 0.3;
      }
    }
  }
  // \u7A97\u5916\u7684\u96E8\uFF1A\u76F8\u5BF9\u8F66\u8EAB\u7684\u901F\u5EA6 = \u5F80\u4E0B\u843D + \u5F80\u540E\uFF08\u8F66\u5F80\u53F3\u5F00\uFF0C\u7A97\u5916\u5F80\u5DE6\u8D70\uFF09\uFF0C\u8F66\u8D8A\u5FEB\u8D8A\u659C\uFF1B\u505C\u7AD9\u65F6\u7AD6\u76F4\u843D\u3002
  // \u96E8\u4E1D\u53EA\u5728\u805A\u5149\u706F\u5149\u67F1\u91CC\u753B\uFF08\u88AB\u7167\u4EAE\u7684\u90A3\u4E9B\uFF09\u3002\u8BBE\u7F6E\u91CC\u53EF\u4EE5\u8BA9\u5B83\u603B\u662F\u7AD6\u76F4\u843D\uFF0C\u6216\u8005\u4E0D\u4E0B\uFF08\u53EA\u5269\u5149\u67F1\uFF09
  float beam = spotBeam(q, b);
  if (!sceneryOn(SCN_RAIN)) return col + uLa * beam * dayDim;
  vec2 rd = normalize(vec2(sceneryOn(SCN_RAIN_SLANT) ? -WIND * uBus : 0.0, 1.0));
  vec2 r = vec2(dot(q, rd), dot(q, vec2(-rd.y, rd.x)));
  float colId = floor(r.y / 0.007), hr = h1(colId);
  float seg = fract(r.x * (1.5 + hr) - uTime * (2.5 + hr * 2.0) * (1.0 + 0.4 * uBus) + hr * 10.0);
  float line = smoothstep(0.0012 + b, 0.0, abs(fract(r.y / 0.007) - 0.5) * 0.007) * smoothstep(0.0, 0.1, seg) * smoothstep(0.3, 0.1, seg);
  // \u805A\u5149\u706F\uFF1A\u5149\u67F1\u53E0\u5728\u6700\u524D\u9762\uFF1B\u5149\u67F1\u91CC\u7684\u96E8\u4E1D\u88AB\u7167\u4EAE
  col += uLa * beam * dayDim + mix(uLa, vec3(1.0), 0.5) * line * beam * 1.6 * step(0.3, hr) * (1.0 - clamp(b * 40.0, 0.0, 1.0)) * dayDim;
  return col;
}
`;var In=`#version 300 es
in vec2 aPos; out vec2 vUv;
void main() { vUv = aPos * 0.5 + 0.5; vUv.y = 1.0 - vUv.y; gl_Position = vec4(aPos, 0.0, 1.0); }`,Nn=s=>`precision highp float;
uniform vec2 uRes, uSceneShift; uniform float uTime, uBus, uNeon, uSnowNight, uDay, uSnowLight;
uniform vec3 uSky0, uSky1, uLa, uLb, uLc;
// \u805A\u5149\u706F\uFF1A\u5149\u6E90\uFF08\u8FDC\u5904\u697C\u5E95\uFF09\u3001\u7167\u5230\u73BB\u7483\u4E0A\u7684\u70B9\u3001\u5149\u6591\u534A\u5F84\uFF0C\u90FD\u5728 scene \u5750\u6807\uFF1BuSpotI \u5F3A\u5EA6
uniform vec2 uSpotSrc, uSpotSrc2, uSpotTgt; uniform float uSpotR, uSpotI;
// \u7A97\u5916\u753B\u54EA\u51E0\u6837\uFF08\u4F4D\u89C1 nebbiaSceneGlsl.ts \u7684 SCN_*\uFF09
uniform int uScenery;
// \u697C\u7FA4\u7F13\u5B58\uFF08nebbiaBuildingCache.ts\uFF09\uFF1A\u4E09\u6863\u6A21\u7CCA \xD7 \u8FDC\u8FD1\u4E24\u5C42\uFF0C\u9884\u4E58\u989C\u8272\uFF1BuBldOn \u6BCF\u6863\u753B\u597D\u4E86\u6CA1\u6709\uFF0CuBldGeo \u6BCF\u6863 (y0, y1, \u6A2A\u5411\u5468\u671F)
uniform bvec3 uBldOn; uniform sampler2D uBld0, uBld1, uBld2, uBld3, uBld4, uBld5; uniform vec3 uBldGeo[3];
in vec2 vUv; layout(location = 0) out vec4 outColor;
${s}`,Ge=Nn(Bn),St=Nn(Rn),Dn=s=>`#version 300 es
${s}
uniform float uFogB;
void main() {
  vec2 s0 = vUv + uSceneShift, q0 = vec2(s0.x * uRes.x / uRes.y, s0.y);
  outColor = vec4(scene(q0, uFogB), 1.0);
}`,_n=Dn(Ge),Pn=`#version 300 es
${Ge}
uniform float uFillB, uFillLayer, uFillX0; uniform vec3 uFillGeo; uniform vec2 uFillSize;
void main() {
  float span = uFillGeo.z;
  float xw = uFillX0 + fract((gl_FragCoord.x / uFillSize.x * span - uFillX0) / span) * span;
  vec4 r = building(vec2(xw, mix(uFillGeo.x, uFillGeo.y, gl_FragCoord.y / uFillSize.y)), uFillB, 0.0, uFillLayer);
  outColor = vec4(r.rgb * r.a, r.a);
}`,Cn=`
vec3 staticNoise(vec2 px) { return vec3(vnoise(px / 6.0) * 0.6 + vnoise(px / 2.2) * 0.4, vnoise(px / 55.0 + 3.1), vnoise(px / 1.6)); }`,Gn=`#version 300 es
${Ge}
${Cn}
void main() { outColor = vec4(staticNoise(gl_FragCoord.xy), 1.0); }`,Ce=(s,e=Ge,t=!1)=>`#version 300 es
#define NEBBIA_FOG_TEX ${s?1:0}
${t?`#define NEBBIA_DEW 1
`:""}${e===St?`#define NEBBIA_SOFT_HIGHLIGHT 1
`:""}${e}
uniform sampler2D uMask, uDrop, uField;
#ifdef NEBBIA_DEW
// \u51DD\u9732\u73BB\u7483\u4E0A\u51B7\u51DD\u6C34\u73E0\u7684\u9AD8\u5149\uFF08tuning.dewGlint\uFF09\uFF1B\u7EC6\u6C34\u73E0\u6298\u5C04\u7684\u7A97\u5916\uFF08nebbiaFogGl.ts \u9884\u6E32\u67D3\u7684\u6E05\u6670\u7684\u90A3\u5C42\uFF09
uniform float uDewGlint;
uniform sampler2D uFogSharp;
#endif
// \u54C8\u6C14\u7684\u767D\u6C14\u906E\u7F69\uFF08R \u5F62\u72B6\u3001G \u6D53\u5EA6\uFF0CnebbiaBreath.ts\uFF09\uFF1B\u5C4F\u4E0A\u6CA1\u6709\u54C8\u6C14\u65F6 uBreathOn \u4E3A\u5047\uFF0C\u4E0D\u91C7\u6837
uniform sampler2D uBreath; uniform bool uBreathOn; uniform float uBreathThick;
uniform vec2 uGlassShift; uniform float uMist, uEdge, uRefract, uGlint;
// \u9884\u6E32\u67D3\u597D\u7684\u4E24\u5C42\u96FE\uFF08NEBBIA_FOG_TEX \u4E3A 0 \u65F6\u4E3B\u753B\u9762\u81EA\u5DF1\u7B97\uFF1A\u4E0D\u652F\u6301\u6D6E\u70B9\u6E32\u67D3\u76EE\u6807\u65F6\uFF09
uniform sampler2D uFogBlur, uFogGlow;
// \u9759\u6001\u566A\u58F0\u7EB9\u7406\uFF08nebbiaNoiseTex.ts\uFF09\uFF1A\u6309 px \u53D6\u6837\uFF1BuNoiseOn \u4E3A\u5047\uFF08\u8FD8\u6CA1\u7B97\u597D\u3001\u753B\u5E03\u8D85\u8FC7\u7EB9\u7406\u5C3A\u5BF8\u4E0A\u9650\uFF09\u65F6\u73B0\u7B97
uniform bool uNoiseOn; uniform sampler2D uNoise;
// \u900F\u660E\uFF08\u7A97\u5916\u662F\u5171\u7528\u80CC\u666F\u6216\u684C\u9762\uFF09\uFF1A\u4E0D\u753B\u7A97\u5916\uFF0C\u8F93\u51FA\u9884\u4E58\u7684\u900F\u660E\u5EA6\u3002\u96FE\u662F\u4E00\u5C42\u534A\u900F\u660E\u7684\u96FE\uFF0C\u64E6\u5F00\u7684\u5730\u65B9\u5168\u900F\u660E\uFF0C
// \u5149\uFF08\u805A\u5149\u706F\u3001\u64E6\u75D5\u8FB9\u3001\u6C34\u73E0\u9AD8\u5149\uFF09\u53EA\u52A0\u989C\u8272\u4E0D\u52A0\u4E0D\u900F\u660E\u5EA6\uFF0C\u53E0\u5728\u540E\u9762\u7684\u4E1C\u897F\u4E0A\u3002\u96FE\u7684\u989C\u8272\u8DDF\u4E3B\u9898\u65E5\u591C\uFF1A\u65E5\u95F4\u4E73\u767D\u3001\u591C\u95F4\u6DF1\u8272
uniform bool uSeeThrough; uniform vec3 uMistTint;
${Cn}
void main() {
  // \u98A0\u7C38\uFF1A\u73BB\u7483\u4E0A\u7684\u4E1C\u897F\uFF08\u96FE\u3001\u64E6\u75D5\u3001\u6C34\u73E0\uFF09\u8DDF\u8F66\u8EAB\u4E00\u8D77\u6643\uFF0C\u7A97\u5916\u6643\u5F97\u66F4\u591A
  vec2 gv = vUv + uGlassShift, sv = vUv + uSceneShift;
  vec2 px = gv * uRes;
  float aspect = uRes.x / uRes.y;
  vec2 q = vec2(sv.x * aspect, sv.y);
  // \u64E6\u75D5\u8FB9\u7F18\uFF1A\u7EC6\u566A\u58F0\u8BA9\u8FB9\u7F18\u6BDB\u7CD9\uFF0C\u5927\u5757\u566A\u58F0\u8BA9\u91CD\u65B0\u8D77\u96FE\u65F6\u4E00\u7247\u7247\u56DE\u6765
  vec3 nz = uNoiseOn ? texture(uNoise, px / uRes).rgb : staticNoise(px);
  float fine = nz.r, blotch = nz.g;
  // \u54C8\u6C14\uFF1A\u5C31\u662F\u8FD9\u4E00\u7247\u7684\u96FE\u4E00\u4E0B\u53D8\u5BC6\uFF08\u66F4\u7EC6\u5BC6\u7684\u4E00\u5C42\u6C34\u6C7D\u51DD\u4E0A\u6765\uFF09\uFF0C\u4E0D\u662F\u53E6\u76D6\u4E00\u5C42\u3002\u8FB9\u7531\u5927\u5757\u566A\u58F0\u63C9\u6563\u6210\u4E00\u5377\u5377\u7684\u3001
  // \u7EC6\u566A\u58F0\u8BA9\u5B83\u53D1\u6BDB\uFF0C\u6563\u7684\u65F6\u5019\u4ECE\u8584\u7684\u5730\u65B9\u5148\u900F\u3002\u5728\u767D\u6C14\u4E0A\u5199\u7684\u5B57\u7167\u6837\u64E6\u5F00\uFF0C\u6C34\u73E0\u5468\u56F4\u7167\u6837\u62B9\u5F00\u4E00\u5708
  float breath = 0.0, melt = 0.0;
  if (uBreathOn) {
    vec3 bm = texture(uBreath, gv).rgb;
    if (bm.r > 0.003) {
      // \u503C\u566A\u58F0\u76F4\u63A5\u53D6\u9608\u503C\u4F1A\u9732\u51FA\u6A2A\u5E73\u7AD6\u76F4\u7684\u683C\u5B50\uFF1A\u6BCF\u5C42\u8F6C\u4E00\u4E2A\u89D2\u5EA6\u3001\u53E0\u4E09\u5C42\uFF0C\u8FB9\u7F18\u624D\u662F\u4E00\u5377\u5377\u7684
      vec2 r1 = mat2(0.80, -0.60, 0.60, 0.80) * px, r2 = mat2(0.36, 0.93, -0.93, 0.36) * px;
      float bn = vnoise(r1 / 34.0 + 7.0) * 0.55 + vnoise(r2 / 15.0 + 2.3) * 0.3 + vnoise(px / 6.5) * 0.15;
      float bth = 0.3 + (bn - 0.5) * 0.5;
      float cover = smoothstep(bth - 0.2, bth + 0.25, bm.r);
      breath = cover * bm.g * uBreathThick;
      // \u767D\u6C14\u6F2B\u5230\u54EA\uFF0C\u90A3\u513F\u88AB\u76D6\u4F4F\u7684\u65E7\u5B57\u8DDF\u7740\u7CCA\u5F00\uFF08B \u901A\u9053\uFF0C\u53EA\u5728\u9F13\u5F00\u7684\u90A3\u4E00\u9635\uFF09
      melt = cover * bm.b;
    }
  }
  float m = texture(uMask, gv).r;
  // \u88AB\u767D\u6C14\u76D6\u4F4F\u7684\u65E7\u5B57\uFF1A\u906E\u7F69\u5728\u5468\u56F4\u4E00\u5708\u53D6\u51E0\u4E0B\uFF08\u6BCF\u4E2A\u50CF\u7D20\u8F6C\u4E00\u4E2A\u89D2\u5EA6\uFF0C\u7CCA\u51FA\u6765\u662F\u9897\u7C92\u7684\u96FE\u6C14\uFF0C\u4E0D\u662F\u51E0\u9053\u91CD\u5F71\uFF09\uFF0C\u5B57\u5148\u7CCA\u5F00\u3001\u8FB9\u53D8\u8F6F\uFF0C
  // \u518D\u968F yieldFactor \u6DE1\u8FDB\u96FE\u91CC
  if (melt > 0.01) {
    float rad = melt * 0.014 * uRes.y, a0 = hash(px) * 6.2832, acc = 0.0;
    for (int i = 0; i < 8; i++) {
      float a = a0 + float(i) * 0.7854, rr = rad * ((i & 1) == 0 ? 1.0 : 0.5);
      acc += texture(uMask, gv + vec2(cos(a), sin(a)) * rr / uRes).r;
    }
    m = mix(m, acc / 8.0, melt);
  }
  float th = 0.3 + (fine - 0.5) * 0.22 * uEdge + (blotch - 0.5) * 0.12;
  float clear = smoothstep(th - 0.05 - 0.12 * melt, th + 0.06 + 0.06 * melt, m);
  // \u767D\u6C14\u94FA\u5F00\u540E\uFF0C\u76D6\u6389\u7684\u65E7\u5B57\u5728\u906E\u7F69\u4E0A\u7559\u7740 BREATH_GHOST\uFF08nebbiaScene.ts\uFF09\u90A3\u4E48\u4E00\u70B9\uFF1A\u6BD4\u9608\u503C\u4F4E\u3001\u4E0D\u900F\u51FA\u7A97\u5916\uFF0C
  // \u53EA\u8BA9\u90A3\u513F\u7684\u767D\u6C14\u8584\u4E00\u70B9\uFF0C\u7CCA\u7CCA\u7684\u7559\u4E2A\u6D45\u6D45\u7684\u5370\u5B50\u3002\u5728\u5468\u56F4\u56DB\u4E0B\u53D6\u6837\u7CCA\u5F00\uFF1B\u65B0\u5199\u7684\u5B57\u5728\u906E\u7F69\u4E0A\u662F\u6EE1\u7684\uFF0C\u53D6\u5230\u7684\u6709\u4E00\u4E0B\u8D85\u8FC7 0.15
  // \u5C31\u662F\u6328\u7740\u65B0\u5B57\uFF0C\u4E0D\u8584\uFF08\u4E0D\u7136\u65B0\u5B57\u5916\u9762\u4E5F\u8584\u4E00\u5708\uFF09
  if (breath > 0.001) {
    // \u65E7\u5B57\u88AB\u767D\u6C14\u7CCA\u5F00\u7684\u8FD9\u4E00\u9635\uFF08melt\uFF0CB \u901A\u9053\uFF09\u95E8\u69DB\u653E\u5BBD\u5230\u5B57\u81EA\u5DF1\u6D88\u5931\u7684\u9608\u503C\uFF0C\u5370\u5B50\u548C\u5B57\u63A5\u5F97\u4E0A\uFF1B\u7CCA\u5F00\u5B8C\u4E86\uFF08\u65B0\u5B57\u8FD9\u65F6\u624D\u5199\u4E0A\u6765\uFF09\u95E8\u69DB\u6536\u56DE\u53BB\uFF0C\u65B0\u5B57\u5916\u9762\u4E0D\u8584\u4E00\u5708
    float mg = smoothstep(0.0, 0.3, melt);
    float gr = 0.006 * uRes.y, ga = hash(px + 17.0) * 6.2832, gm = 0.0, gx = m;
    for (int i = 0; i < 4; i++) {
      float a = ga + float(i) * 1.5708, g = texture(uMask, gv + vec2(cos(a), sin(a)) * gr / uRes).r;
      gm += g; gx = max(gx, g);
    }
    breath *= 1.0 - 0.55 * smoothstep(0.0, 0.07, gm * 0.25) * (1.0 - smoothstep(0.1 + 0.1 * mg, 0.15 + 0.35 * mg, gx));
  }
  // \u96FE\uFF1A\u6A21\u7CCA\u7684\u7A97\u5916\u63D0\u4EAE\u53D1\u7070\uFF0C\u5149\u6655\u6563\u5F97\u66F4\u5F00\uFF0C\u52A0\u6D53\u6DE1\u8D77\u4F0F\u548C\u7EC6\u9897\u7C92\uFF0C\u4E0B\u534A\u90E8\u5206\u7565\u6D53
  float dens = uMist * (0.82 + 0.3 * vnoise(px / 380.0 + uTime * 0.015)) * (0.9 + 0.2 * vUv.y) + breath * 0.9;
  vec3 haze = vec3(0.70, 0.74, 0.78);
  vec3 blur = vec3(0.0), glow = vec3(0.0);
  if (!uSeeThrough) {
#if NEBBIA_FOG_TEX
  // \u9884\u6E32\u67D3\u7EB9\u7406\u7684\u7B2C 0 \u884C\u662F vUv.y = 1\uFF08\u5C4F\u5E55\u5E95\u90E8\uFF09\uFF0C\u6240\u4EE5\u7EB5\u5411\u7FFB\u4E00\u4E0B
  vec2 fu = vec2(vUv.x, 1.0 - vUv.y);
  blur = texture(uFogBlur, fu).rgb;
  glow = texture(uFogGlow, fu).rgb;
#else
  blur = scene(q, 0.03);
  glow = scene(q, 0.09);
#endif
  }
  // \u5BC6\u5230\u666E\u901A\u96FE\u7684\u8303\u56F4\u4EE5\u4E0A\uFF08\u54C8\u6C14\uFF09\u65F6\uFF0C\u7A97\u5916\u518D\u6697\u4E00\u70B9\u3001\u4E73\u767D\u518D\u591A\u4E00\u70B9
  vec3 fog = blur * max(0.08, 1.0 - 0.45 * dens - 0.25 * breath) + glow * 0.9 * dens + haze * (0.2 * dens + 0.25 * breath);
  // \u900F\u660E\u65F6\u96FE\u7684\u6D53\u6DE1\u5C31\u662F\u4E0D\u900F\u660E\u5EA6\uFF0C\u989C\u8272\u662F uMistTint
  float alpha = 1.0;
  if (uSeeThrough) {
    // \u6DF1\u8272\u7684\u96FE\u53E0\u5728\u6697\u684C\u9762\u4E0A\u4E0D\u663E\uFF0C\u6BD4\u767D\u96FE\u6D53\u4E00\u70B9
    alpha = clamp((0.62 * dens + 0.3 * breath) * mix(1.3, 1.0, dot(uMistTint, vec3(0.333))), 0.0, 0.92);
    fog = uMistTint * alpha;
  }
  // \u900F\u660E\u65F6\u9897\u7C92\u4E58\u4E0D\u900F\u660E\u5EA6\uFF1A\u96FE\u5F88\u6DE1\u7684\u5730\u65B9\u4E0D\u5728\u540E\u9762\u7684\u4E1C\u897F\u4E0A\u6492\u4EAE\u70B9
  fog += (hash(px) - 0.5) * 0.025 * alpha;
  // \u805A\u5149\u706F\u7167\u5230\u73BB\u7483\u4E0A\uFF1A\u96FE\u91CC\u7684\u5C0F\u6C34\u6EF4\u628A\u5149\u6563\u5F00\uFF0C\u5B57\u5468\u56F4\u4E00\u5708\u96FE\u88AB\u7167\u6210\u5F3A\u8C03\u8272
  vec2 sd = q - uSpotTgt;
  fog += uLa * uSpotI * exp(-dot(sd, sd) / (uSpotR * uSpotR * 2.2)) * (0.18 + 0.4 * dens);
  fog += smoothstep(0.78, 0.98, nz.b) * 0.05 * dens;
  // \u6C34\u73E0\u7EB9\u7406\uFF1A\u64E6\u75D5\u8FB9 / \u4E0B\u6DCC\u7684\u6C34\u73E0 rd\uFF0C\u96FE\u4E0A\u7684\u51DD\u7ED3\u6C34\u73E0 fd\uFF08\u64E6\u5F00\u7684\u5730\u65B9\u6CA1\u6709\uFF09
  vec4 rd = texture(uDrop, gv);
  vec4 fd = texture(uField, gv) * (1.0 - clear);
  // \u548C raindrop-fx \u4E00\u6837\uFF0C\u6C34\u73E0\u5468\u56F4\u4E00\u5708\u7684\u96FE\u4E5F\u88AB\u62B9\u6389
  clear = max(clear, smoothstep(0.93, 1.0, rd.a));
  vec3 col = fog;
  if (clear > 0.001) {
    // \u64E6\u5F00\u7684\u5730\u65B9\uFF1A\u6E05\u6670\u7684\u7A97\u5916\uFF0C\u7559\u4E00\u5C42\u5F88\u8584\u7684\u6C34\u819C
    vec3 wiped = (uSeeThrough ? vec3(0.0) : scene(q, 0.0012) * 1.05) + haze * 0.02 * dens;
    float rim = clear * (1.0 - clear) * 4.0;
    col = mix(fog, wiped, clear) + rim * haze * 0.16 * dens;
    if (uSeeThrough) alpha = mix(alpha, 0.02 * dens, clear) + rim * 0.16 * dens;
  }
  // \u5408\u6210\u65B9\u5F0F\u7167\u642C raindrop-fx \u7684 compose.glsl\uFF1A\u9608\u503C\u6210\u5F62\u3001\u6309\u6CD5\u7EBF\u6298\u5C04\u6E05\u6670\u7684\u7A97\u5916\u3001\u6309\u5149\u7167\u660E\u6697
  vec4 comp = vec4(rd.rgb + fd.rgb - 2.0 * rd.rgb * fd.rgb, max(rd.a, fd.a));
  float dmask = smoothstep(0.96, 0.99, comp.a);
  if (dmask > 0.001) {
    vec2 nn = comp.rg - 0.5;
    vec2 ruv = sv + vec2(-nn.x, nn.y) * (comp.b * 0.6 + 0.4) * uRefract;
    // \u96FE\u7B3A demo \u7528\u7684\u662F\u8F7B\u5EA6\u6A21\u7CCA\u7684\u80CC\u666F\u3001\u6F2B\u53CD\u5C04 0.2\u20130.5\u3001\u9AD8\u5149\u6307\u6570 48
    vec3 lens;
#if defined(NEBBIA_DEW) && NEBBIA_FOG_TEX
    // \u51DD\u9732\u7684\u7EC6\u6C34\u73E0\u53C8\u5BC6\u53C8\u5C0F\uFF0C\u6BCF\u4E2A\u50CF\u7D20\u91CD\u7B97\u4E00\u904D\u7A97\u5916\u592A\u8D35\uFF1A\u8BFB\u9884\u6E32\u67D3\u597D\u7684\u540C\u6837\u6A21\u7CCA\uFF080.006\uFF09\u7684\u7A97\u5916\uFF0C\u4F4E\u5206\u8FA8\u7387\u4E0B\u653E\u5927\u770B\u4E0D\u51FA\u5DEE\u522B\u3002
    // \u64E6\u75D5\u8FB9\u7684\u6C34\u73E0\uFF08rd \u5360\u4E0A\u98CE\uFF09\u7167\u65E7\u73B0\u7B97
    if (!uSeeThrough && fd.a > rd.a) lens = texture(uFogSharp, vec2(ruv.x - uSceneShift.x, 1.0 - ruv.y + uSceneShift.y)).rgb;
    else
#endif
    lens = scene(vec2(ruv.x * aspect, ruv.y), 0.006);
    vec3 normal = normalize(vec3(nn * 2.0, 1.0));
    vec3 lightDir = normalize(vec3(-1.0, 1.0, 2.0));
    float lambert = clamp(dot(lightDir, normal), 0.0, 1.0);
    float spec = pow(max(dot(normal, normalize(lightDir + vec3(0.0, 0.0, 1.0))), 0.0), 48.0);
    lens += (lambert - 0.8) * vec3(0.3, 0.3, 0.32) + spec * vec3(0.3, 0.3, 0.33) * uGlint;
    if (uSeeThrough) {
      // \u548C raindrop-fx \u4E00\u6837\uFF0C\u6C34\u73E0\u662F\u4E00\u9897\u900F\u955C\uFF0C\u91CC\u9762\u662F\u6298\u5C04\u8FC7\u6765\u7684\u80CC\u666F\u3002\u900F\u660E\u65F6\u62FF\u4E0D\u5230\u7A97\u540E\u9762\u7684\u753B\u9762\uFF0C\u6298\u5C04\u7684\u8FD8\u662F\u96FE\u7B3A\u81EA\u5DF1\u7684
      // \u7A97\u5916\uFF08\u9009\u4E86\u6C34\u65CF\u7BB1\u6298\u5C04\u6C34\u65CF\u7BB1\uFF0C\u522B\u7684\u6298\u5C04\u7EC6\u96E8\u90FD\u5E02\uFF09\u3002\u767D\u96FE\u65F6\u6C34\u73E0\u4E0D\u900F\u660E\uFF1A\u8857\u666F\u6BD4\u96FE\u6697\uFF0C\u548C\u900F\u51FA\u540E\u9762\u7684\u5B57\u4E00\u6837\u662F\u6697\u7684\uFF1B
      // \u6DF1\u8272\u96FE\u65F6\u5B57\u900F\u51FA\u7684\u540E\u9762\u6BD4\u96FE\u4EAE\uFF0C\u6C34\u73E0\u4E5F\u8981\u4EE5\u900F\u51FA\u540E\u9762\u4E3A\u4E3B\uFF1A\u8857\u666F\u7559\u4E00\u534A\u4E0D\u5230\uFF0C\u8FB9\u4E0A\u4E00\u5708\u6298\u5C04\u7684\u6697\u8FB9
      float dark = 1.0 - dot(uMistTint, vec3(0.333));
      float rimA = (1.0 - smoothstep(0.975, 0.995, comp.a)) * 0.21;
      float da = mix(1.0, 0.47 + rimA, dark);
      lens = max(lens, vec3(0.0)) * mix(1.0, 0.47, dark);
      alpha = mix(alpha, da, dmask);
    } else {
      // \u8F66\u53A2\u91CC\u7684\u706F\u7167\u5728\u6C34\u73E0\u8868\u9762\uFF1A\u6BD4\u7EAF\u900F\u8FC7\u53BB\u7684\u7A97\u5916\u4EAE\u4E00\u70B9\uFF0C\u4E0D\u4F1A\u5728\u7070\u767D\u7684\u96FE\u4E0A\u663E\u6210\u9ED1\u70B9
      lens = max(lens, fog * 0.55) + haze * 0.08 * dens;
#ifdef NEBBIA_DEW
      // \u51DD\u9732\u73BB\u7483\u4E0A\u7684\u7EC6\u5C0F\u51B7\u51DD\u6C34\u73E0\uFF08nebbiaCondensation.ts\uFF09\uFF1A\u540E\u9762\u6697\uFF08\u6C34\u65CF\u7BB1\u7684\u6C34\u3001\u591C\u91CC\u7684\u8857\uFF09\u65F6\u7167\u5E38\u753B\u4F1A\u50CF\u4E00\u7C92\u7C92\u810F\u70B9\uFF1B
      // \u6309\u6302\u5728\u73BB\u7483\u4E0A\u7684\u6C34\u73E0\u753B\uFF0C\u6BD4\u96FE\u4EAE\u4E00\u70B9\u3001\u5E26\u4E00\u70B9\u9AD8\u5149\u3002\u64E6\u75D5\u8FB9\u7684\u6C34\u73E0\uFF08rd \u5360\u4E0A\u98CE\u7684\u5730\u65B9\uFF09\u7167\u65E7
      float fine = step(rd.a, fd.a);
      lens = mix(lens, max(lens * 1.15, fog * (1.0 + 0.051 * uDewGlint)) + (spec * 0.544 + lambert * 0.068) * dens * uDewGlint, fine);
#endif
    }
    col = mix(col, lens, dmask);
  }
#ifdef NEBBIA_SOFT_HIGHLIGHT
  // \u6C34\u65CF\u7BB1\uFF1A\u805A\u5149\u706F\u3001\u6C34\u6BCD\u3001\u51DD\u9732\u7684\u6C34\u73E0\u53E0\u5728\u540C\u4E00\u5904\u4F1A\u52A0\u8FC7 1\uFF0C\u70E7\u6210\u4E00\u5757\u767D\u3002\u6700\u4EAE\u7684\u90A3\u4E2A\u901A\u9053\u8FC7\u4E86 0.75 \u4EE5\u540E
  // \u6309\u6307\u6570\u6162\u6162\u903C\u8FD1 1\uFF0C\u4E09\u4E2A\u901A\u9053\u540C\u6BD4\u4F8B\u538B\uFF0C\u989C\u8272\u4E0D\u53D8\uFF1B0.75 \u4EE5\u4E0B\u4E0D\u52A8
  if (!uSeeThrough) {
    float pk = max(col.r, max(col.g, col.b));
    if (pk > 0.75) col *= (0.75 + 0.25 * (1.0 - exp((0.75 - pk) / 0.25))) / pk;
  }
#endif
  outColor = uSeeThrough ? vec4(max(col, 0.0), alpha) : vec4(col, 1.0);
}`,vs=Ce(!0),gs=Ce(!1),Un=(s,e="rain")=>{let t=e==="dew";return s==="aquarium"?{fog:Dn(St),main:Ce(!0,St,t),mainFallback:Ce(!1,St,t)}:t?{fog:_n,main:Ce(!0,Ge,!0),mainFallback:Ce(!1,Ge,!0)}:{fog:_n,main:vs,mainFallback:gs}},On=`#version 300 es
in vec2 aCorner; in vec4 aRect; in vec2 aParam;
uniform vec2 uView;
out vec2 vUV; out float vSize; out float vAlpha;
void main() {
  vec2 p = aRect.xy + (aCorner - 0.5) * aRect.zw;
  vUV = aCorner; vSize = aParam.x; vAlpha = aParam.y;
  gl_Position = vec4(p.x / uView.x * 2.0 - 1.0, p.y / uView.y * 2.0 - 1.0, 0.0, 1.0);
}`,Wn=`#version 300 es
precision mediump float;
uniform sampler2D uSprite;
in vec2 vUV; in float vSize; in float vAlpha; out vec4 o;
void main() {
  vec4 c = texture(uSprite, vUV);
  c.a *= vAlpha;
  o = vec4(c.rg * c.a, vSize * c.a, c.a);
}`;var Se=Math.PI*2,B=(s,e)=>s+Math.random()*(e-s),Et=(s,e,t)=>{let r=Math.max(0,Math.min(1,(t-s)/(e-s)));return r*r*(3-2*r)},qn=()=>{let s=document.createElement("canvas");return s.width=s.height=64,s},ws=s=>{let e=[],t=[],r=[],o=B(.13,.18),n=a=>{let h=[];for(let c=B(.2,.4);c<a-.08;c+=B(.14,.28))Math.random()<.3||h.push({at:c,len:B(.1,.3)*(1-c),ang:B(.85,1.2),side:Math.random()<.25?Math.random()<.5?1:-1:0});return h};if(s==="bead"){t.push({x:B(-.05,.05),y:B(-.05,.05),r:B(.45,.55),a:.95});for(let a=0,h=4+Math.floor(Math.random()*3);a<h;a+=1){let c=Math.random()*Se,u=B(.15,.32);t.push({x:Math.cos(c)*u,y:Math.sin(c)*u,r:B(.18,.3),a:B(.55,.8)})}for(let a=0,h=5+Math.floor(Math.random()*3);a<h;a+=1)e.push({ang:Math.random()*Se,len:B(.45,.75),w:B(.04,.07),branches:[]})}else if(s==="clump"){let a=0,h=0,c=Math.random()*Se;for(let u=0,m=7+Math.floor(Math.random()*10);u<m;u+=1){t.push({x:a,y:h,r:B(.1,.22),a:B(.6,.95)}),c+=B(-1.6,1.6);let f=B(.07,.15);a=Math.max(-.42,Math.min(.42,a+Math.cos(c)*f)),h=Math.max(-.42,Math.min(.42,h+Math.sin(c)*f))}}else{t.push({x:0,y:0,r:B(.1,.22),a:.9});let a=B(.7,1),h=new Set;Math.random()<.5&&h.add(Math.floor(Math.random()*6)),h.size&&Math.random()<.3&&h.add(Math.floor(Math.random()*6));for(let c=0;c<6;c+=1){if(h.has(c)&&Math.random()<.4)continue;let u=a*B(.86,1)*(h.has(c)?B(.3,.6):1);e.push({ang:c*Se/6+B(-.05,.05),len:u,w:o*B(.9,1.1),branches:n(u)})}Math.random()<.5&&t.push({x:B(-.2,.2),y:B(-.2,.2),r:B(.12,.25),a:.6})}for(let a=0,h=6+Math.floor(Math.random()*14);a<h;a+=1)if(e.length&&Math.random()<.6){let c=e[Math.floor(Math.random()*e.length)],u=Math.random()*c.len;r.push({x:Math.cos(c.ang)*u+B(-.04,.04),y:Math.sin(c.ang)*u+B(-.04,.04),r:B(.025,.06)})}else{let c=t[Math.floor(Math.random()*t.length)],u=Math.random()*Se,m=Math.random()*c.r;r.push({x:c.x+Math.cos(u)*m,y:c.y+Math.sin(u)*m,r:B(.03,.07)})}let i=t.slice().sort((a,h)=>h.r-a.r).slice(0,3).map(a=>({x:a.x,y:a.y,w:a.r*a.r})),l=i.reduce((a,h)=>a+h.w,0);for(let a of i)a.w/=l;return{arms:e,discs:t,specks:r,lumps:i}},Hn=(s,e)=>{let t=qn(),r=t.getContext("2d"),o=26.88;r.translate(64/2,64/2),r.lineCap="round";for(let h of s.discs){let c=r.createRadialGradient(h.x*o,h.y*o,0,h.x*o,h.y*o,h.r*o);c.addColorStop(0,`rgba(255,255,255,${h.a})`),c.addColorStop(.6,`rgba(255,255,255,${h.a*.6})`),c.addColorStop(1,"rgba(255,255,255,0)"),r.fillStyle=c,r.beginPath(),r.arc(h.x*o,h.y*o,h.r*o,0,Se),r.fill()}for(let h of s.arms){r.save(),r.rotate(h.ang),r.strokeStyle="rgba(255,255,255,0.55)",r.lineWidth=h.w*o,r.beginPath(),r.moveTo(0,0),r.lineTo(h.len*o,0),r.stroke(),r.strokeStyle="rgba(215,215,215,0.42)",r.lineWidth=h.w*o*.75;for(let c of h.branches)for(let u of[-1,1])c.side&&c.side!==u||(r.beginPath(),r.moveTo(c.at*o,0),r.lineTo((c.at+Math.cos(c.ang)*c.len)*o,u*Math.sin(c.ang)*c.len*o),r.stroke());r.restore()}r.fillStyle="rgba(255,255,255,0.95)";for(let h of s.specks)r.beginPath(),r.arc(h.x*o,h.y*o,h.r*o,0,Se),r.fill();let n=qn(),i=n.getContext("2d");i.filter=`blur(${e}px)`,i.drawImage(t,0,0);let l=i.getImageData(0,0,64,64).data,a=new Uint8ClampedArray(4096);for(let h=0;h<a.length;h+=1)a[h]=l[h*4+3];return a},br=(s,e)=>{let t=ws(s),r=Hn(t,.35),o=Hn(t,2),n=[228,236,250],i=[196,212,236],l=[16,20,30],a=[];for(let h=0;h<16;h+=1){let c=h/15,u=c*.85,m=new ImageData(64,64),f=m.data;for(let b=0;b<r.length;b+=1){let p=r[b]/255,d=o[b]/255,y=Et(u,u+.3,p),x=y*(.88-.45*c),M=c>0?Et(u-.2,u,p)*Et(.04,.12,p)*(1-y)*.32*Math.min(1,c*2):0,g=Math.min(1,d*2)*(1-y)*.2*(1-c),v=x+M;if(v+g<.004)continue;let w=Et(.8,1,p)*(1-c),S=v+g*(1-v);for(let F=0;F<3;F+=1){let k=n[F]+(255-n[F])*w,E=v>0?(k*x+i[F]*M)/v:0;f[b*4+F]=(E*v+l[F]*g*(1-v))/S}f[b*4+3]=S*255}a.push(m)}return{type:s,row:e,stages:a,lumps:t.lumps}},zn=s=>{let e=document.createElement("canvas"),t=e.getContext("2d");return e.width=1024,e.height=64*s.length,s.forEach((r,o)=>r.stages.forEach((n,i)=>t.putImageData(n,i*64,o*64))),e};var Vn=`
// glow\uFF1A\u96FE\u7684\u5149\u6655\u5C42\uFF1Bfu\uFF1A\u5C4F\u5E55 uv\uFF08y \u5411\u4E0A\uFF09\uFF1Bn\uFF1A\u51B0\u9762\u659C\u9762\uFF08\u5C4F\u5E55\u65B9\u5411\uFF0Cy \u5411\u4E0A\uFF09\uFF1Bseed\uFF1A\u8FD9\u5757\u51B0\u9762\u7684\u968F\u673A\u6570\uFF08\u5B9A\u5B83\u7684\u6298\u5C04\u89D2\uFF09
vec3 fixedFire(sampler2D glow, vec2 fu, vec2 n, float seed) {
  const vec3 W = vec3(0.3, 0.59, 0.11);
  vec2 e = vec2(0.025, 0.0);
  vec2 lg = vec2(dot(textureLod(glow, fu + e.xy, 0.0).rgb - textureLod(glow, fu - e.xy, 0.0).rgb, W),
                 dot(textureLod(glow, fu + e.yx, 0.0).rgb - textureLod(glow, fu - e.yx, 0.0).rgb, W));
  float ll = length(lg), nl = length(n);
  if (ll < 1e-4 || nl < 1e-4) return vec3(0.0);
  float x = (dot(n / nl, lg / ll) - mix(0.6, 0.95, seed)) / 0.05;
  if (abs(x) >= 1.0) return vec3(0.0);
  float h = (x * 0.5 + 0.5) * 0.75;
  vec3 spec = clamp(abs(fract(h + vec3(0.0, 0.667, 0.333)) * 6.0 - 3.0) - 1.0, 0.0, 1.0);
  return spec * (1.0 - x * x) * smoothstep(0.002, 0.03, ll);
}
`;var H=10,As="9.0",Ms=2.6,Kn=`#version 300 es
in vec2 aCorner; in vec4 aA; in vec4 aB; in vec2 aC;
uniform vec2 uView, uShift;
out vec2 vLocal; out vec2 vHalo; out vec2 vFu; flat out vec4 vB; flat out float vR; flat out float vSeed;
void main() {
  vec2 c = (aCorner * 2.0 - 1.0) * ${Ms.toFixed(2)};
  float cs = cos(aA.w), sn = sin(aA.w);
  vec2 off = c * aA.z;
  vec2 p = aA.xy + vec2(off.x * cs - off.y * sn, off.x * sn + off.y * cs) + uShift;
  // vLocal\uFF1A\u8D34\u56FE\u91CC\u7684\u5750\u6807\uFF08\u5355\u4F4D\u662F\u96EA\u82B1\u534A\u5F84\uFF0C\u538B\u6241\u4E4B\u524D\uFF09\uFF1BvHalo\uFF1A\u7CCA\u5149\u3001\u67D4\u5149\u7528\u7684\uFF08\u4E0D\u538B\u6241\uFF09
  vLocal = c / aC; vHalo = c; vB = aB; vR = aA.z;
  // \u6BCF\u7247\u96EA\u81EA\u5DF1\u7684\u968F\u673A\u6570\uFF08\u95EA\u5149\u7528\uFF09\uFF1A\u8D34\u4E0A\u4EE5\u540E\u8F6C\u89D2\u3001\u79CD\u7C7B\u90FD\u4E0D\u518D\u53D8
  vSeed = fract(sin(aA.w * 12.9898 + aB.y * 78.233) * 43758.5453);
  // \u96FE\u7684\u9884\u6E32\u67D3\u7EB9\u7406\u7B2C 0 \u884C\u662F\u5C4F\u5E55\u5E95\u90E8
  vFu = vec2(p.x / uView.x, 1.0 - p.y / uView.y);
  gl_Position = vec4(p.x / uView.x * 2.0 - 1.0, 1.0 - p.y / uView.y * 2.0, 0.0, 1.0);
}`,Xn=`#version 300 es
precision mediump float;
uniform sampler2D uAtlas, uGlow, uBehind;
uniform bool uLit; uniform vec2 uGrid; uniform highp vec2 uView;
in vec2 vLocal; in vec2 vHalo; in vec2 vFu; flat in vec4 vB; flat in float vR; flat in float vSeed;
out vec4 o;
${Vn}
vec4 tile(float col, vec2 t, float bias) { return texture(uAtlas, (vec2(col, vB.y) + t) / uGrid, bias); }
void main() {
  float p = vB.w;
  vec2 t = 0.5 + vLocal * ${(.84/2).toFixed(3)};
  // \u76F8\u90BB\u4E24\u4E2A\u878D\u5316\u9636\u6BB5\u4EA4\u53C9\uFF1B\u8FD8\u6CA1\u98D8\u5230\u7126\u70B9\u4E0A\u7684\u53D6\u66F4\u7CCA\u7684\u4E00\u7EA7\u3002\u4E0D\u653E\u5728\u5206\u652F\u91CC\u53D6\uFF08\u5206\u652F\u91CC\u53D6\u6837\u7684 mipmap \u7EA7\u522B\u4E0D\u53EF\u9760\uFF09\uFF0C\u683C\u5B50\u5916\u9762\u4E58 0
  float st = floor(vB.x), fr = vB.x - st, bias = 2.0 * (1.0 - p);
  vec2 tc = clamp(t, 0.0, 1.0);
  vec4 c = mix(tile(st, tc, bias), tile(min(st + 1.0, uGrid.x - 1.0), tc, bias), fr);
  c *= vB.z * float(t == tc);
  // \u8EAB\u540E\u7684\u5149\uFF1A\u989C\u8272\u5E26\u5927\u534A\uFF08\u8FD8\u770B\u5F97\u51FA\u662F\u767D\u96EA\uFF09\uFF0C\u4EAE\u5EA6\u8DDF\u7740\u8D70\uFF1A\u6697\u5904\u538B\u5F97\u5F88\u6697\uFF0C\u706F\u4E0B\u4EAE\u8FC7\u96FE
  vec3 L = uLit ? texture(uGlow, vFu).rgb : vec3(0.42);
  float lum = dot(L, vec3(0.3, 0.59, 0.11));
  vec3 hue = clamp(mix(vec3(1.0), L / max(lum, 0.02), 0.8), 0.0, 2.2);
  vec3 lit = hue * clamp(0.22 + 2.5 * lum, 0.0, 1.4);
  vec3 rgb = c.rgb * lit;
  // \u9006\u5149\uFF08\u8EAB\u540E\u6709\u4EAE\u5149\uFF09\uFF1A\u96EA\u50CF\u51B0\u4E00\u6837\u88AB\u7167\u900F\u3002\u51B0\u6676\u7684\u539A\u8584\uFF08\u8D34\u56FE\u7684\u4E0D\u900F\u660E\u5EA6\uFF09\u5F53\u6210\u8868\u9762\u7684\u8D77\u4F0F\uFF0C\u659C\u7684\u5730\u65B9\u628A\u8EAB\u540E\u7684\u7A97\u5916\u5F80\u91CC\u6298\uFF08\u53D6\u4E3B\u753B\u9762\u90A3\u5C42\u7A0D\u7CCA\u7684\u7A97\u5916\uFF0CuBehind\uFF09\uFF0C
  // \u900F\u8FC7\u6765\u7684\u5149\u6BD4\u56DB\u5468\u4EAE\u4E00\u70B9\uFF1B\u8584\u7684\u8FB9\u3001\u659C\u9762\u4E0A\u518D\u4EAE\u4E00\u9053\u3002\u6697\u5904\u7167\u65E7\u662F\u767D\u96EA\u3002\u53EA\u5728\u5BF9\u4E0A\u7126\uFF08\u8D34\u4E0A\u73BB\u7483\uFF09\u540E\uFF0C\u5316\u5F97\u8D8A\u591A\u8D8A\u5F31\uFF08\u5316\u6210\u6C34\u4EA4\u7ED9\u6C34\u73E0\u53BB\u6298\u5C04\uFF09
  float back = float(uLit) * smoothstep(0.08, 0.45, lum) * p * (1.0 - 0.7 * vB.x / ${15 .toFixed(1)});
  float a0 = c.a / max(vB.z, 0.001);
  vec2 n = vec2(dFdx(a0), dFdy(a0)) * vR;
  float edge = clamp(length(n) * 0.5, 0.0, 1.0);
  // \u8272\u6563\uFF08\u6BD4\u771F\u51B0\u653E\u5927\u4E86\u4E0D\u5C11\uFF0C\u8981\u770B\u5F97\u51FA\uFF09\uFF1A\u7EA2\u3001\u7EFF\u3001\u84DD\u6298\u5F97\u4E0D\u4E00\u6837\u591A\uFF0C\u68F1\u4E0A\u518D\u6CBF\u659C\u7684\u65B9\u5411\u5206\u5F00\u4E00\u70B9\uFF0C\u900F\u8FC7\u6765\u7684\u7A97\u5916\u5728\u8FB9\u4E0A\u9519\u51FA\u5F69\u8FB9\u3001\u989C\u8272\u52A0\u6D53\uFF1B
  vec2 bend = n * vR * 0.7 / uView, split = n / max(length(n), 0.001) * vR * 0.35 * edge / uView;
  vec3 through = vec3(texture(uBehind, vFu - bend * 0.8 - split).r, texture(uBehind, vFu - bend).g, texture(uBehind, vFu - bend * 1.25 + split).b);
  vec3 gray = vec3(dot(through, vec3(0.3333)));
  through = gray + (through - gray) * (1.0 + 1.5 * edge);
  vec3 ice = (through * (1.1 + 0.3 * edge) + min(L, vec3(1.2)) * edge * 0.3) * c.a + c.rgb * lit * 0.15;
  rgb = mix(rgb, ice, back * 0.85);
  float d = length(vHalo);
  // \u8FD8\u6CA1\u98D8\u5230\u7126\u70B9\u4E0A\uFF1A\u5916\u9762\u5957\u4E00\u5708\u7CCA\u7684
  float ha = 0.35 * (1.0 - p) * max(0.0, 1.0 - d / (1.6 - 0.6 * p));
  rgb = vec3(0.92, 0.95, 1.0) * lit * ha + rgb * (1.0 - ha);
  float a = ha + c.a * (1.0 - ha);
  // \u9760\u8FD1\u4EAE\u5149\uFF1A\u5916\u9762\u6563\u4E00\u5708\u5F88\u6DE1\u7684\u67D4\u5149\uFF08\u53EA\u52A0\u989C\u8272\uFF0C\u6BD4\u96EA\u82B1\u5927\u4E0D\u4E86\u591A\u5C11\uFF09\uFF0C\u5316\u5F97\u8D8A\u591A\u8D8A\u6DE1\uFF1B\u6CA1\u6709\u5149\u7167\uFF08\u900F\u660E\uFF09\u65F6\u4E0D\u52A0
  float soft = float(uLit) * smoothstep(0.12, 0.6, lum) * 0.45 * exp(-d * d * 2.4) * vB.z * (1.0 - vB.x / ${15 .toFixed(1)});
  // \u706B\u5F69\uFF08\u8272\u6563\uFF09\uFF1A\u8D34\u56FE\u6309\u683C\u5B50\u5206\uFF0C\u6BCF\u683C\u4E00\u5757\u51B0\u9762\u3001\u6709\u81EA\u5DF1\u56FA\u5B9A\u7684\u6298\u5C04\u89D2\uFF0C\u53EA\u6709\u51B0\u68F1\u4E0A\uFF08\u659C\u9762\uFF09\u7684\u683C\u5B50\u4F1A\u51FA\uFF1B\u989C\u8272\u7531\u659C\u9762\u548C\u5149\u7684\u65B9\u5411\u5B9A\uFF08nebbiaFireGlsl.ts\uFF09\uFF0C
  // \u53EA\u52A0\u5149\uFF0C\u4EAE\u5EA6\u6309\u8EAB\u540E\u5149\u7684\u4EAE\u5EA6\u7ED9\uFF0C\u4E0D\u8DDF\u706F\u7684\u989C\u8272\u8D70\uFF1B\u7EA6\u56DB\u6210\u683C\u5B50\u6709\u671D\u5F97\u5BF9\u7684\u51B0\u9762
  vec2 g = tc * ${As}, gc = floor(g), gf = fract(g) - 0.5;
  float h = fract(sin(dot(gc, vec2(12.9898, 78.233)) + vSeed * 91.7) * 43758.5453);
  vec3 fire = fixedFire(uGlow, vFu, n, fract(h * 7.31)) * step(h, 0.4);
  float glint = back * exp(-dot(gf, gf) * 18.0) * edge * (0.6 + 2.0 * lum) * vB.z;
  o = vec4(rgb + min(L, vec3(1.2)) * soft + fire * glint * 2.2, a);
}`,kt=class{constructor(e,t){this.gl=e;this.atlas=Y(e,t),this.vao=e.createVertexArray(),e.bindVertexArray(this.vao),e.bindBuffer(e.ARRAY_BUFFER,e.createBuffer()),e.bufferData(e.ARRAY_BUFFER,new Float32Array([0,0,1,0,0,1,1,1]),e.STATIC_DRAW),e.enableVertexAttribArray(0),e.vertexAttribPointer(0,2,e.FLOAT,!1,0,0),this.buf=e.createBuffer(),e.bindBuffer(e.ARRAY_BUFFER,this.buf);let r=H*4;e.enableVertexAttribArray(1),e.vertexAttribPointer(1,4,e.FLOAT,!1,r,0),e.vertexAttribDivisor(1,1),e.enableVertexAttribArray(2),e.vertexAttribPointer(2,4,e.FLOAT,!1,r,16),e.vertexAttribDivisor(2,1),e.enableVertexAttribArray(3),e.vertexAttribPointer(3,2,e.FLOAT,!1,r,32),e.vertexAttribDivisor(3,1),e.bindVertexArray(null)}gl;vao;buf;atlas;prog=null;uView=null;uShift=null;uGrid=null;rows=0;capacity=0;attach(e,t,r,o){let{gl:n}=this;this.prog=e,n.useProgram(e),this.uView=n.getUniformLocation(e,"uView"),this.uShift=n.getUniformLocation(e,"uShift"),this.uGrid=n.getUniformLocation(e,"uGrid"),n.uniform1i(n.getUniformLocation(e,"uAtlas"),this.atlas.unit),n.uniform1i(n.getUniformLocation(e,"uGlow"),t),n.uniform1i(n.getUniformLocation(e,"uBehind"),r),n.uniform1i(n.getUniformLocation(e,"uLit"),o?1:0)}setAtlas(e,t){let{gl:r}=this;this.rows=t,r.activeTexture(r.TEXTURE0+this.atlas.unit),r.bindTexture(r.TEXTURE_2D,this.atlas.t),r.pixelStorei(r.UNPACK_PREMULTIPLY_ALPHA_WEBGL,!0),r.texImage2D(r.TEXTURE_2D,0,r.RGBA,r.RGBA,r.UNSIGNED_BYTE,e),r.pixelStorei(r.UNPACK_PREMULTIPLY_ALPHA_WEBGL,!1),r.generateMipmap(r.TEXTURE_2D),r.texParameteri(r.TEXTURE_2D,r.TEXTURE_MIN_FILTER,r.LINEAR_MIPMAP_LINEAR),r.texParameteri(r.TEXTURE_2D,r.TEXTURE_MAX_LEVEL,4)}draw(e,t,r,o,n){let{gl:i}=this;!this.prog||!this.rows||!t||(i.useProgram(this.prog),i.bindVertexArray(this.vao),i.bindBuffer(i.ARRAY_BUFFER,this.buf),e.length>this.capacity&&(i.bufferData(i.ARRAY_BUFFER,e.byteLength,i.DYNAMIC_DRAW),this.capacity=e.length),i.bufferSubData(i.ARRAY_BUFFER,0,e,0,t*H),i.uniform2f(this.uView,r,o),i.uniform2f(this.uShift,n[0],n[1]),i.uniform2f(this.uGrid,16,this.rows),i.enable(i.BLEND),i.blendFunc(i.ONE,i.ONE_MINUS_SRC_ALPHA),i.drawArraysInstanced(i.TRIANGLE_STRIP,0,4,t),i.disable(i.BLEND),i.bindVertexArray(null))}};var Ue=12,Ee={count:100,size:1,halo:2,speed:1,glow:1},ye=Math.PI*2,Ft=.4,Ss=4.5*(7.5-1+Ft+.05),he=(s,e)=>s+Math.random()*(e-s),dr=s=>s*s*(3-2*s),Es=(s,e,t)=>s+Math.atan2(Math.sin(e-s),Math.cos(e-s))*t,Tt=class{flies=[];out=new Float32Array(0);W=0;H=0;k=1;spawnAcc=0;palette=[[1,.81,.54],[.54,.8,1],[.8,.54,1],[1,.68,.32],[1,.95,.85]];setPalette(e,t,r){let o=[e,t,r].map(n=>{let i=Math.max(n[0],n[1],n[2],.05);return n.map(l=>l/i)});this.palette=[...o,...this.palette.slice(3)]}resize(e,t){if(e===this.W&&t===this.H)return;let r=!this.W,o=e/(this.W||e),n=t/(this.H||t);if(this.W=e,this.H=t,this.k=t/1e3,r){let i=Ee,l=Math.round(i.count*e*t/(1280*720));this.flies=Array.from({length:l},()=>{let a=this.spawn();return a.age=Math.random()*(a.app+a.hold+a.leave),a.px=a.py=NaN,a});return}for(let i of this.flies)i.x*=o,i.y*=n,i.px*=o,i.py*=n}spawn(){let{k:e}=this,t=Ee.speed||1,r=Math.random()*ye,o=he(80,220)*e,n=Math.random()*this.W,i=Math.random()*this.H,l=Math.cos(r)*o,a=Math.sin(r)*o-he(0,50)*e,h=he(1.5,3)/t,c=he(3,6),u=5+Math.floor(Math.random()*6);return{x:n,y:i,r:(Math.random()<.3?he(4.5,6):he(2.5,4.5))*e*Ee.size,app:h,ox:l,oy:a,zig:he(12,30)*e,zf:he(1.2,2.2),fp:Math.random()*ye,hold:c*(u-1+Ft+.05),leave:he(.8,1.4)/t,dir:Math.random()*ye,far:he(120,260)*e,age:0,crawl:Math.random()*ye,blink:c,bp:(1-h/c%1)%1,tint:Math.floor(Math.random()*5),px:n+l,py:i+a,head:Math.atan2(-a,-l)}}step(e){let t=Ee,{W:r,H:o}=this;if(!r||!o)return[this.out,0];let n=t.count*r*o/(1280*720),i=3.35/(t.speed||1)+Ss;for(this.spawnAcc+=e*n/i;this.spawnAcc>=1;this.spawnAcc-=1)this.flies.push(this.spawn());let l=this.flies,a=0;for(let h of l)(h.age+=e)<h.app+h.hold+h.leave&&(l[a++]=h);l.length=a,this.out.length<a*Ue&&(this.out=new Float32Array(Math.ceil(a*1.5)*Ue));for(let h=0;h<a;h+=1)this.pack(l[h],h*Ue,e);return[this.out,a]}pack(e,t,r){let{k:o}=this,n=e.x,i=e.y,l=1,a=.92,h=1,c=0,u=Math.min(1,e.age/e.app),m=(e.age-e.app-e.hold)/e.leave;if(u<1){let M=ye*2.5,g=A(u+.85*(Math.sin(M*u+e.fp)-Math.sin(e.fp)*(1-u)-Math.sin(M+e.fp)*u)/M),v=(1-g)**2,w=Math.hypot(e.ox,e.oy)||1,S=-e.oy/w,F=e.ox/w,k=e.zig*(1-g)*(Math.sin(e.age*e.zf*ye+e.fp)+.5*Math.sin(e.age*e.zf*2.7*ye+e.fp*2));n+=e.ox*v+S*k,i+=e.oy*v+F*k,l=.7+.3*u,a*=.45+.55*u,h=u,c=(.6+.4*Math.abs(Math.sin(e.age*47+e.fp)))*(1-u**4)}else if(m<0){let M=e.age-e.app,g=dr(A((Math.sin(M*.9+e.fp)-.2)/.4));e.crawl+=(Math.random()-.5)*.78*Math.sqrt(r),e.x+=Math.cos(e.crawl)*7*o*g*r,e.y+=Math.sin(e.crawl)*7*o*g*r,n=e.x,i=e.y,c=.35*Math.max(0,Math.sin(M*1.7+e.fp*3)-.94)/.06*Math.abs(Math.sin(M*40))}else{let M=m*m*e.far,g=e.zig*.6*m*Math.sin(e.age*e.zf*ye+e.fp);n+=Math.cos(e.dir)*M-Math.sin(e.dir)*g,i+=Math.sin(e.dir)*M+Math.cos(e.dir)*g,l=1-.3*m,h=1-m,a*=1-m**1.5,c=.6+.4*Math.abs(Math.sin(e.age*47+e.fp))}let f=n-e.px,b=i-e.py;f*f+b*b>.0025*o*o&&(e.head=Es(e.head,Math.atan2(b,f),Math.min(1,r*10))),e.px=n,e.py=i;let p=(e.age/e.blink+e.bp)%1,d=p<.15?dr(p/.15):p<Ft?1-dr((p-.15)/(Ft-.15)):0,y=this.out;y[t]=n,y[t+1]=i,y[t+2]=e.r*l,y[t+3]=a,y[t+4]=h,y[t+5]=m<0?1:1-m,y[t+6]=e.head,y[t+7]=c,y[t+8]=d*Ee.glow*(m<0?1:1-m);let x=this.palette[e.tint];y[t+9]=x[0],y[t+10]=x[1],y[t+11]=x[2]}};var jn=`#version 300 es
in vec2 aCorner; in vec4 aA; in vec4 aB; in vec4 aC;
uniform vec2 uView; uniform float uHalo;
out vec2 vLocal; out vec2 vFu; flat out vec4 vP; flat out vec4 vGlow;
void main() {
  // \u65B9\u5757\u8981\u76D6\u4F4F\u7CCA\u5F00\u7684\u866B\u5B50\u548C\u67D4\u5149\uFF1A\u67D4\u5149\u5230\u65B9\u5757\u8FB9\u4E0A\u8981\u6DE1\u5230\u770B\u4E0D\u51FA\uFF08\u4F4E\u4E8E 1/255\uFF09\uFF0C\u4E0D\u7136\u706F\u4E0B\u770B\u5F97\u89C1\u65B9\u6846
  float ext = max(2.6, 4.1 * uHalo);
  vec2 c = (aCorner * 2.0 - 1.0) * ext;
  // \u6309\u8EAB\u5B50\u671D\u5411\u8F6C\uFF1AvLocal \u662F\u866B\u5B50\u81EA\u5DF1\u7684\u5750\u6807\uFF08x \u671D\u5934\uFF0C\u5355\u4F4D\u662F\u534A\u5F84\uFF09
  float cs = cos(aB.z), sn = sin(aB.z);
  vec2 off = c * aA.z;
  vec2 p = aA.xy + vec2(off.x * cs - off.y * sn, off.x * sn + off.y * cs);
  vLocal = c; vP = vec4(aA.w, aB.x, aB.y, aB.w); vGlow = aC;
  // \u96FE\u7684\u9884\u6E32\u67D3\u7EB9\u7406\u7B2C 0 \u884C\u662F\u5C4F\u5E55\u5E95\u90E8
  vFu = vec2(p.x / uView.x, 1.0 - p.y / uView.y);
  gl_Position = vec4(p.x / uView.x * 2.0 - 1.0, 1.0 - p.y / uView.y * 2.0, 0.0, 1.0);
}`,Yn=`#version 300 es
precision mediump float;
uniform sampler2D uGlow;
// uHalo \u4E24\u8FB9\u90FD\u7528\uFF1A\u548C\u9876\u70B9\u7740\u8272\u5668\u7684\u7CBE\u5EA6\u8981\u4E00\u6837
uniform bool uLit; uniform highp float uHalo;
in vec2 vLocal; in vec2 vFu; flat in vec4 vP; flat in vec4 vGlow;
out vec4 o;
// \u4E00\u4E2A\u692D\u5706\uFF08\u4E2D\u5FC3 c\u3001\u534A\u8F74 ab\u3001\u8F6C a \u5F27\u5EA6\uFF09\u7684\u8986\u76D6\uFF0C\u8FB9\u7F18\u5BBD e
float blob(vec2 q, vec2 c, vec2 ab, float a, float e) {
  q -= c;
  float cs = cos(a), sn = sin(a);
  q = vec2(q.x * cs + q.y * sn, -q.x * sn + q.y * cs) / ab;
  return 1.0 - smoothstep(1.0 - e, 1.0 + e, length(q));
}
void main() {
  float p = vP.y, flap = vP.w;
  vec2 q = vLocal;
  // \u6CA1\u5BF9\u4E0A\u7126\uFF1A\u8FB9\u7F18\u7CCA\u5F00
  float e = 0.18 + 0.9 * (1.0 - p);
  // \u8EAB\u5B50\uFF1A\u5934\u3001\u80F8\u3001\u957F\u4E00\u70B9\u7684\u809A\u5B50
  float body = max(max(blob(q, vec2(0.62, 0.0), vec2(0.17, 0.15), 0.0, e),
                       blob(q, vec2(0.3, 0.0), vec2(0.22, 0.2), 0.0, e)),
                   blob(q, vec2(-0.25, 0.0), vec2(0.48, 0.19), 0.0, e));
  // \u7FC5\u8180\uFF1A\u6536\u62E2\u65F6\u76D6\u5728\u80CC\u4E0A\u5F80\u540E\uFF0C\u5F20\u5F00\u65F6\u5F80\u4E24\u8FB9\u6446\uFF1B\u6247\u5F97\u5FEB\uFF0C\u770B\u7740\u662F\u4E00\u7247\u534A\u900F\u660E\u7684\u7CCA\u5F71
  float wa = 0.12 + 1.2 * flap, we = e + 0.3 * flap;
  float wing = max(blob(q, vec2(-0.15 + 0.2 * flap, 0.08 + 0.45 * flap), vec2(0.62, 0.17), wa, we),
                   blob(q, vec2(-0.15 + 0.2 * flap, -0.08 - 0.45 * flap), vec2(0.62, 0.17), -wa, we));
  // \u8EAB\u540E\u7684\u5149\uFF1A\u989C\u8272\u5E26\u5927\u534A\uFF0C\u4EAE\u5EA6\u8DDF\u7740\u8D70\uFF1A\u6697\u5904\u538B\u5F97\u5F88\u6697\uFF0C\u706F\u4E0B\u4EAE\u8FC7\u96FE
  vec3 L = uLit ? texture(uGlow, vFu).rgb : vec3(0.42);
  float lum = dot(L, vec3(0.3, 0.59, 0.11));
  vec3 hue = clamp(mix(vec3(1.0), L / max(lum, 0.02), 0.8), 0.0, 2.2);
  vec3 lit = hue * clamp(0.22 + 2.5 * lum, 0.0, 1.4);
  // \u8EAB\u5B50\u6DE1\u6DE1\u7684\u767D\uFF1B\u7FC5\u8180\u66F4\u8584\u3001\u900F\u5149\uFF0C\u53E0\u5728\u8EAB\u5B50\u4E0A\u9762
  float ab = body * 0.5, aw = wing * (0.3 - 0.1 * flap);
  float ca = (aw + ab * (1.0 - aw)) * vP.x;
  vec3 rgb = (vec3(0.95, 0.97, 1.0) * aw + vec3(0.86, 0.88, 0.92) * ab * (1.0 - aw)) * lit * vP.x;
  float d = length(q);
  // \u8FD8\u6CA1\u98D8\u5230\u7126\u70B9\u4E0A\uFF1A\u5916\u9762\u5957\u4E00\u5708\u7CCA\u7684
  float ha = 0.35 * (1.0 - p) * max(0.0, 1.0 - d / (1.6 - 0.6 * p)) * vP.x;
  rgb = vec3(0.92, 0.95, 1.0) * lit * ha + rgb * (1.0 - ha);
  float a = ha + ca * (1.0 - ha);
  // \u9760\u8FD1\u4EAE\u5149\uFF1A\u6563\u4E00\u5708\u5F88\u6DE1\u7684\u67D4\u5149\uFF08\u53EA\u52A0\u989C\u8272\uFF09\uFF1B\u6CA1\u6709\u5149\u7167\uFF08\u900F\u660E\uFF09\u65F6\u4E0D\u52A0
  // \u8EAB\u540E\u5DF2\u7ECF\u5F88\u4EAE\uFF08\u805A\u5149\u706F\u6B63\u7167\u7740\uFF09\u65F6\u67D4\u5149\u6536\u6389\u5927\u534A\uFF1A\u518D\u5F80\u4EAE\u5904\u52A0\u5149\u53EA\u4F1A\u53E0\u6210\u4E00\u7247\u767D
  float soft = float(uLit) * smoothstep(0.12, 0.6, lum) * (1.0 - 0.75 * smoothstep(0.6, 1.2, lum)) * 0.45 * exp(-d * d * 0.3 / (uHalo * uHalo)) * vP.z;
  // \u5C3E\u5DF4\u7684\u5149\uFF1A\u809A\u5B50\u5C16\u4E0A\u4E00\u5C0F\u56E2\uFF0C\u5916\u9762\u4E00\u5C0F\u5708\u5149\u6655\uFF0C\u53EA\u52A0\u989C\u8272\uFF08\u81EA\u5DF1\u53D1\u5149\uFF0C\u4E0D\u6321\u540E\u9762\uFF09\uFF1B\u6CA1\u5BF9\u4E0A\u7126\u65F6\u7CCA\u5927
  float dt = length(q - vec2(-0.55, 0.0)), gr = 0.45 + 0.35 * (1.0 - p);
  float lamp = (1.0 - smoothstep(0.0, gr, dt)) + 0.8 * exp(-dt * dt * 0.7);
  // \u4E2D\u5FC3\u504F\u767D\u4E00\u70B9\uFF08\u4EAE\u5230\u53D1\u767D\uFF09\uFF0C\u5916\u5708\u662F\u706F\u5149\u8272
  vec3 tint = mix(vGlow.yzw, vec3(1.0), 0.35 * (1.0 - smoothstep(0.0, gr, dt)));
  vec3 glow = tint * lamp * vGlow.x * vP.x * mix(0.5, 1.0, p);
  o = vec4(rgb + min(L, vec3(1.2)) * soft + glow, a);
}`,Lt=class{constructor(e){this.gl=e;this.vao=e.createVertexArray(),e.bindVertexArray(this.vao),e.bindBuffer(e.ARRAY_BUFFER,e.createBuffer()),e.bufferData(e.ARRAY_BUFFER,new Float32Array([0,0,1,0,0,1,1,1]),e.STATIC_DRAW),e.enableVertexAttribArray(0),e.vertexAttribPointer(0,2,e.FLOAT,!1,0,0),this.buf=e.createBuffer(),e.bindBuffer(e.ARRAY_BUFFER,this.buf);let t=Ue*4;e.enableVertexAttribArray(1),e.vertexAttribPointer(1,4,e.FLOAT,!1,t,0),e.vertexAttribDivisor(1,1),e.enableVertexAttribArray(2),e.vertexAttribPointer(2,4,e.FLOAT,!1,t,16),e.vertexAttribDivisor(2,1),e.enableVertexAttribArray(3),e.vertexAttribPointer(3,4,e.FLOAT,!1,t,32),e.vertexAttribDivisor(3,1),e.bindVertexArray(null)}gl;vao;buf;prog=null;uView=null;uHalo=null;attach(e,t,r){let{gl:o}=this;this.prog=e,o.useProgram(e),this.uView=o.getUniformLocation(e,"uView"),this.uHalo=o.getUniformLocation(e,"uHalo"),o.uniform1i(o.getUniformLocation(e,"uGlow"),t),o.uniform1i(o.getUniformLocation(e,"uLit"),r?1:0)}draw(e,t,r,o){let{gl:n}=this;!this.prog||!t||(n.useProgram(this.prog),n.bindVertexArray(this.vao),n.bindBuffer(n.ARRAY_BUFFER,this.buf),n.bufferData(n.ARRAY_BUFFER,e.subarray(0,t*Ue),n.DYNAMIC_DRAW),n.uniform2f(this.uView,r,o),n.uniform1f(this.uHalo,Math.max(.05,Ee.halo)),n.enable(n.BLEND),n.blendFunc(n.ONE,n.ONE_MINUS_SRC_ALPHA),n.drawArraysInstanced(n.TRIANGLE_STRIP,0,4,t),n.disable(n.BLEND),n.bindVertexArray(null))}};var $n=s=>{if(!s.getExtension("EXT_color_buffer_float"))return!1;let e=s.createTexture(),t=s.createFramebuffer();s.bindTexture(s.TEXTURE_2D,e),s.texImage2D(s.TEXTURE_2D,0,s.RGBA16F,1,1,0,s.RGBA,s.HALF_FLOAT,null),s.bindFramebuffer(s.FRAMEBUFFER,t),s.framebufferTexture2D(s.FRAMEBUFFER,s.COLOR_ATTACHMENT0,s.TEXTURE_2D,e,0);let r=s.checkFramebufferStatus(s.FRAMEBUFFER)===s.FRAMEBUFFER_COMPLETE;return s.bindFramebuffer(s.FRAMEBUFFER,null),s.bindTexture(s.TEXTURE_2D,null),s.deleteFramebuffer(t),s.deleteTexture(e),r||console.warn("[Nebbia] fog prepass framebuffer incomplete, computing the fog in the main pass"),r},Rt=class{constructor(e,t,r="night",o="rain"){this.gl=e;this.parallel=e.getExtension("KHR_parallel_shader_compile");let n=Ae(e,e.VERTEX_SHADER,In),i=a=>Ae(e,e.FRAGMENT_SHADER,a),l=Un(r,o);this.programs={fog:t?fe(e,n,i(l.fog),{aPos:0}):null,main:fe(e,n,i(t?l.main:l.mainFallback),{aPos:0}),sprite:fe(e,Ae(e,e.VERTEX_SHADER,On),i(Wn),{aCorner:0,aRect:1,aParam:2}),mask:fe(e,Ae(e,e.VERTEX_SHADER,kn),i(Fn),{aCorner:0,aSeg:1,aParam:2}),bldFill:r!=="aquarium"?fe(e,n,i(Pn),{aPos:0}):null,noise:fe(e,n,i(Gn),{aPos:0}),flake:r==="snowNight"||o==="snow"?fe(e,Ae(e,e.VERTEX_SHADER,Kn),i(Xn),{aCorner:0,aA:1,aB:2,aC:3}):null,firefly:o==="dew"?fe(e,Ae(e,e.VERTEX_SHADER,jn),i(Yn),{aCorner:0,aA:1,aB:2,aC:3}):null}}gl;programs;parallel;done=!1;poll(){if(this.done)return!0;let{gl:e,parallel:t}=this,r=[this.programs.fog,this.programs.main,this.programs.sprite,this.programs.mask,this.programs.bldFill,this.programs.noise,this.programs.flake,this.programs.firefly].filter(o=>!!o);if(t&&!r.every(o=>e.getProgramParameter(o,t.COMPLETION_STATUS_KHR)))return!1;for(let o of r)An(e,o);for(let o of r)for(let n of e.getAttachedShaders(o)??[])e.deleteShader(n);return this.done=!0,!0}};var Jn=["uSky0","uSky1","uLa","uLb","uLc"],Qn=["uRes","uSceneShift","uTime","uBus","uNeon","uSnowNight","uDay","uSnowLight",...Jn,"uSpotSrc","uSpotSrc2","uSpotTgt","uSpotR","uSpotI","uScenery","uBldOn","uBldGeo","uJelly","uJellyC","uJellyN","uBubbles","uSway","uBurst","uBurstN","uBeatRows","uWeedIdle"],ks=[...Qn,"uDewGlint","uMist","uEdge","uRefract","uGlint","uGlassShift","uBreathOn","uBreathThick","uNoiseOn","uSeeThrough","uMistTint"],Fs=1,Ts={on:[0,0,0],geo:[0,1,1,0,1,1,0,1,1]},yr=(s,e,t)=>Object.fromEntries(t.map(r=>[r,s.getUniformLocation(e,r)])),Bt=class{constructor(e,t=!1,r="night",o="rain"){this.canvas=e;this.seeThrough=t;let n=e.getContext("webgl2",{antialias:!1,alpha:t,preserveDrawingBuffer:!1});if(!n)throw new Error("Nebbia: WebGL2 unavailable");this.gl=n,this.fogOK=$n(n),this.build=new Rt(n,this.fogOK,r,o),this.quadVao=n.createVertexArray(),n.bindVertexArray(this.quadVao),n.bindBuffer(n.ARRAY_BUFFER,n.createBuffer()),n.bufferData(n.ARRAY_BUFFER,new Float32Array([-1,-1,1,-1,-1,1,1,1]),n.STATIC_DRAW),n.enableVertexAttribArray(0),n.vertexAttribPointer(0,2,n.FLOAT,!1,0,0),this.mask=new wt(n,2),this.drop=Y(n,3),this.field=Y(n,4),this.sprite=Y(n,5),this.fogGl=new xt(n,6,this.fogOK,o==="dew"&&!t?1:null),this.breath=Y(n,8),this.bld=r!=="aquarium"?new yt(n,9):null,this.noise=new vt(n,15),this.snow=r==="snowNight"||o==="snow"?new kt(n,1):null,this.fireflies=o==="dew"?new Lt(n):null,this.spriteVao=n.createVertexArray(),n.bindVertexArray(this.spriteVao),n.bindBuffer(n.ARRAY_BUFFER,n.createBuffer()),n.bufferData(n.ARRAY_BUFFER,new Float32Array([0,0,1,0,0,1,1,1]),n.STATIC_DRAW),n.enableVertexAttribArray(0),n.vertexAttribPointer(0,2,n.FLOAT,!1,0,0),this.instBuf=n.createBuffer(),n.bindBuffer(n.ARRAY_BUFFER,this.instBuf),n.enableVertexAttribArray(1),n.vertexAttribPointer(1,4,n.FLOAT,!1,24,0),n.vertexAttribDivisor(1,1),n.enableVertexAttribArray(2),n.vertexAttribPointer(2,2,n.FLOAT,!1,24,16),n.vertexAttribDivisor(2,1),n.bindVertexArray(null),this.loadSprite()}canvas;seeThrough;gl;build;quadVao;spriteVao;instBuf;U={};F={};B={};bld;uView=null;uFogB=null;linked=!1;mask;drop;field;sprite;breath;fogGl;fogOK;noise;snow;fireflies;W=1;H=1;spriteReady=!1;breathVersion=-1;breathW=0;breathH=0;fieldValid=!1;instData=new Float32Array(0);palette=null;dayOn=0;mistTint=[.07,.08,.1];onSpriteReady=null;get isContextLost(){return this.gl.isContextLost()}get ready(){if(this.linked)return!0;if(!this.build.poll())return!1;let{gl:e}=this,{main:t,fog:r,sprite:o,mask:n,bldFill:i,flake:l,firefly:a}=this.build.programs;this.mask.attach(n),this.U=yr(e,t,ks),e.useProgram(t);let[h,c,u]=this.fogGl.layers,m=[["uMask",this.mask.tex],["uDrop",this.drop],["uField",this.field],["uFogBlur",h.tex],["uFogGlow",c.tex],["uBreath",this.breath],["uNoise",this.noise.tex]];u&&m.push(["uFogSharp",u.tex]);for(let[f,b]of m)e.uniform1i(e.getUniformLocation(t,f),b.unit);return e.uniform1f(this.U.uBreathThick,L.breathThick),e.uniform1i(this.U.uSeeThrough,this.seeThrough?1:0),this.bld?.bindSamplers(t),r&&(this.F=yr(e,r,Qn),this.uFogB=e.getUniformLocation(r,"uFogB"),this.bld?.bindSamplers(r)),i&&(this.B=yr(e,i,[...Jn,"uDay",...Sn])),l&&this.snow?.attach(l,c.tex.unit,h.tex.unit,this.fogOK&&!this.seeThrough),a&&this.fireflies?.attach(a,c.tex.unit,this.fogOK&&!this.seeThrough),e.useProgram(o),this.uView=e.getUniformLocation(o,"uView"),e.uniform1i(e.getUniformLocation(o,"uSprite"),this.sprite.unit),this.linked=!0,this.palette&&this.applyPalette(this.palette),this.dayOn&&this.applyDay(),!0}loadSprite(){let e=new Image;e.onload=()=>{let{gl:t}=this;t.isContextLost()||(t.activeTexture(t.TEXTURE0+this.sprite.unit),t.bindTexture(t.TEXTURE_2D,this.sprite.t),t.texImage2D(t.TEXTURE_2D,0,t.RGBA,t.RGBA,t.UNSIGNED_BYTE,e),t.generateMipmap(t.TEXTURE_2D),t.texParameteri(t.TEXTURE_2D,t.TEXTURE_MIN_FILTER,t.LINEAR_MIPMAP_LINEAR),this.spriteReady=!0,this.onSpriteReady?.())},e.src=wn}setPalette(e,t,r,o,n){this.palette=[e,t,r,o,n],this.linked&&this.applyPalette(this.palette)}applyPalette([e,t,r,o,n]){let{gl:i}=this,{main:l,fog:a,bldFill:h}=this.build.programs;for(let[c,u]of[[l,this.U],[a,this.F],[h,this.B]])c&&(i.useProgram(c),i.uniform3fv(u.uSky0,e),i.uniform3fv(u.uSky1,t),i.uniform3fv(u.uLa,r),i.uniform3fv(u.uLb,o),i.uniform3fv(u.uLc,n));this.bld?.invalidate()}setDay(e){this.dayOn!==e&&(this.dayOn=e,this.linked&&this.applyDay())}applyDay(){let{gl:e}=this,{main:t,fog:r,bldFill:o}=this.build.programs;for(let[n,i]of[[t,this.U],[r,this.F],[o,this.B]])n&&(e.useProgram(n),e.uniform1f(i.uDay,this.dayOn))}resize(e,t,r){let{gl:o}=this;this.W=Math.max(1,Math.round(e)),this.H=Math.max(1,Math.round(t)),this.canvas.width=Math.max(1,Math.round(e*r)),this.canvas.height=Math.max(1,Math.round(t*r)),this.mask.resize(e,t),this.fieldValid=!1;for(let n of[this.drop,this.field])o.activeTexture(o.TEXTURE0+n.unit),o.bindTexture(o.TEXTURE_2D,n.t),o.texImage2D(o.TEXTURE_2D,0,o.RGBA,this.W,this.H,0,o.RGBA,o.UNSIGNED_BYTE,null),n.fb||(n.fb=o.createFramebuffer()),o.bindFramebuffer(o.FRAMEBUFFER,n.fb),o.framebufferTexture2D(o.FRAMEBUFFER,o.COLOR_ATTACHMENT0,o.TEXTURE_2D,n.t,0);o.bindFramebuffer(o.FRAMEBUFFER,null),this.fogGl.resize(this.canvas.width,this.canvas.height),this.noise.resize(this.canvas.width,this.canvas.height),this.bld?.resize(this.canvas.width,this.canvas.height,Math.max(1,Math.ceil(this.canvas.height/Ye)))}renderDrops(e,t){let{gl:r}=this;if(r.bindFramebuffer(r.FRAMEBUFFER,e.fb),r.viewport(0,0,this.W,this.H),r.clearColor(0,0,0,0),r.clear(r.COLOR_BUFFER_BIT),t.length&&this.spriteReady){let o;t instanceof Float32Array?o=t:(this.instData.length<t.length&&(this.instData=new Float32Array(Math.ceil(t.length*1.5))),this.instData.set(t),o=this.instData.subarray(0,t.length)),r.useProgram(this.build.programs.sprite),r.bindVertexArray(this.spriteVao),r.bindBuffer(r.ARRAY_BUFFER,this.instBuf),r.bufferData(r.ARRAY_BUFFER,o,r.DYNAMIC_DRAW),r.uniform2f(this.uView,this.W,this.H),r.enable(r.BLEND),r.blendFuncSeparate(r.ONE_MINUS_DST_COLOR,r.ONE_MINUS_SRC_COLOR,r.ONE,r.ONE_MINUS_SRC_ALPHA),r.drawArraysInstanced(r.TRIANGLE_STRIP,0,4,t.length/6),r.disable(r.BLEND),r.bindVertexArray(null)}r.bindFramebuffer(r.FRAMEBUFFER,null)}setScene(e,t){let{gl:r}=this;r.uniform2f(e.uRes,this.canvas.width,this.canvas.height),r.uniform1f(e.uTime,t.time),r.uniform1f(e.uBus,t.bus),r.uniform1f(e.uNeon,t.neon),r.uniform1f(e.uSnowNight,t.snowNight),r.uniform1f(e.uDay,t.day),r.uniform1f(e.uSnowLight,t.snowLight),r.uniform2fv(e.uSceneShift,t.sceneShift),r.uniform2fv(e.uSpotSrc,t.spotSrc),r.uniform2fv(e.uSpotSrc2,t.spotSrc2),r.uniform2fv(e.uSpotTgt,t.spotTgt),r.uniform1f(e.uSpotR,t.spotR),r.uniform1f(e.uSpotI,t.spotI),r.uniform1i(e.uScenery,t.scenery),r.uniform1f(e.uDewGlint,t.dewGlint),t.aqua&&(r.uniform4fv(e.uJelly,t.aqua.jelly),r.uniform4fv(e.uJellyC,t.aqua.jellyColor),r.uniform1i(e.uJellyN,t.aqua.count),r.uniform1f(e.uBubbles,t.aqua.bubbles),r.uniform4fv(e.uSway,t.aqua.sway),r.uniform4fv(e.uBurst,t.aqua.bursts),r.uniform1i(e.uBurstN,t.aqua.burstCount),r.uniform1f(e.uBeatRows,t.aqua.beatRows),r.uniform1f(e.uWeedIdle,t.aqua.weedIdle))}setBuildings(e,t){let{gl:r}=this;r.uniform3i(e.uBldOn,t.on[0],t.on[1],t.on[2]),r.uniform3fv(e.uBldGeo,t.geo)}render(e,t,r,o,n,i=!0){let{gl:l,U:a}=this,{main:h,fog:c,bldFill:u,noise:m}=this.build.programs;if(this.mask.draw(e),t&&t.version!==this.breathVersion){let{canvas:p}=t;l.activeTexture(l.TEXTURE0+this.breath.unit),l.bindTexture(l.TEXTURE_2D,this.breath.t),p.width===this.breathW&&p.height===this.breathH?l.texSubImage2D(l.TEXTURE_2D,0,0,0,l.RGBA,l.UNSIGNED_BYTE,p):l.texImage2D(l.TEXTURE_2D,0,l.RGBA,l.RGBA,l.UNSIGNED_BYTE,p),this.breathVersion=t.version,this.breathW=p.width,this.breathH=p.height}this.renderDrops(this.drop,r),(i||!this.fieldValid)&&(this.renderDrops(this.field,o),this.fieldValid=this.spriteReady),l.bindVertexArray(this.quadVao);let f=n.scenery&Fs&&!this.seeThrough&&u&&this.bld?this.bld.update(n.time*n.bus,u,this.B):Ts,b=this.noise.update(m);c&&!this.seeThrough&&(l.useProgram(c),this.setScene(this.F,n),this.setBuildings(this.F,f),this.fogGl.draw(this.uFogB)),l.useProgram(h),this.setScene(a,n),this.setBuildings(a,f),l.uniform1f(a.uMist,n.mist),l.uniform1f(a.uEdge,n.edge),l.uniform1f(a.uRefract,n.refract),l.uniform1f(a.uGlint,n.glint),l.uniform2fv(a.uGlassShift,n.glassShift),l.uniform1i(a.uBreathOn,t?1:0),l.uniform1i(a.uNoiseOn,b?1:0),l.uniform3fv(a.uMistTint,this.mistTint),l.viewport(0,0,this.canvas.width,this.canvas.height),l.drawArrays(l.TRIANGLE_STRIP,0,4),l.bindVertexArray(null)}setFlakeAtlas(e,t){this.snow?.setAtlas(e,t)}drawFlakes(e,t,r){this.snow?.draw(e,t,this.W,this.H,[-r[0]*this.W,-r[1]*this.H])}drawFireflies(e,t){this.fireflies?.draw(e,t,this.W,this.H)}destroy(){this.gl.getExtension("WEBGL_lose_context")?.loseContext()}};var Ze=null,ce=null,Ls=s=>{let e=(r,o)=>r<0||o<0||r>=96||o>=96?0:s[o*96+r],t=!0;for(;t;){t=!1;for(let r=0;r<2;r+=1){let o=[];for(let n=0;n<96;n+=1)for(let i=0;i<96;i+=1){if(!s[n*96+i])continue;let l=[e(i,n-1),e(i+1,n-1),e(i+1,n),e(i+1,n+1),e(i,n+1),e(i-1,n+1),e(i-1,n),e(i-1,n-1)],a=l.reduce((c,u)=>c+u,0);if(a<2||a>6)continue;let h=0;for(let c=0;c<8;c+=1)!l[c]&&l[(c+1)%8]&&(h+=1);h===1&&((r===0?l[0]*l[2]*l[4]||l[2]*l[4]*l[6]:l[0]*l[2]*l[6]||l[0]*l[4]*l[6])||o.push(n*96+i))}for(let n of o)s[n]=0;o.length&&(t=!0)}}},Rs=s=>{let e=[[1,0],[0,1],[-1,0],[0,-1],[1,1],[-1,1],[-1,-1],[1,-1]],t=(a,h)=>a>=0&&h>=0&&a<96&&h<96&&s[h*96+a]===1,r=(a,h)=>e.reduce((c,[u,m])=>c+(t(a+u,h+m)?1:0),0),o=new Uint8Array(9216),n=[],i=(a,h)=>{let c=a,u=h,m=[[c,u]];o[u*96+c]=1;let f=null;for(;;){let b=null,p=-9;for(let[d,y]of e){let x=c+d,M=u+y;if(!t(x,M)||o[M*96+x])continue;let g=f?(d*f[0]+y*f[1])/Math.hypot(d,y):0;g>p&&(p=g,b=[x,M,d,y])}if(!b)break;[c,u]=b,f=[b[2],b[3]],o[u*96+c]=1,m.push([c,u])}m.length>=4?n.push(m):l(m)&&n.push(m.length>1?m:[m[0],[m[0][0]+1,m[0][1]+1]])},l=a=>a.every(([h,c])=>e.every(([u,m])=>!t(h+u,c+m)||a.some(([f,b])=>f===h+u&&b===c+m)));for(let a=0;a<96;a+=1)for(let h=0;h<96;h+=1)s[a*96+h]&&r(h,a)===1&&!o[a*96+h]&&i(h,a);for(let a=0;a<96;a+=1)for(let h=0;h<96;h+=1)s[a*96+h]&&!o[a*96+h]&&i(h,a);return n},xr=(s,e)=>{if(s.length<3)return s;let t=s[0],r=s[s.length-1],o=Math.hypot(r[0]-t[0],r[1]-t[1])||1,n=0,i=0;for(let l=1;l<s.length-1;l+=1){let a=Math.abs((r[0]-t[0])*(t[1]-s[l][1])-(t[0]-s[l][0])*(r[1]-t[1]))/o;a>i&&(i=a,n=l)}return i>e?[...xr(s.slice(0,n+1),e).slice(0,-1),...xr(s.slice(n),e)]:[t,r]},Bs=(s,e)=>{let t=s;for(let r=0;r<e&&t.length>2;r+=1){let o=[t[0]];for(let n=0;n<t.length-1;n+=1){let i=t[n],l=t[n+1];o.push([i[0]*.75+l[0]*.25,i[1]*.75+l[1]*.25],[i[0]*.25+l[0]*.75,i[1]*.25+l[1]*.75])}o.push(t[t.length-1]),t=o}return t},Zn=(s,e,t)=>{if(typeof document>"u"||(Ze||(Ze=document.createElement("canvas"),Ze.width=Ze.height=96,ce=Ze.getContext("2d",{willReadFrequently:!0})),!ce))return null;ce.fillStyle="#000",ce.fillRect(0,0,96,96),ce.fillStyle="#fff",ce.textAlign="center",ce.textBaseline="alphabetic",ce.font=`${t} ${96*.78}px ${e}`,ce.fillText(s,96/2,96*.8);let r=ce.getImageData(0,0,96,96).data,o=new Uint8Array(9216);for(let l=0;l<9216;l+=1)o[l]=r[l*4]>110?1:0;Ls(o);let n=Rs(o).map(l=>Bs(xr(l,1.2),2).map(([a,h])=>[a/96,h/96]));for(let l of n)l[0][1]+l[0][0]*.6>l[l.length-1][1]+l[l.length-1][0]*.6&&l.reverse();let i=(l,a)=>l.reduce((h,c)=>Math.min(h,c[a]),1/0);return n.sort((l,a)=>(i(l,1)-i(a,1))*.6+(i(l,0)-i(a,0))),n.length?n:null};var vr=class{view;start;count;recent=new Map;constructor(e){let t=this.view=new DataView(e),r=new Uint8Array(e).indexOf(0,4)+1;if(t.getUint32(0)!==1498300977||!r||t.getUint32(r,!0)!==e.byteLength)throw Error("Invalid Nebbia stroke table");if(this.start=r+8,this.count=t.getUint32(r+4,!0),this.start+this.count*8>e.byteLength)throw Error("Missing Nebbia index")}lookup(e){let t=e.codePointAt(0);if(t===void 0||e.length!==(t>65535?2:1))return null;let r=this.recent.get(t);if(r)return r;let o=this.view,n=0,i=this.count;for(;n<i;){let l=n+i>>>1,a=this.start+l*8,h=o.getUint32(a,!0);if(h<t)n=l+1;else if(h>t)i=l;else{let c=o.getUint32(a+4,!0),u=[];for(let m=o.getUint8(c++);m>0;m--){let f=[];for(let b=o.getUint8(c++);b>0;b--,c+=4)f.push([o.getUint16(c,!0),o.getUint16(c+2,!0)]);u.push(f)}return this.recent.size>=128&&this.recent.delete(this.recent.keys().next().value),this.recent.set(t,u),u}}return null}},_s,eo=null;function to(){return _s??=fetch("./nebbia-strokes.bin").then(async s=>s.ok?eo=new vr(await s.arrayBuffer()):null).catch(()=>null)}var _t=s=>eo?.lookup(s)??null;var Oe=s=>{let e=0,t=s.filter(r=>r.length>1).map(r=>{let o=[0];for(let n=1;n<r.length;n+=1)o.push(o[n-1]+Math.hypot(r[n][0]-r[n-1][0],r[n][1]-r[n-1][1]));return e+=o[o.length-1],{pts:r,cum:o,len:o[o.length-1]}}).filter(r=>r.len>.005);return t.length?{strokes:t,total:e}:null};var wr=s=>{if(!s.length)return 0;let e=[...s].sort((r,o)=>r-o),t=e.length>>1;return e.length%2?e[t]:(e[t-1]+e[t])/2},ro=(s,e,t)=>{let r=1;for(;r<s.length-1&&s[r]<t;)r+=1;let o=Math.max(1e-6,s[r]-s[r-1]),n=A((t-s[r-1])/o);return e[r-1]+(e[r]-e[r-1])*n},no=.012,oo=.055,Is=.9,so=(s,e)=>{if(s.length<2)return s.map(l=>[l[0],l[1]]);let t=[0];for(let l=1;l<s.length;l+=1)t.push(t[l-1]+Math.hypot(s[l][0]-s[l-1][0],s[l][1]-s[l-1][1]));let r=t[t.length-1],o=Math.max(2,Math.ceil(r/e)+1),n=[],i=1;for(let l=0;l<o;l+=1){let a=r*l/(o-1);for(;i<s.length-1&&t[i]<a;)i+=1;let h=Math.max(1e-9,t[i]-t[i-1]),c=A((a-t[i-1])/h);n.push([s[i-1][0]+(s[i][0]-s[i-1][0])*c,s[i-1][1]+(s[i][1]-s[i-1][1])*c])}return n},io=(s,e,t,r,o)=>{let n=o.map(a=>new Float64Array(a.n)),i=o.map(a=>new Uint8Array(a.n)),l=1/(t*t);for(let a=0;a<s.length;a+=1){if(s[a]===65535||e[a]<=0)continue;let h=s[a]/65534*r,c=0,u=o.length-1;for(;c<u;){let p=c+u+1>>1;o[p].start<=h?c=p:u=p-1}let m=o[c],f=m.len/(m.n-1),b=Math.max(0,Math.min(m.n-1,Math.round((h-m.start)/f)));n[c][b]+=e[a]*l,i[c][b]=1}return o.map((a,h)=>{let c=a.len/(a.n-1),u=[];for(let b=0;b<a.n;b+=1)i[h][b]&&u.push(n[h][b]/(b===0||b===a.n-1?c/2:c));let m=wr(u)||oo,f=Array.from({length:a.n},(b,p)=>i[h][p]?A(n[h][p]/(p===0||p===a.n-1?c/2:c),m*.5,m*1.6):m);for(let b=0;b<3;b+=1)f=f.map((p,d)=>(f[Math.max(0,d-1)]+2*p+f[Math.min(f.length-1,d+1)])/4);return f})},ao=s=>1+Is*(A(s/oo,.35,2.2)-1);var Ds=(s,e,t)=>{let r=1/0,o=-1/0;for(let a of s)for(let h=1;h<a.length;h+=2)r=Math.min(r,a[h]),o=Math.max(o,a[h]);let n=Math.max(0,Math.floor(r-.5)),i=Math.min(e-1,Math.ceil(o-.5)),l=[];for(let a=n;a<=i;a+=1){let h=a+.5;l.length=0;for(let u of s){let m=u.length>>1;for(let f=0;f<m;f+=1){let b=(f+1)%m,p=u[2*f+1],d=u[2*b+1];if(p<=h==d<=h)continue;let y=u[2*f],x=u[2*b];l.push({x:y+(h-p)*(x-y)/(d-p),w:d>p?1:-1})}}if(l.length<2)continue;l.sort((u,m)=>u.x-m.x);let c=0;for(let u=0;u+1<l.length;u+=1){if(c+=l[u].w,!c)continue;let m=Math.max(0,Math.ceil(l[u].x-.5)),f=Math.min(e-1,Math.ceil(l[u+1].x-.5)-1);for(let b=m;b<=f;b+=1)t(a*e+b)}}},Ps=(s,e,t)=>s.map(r=>{let o=new Array(r.length);for(let n=0;n<r.length;n+=2)o[n]=r[n]/e*t.a+t.bx,o[n+1]=r[n+1]/e*t.a+t.by;return o}),Cs=(s,e,t,r=256,o)=>{let n=new Int8Array(r*r).fill(-1);return s.forEach((i,l)=>{l>127||!i.length||Ds(Ps(i,e,t),r,a=>{n[a]<0?n[a]=l:o&&o(a,n[a],l)})}),n},Gs=65535,lo=.1,ho=(s,e,t,r)=>{if(s.length===1)return{d2:(t-s[0][0])**2+(r-s[0][1])**2,s:0};let o=1/0,n=0;for(let i=0;i+1<s.length;i+=1){let l=s[i][0],a=s[i][1],h=s[i+1][0]-l,c=s[i+1][1]-a,u=h*h+c*c,m=u>0?A(((t-l)*h+(r-a)*c)/u):0,f=(l+m*h-t)**2+(a+m*c-r)**2;f<o&&(o=f,n=e[i]+m*(e[i+1]-e[i]))}return{d2:o,s:n}},co=(s,e,t,r,o,n=256)=>{let i=n*n,l=new Uint16Array(i).fill(Gs),a=s.map(p=>{let d=[0];for(let y=1;y<p.length;y+=1)d.push(d[y-1]+Math.hypot(p[y][0]-p[y-1][0],p[y][1]-p[y-1][1]));return d}),h=[],c=0;for(let p of a)h.push(c),c+=p[p.length-1];if(c<=0)return l;let u=new Map,m=e.map((p,d)=>d<s.length&&s[d].length&&p.length?p:[]),f=Cs(m,t,o,n,(p,d,y)=>{if(r[p]<=lo)return;let x=u.get(p);x?x.push(y):u.set(p,[d,y])});if(!m.some(p=>p.length))return l;let b=bn(f,2*n,n);for(let p=0;p<i;p+=1){if(r[p]<=lo)continue;let d=p%n,y=(p-d)/n,x=(d+.5-o.bx)/o.a,M=(y+.5-o.by)/o.a,g=b[p],v=0,w=u.get(p);if(w){let S=1/0;for(let F of w){let k=ho(s[F],a[F],x,M);k.d2<S&&(S=k.d2,g=F,v=k.s)}}else{if(g<0)continue;v=ho(s[g],a[g],x,M).s}l[p]=Math.round(Math.min(1,(h[g]+v)/c)*65534)}return l};var Us=(s,e,t,r)=>{let o=s.map(c=>c.reduce((u,m,f)=>f?u+Math.hypot(m[0]-c[f-1][0],m[1]-c[f-1][1]):0,0)),n=o.reduce((c,u)=>c+u,0),i=[],l=[],a=0;s.forEach((c,u)=>{if(c.length>1&&o[u]>.005){let m=so(c,no);l.push(m),i.push({start:a,len:o[u],n:m.length})}a+=o[u]});let h=Oe(l);if(!h)return null;if(h.strokes.length===i.length){let c=io(e,t,r,n,i),u=[];h.strokes.forEach((m,f)=>{m.pw=c[f].map(ao),u.push(...m.pw)}),h.penRel=wr(u)}return h};var Os=s=>s.pens.map(e=>{let t=[];for(let r=0;r+1<e.length;r+=2)t.push([e[r]/2048,e[r+1]/2048]);return t}),uo=(s,e)=>{let t=Os(s),r=co(t,s.outlines,2048,e.img,e);return Us(t,r,e.img,e.a)};var Ws=(s,e)=>{if(s.length<3)return s;let t=[];for(let r=0;r<s.length-1;r+=1){let o=s[Math.max(0,r-1)],n=s[r],i=s[r+1],l=s[Math.min(s.length-1,r+2)];for(let a=0;a<e;a+=1){let h=a/e,c=h*h,u=c*h,m=f=>.5*(2*n[f]+(-o[f]+i[f])*h+(2*o[f]-5*n[f]+4*i[f]-l[f])*c+(-o[f]+3*n[f]-3*i[f]+l[f])*u);t.push([m(0),m(1)])}}return t.push(s[s.length-1]),t},We=null,qs=s=>{let e=ln(s);if(!e||typeof document>"u")return null;We||(We=document.createElementNS("http://www.w3.org/2000/svg","svg"),We.setAttribute("viewBox","0 0 24 24"),We.style.cssText="position:absolute;width:24px;height:24px;left:-99px;top:-99px;visibility:hidden;pointer-events:none",document.body.appendChild(We));let t=[];for(let[r,o]of e){let n=document.createElementNS("http://www.w3.org/2000/svg",r);for(let[c,u]of Object.entries(o))c!=="key"&&n.setAttribute(c,String(u));We.appendChild(n);let i=typeof n.getTotalLength=="function"?n.getTotalLength():0,l=.35,a=[],h=null;for(let c=0;i>0&&c<=i+1e-6;c+=l){let u=n.getPointAtLength(Math.min(c,i)),m=[u.x/24,u.y/24];h&&Math.hypot(m[0]-h[0],m[1]-h[1])>l*3/24&&(a.length>1&&t.push(a),a=[]),a.push(m),h=m}a.length>1&&t.push(a),n.remove()}return t.length?t:null},It=class{constructor(e,t){this.fontFamily=e;this.fontWeight=t;this.font=`${t} ${e}`}fontFamily;fontWeight;cache=new Map;model=new Map;font="";strokesKey=null;setFont(e,t){let r=`${t} ${e}`;return r===this.font?!1:(this.fontFamily=e,this.fontWeight=t,this.font=r,this.cache.clear(),this.model.clear(),!0)}setFontStrokesKey(e){return e===this.strokesKey?!1:(this.strokesKey=e,this.model.clear(),!0)}get fontStrokesKey(){return this.strokesKey}clear(){this.cache.clear(),this.model.clear()}fontReady(){try{return document.fonts?.check(`${this.fontWeight} 16px ${this.fontFamily}`)??!0}catch{return!0}}get family(){return this.fontFamily}get weight(){return this.fontWeight}modelPending(e){return!!this.pendingStrokes(e)}pendingStrokes(e){if(!this.strokesKey||this.model.has(e)||!je(e))return null;let t=cn(this.strokesKey,e);return t&&this.fontReady()?t:null}buildModel(e){let t=this.pendingStrokes(e);if(!t)return;let r=fn(e,this.fontFamily,this.fontWeight);this.model.set(e,r?uo(t,r):null)}get(e){if(this.strokesKey&&je(e)){let i=this.model.get(e);if(i)return i}let t=this.cache.get(e);if(t!==void 0)return t;let r=null,o=_t(e);e.startsWith(De)?r=qs(e.slice(De.length)):o?r=o.map(i=>Ws(i.map(([l,a])=>[l/1024,a/1024]),6)):e.trim()&&(r=Zn(e,this.fontFamily,this.fontWeight));let n=r?Oe(r):null;return this.cache.set(e,n),n}},mo=(s,e,t)=>{if(t<=0)return s;let r=()=>e()*2-1,o=r()*.16*t,n=1+r()*.1*t,i=1+r()*.1*t,l=r()*.035*t,a=r()*.035*t,h=e()*6.28,c=e()*6.28,u=([p,d])=>{let y=(p-.5)*n,x=(d-.5)*i;return y+=x*o,y+=l*Math.sin(x*Math.PI*1.6+h),x+=a*Math.sin(y*Math.PI*1.6+c),[y+.5,x+.5]},m=A(8/s.strokes.length,.35,1),f=s.strokes.map(p=>{let d=p.pts,y=d.length,x=d.reduce((V,_)=>V+_[0],0)/y,M=d.reduce((V,_)=>V+_[1],0)/y,g=r()*.09*t*m,v=1+r()*.1*t*m,w=r()*.022*t*m,S=r()*.022*t*m,F=Math.cos(g),k=Math.sin(g),[E,T]=d[0],D=.006*t,P=18+e()*14,U=e()*6.28;return d.map(([V,_],K)=>{let ee=E+(V-E)*v,te=T+(_-T)*v,Q=ee-x,re=te-M;ee=x+Q*F-re*k+w,te=M+Q*k+re*F+S;let j=d[Math.max(0,K-1)],I=d[Math.min(y-1,K+1)],G=I[0]-j[0],O=I[1]-j[1],R=Math.hypot(G,O)||1,C=Math.sin(p.cum[K]*P+U)*D;return u([ee-O/R*C,te+G/R*C])})}),b=Oe(f);return b?(s.penRel!==void 0&&b.strokes.length===s.strokes.length&&(b.strokes.forEach((p,d)=>{p.pw=s.strokes[d].pw}),b.penRel=s.penRel),b):s},xe=(s,e)=>{let{pts:t,cum:r}=s,o=1;for(;o<t.length-1&&r[o]<e;)o+=1;let n=t[o-1],i=t[o],l=Math.max(1e-6,r[o]-r[o-1]),a=A((e-r[o-1])/l),h=(i[0]-n[0])/l,c=(i[1]-n[1])/l;return[n[0]+(i[0]-n[0])*a,n[1]+(i[1]-n[1])*a,-c,h]};var Hs=/[぀-ヿ㐀-鿿豈-﫿가-힯]/,Nt=/^[，。、！？!?,.・…]$/,zs=/^[ー—～〜…-]$/,Vs=new Set([..."\u7684\u4E86\u7740\u8FC7\u5417\u5462\u5427\u554A\u5440\u561B\u4E4B\u4E0E\u548C\u662F\u4E5F\u90FD\u5C31\u8FD8\u53C8\u88AB\u628A\u7ED9\u306E\u304C\u3092\u306B\u306F\u3078\u3068\u3067\u3084\u3082\u306D\u3088\u306A\u304B\u3057\u3066\u305F\u3063"]),Mr={hero:2,semi:1.35,support:1,particle:.78},Sr={hero:1.55,semi:1.18,support:1,particle:.85},$=.3,J=.32,Er=s=>/[　-鿿＀-￯]/.test(s),Ks=s=>Pe(s)?1.1:s===" "?.32:/[，。、・．]/.test(s)?.5:Er(s)?1:/[il.,'!|:;]/.test(s)?.3:/[mwMW]/.test(s)?.72:.5,fo=(s,e)=>{let t=[],r=o=>o.every(n=>/^[゠-ヿ]$/.test(s[n].ch));for(let o of e){let n=t[t.length-1];n&&(o.every(i=>Nt.test(s[i].ch))||r(o)&&r(n)&&o[0]===n[n.length-1]+1)?n.push(...o):t.push([...o])}return t},Xs=(s,e)=>{let t=e.filter(n=>s[n].ch.trim()).length,r=s[e[0]].t,o=s[e[e.length-1]];return Math.min(t,8)*14+A(o.t+o.d-r,0,2.5)*18},bo=(s,e)=>{let t=e.map(n=>Xs(s,n)),r=0;t.forEach((n,i)=>{n>t[r]&&(r=i)});let o=-1;return e.length>=4&&e.forEach((n,i)=>{i===r||Math.abs(i-r)<2||n.length<2||t[i]<t[r]*.35||(o<0||t[i]>t[o])&&(o=i)}),e.map((n,i)=>i===r&&e.length>1?"hero":i===o?"semi":n.length===1&&Vs.has(s[n[0]].ch)?"particle":"support")},js=(s,e)=>e.every(t=>Hs.test(s[t].ch)||Nt.test(s[t].ch)),Dt=(s,e,t,r,o)=>{let n=[];e.forEach((a,h)=>{let c=t[h],u={idx:a,scale:r[c],cjk:js(s,a)},m=n[n.length-1];c==="particle"&&m&&m.role!=="hero"&&m.role!=="semi"?m.words.push(u):n.push({role:c,words:[u]})});let i=a=>a.words.reduce((h,c)=>h+c.idx.length,0),l=a=>a.role==="hero"||a.role==="semi";for(;n.length>o;){let a=-1,h=1/0;for(let c=0;c<n.length-1;c+=1)l(n[c])||l(n[c+1])||i(n[c])+i(n[c+1])<h&&(h=i(n[c])+i(n[c+1]),a=c);if(a<0)break;n[a]={role:"support",words:[...n[a].words,...n[a+1].words]},n.splice(a+1,1)}return n},Ys=(s,e)=>s.cjk&&e.cjk?.04:.24,$s=(s,e)=>{let t=_t(s)?.length??0;return 1+.25*A((t-9)/10)/Math.max(1,e)},po=(s,e,t)=>{let r=[],o=0,n=0;return s.words.forEach((i,l)=>{l>0&&(o+=Ys(s.words[l-1],i)*(t==="v"&&i.cjk?0:1));for(let a of i.idx){let h=e[a].ch,c=t==="v"&&i.cjk,u=c?Nt.test(h)?.55:1.02:Ks(h),m=t==="v"&&(!i.cjk||zs.test(h))?Math.PI/2:0,f=i.scale*(i.cjk?$s(h,i.scale):1);r.push({k:a,off:o+u*f/2,s:f,rot:m,punct:c&&Nt.test(h)}),o+=u*f,n=Math.max(n,f)}}),t==="h"?{dir:t,items:r,w:o,h:n}:{dir:t,items:r,w:n,h:o}},X=(s,e,t,r)=>{for(let o of s.items)s.dir==="h"?r.push({k:o.k,x:e-s.w/2+o.off,y:t+s.h/2-o.s/2,s:o.s,rot:0}):r.push({k:o.k,x:e+(o.punct?o.s*.3:0),y:t-s.h/2+o.off-(o.punct?o.s*.2:0),s:o.s,rot:o.rot})},ke=s=>s.items.some(e=>e.rot)?1:0;var z=(s,e,t)=>po(s.blocks[e],s.chars,t),kr=(s,e,t)=>{let r=[],o=e.map(a=>a.map(h=>z(s,h,"h"))),n=o.map(a=>a.reduce((h,c)=>h+c.w,0)+$*(a.length-1)),i=Math.max(...n),l=0;return o.forEach((a,h)=>{let c=Math.max(...a.map(m=>m.h)),u=-n[h]/2+t[h]*i;a.forEach(m=>{X(m,u+m.w/2,l+c-m.h/2,r),u+=m.w+$}),l+=c+J}),{items:r,vRot:0}},be={ribbon:s=>kr(s,[s.blocks.map((e,t)=>t)],[0]),lines2(s){let e=s.blocks.length;if(e<2)return null;let t=s.blocks.map((l,a)=>z(s,a,"h")),r=t.reduce((l,a)=>l+a.w,0),o=0,n=1,i=1/0;return t.forEach((l,a)=>{o+=l.w,a<e-1&&Math.abs(o-r/2)<i&&(i=Math.abs(o-r/2),n=a+1)}),kr(s,[[...Array(n).keys()],[...Array(e-n).keys()].map(l=>l+n)],[-.12,.12])},lines3(s){let e=s.blocks.length;if(e<3)return null;let t=s.blocks.map((i,l)=>z(s,l,"h")),r=t.reduce((i,l)=>i+l.w,0),o=[[]],n=0;return t.forEach((i,l)=>{o[o.length-1].length&&o.length<3&&(n+i.w/2>r/3*o.length||e-l<=3-o.length)&&o.push([]),o[o.length-1].push(l),n+=i.w}),o.length===3?kr(s,o,[-.14,.1,-.04]):null},cross(s){let{blocks:e,h:t}=s,r=e.length;if(r<3||r>7)return null;let o=Math.floor(t/2),n=Math.ceil((r-1-t)/2);if(o===0&&t+n+1>=r)return null;let i=[],l=z(s,t,"h");X(l,0,0,i);let a=0,h=-l.w/2-J;for(let u=t-1;u>=o;u-=1){let m=z(s,u,"h");X(m,h-m.w/2,(l.h-m.h)/2,i),h-=m.w+$}let c=-l.h/2-J;for(let u=o-1;u>=0;u-=1){let m=z(s,u,"v");a+=ke(m),X(m,0,c-m.h/2,i),c-=m.h+J}h=l.w/2+J;for(let u=t+1;u<=t+n;u+=1){let m=z(s,u,"h");X(m,h+m.w/2,(l.h-m.h)/2,i),h+=m.w+$}c=l.h/2+J;for(let u=t+n+1;u<r;u+=1){let m=z(s,u,"v");a+=ke(m),X(m,0,c+m.h/2,i),c+=m.h+J}return{items:i,vRot:a}},pillar(s){let{blocks:e,h:t}=s,r=e.length;if(r<2||r>6)return null;let o=[],n=z(s,t,"v"),i=ke(n);X(n,0,0,o);let l=-n.h/2+.15,a=(h,c,u)=>{let m=[[]],f=l;for(let p=h;p!==c;p+=1){let d=z(s,p,"v");i+=ke(d),f+d.h>n.h/2+.6&&m[m.length-1].length&&(m.push([]),f=l),m[m.length-1].push(d),f+=d.h+J}let b=u*(n.w/2+$);for(let p of u>0?m:[...m].reverse()){f=l;for(let d of p)X(d,b+u*d.w/2,f+d.h/2,o),f+=d.h+J;b+=u*(Math.max(0,...p.map(d=>d.w))+$)}};return a(0,t,-1),a(t+1,r,1),{items:o,vRot:i}},header(s){let{blocks:e,h:t}=s,r=e.length;if(r<3||r-1-t<2)return null;let o=[],n=z(s,t,"h");if(X(n,0,0,o),t>0){let h=e.slice(0,t).map((b,p)=>z(s,p,"h")),c=h.reduce((b,p)=>b+p.w,0)+$*(t-1),u=Math.max(...h.map(b=>b.h)),m=-c/2,f=-n.h/2-J-u/2;h.forEach(b=>{X(b,m+b.w/2,f+(u-b.h)/2,o),m+=b.w+$})}let i=n.h/2+J,l=-n.w*.22-$/2,a=n.w*.22+$/2;for(let h=t+1;h<r;h+=2){let c=z(s,h,"h"),u=h+1<r?z(s,h+1,"h"):null,m=Math.max(c.h,u?u.h:0);X(c,l-c.w/2,i+m-c.h/2,o),u&&X(u,a+u.w/2,i+m-u.h/2,o),i+=m+J}return{items:o,vRot:0}},badge(s){let{blocks:e,h:t}=s,r=e.length;if(r<3||r>7||t!==0)return null;let o=[],n=z(s,0,"v"),i=e.slice(1).map((m,f)=>z(s,f+1,"h")),l=Math.max(Math.max(...i.map(m=>m.w)),n.h*.9);X(n,n.w/2,n.h/2,o);let a=n.w+$,h=0,c=0,u=()=>h<n.h?n.w+$:0;return i.forEach(m=>{a>u()&&a+m.w>n.w+$+l&&(h+=c+J,a=u(),c=0),X(m,a+m.w/2,h+m.h/2,o),a+=m.w+$,c=Math.max(c,m.h)}),{items:o,vRot:ke(n)}},columns(s){let{blocks:e}=s,t=e.length;if(t<2||t>5||e.some(n=>n.words.some(i=>!i.cjk)))return null;let r=[],o=0;return e.forEach((n,i)=>{let l=z(s,i,"v");X(l,o+l.w/2,l.h/2+i%2*.5,r),o+=l.w+J}),{items:r,vRot:0}},orbit(s){let{blocks:e,h:t}=s,r=e.length;if(r<4||r>7)return null;let o=[],n=z(s,t,"h");X(n,0,0,o);let i=[{x0:-n.w/2,x1:n.w/2,y0:-n.h/2,y1:n.h/2}],l=(u,m)=>Math.max(u.x0-m.x1,m.x0-u.x1,u.y0-m.y1,m.y0-u.y1),a=-Math.PI*.75,h=0,c=Math.hypot(n.w,n.h)/2+J;for(let u=0;u<r;u+=1){if(u===t)continue;let m=c,f=a,b=null,p=z(s,u,"h");for(let d=0;d<600&&!b;d+=1){p=z(s,u,Math.abs(Math.cos(f))>.75?"v":"h");let y=Math.cos(f)*m*1.25,x=Math.sin(f)*m*.8,M={x0:y-p.w/2,x1:y+p.w/2,y0:x-p.h/2,y1:x+p.h/2};i.every(g=>l(g,M)>=$)?b=M:(f+=.08,d%80===79&&(m+=.5))}if(!b)return null;i.push(b),h+=ke(p),X(p,(b.x0+b.x1)/2,(b.y0+b.y1)/2,o),a=f+.5}return{items:o,vRot:h}}},yo={ribbon:12,lines2:10,lines3:14,cross:0,pillar:1,header:1,badge:4,columns:2,orbit:4},Fr=new Set(["ribbon","lines2","lines3"]);var Js=.03,Pt=s=>{let e=1/0,t=-1/0,r=1/0,o=-1/0;for(let n of s)e=Math.min(e,n.x-n.s/2),t=Math.max(t,n.x+n.s/2),r=Math.min(r,n.y-n.s/2),o=Math.max(o,n.y+n.s/2);return{x0:e,x1:t,y0:r,y1:o,w:t-e,h:o-r}},Qs=(s,e)=>Math.max(0,Math.min(s.x1,e.x1)-Math.max(s.x0,e.x0))*Math.max(0,Math.min(s.y1,e.y1)-Math.max(s.y0,e.y0)),xo=(s,e)=>{let{W:t,H:r,jitter:o,layouts:n,fontScale:i,visibleUntil:l,fogAt:a,lingerUntil:h}=e,c=t*.05,u=r*.07,m=Math.max(26,r*.065)*i,f=r*.14*i,b=[],p=[],d=null,y=null,x=(g,v)=>{let w=(v==="title"?null:be.ribbon(g))??M(g),S=Pt(w.items),F=v==="title"?f*1.15:f*.55,k=Math.min(F,(t-c*2)*.8/S.w,r*.32/S.h),E=S.w*k,T=S.h*k,D=v==="title"||!y?r*.42:y.y1+T/2+k*.6,P={x0:t/2-E/2,x1:t/2+E/2,y0:D-T/2,y1:D+T/2};return v==="title"&&(y=P),{score:0,name:"ribbon",items:w.items,bb:S,S:k,cx:t/2,cy:D,box:P}},M=g=>{let v=be.ribbon(g),w=Pt(v.items);return(Math.min(f*1.15,(t-c*2)*.8/w.w)>=m?null:be.lines2(g))??v};return s.map((g,v)=>{let{chars:w}=g,S=W(me(w.map(I=>I.ch).join(""))+v*7919>>>0),F=w.filter(I=>I.ch.trim()),k=F.length>0&&(g.end-g.t)/F.length<.22,E=fo(w,g.words);if(!E.length)return w.map(()=>({x:t/2,y:r/2,s:m,rot:0}));let T=bo(w,E),D=k?Sr:Mr,P=b.filter(I=>I.linger>g.t-.3).map(I=>({box:I.box,w:I.until<=g.t-.3?Js:g.t<=I.fogAt?1:.6+.4*A((I.until-g.t)/Math.max(.001,I.until-I.fogAt))})),U=g.credits?x({blocks:Dt(w,E,E.map(()=>"support"),Mr,9),h:0,chars:w},g.credits):null;if(!U)for(let I of[5,7]){let G=Dt(w,E,T,D,I),O={blocks:G,h:Math.max(0,G.findIndex(R=>R.role==="hero")),chars:w};for(let R of Object.keys(be)){if(!n.includes(R))continue;let C=be[R](O);if(!C||!C.items.length)continue;let Z=Pt(C.items),ot=r*(R==="ribbon"?.28:.5),st=(t-c*2)*(Fr.has(R)?.94:.68),pe=Math.min(st/Z.w,ot/Z.h,f);if(!(pe<m*.75))for(let ae of[pe,pe*.8,pe*.64,pe*.5].filter((ge,we)=>we===0||ge>=m*.75)){let ge=Z.w*ae,we=Z.h*ae;for(let ts of[.5,.3,.7])for(let rs of[.25,.42,.58,.75]){let it=A(ts*t,c+ge/2,t-c-ge/2),Ke=A(rs*r,u+we/2,r-u-we/2),Xe={x0:it-ge/2,x1:it+ge/2,y0:Ke-we/2,y1:Ke+we/2},at=ae*.3,ns={x0:Xe.x0-at,x1:Xe.x1+at,y0:Xe.y0-at,y1:Xe.y1+at},ne=0;for(let Jr of P)ne+=Qs(ns,Jr.box)/(ge*we)*1e3*Jr.w;ne-=ae/r*100,ae<m&&(ne+=40+(m-ae)/m*200),ne+=yo[R],ne+=C.vRot*(k?10:4),k&&!Fr.has(R)&&(ne+=6),I===7&&G.length<=5&&(ne+=100);let $r=p.lastIndexOf(R);$r>=0&&(ne+=[18,9,4][p.length-1-$r]),d&&Math.abs(d.cx-it)<t*.08&&Math.abs(d.cy-Ke)<r*.08&&(ne+=8),ne+=Math.abs(Ke-r*.5)/r*8,ne+=S()*8,(!U||ne<U.score)&&(U={score:ne,name:R,items:C.items,bb:Z,S:ae,cx:it,cy:Ke,box:Xe})}}}}if(!U){let G={blocks:Dt(w,E,T,Sr,9),h:0,chars:w},O=be.lines3(G)??be.lines2(G)??be.ribbon(G),R=Pt(O.items),C=Math.min(f,(t-c*2)/R.w,(r-u*2)/R.h);U={score:0,name:"lines3",items:O.items,bb:R,S:C,cx:t/2,cy:r/2,box:{x0:t/2-R.w*C/2,x1:t/2+R.w*C/2,y0:r/2-R.h*C/2,y1:r/2+R.h*C/2}}}let V=U;b.push({box:V.box,until:l(v),fogAt:a(v),linger:Math.max(l(v),h?.(v)??0)}),p.push(V.name),p.length>3&&p.shift(),d=V;let{bb:_,S:K,cx:ee,cy:te}=V,Q=(S()-.5)*.04*o,re=new Map(V.items.map(I=>[I.k,I])),j={x:ee,y:te,s:K,rot:0};return w.map((I,G)=>{let O=re.get(G);if(!O)return{...j,rot:0};let R=ee+(O.x-(_.x0+_.x1)/2)*K,C=te+(O.y-(_.y0+_.y1)/2)*K,Z=O.s*K*(1+(S()-.5)*.08*o);return j={x:R+(S()-.5)*K*.04*o,y:C+(R-ee)*Q+(S()-.5)*K*.05*o,s:Z,rot:O.rot+(S()-.5)*.08*o+Q},j})})};var Zs=(s,e,t)=>s.length===1?s[0]:W(t+e*977+3>>>0)()<.5?"fog":"fingers",ei=(s,e,t)=>Math.min(e,s+6)+t,ti=16,ri=3,ni=(s,e,t,r)=>{let o=mo(e,W(Math.floor(t()*1e9)),r);s.glyph=o,s.beads=o.strokes.map(n=>{let i=[],l=7/s.s;for(let a=l*t();a<n.len;a+=l*(.5+t())){if(t()>L.beads)continue;let[h,c,u,m]=xe(n,a),f=t()<.5?-1:1;i.push({s:a,x:h,y:c,nx:u*f,ny:m*f,r:1.6+t()**2.2*3.6,j:t()})}return i}),s.drips=o.strokes.map(()=>t()<L.drip*.22?{delay:.3+t()*1.6,len:30+t()*130,dur:2+t()*3.5,r:3.2+t()*2.6,seed:t()*100}:null),s.ends=o.strokes.map(()=>({h:t(),j:t()}))},oi=(s,e)=>(s.total*.28+(s.strokes.length-1)*.06)/e,Tr=(s,e,t)=>{let r=-1/0;return{starts:s.map((n,i)=>{let l=Math.max(n.t,r);return r=l+e[i]*t,l}),end:r}},si=(s,e,t,r)=>{let o=e.appear.filter(f=>f!=="fade"),n=e.appear.includes("fade"),i=o.length?o[Math.floor(W(r+t*613+11>>>0)()*o.length)]:null;s.appearBreathAt=1/0,s.appearBreathUntil=1/0;let l=s.chars.filter(f=>f.glyph),a=l.map(f=>oi(f.glyph,e.writeSpeed)),h=Math.max(s.next,s.end),c=1;if(Tr(l,a,1).end>h){let f=.3,b=1;for(let p=0;p<14;p+=1){let d=(f+b)/2;Tr(l,a,d).end>h?b=d:f=d}c=f}let u=Tr(l,a,c),m=!i||n&&l.length>0&&u.end>h+.001;l.forEach((f,b)=>{f.wt=u.starts[b],f.wd=a[b]*c}),i==="breath"&&!m&&l.length&&(s.appearBreathAt=l[0].wt-L.breathSpread-.3,s.appearBreathUntil=s.end+L.breathHold);for(let f of s.chars)f.appearDur=m?A(f.d*3,.35,1.2):0},ii=(s,e,t=()=>!1)=>{let r=e.findIndex(h=>h.credits==="title"),o=e.findIndex(h=>h.credits==="artist");if(r<0||o<0||t(o))return;let n=s[r].chars.filter(h=>h.glyph),i=n[n.length-1];if(!i)return;let l=s[o].chars.find(h=>h.glyph),a=l?Math.max(0,i.wt+i.wd+.4-l.wt):0;for(let h of s[o].chars)h.wt+=a},Fe=s=>{let e=1/0,t=-1/0,r=1/0,o=-1/0,n=0;for(let i of s.chars)i.glyph&&(e=Math.min(e,i.x-i.s/2),t=Math.max(t,i.x+i.s/2),r=Math.min(r,i.y-i.s/2),o=Math.max(o,i.y+i.s/2),n=Math.max(n,i.s));return{x0:e,x1:t,y0:r,y1:o,S:n}},vo=(s,e,t)=>{let r=s.map((c,u)=>c.credits?"fog":Zs(e.fade,u,t)),o=c=>e.refog+(r[c]==="fog"?0:2.5),n=s.find(c=>c.credits)?.t??1/0,i=c=>Math.max(s[c].end+.5,n-o(c)*.6),l=c=>s[c].credits?1/0:Math.min(ei(s[c].end,s[c].next,e.hold),i(c));return{modes:r,fadeOf:o,fogAt:l,lingerAt:c=>Math.max(l(c),Math.min(l(c)+ti,(s[c+ri]?.t??1/0)+e.hold,i(c))),goneAt:c=>l(c)+o(c)}},Lr=(s,e,t,r,o)=>{s.glyph=null,s.beads=[],s.drips=[],s.ends=[],s.base=e,e&&ni(s,e,W(t*131+r*17+5>>>0),o)},go=(s,e,t,r,o)=>{let n=me(String(o)),{modes:i,fadeOf:l,fogAt:a,lingerAt:h,goneAt:c}=vo(s,t,n),u=xo(s,{W:r.W,H:r.H,jitter:t.jitter,layouts:t.layouts,fontScale:r.fontScale,visibleUntil:c,fogAt:a,lingerUntil:f=>h(f)+l(f)}),m=s.map((f,b)=>({t:f.t,end:f.end,next:f.next,mode:i[b],fogAt:a(b),yieldAt:1/0,breathAt:1/0,breathUntil:1/0,breathDur:L.breathSpread,appearBreathAt:1/0,appearBreathUntil:1/0,chars:f.chars.map((p,d)=>{let y=u[b][d],x=Er(p.ch)||Pe(p.ch),M={...p,x:y.x,y:y.y,s:y.s*(x?1:1.15),rot:y.rot,glyph:null,base:null,beads:[],drips:[],ends:[],appearDur:0,wt:p.t,wd:0};return Lr(M,e.get(p.ch),b,d,t.warp),M})}));return Rr(m,s,t,o),m},Rr=(s,e,t,r,o=()=>!1)=>{let n=me(String(r)),{fadeOf:i,fogAt:l,lingerAt:a}=vo(e,t,n);s.forEach((m,f)=>{o(f)||(m.fogAt=l(f),m.yieldAt=1/0,m.breathAt=1/0,m.breathUntil=1/0,m.breathDur=L.breathSpread,si(m,t,f,n))}),ii(s,e,o);let h=s.map(Fe),{breathSpread:c,breathHold:u}=L;s.forEach((m,f)=>{if(e[f].credits)return;let b=a(f)+i(f),p=-1;for(let x=f+1;x<s.length&&s[x].t<b;x+=1){let M=h[f],g=h[x];if(Math.min(M.x1,g.x1)>Math.max(M.x0,g.x0)&&Math.min(M.y1,g.y1)>Math.max(M.y0,g.y0)){o(f)||(m.yieldAt=ai(s[x].t,m)),p=x;break}}let d=o(f),y=d?m.fogAt:Math.max(l(f),Math.min(a(f),m.yieldAt-i(f)));if(d||(m.fogAt=y),p>=0&&!e[p].credits&&m.yieldAt<y+i(f)){if(d)return;let x=Math.max(m.yieldAt-c-.3,Mo(m)+Ao);m.breathAt=x,m.breathDur=Math.max(.3,m.yieldAt-.3-x),m.breathUntil=s[p].end+u}else p>=0&&m.mode==="fingers"&&(s[p].appearBreathAt=1/0)})},wo=.6,Ao=.3,ai=(s,e)=>Math.max(s,Mo(e)+Ao+wo),Mo=s=>{let e=s.t;for(let t of s.chars)t.glyph&&(e=Math.max(e,t.wd>0?t.wt+t.wd:t.t+Math.min(t.appearDur,.5)));return e},Br=(s,e)=>s.breathAt<1/0?1-N(A(((e-s.breathAt)/s.breathDur-.15)/.7)):1-N(A((e-s.yieldAt+wo)/1)),li=.08,So=(s,e)=>{let t=Br(s,e);return s.breathAt<1/0?Math.max(t,li):t};var et=1/ur,hi=s=>A(2**((s+17.4)/8),.5,3),ci=(s,e)=>s.find(t=>e>=t.t-.3&&e<=t.end+1)??null,Ct=class{floor=0;peak=1;value=0;update(e,t){let r=1-Math.exp(-t/3);return this.peak=Math.max(e,this.peak+(e-this.peak)*r*.5),this.floor=Math.min(e,this.floor+(e-this.floor)*r*.3),this.value=A((e-this.floor)/Math.max(this.peak-this.floor,8))**1.2,this.value}},qe=class{constructor(e){this.seed=e}seed;big=[];small=[];lastBucket=-1;vocal=null;vocalFrom=0;loud=1;buildBig(e,t,r,o,n=null){this.big=[],this.small=[],this.lastBucket=-1,this.vocal=n&&n.fps===ur?ut(n):null,this.vocalFrom=this.vocal?n?.from??0:0,this.loud=n&&this.vocal?hi(n.top):1;let i=W(hr(this.seed,911)),l=Math.min(r,o)/720,a=(c,u)=>{let m=u?Fe(u):null,f=0,b=0;for(let y=0;y<8&&(f=r*(.03+.94*i()),b=o*(.03+.94*i()),!(!m||f<m.x0-20||f>m.x1+20||b<m.y0-20||b>m.y1+20));y+=1);let p=(7+i()*6)*l,d=Array.from({length:4+Math.floor(i()*5)},()=>{let y=i()*6.28,x=p*(1.5+i()*1.4);return[Math.cos(y)*x,Math.sin(y)*x*.85+p*.2,(1+i()*1.6)*l]});this.big.push({t:c,x:f,y:b,R:p,big:!0,sat:d,seed:i()*100})},h=n&&this.vocal?this.vocalFrom/n.fps:1/0;if(e.forEach((c,u)=>{for(let m of t[u]??[]){let f=c.chars[m[0]].t;f<h&&i()<.6&&a(f,c)}}),n&&this.vocal){let c=this.vocal;for(let u of n.onsets)(c[u]>.15||i()<.3)&&a(u/n.fps,ci(e,u/n.fps))}this.big.sort((c,u)=>c.t-u.t)}advance(e,t,r,o,n,i){let l=Math.floor(e/et);if((l<this.lastBucket||l-this.lastBucket>o/et)&&(this.small=[],this.lastBucket=l-Math.ceil(o/et)),r>0){let a=Math.min(n,i)/720,h=this.vocal,c=m=>(.15+7*m*m)*r*et,u=c(t);for(let m=this.lastBucket+1;m<=l;m+=1){let f=W(hr(this.seed+m,23249));f()>=(h&&(m<0||m>=this.vocalFrom)?c(m>=0&&m<h.length?h[m]:0)*this.loud:u)||this.small.push({t:(m+f())*et,x:n*(.03+.94*f()),y:i*(.03+.94*f()),R:(2+f()*3.5)*a,big:!1,sat:null,seed:f()*100})}}for(this.lastBucket=l;this.small.length&&this.small[0].t<e-o;)this.small.shift()}draw(e,t,r,o,n,i){let l=o*.3,a=.4+l+n*.5+o,h=0,c=this.big.length;for(;h<c;){let m=h+c>>1;this.big[m].t<r-a?h=m+1:c=m}e.setTransform(q,0,0,q,0,0);let u=(m,f)=>{let b=m.R*f,p=r-m.t,d=1-N(A((p-.4)/l)),y=1-N(A((p-.4-n*.5)/o));if(m.big&&d>.002){for(let x=0;x<7;x+=1){let M=m.seed+x*.9,g=b*.3,v=m.x+Math.cos(M)*g,w=m.y+Math.sin(M*1.3)*g;e.moveTo(v,w),e.lineTo(v+.1,w)}e.stroke(b*1.3,d)}if(y>.01){let x=Math.exp(-p/.05);if(t.put(m.x,m.y+b*.1,b*.9*(.6+.4*y),y,1+.5*x,1-.35*x),m.sat)for(let[M,g,v]of m.sat){let w=A(p/.08),S=M*f,F=g*f;t.put(m.x+S*w,m.y+F*w,v*(.55+.45*y),y*w)}}};if(i>0)for(let m=h;m<this.big.length&&this.big[m].t<=r;m+=1)this.big[m].R*i>=1&&u(this.big[m],i);for(let m of this.small)m.t<=r&&u(m,1);e.setTransform(1,0,0,1,0,0)}scheduled(){return{big:this.big,small:this.small}}static lifeOf(e,t){return .4+e*.3+t*.5+e}};var He=.25,ui=(s,e)=>{let t=W(e*6151+29>>>0),{x0:r,x1:o,y0:n,y1:i,S:l}=Fe(s);if(!Number.isFinite(r))return null;let a=(r+o)/2,h=(n+i)/2,c=(o-r)/2+l*.3,u=(i-n)/2+l*.3,m=[{x:a,y:h,rx:c*.95,ry:u*.95}],f=5+Math.floor(t()*2),b=Math.min(c,u);for(let p=0;p<f;p+=1){let d=(p+t()*.6)/f*Math.PI*2,y=b*(.45+t()*.25);m.push({x:a+Math.cos(d)*c*.6,y:h+Math.sin(d)*u*.6,rx:y,ry:y})}return{lobes:m,cx:a,cy:h,ry:u}},mi=(s,e)=>s.length===e.length&&s.every((t,r)=>t.b===e[r].b&&t.c0===e[r].c0&&t.g0===e[r].g0&&t.b0===e[r].b0&&t.u===e[r].u),Gt=class{canvas=document.createElement("canvas");ctx;active=!1;version=0;puffs=[];drawn=[];constructor(){let e=this.canvas.getContext("2d");if(!e)throw new Error("Nebbia: no 2D context for the breath mask");this.ctx=e}resize(e,t){this.canvas.width=Math.max(1,Math.round(e*He)),this.canvas.height=Math.max(1,Math.round(t*He)),this.drawn=[],this.version+=1}begin(){this.puffs=[]}drawLine(e,t,r,o,n,i,l){let{breathFade:a}=L;if(r<o)return;let h=1-N(A((r-Math.max(n,o+i))/a));if(h<=.002)return;e.breath===void 0&&(e.breath=ui(e,t));let c=e.breath;if(!c)return;let u=A((r-o)/i),m=Math.round(255*N(A(u*1.4))),f=l?Math.round(255*N(A(u*2.5))*(1-N(A((u-.8)/.2)))):0;this.puffs.push({b:c,c0:Math.round(255*h),g0:m,b0:f,u})}end(){let{puffs:e}=this;if(this.active=e.length>0,mi(e,this.drawn))return;let{ctx:t}=this;this.drawn.length&&(t.setTransform(1,0,0,1,0,0),t.globalCompositeOperation="source-over",t.fillStyle="#000",t.fillRect(0,0,this.canvas.width,this.canvas.height));for(let r of e)this.paint(r);this.drawn=e,this.version+=1}paint({b:e,c0:t,g0:r,b0:o,u:n}){let i=1-(1-n)**3,l=.7+.3*i,a=.08+.92*i,{ctx:h}=this;h.globalCompositeOperation="lighten";for(let c of e.lobes){let u=e.cx+(c.x-e.cx)*l,m=e.cy+(c.y-e.cy)*a;h.setTransform(He*c.rx*l,0,0,He*Math.max(c.ry*a,4),He*u,He*m);let f=h.createRadialGradient(0,0,0,0,0,1);f.addColorStop(0,`rgb(${t},${r},${o})`),f.addColorStop(.45,`rgb(${Math.round(t*.7)},${r},${o})`),f.addColorStop(.999,`rgb(0,${r},${o})`),f.addColorStop(1,"rgb(0,0,0)"),h.fillStyle=f,h.beginPath(),h.arc(0,0,1,0,Math.PI*2),h.fill()}h.setTransform(1,0,0,1,0,0)}};var Ut=class{cells=[];gw=1;gh=1;size=30;reset(e,t,r){this.size=r,this.gw=Math.ceil(e/r)+1,this.gh=Math.ceil(t/r)+1,this.cells=Array.from({length:this.gw*this.gh},()=>[])}gx(e){return Math.min(this.gw-1,Math.max(0,Math.floor(e/this.size)))}gy(e){return Math.min(this.gh-1,Math.max(0,Math.floor(e/this.size)))}place(e){if(!this.cells.length)return;let t=this.gx(e.x)+this.gy(e.y)*this.gw;t!==e.cell&&(this.unplace(e),this.cells[t].push(e),e.cell=t)}unplace(e){if(e.cell<0)return;let t=this.cells[e.cell],r=t.indexOf(e);r>=0&&(t[r]=t[t.length-1],t.pop()),e.cell=-1}alongSegments(e,t,r,o,n){for(let i=0;i<e.length;i+=5){let l=e[i+4]/2,a=l+t+r,h=this.gx(Math.min(e[i],e[i+2])-a),c=this.gx(Math.max(e[i],e[i+2])+a),u=this.gy(Math.min(e[i+1],e[i+3])-a),m=this.gy(Math.max(e[i+1],e[i+3])+a);for(let f=u;f<=m;f+=1)for(let b=h;b<=c;b+=1)for(let p of this.cells[b+f*this.gw])!p.dead&&Me(p.x,p.y,e,i)<l+t+o(p)&&n(p)}}at(e,t,r,o){if(!this.cells.length)return null;let n=this.gx(e),i=this.gy(t);for(let l=Math.max(0,i-1);l<=Math.min(this.gh-1,i+1);l+=1)for(let a=Math.max(0,n-1);a<=Math.min(this.gw-1,n+1);a+=1)for(let h of this.cells[a+l*this.gw])if(!h.dead&&Math.hypot(h.x-e,h.y-t)<o(h)+r)return h;return null}};var fi=3,bi=.5,Ot=class{list=[];clear(){this.list.length=0}track(e,t,r,o){if(!e){let i={pts:[t,r],w:o,end:null};return this.list.push(i),i}let n=e.pts;return e.w=Math.max(e.w*.98,o),Math.hypot(t-n[n.length-2],r-n[n.length-1])>fi&&n.push(t,r),e}draw(e,t,r,o){e.setTransform(q,0,0,q,0,0);for(let n=this.list.length-1;n>=0;n-=1){let i=this.list[n],l=i.end===null?1:1-N(A((t-i.end-r*.5)/(o*.6)));if(l<=.002){this.list.splice(n,1);continue}let a=i.pts;if(!(a.length<4)){e.moveTo(a[0],a[1]);for(let h=2;h<a.length;h+=2)e.lineTo(a[h],a[h+1]);e.stroke(i.w,l*bi)}}e.setTransform(1,0,0,1,0,0)}};var qt={freezeAfter:1.5,freezeDur:3,slide:3,minR:2.5,grow:.75,spinR:7.5,spin:.35,maxIce:200,off:!1},Eo=.3,_r=(s,e)=>1+Math.log(Math.max(1,s/(Math.max(.5,qt.minR)*e))),pi=1.5,ue=(s,e)=>s+Math.random()*(e-s),ko=.05,Wt=class{drops=[];trails=new Ot;woken=[];changed=!0;urgent=!0;fieldAt=-1/0;maxR=40;grid=new Ut;W=1;H=1;k=1;time=0;specks=0;frozen=0;slip=0;stick=1600;evapTau=150;evapEdge=2.6;maxSize=72;resize(e,t){e===this.W&&t===this.H||(this.W=e,this.H=t,this.k=t/1e3,this.grid.reset(e,t,70*this.k*.3),this.drops.length=0,this.trails.clear(),this.woken=[],this.urgent=!0,this.maxR=40*this.k)}spawn(e,t,r,o=1,n=.5){let i={x:e,y:t,vx:0,vy:0,mass:(r*o)**2,density:o,sx:n,sy:n,resist:0,shift:0,nextMotion:0,lastTx:e,lastTy:t,nextTrail:ue(20,30)*this.k,parent:null,dead:!1,pin:null,wipe:null,awake:!1,cell:-1,wokeMass:0,wokeX:0,wokeY:0,still:0,ice:0,iceV:1,iceDur:1,rot:Math.random()*Math.PI*2,speck:!1,slid:0,tilt:0};return this.drops.push(i),this.grid.place(i),this.wake(i),i}wake(e){!e.awake&&!e.dead&&(e.awake=!0,e.wokeMass=e.mass,e.wokeX=e.x,e.wokeY=e.y,this.woken.push(e))}grew(e){e.mass>e.wokeMass*1.05&&this.wake(e)}kill(e){e.dead=!0,this.urgent=!0}size(e){return[this.sizeX(e),(e.sy+1)*Math.sqrt(Math.max(0,e.mass))/e.density]}sizeX(e){return(e.sx+1)*Math.sqrt(Math.max(0,e.mass))/e.density}step(e){if(e<=0)return;this.time+=e;let t=.01**e;for(let n=0;n<this.drops.length;n+=1)this.drops[n].dead||this.move(this.drops[n],e,t);this.collide();let r=0,o=0;for(let n of this.drops)n.speck?r+=1:n.ice>0&&(o+=1);this.specks=r,this.frozen=o;for(let n=this.drops.length-1;n>=0;n-=1){let i=this.drops[n];i.dead&&(this.endWipe(i),this.grid.unplace(i),this.drops[n]=this.drops[this.drops.length-1],this.drops.pop())}}move(e,t,r){let o=this.k;if(e.mass=Math.min(e.mass,this.massCap(e)),e.mass-=(this.evapEdge*o*Math.sqrt(Math.max(0,e.mass))+e.mass/this.evapTau)*t*(1-.85*e.ice),e.mass<=0){e.dead=!0;return}if(e.sx*=r,e.sy*=r,e.pin){e.x=e.pin.x,e.y=e.pin.y,e.vx=e.vy=0,e.still=0;return}if(this.freeze(e,t))return;if(e.vy===0&&e.mass<this.stick*o*o){e.wipe&&this.endWipe(e);return}if(this.time>=e.nextMotion){e.nextMotion=this.time+ue(.1,.4);let i=(30+40*(1-this.slip))**2*o*o*4;e.resist=Math.random()*2400*o*i,e.shift=Math.random()*ue(0,.1),e.mass<this.stick*o*o&&(e.resist=Math.max(e.resist,2*2400*o*e.mass))}let n=(2400*o*e.mass-e.resist)/e.mass;if(e.vy=Math.max(0,e.vy+n*t),e.vx=e.vy*e.shift,e.x+=e.vx*t,e.y+=e.vy*t,e.sy=Math.max(e.sy,.3*2*Math.atan(e.vy*.005)/Math.PI),e.y>this.H+100){e.dead=!0;return}this.grid.place(e),e.vy>8*o?(e.wipe=this.trails.track(e.wipe,e.x,e.y,this.sizeX(e)*.3),this.wake(e),this.urgent=!0):this.endWipe(e),Math.hypot(e.x-e.lastTx,e.y-e.lastTy)>e.nextTrail&&this.split(e)}freeze(e,t){let r=qt,o=this.k;if(e.speck)return e.ice=1,!0;if(e.ice===0){if(r.off||e.vy>0||this.sizeX(e)/4<r.minR*o)return e.still=0,!1;e.still+=t;let a=_r(this.sizeX(e)/4,o);if(e.still<r.freezeAfter*a||this.frozen>=r.maxIce)return!1;this.frozen+=1,e.ice=.001,e.iceV=ue(.65,1.35),e.iceDur=Math.max(1,r.freezeDur*a)}if(e.ice<1&&(e.mass=Math.min(this.massCap(e),e.mass*Math.max(.25,r.grow)**(2*t/e.iceDur))),e.ice=Math.min(1,e.ice+t/e.iceDur),e.ice<Eo)return e.vx=e.vy=0,!0;let n=r.slide*o*e.iceV*Math.min(1,(e.ice-Eo)/.15);if(e.vy+=(n-e.vy)*Math.min(1,t*2),e.vx=Math.sin(this.time*.7+e.rot*5)*e.vy*.15,e.x+=e.vx*t,e.y+=e.vy*t,e.y>this.H+100)return e.dead=!0,!0;e.slid+=e.vy*t;let i=this.sizeX(e)/4/o-r.spinR,l=i>0?r.spin*Math.min(1,i/6):0;if(e.tilt+=(l*Math.sin(e.slid/(14*o)+e.rot*3)-e.tilt)*Math.min(1,t*3),this.grid.place(e),Math.abs(e.x-e.wokeX)+Math.abs(e.y-e.wokeY)>o?this.wake(e):this.grew(e),e.vy*ko>.25*o&&(this.urgent=!0),Math.hypot(e.x-e.lastTx,e.y-e.lastTy)>e.nextTrail&&e.mass>300*o*o&&this.specks<r.maxIce*pi){let a=this.spawn(e.x+ue(-1.5,1.5)*o,e.y-this.sizeX(e)/4,this.sizeX(e)*ue(.18,.3),1,0);a.speck=!0,a.ice=1,a.parent=e,e.mass-=a.mass,e.lastTx=e.x,e.lastTy=e.y,e.nextTrail=ue(10,18)*o,this.specks+=1}return!0}split(e){if(e.mass<1e3*this.k*this.k)return;let[t,r]=this.size(e),o=this.spawn(e.x+ue(-5,5)*this.k,e.y-r/4,t*ue(.3,.5),.2,0);o.sx=.1,o.sy=e.vy*.01*.6,o.parent=e,e.mass-=o.mass,e.lastTx=e.x,e.lastTy=e.y,e.nextTrail=ue(20,30)*this.k}endWipe(e){e.wipe&&e.wipe.end===null&&(e.wipe.end=this.time),e.wipe=null}collide(){let{cells:e,gw:t,gh:r,size:o}=this.grid,n=this.woken;this.woken=[];for(let i of n){if(i.awake=!1,i.dead)continue;let l=Math.floor(i.x/o),a=Math.floor(i.y/o),h=this.mergeDistance(i);for(let c=a-1;c<=a+1;c+=1)for(let u=l-1;u<=l+1;u+=1)if(!(u<0||c<0||u>=t||c>=r)){for(let m of e[u+c*t]){if(m===i||m.dead||m.parent===i||i.parent===m||i.parent&&i.parent===m.parent||Math.hypot(i.x-m.x,i.y-m.y)>=h+this.mergeDistance(m))continue;let[f,b]=i.mass>=m.mass?[i,m]:[m,i],p=f.mass+b.mass;if(f.vx=(f.vx*f.mass+b.vx*b.mass)/p,f.vy=(f.vy*f.mass+b.vy*b.mass)/p,f.density=(f.density*f.mass+b.density*b.mass)/p,f.mass=Math.min(p,this.massCap(f)),f.ice=f.ice>0?(f.ice*(p-b.mass)+b.ice*b.mass)/p:0,f.ice<.001&&(f.ice=0),f.speck=f.speck&&b.speck,b.dead=!0,this.urgent=!0,this.wake(f),b===i)break}if(i.dead)break}}}absorb(e,t){this.grid.alongSegments(e,t,this.maxR,r=>this.sizeX(r)/4,r=>this.kill(r))}near(e,t,r){return this.grid.at(e,t,r,o=>this.sizeX(o)/4)}massCap(e){return(this.maxSize*this.k*e.density)**2}mergeDistance(e){return this.sizeX(e)*(1+e.sx)*.16}drawFog(e,t,r){this.trails.draw(e,this.time,t,r)}instances(e){if(this.changed=this.urgent||this.time-this.fieldAt>=ko,!this.changed)return e;this.urgent=!1,this.fieldAt=this.time,e.length=0;let t=0;for(let r of this.drops){let o=Math.sqrt(Math.max(0,r.mass))/r.density,n=(r.sx+1)*o,i=(r.sy+1)*o;n<2||r.dead||(e.push(r.x,r.y,n*2,i*2,n/50,1),t=Math.max(t,n/4))}return this.maxR=t+2*this.k,e}};var Ir=6,di=s=>{let e=Math.sin(s*12.9898+78.233)*43758.5453;return e-Math.floor(e)},yi=(s,e,t,r,o,n,i)=>{s.push(e,t+r*.42,r*1.05,o,n,i)},Ht=(s,e,t,r,o,n,i,l=1,a=1)=>{let h=s.ice,c=qt;if(!h||c.off||n<0||r<c.minR*h.k){s.motion.put(e,t,r,o,l,a);return}let u=di(i),m=h.k,f=_r(r,m),b=n-c.freezeAfter*f*(.7+.6*u);if(b<=0){s.motion.put(e,t,r,o,l,a);return}let p=Math.max(1,c.freezeDur*f),d=Math.min(1,b/p),y=r*Math.max(.25,c.grow)**d,x=Math.min(2*m,.5*m*Math.max(0,y/(c.minR*m)-1))*d*d*(3-2*d);s.motion.put(e,t+x,y,o,l,a),yi(h.out,e,t+x,y,d,u*Math.PI*2,o)};var Nr=(s,e,t,r,o,n,i,l)=>{if(!(r-t<2))for(let a=t;a<r;a+=4){let h=Math.min(r,a+5),c=(a-t)/Math.max(1,r-t),u=o*(.72+.28*c)*(.85+.3*(.5+.5*Math.sin(a*.19+i*3)));s.moveTo(e+l(a),a),s.lineTo(e+l(h),h),s.stroke(u,n)}},xi=(s,e,t)=>{let{pts:r,cum:o}=e;s.moveTo(r[0][0],r[0][1]);for(let n=1;n<r.length;n+=1){if(o[n]>=t){let i=(t-o[n-1])/Math.max(1e-6,o[n]-o[n-1]);s.lineTo(r[n-1][0]+(r[n][0]-r[n-1][0])*i,r[n-1][1]+(r[n][1]-r[n-1][1])*i);return}s.lineTo(r[n][0],r[n][1])}},Te=(s,e,t)=>{let r=Math.cos(s.rot),o=Math.sin(s.rot),n=(e-.5)*s.s,i=(t-.5)*s.s;return[s.x+r*n-o*i,s.y+o*n+r*i]},vi=24,gi=(s,e,t,r,o)=>{let[n,i]=xe(t,r),[l,a]=xe(t,Math.max(0,r-vi/e.s)),[h,c]=Te(e,n,i),[u,m]=Te(e,l,a);s.push(u,m,h,c,o*e.s)},wi=(s,e,t,r,o)=>{let{pts:n,cum:i}=t,[l,a]=Te(e,n[0][0],n[0][1]);for(let h=1;h<n.length&&i[h-1]<r;h+=1){let[c,u]=i[h]>r?xe(t,r):n[h],[m,f]=Te(e,c,u);s.push(l,a,m,f,o*e.s),l=m,a=f}},Ai=(s,e,t,r,o,n,i,l,a,h)=>{let c=0,u=-1e9;for(let v of t.pts){let[w,S]=Te(e,v[0],v[1]);S>u&&(c=w,u=S)}u+=n*e.s*.35;let m=A(o/r.dur),f=m-Math.sin(m*6*Math.PI)/(6*Math.PI),b=r.len*f,p=r.r*h*(1-.35*m),d=v=>Math.sin(v*.07+r.seed)*1.6+Math.sin(v*.023+r.seed*2)*2.5+Je(v,s.busSpeed);if(b>1&&i>.002&&Nr(s.ctx,c,u,u+b,p*1.5,i*.95,r.seed,v=>d(v-u)),l<=.002)return;let y=1-Math.cos(m*6*Math.PI);for(let v=14+r.seed%7*2;v<b-p*2;v+=18+(v*7+r.seed*13)%11){let w=c+d(v),S=a?l*a(w,u+v):l;S>.002&&s.motion.put(w,u+v,p*(.3+.2*((v+r.seed)*.37%1)),S)}let x=c+d(b),M=u+b+p*.3,g=a?l*a(x,M):l;if(g>.002&&Ht(s,x,M,p,g,m<1?-1:o-r.dur,r.seed+.5,1,1+.35*y*(m<1?1:0)),s.sweeps&&m<1&&b>1&&l>.3){let v=Math.max(0,b-p*3);s.sweeps.push(c+d(v),u+v,c+d(b),u+b+p*.3,p*2.4)}},Dr=(s,e,t,r,o=r,n=null)=>{let i=e.glyph,l=e.appearDur>0;if(!i||t<(l?e.t:e.wt))return;let{ctx:a,motion:h}=s,c=r,u=o;if(l){let E=N(A((t-e.t)/e.appearDur));c*=E,u*=E}let m=e.wd,f=Math.min(.06/s.writeSpeed,m*.08),b=m-f*(i.strokes.length-1),p=t-(l?e.t:e.wt),d=q,y=Math.cos(e.rot),x=Math.sin(e.rot);a.setTransform(y*e.s*d,x*e.s*d,-x*e.s*d,y*e.s*d,(e.x-e.s/2*(y-x))*d,(e.y-e.s/2*(x+y))*d);let M=A(Math.sqrt(9/i.strokes.length),.55,1),g=.6/(q*e.s),v=s.strokeWidth*M,w=i.penRel!==void 0?i.penRel:null,S=Math.max(w!==null?v*w:v,g),F=w!==null?A(Math.sqrt(w),.6,1):1,k=[];i.strokes.forEach((E,T)=>{let D=l?0:b*E.len/i.total;if(p<=0)return;let P=D>0?A(p/D):1,U=(P*.4+N(P)*.6)*E.len;if(c>.002&&(xi(a,E,U),E.pw?a.strokeProfile(E.pw,v,g,c):a.stroke(S,c)),s.sweeps&&!l&&P>0&&P<1&&gi(s.sweeps,e,E,U,S),s.wet&&!l&&U>0&&u>.3&&wi(s.wet,e,E,U,S),!l){for(let _ of e.beads[T]){if(_.s>U)break;let K=_.r*F,te=(E.pw?Math.max(v*ro(E.cum,E.pw,_.s),g)/2:S/2)+(K*.7+_.j*1.5*F)/e.s,[Q,re]=Te(e,_.x+_.nx*te,_.y+_.ny*te),j=n&&u>.002?u*n(Q,re):u;j<=.002||Ht(s,Q,re,K*(.55+.45*j),j,P>=1?p-D:-1,_.x*131.7+_.y*71.3+T,1+_.j*.25,1+(1-_.j)*.3)}if(L.endBead>0&&U>0&&e.s>=L.endBeadMin){let _=e.ends[T],[K,ee]=xe(E,U),[te,Q]=xe(E,Math.max(0,U-2/e.s)),re=K-te,j=ee-Q,I=Math.hypot(re,j)||1;re/=I,j/=I;let G=e.s*(.031+.018*_.h)*L.endBead*F*(.5+.5*N(P)),[O,R]=Te(e,K+re*G*.35/e.s,ee+(j*G*.35+G*.15)/e.s),C=n&&u>.002?u*n(O,R):u;C>.002&&Ht(s,O,R,G*(.6+.4*C),C,P>=1?p-D:-1,e.x*3.1+e.y*5.7+T*11,1,1.12+_.j*.12)}let V=e.drips[T];V&&P>=1&&p-D>V.delay&&k.push([E,V,p-D-V.delay])}p-=D+(l?0:f)}),a.setTransform(q,0,0,q,0,0);for(let[E,T,D]of k)Ai(s,e,E,T,D,S,c,u,n,F);a.setTransform(1,0,0,1,0,0)};var Fo=(s,e)=>{let t=W(e*4241+77>>>0),{x0:r,x1:o,y0:n,y1:i,S:l}=Fe(s);if(!Number.isFinite(r))return null;let a=Math.max(14,l*.28),h=2,c=a*.8,u=c+a,m=(n+i)/2,f=l*.3,b=[{w:a*(.92+t()*.08),lenK:.88+t()*.04},{w:a*(.97+t()*.08),lenK:1}],p=t()<.5?1:-1,d=t()*Math.PI*2,y=.45+t()*.15,x=i-n+f*2,M=Math.sin(y)*x*.5,g=r-f-M,v=o+f+M,w=Math.max(6,Math.ceil((v-g)/(u*.5))),S=[];for(let k=0;k<w;k+=1){let E=g+(v-g)*(k+.5)/w,T=k%2===0?1:-1,D=Math.floor(k/2),P=y*Math.sin(d+D*.5)+(t()-.5)*.06,U=Math.cos(P),V=Math.sin(P),_=x*(.95+t()*.1),K=p*l*(.08+t()*.03),ee=k/w*.96,te=Math.min(1,(k+1)/w*.96+.04);for(let Q=0;Q<h;Q+=1){let re=(Q-(h-1)/2)*c,{w:j,lenK:I}=b[Q],G=[];for(let Z=0;Z<=12;Z+=1){let ot=Z/12,st=2*ot-1,pe=T*(ot-.5)*_*I,ae=re+K*(1-st*st);G.push([E+V*pe+U*ae,m+U*pe-V*ae])}let O=j*.7,R=G.map(Z=>Z[0]),C=G.map(Z=>Z[1]);S.push({pts:G,w:j,a:ee,b:te,box:[Math.min(...R)-O,Math.min(...C)-O,Math.max(...R)+O,Math.max(...C)+O]})}}let F=[];for(let k of S.slice(-h)){let[E,T]=k.pts[k.pts.length-1];F.push({x:E,y:T,r:k.w*.22+1.5*t()}),t()<.6&&F.push({x:E-(k.pts[1][0]-k.pts[0][0])*.6+(t()-.5)*k.w*.6,y:T-(k.pts[1][1]-k.pts[0][1])*.6,r:1.5+t()*2.5})}return{streaks:S,beads:F,dur:Math.min(.08*w,1.6)}},Pr=(s,e)=>A((e-s.a)/(s.b-s.a)),To=(s,e,t,r)=>s.streaks.some(o=>{let n=Pr(o,e);if(n<=0)return!1;let i=o.box;if(t<i[0]||t>i[2]||r<i[1]||r>i[3])return!1;let l=o.pts,a=n*(l.length-1),h=o.w*.7,c=h*h;for(let u=0;u<a;u+=1){let[m,f]=l[u],b=l[u+1],p=Math.min(1,a-u),d=(b[0]-m)*p,y=(b[1]-f)*p,x=A(((t-m)*d+(r-f)*y)/(d*d+y*y||1)),M=t-m-d*x,g=r-f-y*x;if(M*M+g*g<c)return!0}return!1});var Mi=8,Si=2.5,Ei=.05,zt=class{ctx=new gt;breath=new Gt;H=1;sweeps=null;wet=null;ice=null;wetAt=-1/0;resize(e,t){this.H=t,this.breath.resize(e,t)}draw(e,t,r,o,n,i,l){let{ctx:a}=this;a.clear(),this.breath.begin(),this.sweeps&&(this.sweeps.length=0),this.ice&&(this.ice.length=0);let h=!!this.wet&&r-this.wetAt>=Ei;h&&(this.wet.length=0,this.wetAt=r);let c={ctx:a,motion:n,strokeWidth:o.strokeWidth,writeSpeed:o.writeSpeed,busSpeed:o.busSpeed,sweeps:this.sweeps,wet:h?this.wet:null,ice:this.ice?{out:this.ice,k:this.H/1e3,H:this.H}:null};e.forEach((u,m)=>{u.breathAt<1/0&&this.breath.drawLine(u,m,t,u.breathAt,u.breathUntil,u.breathDur,!0),u.appearBreathAt<1/0&&this.breath.drawLine(u,m,t,u.appearBreathAt,u.appearBreathUntil,L.breathSpread,!1),t>=u.t-.5&&this.drawLine(c,u,m,t,o)}),this.breath.end(),i.draw(a,n,t,o.refog,L.beadHold,l),this.drawTrails(n,r,o)}drawLine(e,t,r,o,n){let{refog:i}=n,l=L.beadHold,{fogAt:a}=t,h=Br(t,o),c=So(t,o);if(t.mode==="fog"||t.breathAt<1/0){let v=(1-N(A((o-a)/i)))*c,w=(1-N(A((o-a-l)/(i*3))))*h;if(w>.002||v>.002)for(let S of t.chars)Dr(e,S,o,v,w);return}t.wipe===void 0&&(t.wipe=Fo(t,r));let u=t.wipe;if(!u)return;let m=t.yieldAt-u.dur-.9,f=a>m&&m>=t.end?m:a,b=A((o-f)/u.dur),p=1-N(A((o-f-u.dur-.5)/i)),d=p*c,y=p*h,x=(1-N(A((o-f-u.dur-.5-l)/(i*3))))*h;if(x<=.002&&d<=.002)return;let M=b<=0?null:(v,w)=>To(u,b,v,w)?0:1;for(let v of t.chars)Dr(e,v,o,b<=0?c:d,b<=0?h:x,M);if(b<=0)return;let{ctx:g}=e;if(g.setTransform(q,0,0,q,0,0),y>.002)for(let v of u.streaks){let w=Pr(v,b);if(w<=0)continue;let S=v.pts,F=S.length-1,k=w*F,E=Math.floor(k);g.moveTo(S[0][0],S[0][1]);for(let T=1;T<=Math.min(E,F);T+=1)g.lineTo(S[T][0],S[T][1]);if(E<F){let T=S[E],D=S[E+1],P=k-E;g.lineTo(T[0]+(D[0]-T[0])*P,T[1]+(D[1]-T[1])*P)}if(g.stroke(v.w,y),e.sweeps&&w<1){let[T,D]=S[Math.max(0,E-1)],P=S[Math.min(F,E+1)];e.sweeps.push(T,D,P[0],P[1],v.w)}}if(g.setTransform(1,0,0,1,0,0),b>=1&&x>.002)for(let v of u.beads)e.motion.put(v.x,v.y,v.r*(.55+.45*x),x)}drawTrails(e,t,r){let{ctx:o}=this,n=e.smears;o.setTransform(q,0,0,q,0,0);for(let l=n.length-1;l>=0;l-=1){let a=n[l],h=a.end===null?1:1-N(A((t-a.end-Mi)/(r.refog*Si)));if(h<=.002){a.gone=!0,n.splice(l,1);continue}o.moveTo(a.x+a.ax,a.y+a.ay),o.lineTo(a.x+a.bx,a.y+a.by),o.stroke(a.w*.14,h*.9)}let i=e.trails;for(let l=i.length-1;l>=0;l-=1){let a=i[l],h=a.end===null?1:1-N(A((t-a.end-r.hold)/r.refog));if(h<=.002){i.splice(l,1);continue}if(a.y1-a.y0<2||a.y0>this.H)continue;o.setTransform(q,0,0,q,0,0);let c=u=>Math.sin(u*.07+a.seed)*1.4+Math.sin(u*.021+a.seed*2)*2.2+Je(u-a.y0,r.busSpeed);Nr(o,a.x,a.y0,a.y1,a.w*.18,h*.95,a.seed,c);for(let u=a.y0+10+a.seed%9;u<a.y1-a.w*.25;u+=16+(u*7+a.seed*13)%13)e.put(a.x+c(u),u,a.w*(.03+.03*((u+a.seed)*.37%1)),h)}o.setTransform(1,0,0,1,0,0)}};var Cr=(s,e)=>{let t=s?rn(s):null;return t?[t.r/255,t.g/255,t.b/255]:e},ze=([s,e,t])=>{let r=Math.max(s,e,t),o=Math.min(s,e,t),n=(r+o)/2,i=r-o;if(i===0)return[0,0,n];let l=i/(1-Math.abs(2*n-1));return[(r===s?((e-t)/i+6)%6:r===e?(t-s)/i+2:(s-e)/i+4)/6,l,n]},Vt=([s,e,t])=>{let r=i=>(i+s*12)%12,o=e*Math.min(t,1-t),n=i=>t-o*Math.max(-1,Math.min(r(i)-3,9-r(i),1));return[n(0),n(8),n(4)]},Gr=s=>{let[e,t,r]=ze(s);return Vt([e,Math.max(.55,t),Math.min(.78,Math.max(.6,r))])},Lo=(s,e)=>{let[t,r]=ze(s);return Vt([t,Math.min(.55,r),e])},Kt=(s,e)=>e?s==="snowNight"?"snow":s==="night"?"rain":"none":"none",Ro=[[.3,.33,.37],[.54,.56,.59]],Bo=(s,e="none")=>{let t=Cr(s.accentColor,[1,.81,.54]),r=Cr(s.backgroundColor,[.04,.06,.09]),o=[s.secondaryColor,s.primaryColor,...(s.wordColors??[]).map(c=>c.color)].map(c=>Cr(c,[0,0,0])).filter(c=>ze(c)[1]>.3&&ze(c)[2]>.25&&ze(c)[2]<.9),[n,i,l]=ze(t),a=o[0]??Vt([(n+.55)%1,i,l]),h=o[1]??Vt([(n+.9)%1,i,l]);return{sky0:e==="rain"?Ro[0]:Lo(r,e==="snow"?.62:.05),sky1:e==="rain"?Ro[1]:Lo(r.map((c,u)=>c*.7+t[u]*.3),e==="snow"?.8:.14),la:Gr(t),lb:Gr(a),lc:Gr(h)}};var Le=s=>s.appearDur>0?s.t:s.wt,ki=s=>Le(s)+(s.appearDur>0?s.appearDur:s.wd),_o=new WeakMap,Fi=s=>{let e=_o.get(s);if(e===void 0){e=s.end;for(let t of s.chars)t.glyph&&(e=Math.max(e,ki(t)));_o.set(s,e)}return e},Ti=(s,e)=>{for(let t=s.length-1;t>=0;t-=1){let r=s[t];if(e<r.t-.05||e>Fi(r)+.8)continue;let o=-1;if(r.chars.forEach((i,l)=>{i.glyph&&Le(i)<=e&&(o<0||Le(i)>=Le(r.chars[o]))&&(o=l)}),o<0)continue;let n=null;for(let i=o+1;i<r.chars.length&&!n;i+=1)r.chars[i].glyph&&(n=r.chars[i]);return{c:r.chars[o],next:n}}return null},Xt=class{x=0;y=0;r=0;i=0;vx=0;vy=0;vr=0;t=0;init=!1;update(e,t,r){this.t+=r,Math.abs(t-this.t)>.25||r===0?this.t=t:this.t+=(t-this.t)*(1-Math.exp(-r/.3));let o=Ti(e,this.t);if(o){let{c:n,next:i}=o,l=i?N(A((this.t-Le(n))/Math.max(.05,Le(i)-Le(n)))):0,a=i?n.x+(i.x-n.x)*l:n.x,h=i?n.y+(i.y-n.y)*l:n.y,c=i?n.s+(i.s-n.s)*l:n.s;(!this.init||r===0)&&(this.x=a,this.y=h,this.r=c,this.vx=this.vy=this.vr=0,this.init=!0);let u=1/.1,m=Math.ceil(r/.008);for(let f=0;f<m;f+=1){let b=r/m;this.vx+=(u*u*(a-this.x)-2*u*this.vx)*b,this.x+=this.vx*b,this.vy+=(u*u*(h-this.y)-2*u*this.vy)*b,this.y+=this.vy*b,this.vr+=(u*u*(c-this.r)-2*u*this.vr)*b,this.r+=this.vr*b}}r===0?this.i=o?1:0:this.i+=((o?1:0)-this.i)*(1-Math.exp(-r/(o?.15:.5)))}reset(){this.init=!1,this.i=0}};var Io=(s,e,t,r,o,n,i)=>{for(let l of n){let a=s[l];a.chars=a.chars.map((h,c)=>{let u={...h,glyph:null,base:null,beads:[],drips:[],ends:[],appearDur:0,wt:h.t,wd:0};return Lr(u,t.get(h.ch),l,c,r.warp),u}),a.wipe=void 0,a.breath=void 0}n.length&&Rr(s,e,r,o,i)};var Do=1.5,Li=5,Ri=16,Bi=.5,No=(s,e)=>e<s.t-Do,jt=class{constructor(e){this.host=e;this.unsubscribe=mn(this.handleArrival)}host;key=null;release=null;unsubscribe;disposed=!1;timer=null;lastT=-1/0;chars="";beforeBuild(e){if(this.disposed)return;let t=this.host.glyphs.fontStrokesKey,r=t?e.map(i=>i.chars.map(l=>l.ch).join("")).join(""):"";if(t!==this.key||r!==this.chars){t!==this.key&&this.cancel();let i=this.release;this.release=t?un({fontKey:t,chars:r}):null,i?.(),this.key=t,this.chars=r}if(!t)return;let{glyphs:o}=this.host,n=this.host.time();for(let i of e)if(!(n<i.t-Do||n>=i.next))for(let l of i.chars)o.buildModel(l.ch)}afterBuild(){this.schedule(0)}tick(e){e<this.lastT-Bi&&this.schedule(0),this.lastT=e}dispose(){this.disposed=!0,this.cancel(),this.unsubscribe(),this.release?.(),this.release=null}cancel(){this.timer!==null&&clearTimeout(this.timer),this.timer=null}schedule(e){this.disposed||!this.key||this.timer!==null||(this.timer=setTimeout(this.pump,e))}handleArrival=e=>{e===this.key&&this.schedule(0)};pump=()=>{this.timer=null;let{glyphs:e}=this.host;if(this.disposed||!this.key||e.fontStrokesKey!==this.key)return;let t=this.host.laid(),r=this.host.source(),o=this.host.time(),n=performance.now(),i=[],l=!1;for(let a=0;a<t.length&&!l;a+=1){let h=t[a];if(!(!No(h,o)||h.chars.length!==r[a]?.chars.length)){for(let c of h.chars)if(e.modelPending(c.ch)){if(performance.now()-n>Li){l=!0;break}e.buildModel(c.ch)}!l&&h.chars.some(c=>je(c.ch)&&e.get(c.ch)!==c.base)&&i.push(a)}}i.length&&(Io(t,r,e,this.host.tuning(),this.host.seed(),i,a=>!No(t[a],o)),this.host.changed()),l&&this.schedule(Ri)}};var _i=.35,Ii=.3,Ni=.5,Ve=class{list=null;key=null;next=0;lastT=-1/0;lastBump=-1/0;step(e,t,r){if(e!==this.list||t!==this.key)return this.list=e,this.key=t,this.seek(r),0;if(r<this.lastT||r-this.lastT>Ni)return this.seek(r),0;let o=0,{times:n,strengths:i,kinds:l}=e;for(;this.next<n.length&&n[this.next]<=r;this.next+=1){let a=n[this.next];l[this.next]!==sn||i[this.next]<_i||a-this.lastBump<Ii||(this.lastBump=a,o=Math.max(o,.3+.7*i[this.next]))}return this.lastT=r,o}reset(){this.list=null,this.key=null}seek(e){let t=this.list?.times,r=0,o=t?.length??0;for(;r<o;){let n=r+o>>1;t[n]<=e?r=n+1:o=n}this.next=r,this.lastT=e,this.lastBump=-1/0}};var Ur=Ie.nebbiaDrizzleRide,Di=ie(Ur,"rain"),Pi=ie(Ur,"bump"),Yt=class{drumBumps=new Ve;env=null;rain=1;step(e,t,r,o,n,i=!0){let l=_e(Ur),a=l?Be().key:null,h=l&&i?ht(a):null;if(e.beginFrame(t,o,i&&!h),h&&!o){let c=this.drumBumps.step(h,a,r),u=se(Pi);c>0&&u>0&&n>0&&e.trigger(t,c*u)}else h||this.drumBumps.reset();this.rain=l?se(Di):1,this.env=l?ct(a):null}};var Or=Ie.nebbiaSnowRide,Ci=ie(Or,"snow"),Gi=ie(Or,"bump"),$t=class{drumBumps=new Ve;env=null;snow=1;step(e,t,r,o,n){let i=_e(Or),l=i?Be().key:null,a=i?ht(l):null;if(e.beginFrame(t,o,!a),a&&!o){let h=this.drumBumps.step(a,l,r),c=se(Gi);h>0&&c>0&&n>0&&e.trigger(t,h*c)}else a||this.drumBumps.reset();this.snow=i?se(Ci):1,this.env=i?ct(l):null}strengthAt(e){let t=this.env;if(!t)return this.snow;let r=Math.round(e*t.fps);return r<0||r>=t.db.length?this.snow:this.snow*(.7+.6*ut(t)[r])}};var Ui={buildings:1,lights:2,cars:4,road:8},Oi={slant:48,straight:16,off:0},Wi=(s,e)=>{let t=Math.min(1,Math.max(0,s));return e?.67+.33*t:.33*t},Po=(s,[e,t],r,o,n,i,l=null,a=!1)=>{let h=o/n,c=l?-.04:.595;return{time:i,mist:s.mist,edge:L.edge,refract:L.refract,bus:s.busSpeed,glint:L.glint,neon:s.neon,glassShift:[-e*.35/o,-t*.35/n],sceneShift:[-e/o,-t/n],spotSrc:[s.spotX*h,c],spotSrc2:[(1-s.spotX)*h,c],spotTgt:[r.x/o*h,r.y/n],spotR:Math.max(.02,r.r/n*.75)*(l?.spotScale??1),spotI:s.scenery.includes("spot")?r.i*s.spot:0,scenery:s.scenery.reduce((u,m)=>u|(Ui[m]??0),(s.behind==="snowNight"||s.glass==="snow")&&!l?0:Oi[s.rain]),snowNight:!l&&s.behind==="snowNight"?1:0,day:!l&&Kt(s.behind,a)!=="none"?1:0,snowLight:Wi(s.snowGroundLight,a),dewGlint:s.dewGlint,aqua:l}};var qi=1e3,Hi=3600,Jt=class{time=0;last=0;tick(e,t){let r=t?0:A(e-this.last,0,.1);return this.time=(this.time+r)%Hi,this.last=e,r}songChanged(){this.time>qi&&(this.time=0)}};var zi=81,Co=1.5,Vi=10,tt=6,Wr=4,Ki=12.5,Xi=25,Go=.05,ve=24,Uo=2,ji=4,Qt=class{list=[];inst=new Float32Array(0);rng=W(9191);W=0;H=0;time=0;sinceUpdate=0;lastSize=-1;lastCount=-1;dirty=!0;changed=!0;cells=[];cellOf=new Int32Array(0);gw=1;wetAt=-1/0;build(e,t){this.W=e,this.H=t,this.time=0,this.wetAt=-1/0;let r=Math.round(e*t/zi*Co);this.list=Array.from({length:r},()=>this.spawn(this.rng()*Vi)),this.inst=new Float32Array(r*6),this.gw=Math.ceil(e/ve)+1,this.cells=Array.from({length:this.gw*(Math.ceil(t/ve)+1)},()=>[]),this.cellOf=new Int32Array(r),this.list.forEach((o,n)=>{this.cellOf[n]=this.cellAt(o.x,o.y),this.cells[this.cellOf[n]].push(n)}),this.dirty=!0}cellAt(e,t){let r=this.cells.length/this.gw;return Math.min(this.gw-1,Math.max(0,Math.floor(e/ve)))+Math.min(r-1,Math.max(0,Math.floor(t/ve)))*this.gw}touchInk(e,t,r){e.length&&this.wipe(e,0,r),!(!t.length||this.time-this.wetAt<Go)&&(this.wetAt=this.time,this.wipe(t,2,r))}wipe(e,t,r=1){let{gw:o,cells:n,list:i,time:l}=this,a=n.length/o;for(let h=0;h<e.length;h+=5){let c=e[h+4]/2+t+5*r,u=Math.max(0,Math.floor((Math.min(e[h],e[h+2])-c)/ve)),m=Math.min(o-1,Math.floor((Math.max(e[h],e[h+2])+c)/ve)),f=Math.max(0,Math.floor((Math.min(e[h+1],e[h+3])-c)/ve)),b=Math.min(a-1,Math.floor((Math.max(e[h+1],e[h+3])+c)/ve));for(let p=f;p<=b;p+=1)for(let d=u;d<=m;d+=1)for(let y of n[d+p*o]){let x=i[y];y>=this.lastCount||x.born>l+Uo*.5||Me(x.x,x.y,e,h)>=e[h+4]/2+t+x.r*r||(x.born<=l&&(x.full=!1),x.born=l+Uo+this.rng()*ji)}}}spawn(e){let{rng:t}=this,r=this.H*(1-t()**1.4),o=r/Math.max(1,this.H),n=t()<.06+.08*o?3+t()*(.55+.7*o):1.2+t()**1.5*(1.35+.4*o);return{x:t()*this.W,y:r,r:n,sy:1+t()*.2,born:e,life:Ki+t()*Xi,full:!1}}instances(e,t=1,r=1){let o=this.inst;this.time+=Math.min(e,.1),this.sinceUpdate+=Math.min(e,.1);let n=this.time,i=Math.min(this.list.length,Math.round(this.list.length*t/Co)),l=r!==this.lastSize,a=this.dirty||l||i!==this.lastCount;if(!a&&this.sinceUpdate<Go)return this.changed=!1,o.subarray(0,i*6);if(this.sinceUpdate=0,l)for(let h of this.list)h.full=!1;for(let h=0;h<i;h+=1){let c=this.list[h];if(n-c.born>tt+c.life+Wr){c=this.list[h]=this.spawn(n+this.rng()*3);let x=this.cellAt(c.x,c.y),M=this.cells[this.cellOf[h]];M.splice(M.indexOf(h),1),this.cells[x].push(h),this.cellOf[h]=x}let u=n-c.born,m=u>=tt&&u<=tt+c.life;if(m&&c.full)continue;let f=Math.min(1,Math.max(0,u/tt)),b=Math.min(1,Math.max(0,(tt+c.life+Wr-u)/Wr)),p=c.r*r*Math.sqrt(f)*Math.sqrt(b),d=p<.5?0:p*8,y=h*6;o[y]=c.x,o[y+1]=c.y,o[y+2]=d,o[y+3]=d*c.sy,o[y+4]=d/100,o[y+5]=1,c.full=m,a=!0}return this.lastSize=r,this.lastCount=i,this.dirty=!1,this.changed=a,o.subarray(0,i*6)}};var qr=5,Oo=(s,e,t)=>{let r=s.x,o=s.y,n=s.r,i=1,l=1,a=.92,h=1,c=Math.min(1,s.age/s.app);if(c<1){let u=(1-c)**1.2,m=Math.sin(Math.PI*c)*s.curl,f=s.fa*u;r+=s.ox*u-s.oy*m+Math.sin(s.age*s.ff+s.fp)*f,o+=s.oy*u+s.ox*m+Math.cos(s.age*s.ff*.7+s.fp)*f;let b=1/(1+(qr-1)*(1-c));n*=b,h=(b-1/qr)/(1-1/qr),a*=Math.min(1,c/.15)*(.35+.65*h)}else{let u=Math.exp(-(s.age-s.app)*14);i=1+.07*u,l=1-.08*u,o-=s.r*.1*s.melt}e[t]=r,e[t+1]=o,e[t+2]=n,e[t+3]=s.rot,e[t+4]=Math.min(s.melt*15,16-1.001),e[t+5]=s.kind.row,e[t+6]=a,e[t+7]=h,e[t+8]=i,e[t+9]=l},Wo=(s,e,t=0)=>{let r=t+s.length;e.length<r*H&&(e=new Float32Array(Math.ceil(r*1.5)*H));for(let o=0;o<s.length;o+=1)Oo(s[o],e,(t+o)*H);return e},qo=(s,e,t,r)=>{let o=Math.min(e,s.length);if(t.length<(r+o)*H){let n=new Float32Array(Math.ceil((r+o)*1.5)*H);n.set(t.subarray(0,r*H)),t=n}for(let n=0;n<o;n+=1)Oo(s[n],t,(r+n)*H);return[t,o]},Ho=(s,e,t,r,o)=>{let n=0;for(let l of s)l.ice>0&&!l.dead&&(n+=1);if(r.length<(o+n)*H){let l=new Float32Array(Math.ceil((o+n)*1.5)*H);l.set(r.subarray(0,o*H)),r=l}let i=o*H;for(let l of s){if(!(l.ice>0)||l.dead)continue;let a=t[Math.floor(l.rot*10)%t.length],h=e(l);r[i]=l.x,r[i+1]=l.y+h*(.42+.2*l.sy),r[i+2]=h*1.05,r[i+3]=l.rot+l.tilt,r[i+4]=Math.min((1-l.ice)*15,16-1.001),r[i+5]=a.row,r[i+6]=.9*Math.min(1,l.ice*5),r[i+7]=1,r[i+8]=1+l.sx*.5,r[i+9]=1+l.sy*.5,i+=H}return[r,n]},zo=(s,e,t,r)=>{let o=s.length/Ir;if(t.length<(r+o)*H){let n=new Float32Array(Math.ceil((r+o)*1.5)*H);n.set(t.subarray(0,r*H)),t=n}for(let n=0;n<o;n+=1){let i=n*Ir,l=(r+n)*H,a=s[i+3];t[l]=s[i],t[l+1]=s[i+1],t[l+2]=s[i+2],t[l+3]=s[i+4],t[l+4]=Math.min((1-a)*15,16-1.001),t[l+5]=e[Math.floor(Math.abs(s[i+4])*10)%e.length].row,t[l+6]=.9*Math.min(1,a*5)*s[i+5],t[l+7]=1,t[l+8]=1,t[l+9]=1}return[t,o]};var Zt=[{n:240,r:[.9,1.7],vy:[45,75],alpha:.3,p:.2,sway:[1,3]},{n:70,r:[2,3.2],vy:[95,140],alpha:.5,p:.55,sway:[2,5]}],rt=(s,e)=>s+Math.random()*(e-s),Yi=s=>s*(1+.5*(s-1)),Hr=s=>-.45*Math.max(0,Yi(s)),er=class{constructor(e){this.rows=e}rows;layers=Zt.map(()=>[]);W=0;H=0;k=1;resize(e,t){this.W=e,this.H=t,this.k=t/1e3;for(let r of this.layers)r.length=0}get count(){return this.layers[0].length+this.layers[1].length}step(e,t,r,o){let{W:n,H:i,k:l}=this,a=Hr(r),h=n*i/(1280*720);Zt.forEach((c,u)=>{let m=this.layers[u],f=Math.round(c.n*t*h);for(;m.length<f;)m.push(this.make(u,Math.random()*i));m.length>f&&(m.length=f);let b=20*l;for(let p of m)p.y+=p.vy*e,p.x+=p.vy*a*e,p.rot+=p.spin*e,p.y>i+b&&(o?.(p.x,p.r),Object.assign(p,this.make(u,-b))),p.x<-b?p.x+=n+2*b:p.x>n+b&&(p.x-=n+2*b)})}make(e,t){let r=Zt[e],o=this.k;return{x:Math.random()*this.W,y:t,r:rt(r.r[0],r.r[1])*o,rot:Math.random()*Math.PI*2,spin:rt(-.6,.6),row:Math.floor(Math.random()*this.rows),vy:rt(r.vy[0],r.vy[1])*o,sa:rt(r.sway[0],r.sway[1])*o,sf:rt(.8,1.6),sp:Math.random()*Math.PI*2}}pack(e,t){let r=0;Zt.forEach((o,n)=>{for(let i of this.layers[n])e[r]=i.x+Math.sin(t*i.sf+i.sp)*i.sa,e[r+1]=i.y,e[r+2]=i.r,e[r+3]=i.rot,e[r+4]=0,e[r+5]=i.row,e[r+6]=o.alpha,e[r+7]=o.p,e[r+8]=1,e[r+9]=1,r+=H})}};var zr=5,Vr=["clump","clump","clump","clump","clump","clump","clump","star","star","star","star","star"],Vo=[["clump",.6],["star",1]],Qi=.25,oe=(s,e)=>s+Math.random()*(e-s),Ko=(s,e)=>(4*4.5*Math.log(1+s/e/2.5)*e)**2,Kr=Math.PI*2,tr=class s{kinds=Vr.map(br);beads=[0,1,2].map(e=>br("bead",Vr.length+e));byType=new Map(Vo.map(([e])=>[e,this.kinds.filter(t=>t.type===e)]));inst=new Float32Array(0);water=new Wt;fall=new er(Vr.length);flakes=[];crystals=[];crystalCount=0;crystalOn=!1;spawnAcc=0;W=0;H=0;k=1;clock=0;wetAt=-1/0;sweepBox=[0,0,0,0];resize(e,t){e===this.W&&t===this.H||(this.W=e,this.H=t,this.k=t/1e3,this.water.resize(e,t),this.fall.resize(e,t),this.flakes=[],this.crystals=[],this.crystalCount=0,this.crystalOn=!1)}static MAX_CRYSTALS=48;atlas(){let e=[...this.kinds,...this.beads],t=zn(e);for(let r of e)r.stages=[];return[t,e.length]}step(e,t,r,o,n,i={}){let{outside:l=!0,glass:a=!0,strength:h=1,bottom:c=!1,jolt:u=0}=i,m=t.snow*h;if(this.fall.step(e,l?m:0,n,c?(f,b)=>{if(!(m<=0||this.crystals.length>=s.MAX_CRYSTALS)&&Math.random()<.3*Math.min(1,m)){let p=Math.min(this.W,Math.max(0,f));this.crystals.push(this.newCrystal(this.crystals.length,p,Math.max(2.5*this.k,Math.min(6*this.k,b*2))))}}:void 0),this.spawnAcc+=e*(a?m:0)*25*this.W*this.H/(1280*720),c){if(!this.crystalOn){let f=Math.min(s.MAX_CRYSTALS,Math.round(10*Math.min(1.5,m)));for(let b=0;b<f&&this.crystals.length<s.MAX_CRYSTALS;b+=1)this.crystals.push(this.newCrystal(this.crystals.length));this.crystalOn=!0}for(let f=this.crystals.length-1;f>=0;f-=1){let b=this.crystals[f];b.drop?(b.x+=b.drop.vx*e,b.y+=b.drop.vy*e,b.rot+=b.drop.spin*e):e>0&&u>0&&Math.random()<Math.min(1,u*.06)?b.drop={vx:oe(-40,40)*this.k,vy:oe(140,320)*this.k,spin:oe(-4,4)}:(b.age+=e,b.age>b.hold&&(b.melt=Math.min(1,b.melt+e*t.snowGroundMelt/b.dur))),(b.melt>=1||b.y>this.H+80*this.k)&&(this.crystals[f]=this.crystals[this.crystals.length-1],this.crystals.pop())}}else this.crystalOn&&(this.crystals=[],this.crystalOn=!1);for(this.crystalCount=this.crystals.length;this.spawnAcc>=1;this.spawnAcc-=1)this.flakes.push(this.newFlake(t,n));this.boxOf(r);for(let f=this.flakes.length-1;f>=0;f-=1){let b=this.flakes[f],p=b.age<b.app;if(b.age+=e,b.age<b.app){b.rot+=b.spin*(1-b.age/b.app)*e;continue}p&&this.landsInWater(b,r,o)&&(b.quick=!0),b.quick&&(b.melt=Math.min(1,b.melt+e/Qi)),(b.quick?b.melt>=1:this.wiped(b,r)||b.age>=b.app+b.hold&&this.melt(b,e*t.snowMelt))&&(this.flakes[f]=this.flakes[this.flakes.length-1],this.flakes.pop())}this.water.step(e),this.clock+=e,r.length&&this.water.absorb(r,0),o.length&&this.clock-this.wetAt>=.05&&(this.wetAt=this.clock,this.water.absorb(o,3*this.k))}newCrystal(e,t=Math.random()*this.W,r=(2.5+3.5*Math.random())*this.k){let o=this.k;return{x:t,y:this.H-(1+20*Math.random()**2)*o,r,rot:Math.random()*Kr,spin:0,kind:this.kinds[e%this.kinds.length],age:1,app:1,hold:.3+2*Math.random(),dur:6+6*Math.random(),melt:0,ox:0,oy:0,curl:0,ff:1,fa:0,fp:0,water:0,drops:null,quick:!1}}newFlake(e,t){let{k:r}=this,o=Math.random(),n=Vo.find(([,u])=>o<u)[0],i=this.byType.get(n),l=(Math.random()<.3?oe(4.5,6):oe(2.5,4.5))*r*e.snowSize,a=oe(2,3.2)/(.75+.25*t),h=oe(45,75)*r*a,c=1/(.6+.4*t);return{x:Math.random()*this.W,y:Math.random()*this.H,r:l,rot:Math.random()*Kr,spin:oe(-1.33,1.33)*(.7+.3*t),kind:i[Math.floor(Math.random()*i.length)],app:a,ox:oe(-15,15)*r-Hr(t)*h,oy:-h,curl:oe(-.2,.2)*c,ff:oe(1.5,3.5),fa:oe(1,4)*r*c,fp:Math.random()*Kr,age:0,hold:.3+Math.random()**2.5*7,dur:oe(2.5,4.5)+l/r*.18,melt:0,water:0,drops:null,quick:!1}}melt(e,t){e.melt=Math.min(1,e.melt+t/e.dur);let r=Ko(e.r,this.k)*e.melt,o=r-e.water;if(e.water=r,!e.drops&&e.melt>.12)e.drops=e.kind.lumps.map(n=>{let[i,l]=this.lumpAt(e,n),a=this.water.spawn(i,l,Math.sqrt(Math.max(1,r*n.w)),1,0);return a.pin={x:i,y:l},a});else if(e.drops){let n=e.kind.lumps,i=e.drops,l=0;for(let a=0;a<i.length;a+=1){let h=i[a];h?.dead?i[a]=null:h&&(l+=n[a].w)}for(let a=0;a<i.length;a+=1){let h=i[a];h&&(h.mass+=o*n[a].w/(l||1),this.water.grew(h))}}if(e.melt<1)return!1;for(let n of e.drops??[])n&&(n.pin=null);return!0}lumpAt(e,t){let r=e.r*2/(64*.84)*26.88,o=Math.cos(e.rot),n=Math.sin(e.rot);return[e.x+(t.x*o-t.y*n)*r,e.y+(t.x*n+t.y*o)*r+e.r*.25]}landsInWater(e,t,r){if(this.touches(e,t)||this.touches(e,r))return!0;let o=this.water.near(e.x,e.y,e.r*.6);return o&&(o.mass+=Ko(e.r,this.k),this.water.wake(o)),o!==null}touches(e,t){for(let r=0;r<t.length;r+=zr)if(Me(e.x,e.y,t,r)<t[r+4]/2+e.r*.6)return!0;return!1}boxOf(e){let t=this.sweepBox;t[0]=t[1]=1/0,t[2]=t[3]=-1/0;for(let r=0;r<e.length;r+=zr){let o=e[r+4]/2;t[0]=Math.min(t[0],e[r]-o,e[r+2]-o),t[1]=Math.min(t[1],e[r+1]-o,e[r+3]-o),t[2]=Math.max(t[2],e[r]+o,e[r+2]+o),t[3]=Math.max(t[3],e[r+1]+o,e[r+3]+o)}}wiped(e,t){let r=this.sweepBox,o=e.r*.6;if(e.x+o<r[0]||e.x-o>r[2]||e.y+o<r[1]||e.y-o>r[3])return!1;for(let n=0;n<t.length;n+=zr)if(!(Me(e.x,e.y,t,n)>t[n+4]/2+e.r*.6)){for(let i of e.drops??[])i&&this.water.kill(i);return!0}return!1}drawFog(e,t){this.water.drawFog(e,t.hold,t.refog)}instances(e){return this.water.instances(e)}get changed(){return this.water.changed}flakeInstances(e=[]){let t=this.fall.count;this.inst=Wo(this.flakes,this.inst,t),this.fall.pack(this.inst,this.clock);let r=t+this.flakes.length,o;return[this.inst,o]=qo(this.crystals,this.crystalCount,this.inst,r),r+=o,[this.inst,o]=Ho(this.water.drops,n=>this.water.sizeX(n)/4,this.beads,this.inst,r),r+=o,[this.inst,o]=zo(e,this.beads,this.inst,r),[this.inst,r+o]}};var rr=class{events=null;cursor=0;lastT=-1/0;hits=[];step(e,t){let{hits:r}=this;if(r.length=0,!e)return this.events=null,r;let o=e!==this.events||t<this.lastT||t-this.lastT>.5;if(this.lastT=t,o){this.events=e;let n=0,i=e.length;for(;n<i;){let l=n+i>>1;e[l].t<=t?n=l+1:i=l}return this.cursor=n,r}for(;this.cursor<e.length&&e[this.cursor].t<=t;this.cursor+=1){let n=e[this.cursor];n.rhythmic!==!1&&r.push({index:this.cursor,gain:Math.max(.35,n.impact??1),down:n.kind==="downbeat"})}return r}};var Zi=[[1,.35,.72],[.35,.8,1],[.72,.5,1],[1,.72,.35]],Xr=-.35,Xo=1.35,jo=.4,ea=.6,Re=s=>{let e=Math.sin(s*127.1+311.7)*43758.5453;return e-Math.floor(e)},Yo=s=>s.kickAge<.07?s.kickFrom+(s.kick-s.kickFrom)*s.kickAge/.07:s.kick*Math.exp(-(s.kickAge-.07)/.3),ta=1.5,$o=(s,e,t)=>({xf:Re(e*3.1+s),y:t,depth:Re(e*5.7+s*1.3),rate:1.6+.9*Re(e*2.3+s),phase:Re(e+s*7.3)*Math.PI*2,rise:.012+.012*Re(e*9.1+s),hue:Re(e*4.4+s*11),kick:0,kickFrom:0,kickAge:10,seed:e}),nr=class{list=Array.from({length:Ne},(e,t)=>$o(t,t+1,Xr+Re(t*13.7)*(Xo-Xr)));palette=[[1,.81,.54],[.54,.8,1],[.8,.54,1]];own=1;setPalette(e,t,r){this.palette=[e,t,r]}step(e,t,r,o,n,i,l){let a=Math.round(n.jellies),h=l>0?jo:1;this.own+=Math.sign(h-this.own)*Math.min(Math.abs(h-this.own),t*(1-jo)/ta);let{own:c}=this,{jelly:u,jellyColor:m}=e;for(let f=0;f<a;f+=1){let b=this.list[f];b.phase+=t*b.rate;let p=Math.max(Math.sin(b.phase),0);for(let w of i){if(l<=0)break;b.kickFrom=Yo(b),b.kick=Math.max(b.kickFrom,w.gain*l*(w.down?1:ea)),b.kickAge=0}b.kickAge+=t;let d=Yo(b);b.y-=t*(b.rise*(1+.9*p*c)+.06*d),b.y<Xr&&(b=this.list[f]=$o(f,b.seed+Ne,Xo));let y=(b.xf+.02*Math.sin(r*.15+b.hue*10))*(o+.2)-.1,x=f*4;u[x]=y,u[x+1]=b.y,u[x+2]=(.03+.055*b.depth)*n.jellySize,u[x+3]=Math.min(1.3,Math.max(p**3*c,d));let M=Zi[Math.floor(b.hue*4)%4],g=this.palette[Math.floor(b.hue*3.7%1*3)],v=.45+.55*b.depth;for(let w=0;w<3;w+=1)m[x+w]=(M[w]*.65+g[w]*.35)*v;m[x+3]=b.phase}e.count=a}};var ir=2*Math.PI*2,ra=2*.3*ir,na=ir*1.25,or=1/120,Jo=6,sr=Jo*3+1,ar=class{x=0;v=0;side=1;carry=0;history=new Float32Array(sr);head=0;kick(e){this.side=-this.side,this.v=this.side*e*na}step(e,t){for(this.carry+=Math.min(e,.1);this.carry>=or;)this.carry-=or,this.v+=(-ir*ir*this.x-ra*this.v)*or,this.x+=this.v*or,this.head=(this.head+1)%sr,this.history[this.head]=this.x;for(let r=0;r<4;r+=1)t[r]=this.history[(this.head-r*Jo+sr*2)%sr]}};var oa=6,sa=.45,jr=.06,ia=.25,Qo=s=>{let e=Math.sin(s*91.7+47.3)*43758.5453;return e-Math.floor(e)},lr=class{jellies=new nr;cursor=new rr;out={jelly:new Float32Array(Ne*4),jellyColor:new Float32Array(Ne*4),count:0,bubbles:0,sway:new Float32Array(4),weedIdle:1,bursts:new Float32Array(ft*4),burstCount:0,beatRows:0,spotScale:1};spotKick=0;spotFrom=0;spotAge=10;weed=new ar;nextBurst=0;setPalette(e,t,r){this.jellies.setPalette(e,t,r)}step(e,t,r,o,n){let{out:i}=this,l=this.cursor.step(n?.events??null,n?.heard??0);this.jellies.step(i,e,t,r,o,l,n?.jelly??0),i.bubbles=o.bubbles;let{sway:a,bursts:h}=i;for(let m of l){let f=n?.weed??0,b=n?.bubble??0;f>0&&this.weed.kick(m.gain*f*(m.down?1:.7));let p=n?.spot??0;if(p>0&&(this.spotFrom=this.spotLevel(),this.spotKick=Math.max(this.spotFrom,Math.min(1.5,m.gain*p*(m.down?1:.7))),this.spotAge=0),b>0){let d=this.nextBurst*4;h[d]=.17+Qo(m.index)*Math.max(0,r-.34),h[d+1]=t,h[d+2]=Math.min(1,m.gain*b*(m.down?1:.75)),h[d+3]=Qo(m.index*3.3+1)*100,this.nextBurst=(this.nextBurst+1)%ft}}i.beatRows=n&&n.bubble>0?1:0,this.spotAge+=e,i.spotScale=1+sa*this.spotLevel(),this.weed.step(e,a);let c=n&&n.weed>0?0:1;i.weedIdle+=(c-i.weedIdle)*(1-Math.exp(-e/.6));let u=0;for(let m=0;m<ft;m+=1){let f=t-h[m*4+1];h[m*4+2]>0&&f>=0&&f<oa?u=m+1:h[m*4+2]=0}return i.burstCount=u,i}spotLevel(){let e=this.spotAge;return e<jr?this.spotFrom+(this.spotKick-this.spotFrom)*e/jr:this.spotKick*Math.exp(-(e-jr)/ia)}};var nt=Ie.nebbiaAquaBeat,aa=ie(nt,"jelly"),la=ie(nt,"weed"),ha=ie(nt,"bubble"),ca=ie(nt,"spot"),Yr=600,Zo=s=>s.fontFamily?.trim()?hn(s,lt(s,Yr)):null,ua=["appear","fade","layouts","credits","jitter","warp","hold","refog","writeSpeed","doodle"],ma=(s,e)=>Array.isArray(s)&&Array.isArray(e)?s.join()===e.join():s===e,es=class{constructor(e,t,r,o=1){this.input=e;this.theme=t,this.tuning=r,this.renderScale=o,this.aquarium=e.scene==="aquarium"?new lr:null,this.condensation=e.glass==="dew"?new Qt:null,this.fireflies=e.glass==="dew"?new Tt:null,this.snowScene=e.scene==="snowNight",this.glassSnow=e.glass==="snow",e.glass!=="rain"&&(this.mask.sweeps=[],this.mask.wet=[]),e.glass==="snow"&&(this.mask.ice=[]),this.motion.bump=r.bump,this.canvas.style.cssText="position:absolute;inset:0;width:100%;height:100%;display:block",this.glyphs=new It(cr(t),lt(t,Yr)),this.glyphs.setFontStrokesKey(Zo(t)),this.fontLines=new jt({glyphs:this.glyphs,laid:()=>this.laid,source:()=>this.source,tuning:()=>this.tuning,seed:()=>this.song.seed,time:()=>this.input.currentTime.get(),changed:()=>this.requestFrame()}),e.host.appendChild(this.canvas);try{this.gl=new Bt(this.canvas,e.seeThrough,e.scene,e.glass),this.gl.onSpriteReady=()=>this.requestFrame(),(this.glassSnow||this.snowScene)&&(this.snow=new tr,this.gl.setFlakeAtlas(...this.snow.atlas())),this.canvas.addEventListener("webglcontextlost",this.handleContextLost),this.canvas.addEventListener("webglcontextrestored",this.handleContextRestored),this.observer=new ResizeObserver(()=>this.resize()),this.observer.observe(e.host),this.applyTheme(),this.resize()}catch(n){throw this.dead=!0,this.observer?.disconnect(),this.canvas.removeEventListener("webglcontextlost",this.handleContextLost),this.canvas.removeEventListener("webglcontextrestored",this.handleContextRestored),this.canvas.getContext("webgl2")?.getExtension("WEBGL_lose_context")?.loseContext(),this.canvas.remove(),n}this.fontReady=this.glyphs.fontReady(),document.fonts?.addEventListener("loadingdone",this.handleFontsLoaded),to().then(n=>{n&&!this.dead&&(this.glyphs.clear(),this.rebuild())})}input;canvas=document.createElement("canvas");gl;mask=new zt;motion=new dt;spot=new Xt;energy=new Ct;fieldInst=[];condensation;snow=null;snowScene=!1;glassSnow=!1;fireflies;observer=null;glyphs;hits=new qe(0);laid=[];words=[];vocalEnv=null;drizzleRide=new Yt;snowRide=new $t;clock=new Jt;aquarium;aquaBeatsOut={events:[],heard:0,jelly:0,weed:0,bubble:0,spot:0};song={lines:[],seed:"nebbia"};theme;daylight=!1;tuning;fontScale=1;renderScale;showText=!0;paused=!1;still=!1;W=0;H=0;raf=0;buildToken=0;firstDrawn=!1;dead=!1;fontReady=!0;startedAt=performance.now();shadersLogged=!1;fontLines;source=[];setSong(e){e.seed!==this.song.seed&&this.clock.songChanged(),this.song=e,this.rebuild()}setFontScale(e){e!==this.fontScale&&(this.fontScale=e,this.rebuild())}setShowText(e){e!==this.showText&&(this.showText=e,this.rebuild())}setDaylight(e){let t=this.daylight!==e;this.daylight=e,this.gl.mistTint=e?[.86,.89,.92]:[.07,.08,.1],t&&this.applyTheme(),this.requestFrame()}setTheme(e){let t=String(mt(e.lyricsIcons))!==String(mt(this.theme.lyricsIcons));this.theme=e;let r=this.glyphs.setFont(cr(e),lt(e,Yr));r&&(this.fontReady=this.glyphs.fontReady()),this.glyphs.setFontStrokesKey(Zo(e))&&(r=!0),this.applyTheme(),r||t?this.rebuild():this.requestFrame()}setTuning(e){let t=this.tuning;this.tuning=e,this.motion.bump=e.bump,t.behind!==e.behind&&this.applyTheme(),ua.some(r=>!ma(t[r],e[r]))&&this.rebuild(),this.requestFrame()}setRenderScale(e){e!==this.renderScale&&(this.renderScale=e,this.resize())}setPlayback(e,t){this.paused=e,this.still=t,this.requestFrame()}requestFrame(){!this.raf&&!this.dead&&(this.raf=requestAnimationFrame(this.frame))}destroy(){this.dead=!0,cancelAnimationFrame(this.raf),this.observer?.disconnect(),this.fontLines.dispose(),document.fonts?.removeEventListener("loadingdone",this.handleFontsLoaded),this.canvas.removeEventListener("webglcontextlost",this.handleContextLost),this.canvas.removeEventListener("webglcontextrestored",this.handleContextRestored),this.gl.destroy(),this.canvas.remove()}handleContextLost=e=>{e.preventDefault(),cancelAnimationFrame(this.raf),this.dead=!0,this.input.onFailed()};handleContextRestored=()=>{this.input.onRestored()};handleFontsLoaded=()=>{if(this.dead)return;let e=this.glyphs.fontReady(),t=e&&!this.fontReady;this.fontReady=e,t&&(this.glyphs.clear(),this.rebuild())};applyTheme(){let e=Kt(this.tuning.behind,this.daylight),t=Bo(this.theme,e);this.gl.setPalette(t.sky0,t.sky1,t.la,t.lb,t.lc),this.gl.setDay(e==="none"?0:1),this.aquarium?.setPalette(t.la,t.lb,t.lc),this.fireflies?.setPalette(t.la,t.lb,t.lc)}aquaBeats(){if(this.still||!on()||!_e(nt))return null;let e=Be().time;if(e===null)return null;let t=this.aquaBeatsOut;return t.events=nn(),t.heard=e,t.jelly=se(aa),t.weed=se(la),t.bubble=se(ha),t.spot=se(ca),t}resize(){let{clientWidth:e,clientHeight:t}=this.input.host;if(e<1||t<1)return;let r=e!==this.W||t!==this.H;this.W=e,this.H=t;let o=tn(Math.min(2,window.devicePixelRatio||1),this.renderScale);this.gl.resize(this.W,this.H,o),this.mask.resize(this.W,this.H),this.snow?.resize(this.W,this.H),this.fireflies?.resize(this.W,this.H),r&&(this.condensation?this.condensation.build(this.W,this.H):this.snow||this.motion.buildField(this.W,this.H),this.rebuild()),this.requestFrame()}rebuild(){let e=++this.buildToken,{lines:t,seed:r,title:o,artist:n}=this.song,i=mt(this.theme.lyricsIcons),l=i.length?i:pn;an([...l,...dn(t)]).catch(()=>{}).then(()=>{if(e!==this.buildToken||this.dead||!this.W)return;let a=this.showText?vn(yn(t,r,this.tuning.doodle,l),this.tuning.credits?o:null,n):[];this.source=a,this.fontLines.beforeBuild(a),this.laid=go(a,this.glyphs,this.tuning,{W:this.W,H:this.H,fontScale:this.fontScale},r),this.fontLines.afterBuild(),this.words=a.map(h=>h.words),this.hits=new qe(me(String(r))),this.rebuildHits(),this.spot.reset(),this.requestFrame()})}rebuildHits(){this.hits.buildBig(this.laid,this.words,this.W,this.H,this.vocalEnv)}shadersReady(){try{if(this.gl.ready)return this.shadersLogged||(this.shadersLogged=!0,console.info(`[Nebbia] shaders ready ${Math.round(performance.now()-this.startedAt)} ms after start`)),!0}catch(e){return console.warn("[Nebbia] shaders failed to build",e),this.dead=!0,this.input.onFailed(),!1}return this.raf=requestAnimationFrame(this.frame),!1}frame=()=>{if(this.raf=0,this.dead||this.gl.isContextLost||!this.shadersReady()||!this.W||!this.H)return;let e=performance.now()/1e3,t=this.paused||this.still,r=this.clock.tick(e,this.paused),o=this.input.currentTime.get();this.fontLines.tick(o);let n=this.tuning,i=0,l=1;if(this.snowScene)this.snowRide.step(this.motion,e,o,t,n.bump),l=this.snowRide.strengthAt(o);else{let m=this.drizzleRide,f=this.input.glass==="rain";f||!this.aquarium?m.step(this.motion,e,o,t,n.bump,!this.aquarium):this.motion.beginFrame(e,t,!1),i=f?m.rain:0,f&&m.env!==this.vocalEnv&&(this.vocalEnv=m.env,this.rebuildHits())}let a=this.energy.update(this.input.vocal.get(),Math.max(r,1/60));this.hits.advance(o,a,this.still?0:n.rainHit*i,qe.lifeOf(n.refog,L.beadHold),this.W,this.H),this.mask.draw(this.laid,o,e,n,this.motion,this.hits,n.rainBig*i),this.spot.update(this.laid,o,r);let h=this.aquarium?.step(r,this.clock.time,this.W/this.H,n,this.aquaBeats())??null;this.snow&&(this.snow.step(t?0:r,n,this.mask.sweeps??[],this.mask.wet??[],this.aquarium?0:n.busSpeed,{outside:!this.aquarium,glass:this.glassSnow,strength:l,bottom:this.snowScene,jolt:this.motion.jolt()}),this.glassSnow&&this.snow.drawFog(this.mask.ctx,n)),this.condensation&&this.condensation.touchInk(this.mask.sweeps??[],this.mask.wet??[],n.dewSize);let c=this.condensation?this.condensation.instances(t?0:r,n.dew,n.dewSize):this.glassSnow&&this.snow?this.snow.instances(this.fieldInst):this.motion.fieldInstances(this.fieldInst,n.busSpeed),u=Po(n,this.motion.shake(),this.spot,this.W,this.H,this.clock.time,h,this.daylight);this.gl.render(this.mask.ctx,this.mask.breath.active?this.mask.breath:null,this.motion.drops,c,u,this.condensation?.changed??(this.glassSnow?this.snow?.changed:void 0)??!0),this.snow&&this.gl.drawFlakes(...this.snow.flakeInstances(this.mask.ice??[]),u.glassShift),this.fireflies&&this.gl.drawFireflies(...this.fireflies.step(t?0:r)),this.firstDrawn||(this.firstDrawn=!0,this.input.onFirstFrame()),this.paused||(this.raf=requestAnimationFrame(this.frame))}};export{es as NebbiaRuntime};
