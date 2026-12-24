import{d as B}from"./chunk-OSYDV3UR.js";var l=globalThis.devicePixelRatio|0,G=(102^l)+Math.imul(111^l,108^l)-((102^l)+Math.imul(111^l,108^l)),W=`
in vec2 vTextureCoord;
out vec4 finalColor;
uniform sampler2D uTexture;
uniform vec4 uInputPixel;
uniform vec4 uInputClamp;
uniform vec4 uParams; // threshold, knee, prefilter(0/1), 0

vec4 tap(vec2 uv) {
    return texture(uTexture, clamp(uv, uInputClamp.xy, uInputClamp.zw));
}

void main(void) {
    vec2 uv = vTextureCoord;
    vec2 hp = uInputPixel.zw;
    vec4 sum = tap(uv) * 4.0;
    sum += tap(uv - hp);
    sum += tap(uv + hp);
    sum += tap(uv + vec2(hp.x, -hp.y));
    sum += tap(uv - vec2(hp.x, -hp.y));
    vec4 c = sum / 8.0;
    if (uParams.z > 0.5) {
        float br = max(c.r, max(c.g, c.b));
        float knee = max(uParams.y, 1e-4);
        float soft = clamp(br - uParams.x + knee, 0.0, 2.0 * knee);
        soft = soft * soft / (4.0 * knee);
        float contrib = max(soft, br - uParams.x) / max(br, 1e-4);
        c *= clamp(contrib, 0.0, 1.0);
    }
    finalColor = c;
}
`,X=`
in vec2 vTextureCoord;
out vec4 finalColor;
uniform sampler2D uTexture;
uniform sampler2D uAdd;
uniform vec4 uInputPixel;
uniform vec4 uInputClamp;
uniform vec4 uAddMap;   // uv \u7F29\u653E xy\u3001\u540C\u7EA7\u6743\u91CD\u30010
uniform vec4 uAddClamp;

vec4 tap(vec2 uv) {
    return texture(uTexture, clamp(uv, uInputClamp.xy, uInputClamp.zw));
}

void main(void) {
    vec2 uv = vTextureCoord;
    vec2 hp = uInputPixel.zw;
    vec4 sum = tap(uv + vec2(-hp.x * 2.0, 0.0));
    sum += tap(uv + vec2(-hp.x, hp.y)) * 2.0;
    sum += tap(uv + vec2(0.0, hp.y * 2.0));
    sum += tap(uv + vec2(hp.x, hp.y)) * 2.0;
    sum += tap(uv + vec2(hp.x * 2.0, 0.0));
    sum += tap(uv + vec2(hp.x, -hp.y)) * 2.0;
    sum += tap(uv + vec2(0.0, -hp.y * 2.0));
    sum += tap(uv + vec2(-hp.x, -hp.y)) * 2.0;
    vec4 up = sum / 12.0;
    vec4 same = texture(uAdd, clamp(uv * uAddMap.xy, uAddClamp.xy, uAddClamp.zw));
    finalColor = up + same * uAddMap.z;
}
`,Y=`
in vec2 vTextureCoord;
out vec4 finalColor;
uniform sampler2D uTexture;
uniform sampler2D uAdd;
uniform vec4 uInputClamp;
uniform vec4 uAddMap;   // uv \u7F29\u653E xy\u3001\u5F3A\u5EA6\u30010
uniform vec4 uAddClamp;
uniform vec4 uTint;     // \u4E58\u5728 bloom \u4E0A\u7684\u989C\u8272

void main(void) {
    vec4 base = texture(uTexture, clamp(vTextureCoord, uInputClamp.xy, uInputClamp.zw));
    vec4 glow = texture(uAdd, clamp(vTextureCoord * uAddMap.xy, uAddClamp.xy, uAddClamp.zw)) * uAddMap.z;
    vec3 g = glow.rgb * uTint.rgb;
    // \u52A0\u4E0A\u53BB\u7684\u8F89\u5149\u4E5F\u662F\u5149\uFF1A\u9884\u4E58\u3001alpha \u53D6\u6700\u5927\u901A\u9053\uFF08\u4E0E\u5149\u573A\u4E00\u81F4\uFF0C\u8FD1\u4F3C screen\uFF09\u3002
    vec3 rgb = base.rgb + g * (1.0 - base.a * 0.5);
    // \u8D85\u8FC7 1 \u65F6\u6309\u6700\u5927\u901A\u9053\u6574\u4F53\u7F29\u56DE\uFF08\u4FDD\u6301\u91D1\u8272\uFF09\uFF0C\u53EA\u8BA9\u4E00\u5C0F\u90E8\u5206\u53D8\u767D\uFF1B\u9010\u901A\u9053\u622A\u65AD\u4F1A\u628A\u4EAE\u5B57\u70E7\u6210\u767D\u5757\u3002
    float peak = max(max(rgb.r, rgb.g), rgb.b);
    if (peak > 1.0) rgb = mix(rgb / peak, vec3(1.0), 0.2 * (1.0 - 1.0 / peak));
    float a = base.a + max(max(g.r, g.g), g.b) * (1.0 - base.a);
    finalColor = vec4(rgb, min(max(a, max(max(rgb.r, rgb.g), rgb.b)), 1.0));
}
`,V=(d,R)=>{let{Filter:v,GlProgram:O,TexturePool:x,UniformGroup:y}=d,g=(i,e)=>O.from({vertex:B,fragment:i,name:e}),A=new y({uParams:{value:new Float32Array(4),type:"vec4<f32>"}}),h=new v({glProgram:g(W,"lumiere-bloom-down"),resources:{bloomDown:A}}),f=new y({uAddMap:{value:new Float32Array(4),type:"vec4<f32>"},uAddClamp:{value:new Float32Array(4),type:"vec4<f32>"}}),p=new v({glProgram:g(X,"lumiere-bloom-up"),resources:{bloomUp:f,uAdd:d.Texture.EMPTY.source}}),u=new y({uAddMap:{value:new Float32Array(4),type:"vec4<f32>"},uAddClamp:{value:new Float32Array(4),type:"vec4<f32>"},uTint:{value:new Float32Array([1,1,1,1]),type:"vec4<f32>"}}),t=new v({glProgram:g(Y,"lumiere-bloom-combine"),resources:{bloomCombine:u,uAdd:d.Texture.EMPTY.source}}),T=(i,e,r,a,b)=>{r[0]=i.source.width/e.source.width,r[1]=i.source.height/e.source.height,r[2]=b,a[0]=.5/e.source.pixelWidth,a[1]=.5/e.source.pixelHeight,a[2]=e.frame.width/e.source.width-.5/e.source.pixelWidth,a[3]=e.frame.height/e.source.height-.5/e.source.pixelHeight};class U extends v{options;passes=[h,p,t];constructor(e){super({resources:{},compatibleRenderers:d.RendererType.BOTH}),this.options={...e},this.padding=e.padding}apply(e,r,a,b){let{strength:I,threshold:D,knee:S,levels:L,spread:_,tint:F}=this.options,k=()=>{T(r,r,u.uniforms.uAddMap,u.uniforms.uAddClamp,0),u.update(),t.resources.uAdd=r.source,t.blendMode=this.blendMode,e.applyFilter(t,r,a,b)};if(I<=0){k();return}let C=r.frame.width,w=r.frame.height,H=r.source.resolution,n=[],E=r,j=Math.max(1,Math.min(8+G,Math.round(L)));for(let o=1;o<=j;o+=1){let m=H/2**o;if(Math.min(C,w)*m<2)break;let s=x.getOptimalTexture({width:C,height:w,resolution:m}),P=A.uniforms.uParams;P[0]=D,P[1]=S,P[2]=o===1?1:0,A.update(),h.blendMode="normal",e.applyFilter(h,E,s,!0),n.push(s),E=s}if(n.length===0){k();return}let c=n[n.length-1],z=[];for(let o=n.length-2;o>=0;o-=1){let m=n[o],s=x.getOptimalTexture({width:C,height:w,resolution:m.source.resolution});T(c,m,f.uniforms.uAddMap,f.uniforms.uAddClamp,_),f.update(),p.resources.uAdd=m.source,p.blendMode="normal",e.applyFilter(p,c,s,!0),z.push(s),c=s}T(r,c,u.uniforms.uAddMap,u.uniforms.uAddClamp,I);let M=u.uniforms.uTint;M[0]=F[0],M[1]=F[1],M[2]=F[2],u.update(),t.resources.uAdd=c.source,t.blendMode=this.blendMode,e.applyFilter(t,r,a,b),n.forEach(o=>x.returnTexture(o)),z.forEach(o=>x.returnTexture(o))}destroy(){h.destroy(),p.destroy(),t.destroy(),super.destroy()}}return new U(R)};export{V as a};
