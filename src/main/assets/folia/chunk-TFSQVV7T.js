import{d as h}from"./chunk-OSYDV3UR.js";var p=t=>Math.min(1,Math.max(0,t)),M=(t,e,r)=>{let o=1-r;return 3*o*o*r*t+3*o*r*r*e+r*r*r},A=(t,e,r,o,n)=>{let i=p(n);if(i===0||i===1)return i;let a=0,c=1,s=i;for(let l=0;l<12;l+=1)M(t,r,s)<i?a=s:c=s,s=(a+c)/2;return M(e,o,s)},T=t=>A(.65,0,.35,1,t);var C=t=>t.animationIntensity==="calm"?.65:t.animationIntensity==="chaotic"?1.35:1,S=t=>t===1?1:1-Math.pow(2,-10*t),q=t=>Math.pow(2,-10*t)*Math.sin((t-.075)*(2*Math.PI)/.3)+1,L=(t,e)=>p((e-t.startTime)/Math.max(t.endTime-t.startTime,.001)),W=(t,e,r)=>S(p((r-t)/Math.max(e-t,.08))),j=(t,e=Math.random)=>t!=="decoration"?0:e()>.5?.5+e()*.8:-.5-e()*.8,G=(t,e,r,o,n)=>{if(t!=="support")return{x:0,y:0};let i=(Math.min(1,Math.max(0,n))*2-1)*o*.3,a=r+(e==="vertical"?0:Math.PI/2);return{x:Math.cos(a)*i,y:Math.sin(a)*i}},E=[{offset:-1,weight:1},{offset:-.5,weight:4},{offset:0,weight:6},{offset:.5,weight:4},{offset:1,weight:1}],X=(t,e,r,o,n=.12,i=96)=>{let a=Math.min(e,r),c=Math.max(e,r),s=Math.max(0,n);if(s===0||a===c)return o(Math.min(c,Math.max(a,t)));let l=E.map(({offset:m,weight:f})=>{let P=Math.min(c,Math.max(a,t+m*s));return{point:o(P),weight:f}}),u=l[2].point,d=Math.max(0,i)**2,g=0,b=0,v=0;return l.forEach(({point:m,weight:f})=>{(m.x-u.x)**2+(m.y-u.y)**2>d||(g+=m.x*f,b+=m.y*f,v+=f)}),{x:g/v,y:b/v}},B=(t,e,r=.35)=>{if(t.length===0)return[];let o=Math.max(.001,r),n=t.map(s=>{let l=Math.min(s.startTime,s.endTime),u=Math.max(s.startTime,s.endTime),d=e<l?l-e:e>u?e-u:0;return-(d*d)/(2*o*o)}),i=Math.max(...n),a=n.map(s=>Math.exp(s-i)),c=a.reduce((s,l)=>s+l,0);return a.map(s=>s/c)},z=(t,e)=>{let r=p(e);if(t==="tracking-ribbon"||t==="fragment-collage"||t==="quiet-tableau"||t==="poster-blocks")return r*.55+T(r)*.45;if(r<.18)return S(r/.18)*.22;if(r<.78)return .22+(r-.18)/.6*.56;let o=(r-.78)/.22;return .78+(1-(1-o)*(1-o))*.22},H=(t,e)=>{let r=p(e),o=z(t,r);return{"editorial-column":{x:-.055+o*.095,y:.025-o*.04,scale:.98+o*.07,rotation:-.006+o*.01},"type-impact":{x:-.035+o*.07,y:.018-o*.028,scale:1+(1-S(Math.min(r/.18,1)))*.22+o*.08,rotation:-.01+o*.016},"fragment-collage":{x:-.045+o*.085,y:.028-Math.sin(o*Math.PI)*.055,scale:.97+o*.09,rotation:-.014+o*.028},"tracking-ribbon":{x:-.16+o*.28,y:.05-o*.085,scale:.98+o*.07,rotation:.008-o*.014},"mask-reveal":{x:.035-o*.065,y:.1-o*.135,scale:.96+o*.12,rotation:-.006+o*.009},"poster-blocks":{x:-.012+o*.024,y:.008-o*.016,scale:.99+o*.025,rotation:-.0015+o*.003},"quiet-tableau":{x:-.022+o*.04,y:.014-o*.025,scale:1+o*.028,rotation:-.002+o*.003}}[t]},y=.006,D=.002,_=.0015,K=(t,e=0)=>{let r=t*Math.PI*2;return{x:(Math.sin(r*.13+e)*.65+Math.sin(r*.31+e*1.7)*.35)*y,y:(Math.cos(r*.11+e*2.3)*.65+Math.sin(r*.29+e*.9)*.35)*y,scale:Math.sin(r*.09+e*1.3)*D,rotation:Math.sin(r*.07+e*2.9)*_}},V=(t,e,r=1.2)=>r<=0?t>=e?1:0:T(p((t-e)/r)),Y=(t,e)=>{if(e<=0)return{x:0,y:0,rotation:0};let r=Math.sin(t*123.456)*Math.cos(t*789.123),o=Math.cos(t*345.678)*Math.sin(t*901.234),n=Math.sin(t*567.89);return{x:r*.02*e,y:o*.02*e,rotation:n*.005*e}};var O=`
in vec2 vTextureCoord;
out vec4 finalColor;

uniform sampler2D uTexture;
uniform highp vec4 uInputSize;
uniform vec4 uInputClamp;
uniform highp vec4 uOutputFrame;
uniform float uDistortion;
uniform float uDispersion;

vec2 screenToTextureUv(vec2 screenUv) {
    return screenUv * uOutputFrame.zw * uInputSize.zw;
}

vec4 sampleInside(vec2 uv) {
    if (uv.x < uInputClamp.x || uv.y < uInputClamp.y
        || uv.x > uInputClamp.z || uv.y > uInputClamp.w) {
        return vec4(0.0);
    }
    return texture(uTexture, uv);
}

void main(void) {
    vec2 screenUv = vTextureCoord * uInputSize.xy / max(uOutputFrame.zw, vec2(1.0));
    vec2 centered = screenUv - 0.5;
    float aspect = uOutputFrame.z / max(uOutputFrame.w, 1.0);
    centered.x *= aspect;

    float radiusSquared = dot(centered, centered);
    // Keep the low end subtle but leave enough headroom for the broad barrel warp in the
    // reference look; the UI/store expose this as a 0..2 amount.
    float curvature = uDistortion * 0.32;
    float radialScale = 1.0 - curvature * radiusSquared
        + curvature * 0.16 * radiusSquared * radiusSquared;
    vec2 lensCentered = centered * radialScale;
    lensCentered.x /= aspect;
    vec2 lensUv = lensCentered + 0.5;

    float radius = sqrt(radiusSquared);
    vec2 radialDirection = radius > 0.0001 ? centered / radius : vec2(0.0);
    float edgeWeight = smoothstep(0.12, 0.9, radius);
    vec2 dispersion = radialDirection * uDispersion * 0.012 * edgeWeight;
    dispersion.x /= aspect;

    vec4 center = sampleInside(screenToTextureUv(lensUv));
    vec4 redSample = sampleInside(screenToTextureUv(lensUv + dispersion));
    vec4 blueSample = sampleInside(screenToTextureUv(lensUv - dispersion));
    float alpha = max(center.a, max(redSample.a, blueSample.a));
    float coreWeight = 0.84 - clamp(uDispersion, 0.0, 1.0) * 0.18;
    vec3 core = center.rgb * coreWeight;
    vec3 separated = vec3(redSample.r, center.g, blueSample.b);
    // Keep a neutral core for thin MG strokes, then add the displaced channels as colored
    // fringes. Without this fallback, a one-pixel line can sample transparent red/blue texels
    // and become an unintended green-only stroke.
    vec3 color = max(core, separated);

    // Pixi render textures are premultiplied; the max channel values remain premultiplied.
    finalColor = vec4(color, alpha);
}
`,F=(t,e)=>{let r=new t.UniformGroup({uDistortion:{value:e.distortion,type:"f32"},uDispersion:{value:e.dispersion,type:"f32"}});return new t.Filter({glProgram:t.GlProgram.from({vertex:h,fragment:O,name:"sonnet-lens-distortion"}),resources:{lensUniforms:r},antialias:"on"})};var R=`
in vec2 vTextureCoord;
out vec4 finalColor;

uniform sampler2D uTexture;
uniform highp vec4 uInputSize;
uniform vec4 uInputClamp;
uniform float uAmount;

vec4 sampleInside(vec2 uv) {
    if (uv.x < uInputClamp.x || uv.y < uInputClamp.y
        || uv.x > uInputClamp.z || uv.y > uInputClamp.w) {
        return vec4(0.0);
    }
    return texture(uTexture, uv);
}

void main(void) {
    vec2 offset = vec2(0.9063, 0.4226) * uAmount * 3.0 * uInputSize.zw;
    vec4 redSample = sampleInside(vTextureCoord + offset);
    vec4 center = sampleInside(vTextureCoord);
    vec4 blueSample = sampleInside(vTextureCoord - offset);
    float alpha = max(center.a, max(redSample.a, blueSample.a));
    float coreWeight = 0.84 - clamp(uAmount, 0.0, 1.0) * 0.18;
    vec3 core = center.rgb * coreWeight;
    vec3 separated = vec3(redSample.r, center.g, blueSample.b);
    // Preserve a neutral core for thin strokes so transparent red/blue offset samples cannot
    // collapse a white MG line into an unintended green-only result.
    finalColor = vec4(max(core, separated), alpha);
}
`,U=`
in vec2 vTextureCoord;
out vec4 finalColor;

uniform sampler2D uTexture;
uniform highp vec4 uInputSize;
uniform highp vec4 uInputPixel;
uniform float uAmount;

float dotScreen(vec2 fragCoord, float angle, float value, float cellSize, float edge) {
    float c = cos(angle);
    float s = sin(angle);
    vec2 rotated = mat2(c, s, -s, c) * fragCoord;
    float dist = length(fract(rotated / cellSize) - 0.5) * cellSize;
    float radius = sqrt(clamp(value, 0.0, 1.0)) * cellSize * 0.62;
    return 1.0 - smoothstep(radius - edge, radius + edge, dist);
}

void main(void) {
    vec4 color = texture(uTexture, vTextureCoord);
    if (color.a > 0.0) {
        color.rgb /= color.a;
    }
    // gl_FragCoord counts the pixels of the pass, which runs at the canvas resolution (a share
    // of it while a transition or outro blur is on): the screen is laid out in CSS pixels (cells
    // stay 5 wide whatever the resolution) and only the dot edge is kept at 1.2 pass pixels.
    float density = max(uInputPixel.x / uInputSize.x, 0.0001);
    vec2 cssCoord = gl_FragCoord.xy / density;
    float edge = 1.2 / density;
    float cellSize = 5.0;
    vec3 screened = vec3(
        dotScreen(cssCoord, radians(15.0), color.r, cellSize, edge),
        dotScreen(cssCoord, radians(75.0), color.g, cellSize, edge),
        dotScreen(cssCoord, radians(0.0), color.b, cellSize, edge)
    );
    color.rgb = mix(color.rgb, screened, uAmount);
    color.rgb *= color.a;
    finalColor = color;
}
`,N=`
in vec2 vTextureCoord;
out vec4 finalColor;

uniform sampler2D uTexture;
uniform highp vec4 uInputSize;
uniform highp vec4 uOutputFrame;
uniform float uAmount;

void main(void) {
    vec4 color = texture(uTexture, vTextureCoord);
    // The filtered container uses a viewport-sized filterArea, so this recovers stable
    // 0..1 viewport coordinates instead of coordinates derived from lyric bounds.
    vec2 screenUv = vTextureCoord * uInputSize.xy / uOutputFrame.zw;
    vec2 centered = screenUv - 0.5;
    centered.x *= uOutputFrame.z / uOutputFrame.w;
    float vignette = clamp(smoothstep(0.52, 1.08, length(centered)) * uAmount * 0.6, 0.0, 1.0);
    finalColor = mix(color, vec4(0.0, 0.0, 0.0, 1.0), vignette);
}
`,x=(t,e,r,o)=>new t.Filter({glProgram:t.GlProgram.from({vertex:h,fragment:r,name:e}),resources:{printUniforms:new t.UniformGroup({uAmount:{value:o,type:"f32"}})},antialias:"on"}),I=(t,e)=>{let r=[];return e.rgbShift>0&&r.push(x(t,"sonnet-print-rgb-shift",R,e.rgbShift)),e.halftone>0&&r.push(x(t,"sonnet-print-halftone",U,e.halftone)),e.vignette>0&&r.push(x(t,"sonnet-print-vignette",N,e.vignette)),r};var w={rgbShift:0,halftone:0,vignette:0},ne=(t,e,r)=>{if(r)return{glowStrength:0,glowAlpha:0,noise:0,contrast:0,glitchIntensity:0,lensDistortion:0,lensDispersion:0,printEffects:w};let o=e.typographyMotion*C(t),n=e.postProcessEnabled;return{glowStrength:2.8+o*1.8,glowAlpha:Math.min(.62,.28+o*.12),noise:n?e.postProcessGrain*.35:0,contrast:n?e.postProcessContrast*.5:0,glitchIntensity:1,lensDistortion:n?e.postProcessLensDistortion:0,lensDispersion:n?e.postProcessLensDispersion:0,printEffects:n?{rgbShift:e.postProcessRgbShift,halftone:e.postProcessHalftone,vignette:e.postProcessVignette}:w}},se=(t,e)=>{let r=new t.Container,o=[];if(e.glowStrength>0){let n=new t.BlurFilter({strength:e.glowStrength,quality:2,kernelSize:5,resolution:.75});r.filters=[n],r.alpha=e.glowAlpha,r.blendMode="screen",o.push(n)}return{layer:r,filters:o}},k=(t,e,r)=>{let o=[];if((e.lensDistortion>0||e.lensDispersion>0)&&o.push(F(t,{distortion:e.lensDistortion,dispersion:e.lensDispersion})),e.noise>0){let i=new t.NoiseFilter({noise:e.noise,seed:r%1e4/1e4,antialias:"on"});o.push(i)}if(e.contrast>0){let i=new t.ColorMatrixFilter;i.contrast(e.contrast,!1),i.antialias="on",o.push(i)}let n=I(t,e.printEffects);return n.length>0&&o.push(...n),o},ie=(t,e,r,o)=>{let n=k(t,r,o);return n.length>0&&(e.filters=n),n};export{p as a,T as b,C as c,S as d,q as e,L as f,W as g,j as h,G as i,X as j,B as k,H as l,K as m,V as n,Y as o,ne as p,se as q,k as r,ie as s};
