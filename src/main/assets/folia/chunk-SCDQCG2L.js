import{b as bt,l as z,m as L,p as Mt}from"./chunk-JMM3HKU2.js";import{$ as Bt,F as wt,M as St,U as _t,a as dt,aa as At,j as vt,o as gt,p as yt}from"./chunk-FRSLWI6Y.js";var k=new Set,J=[],O=!1,Tt=0,it=0;function W(r,t,e=2){let n=t&&t.length,i=n?t[0]*e:r.length;k.size&&k.clear(),Tt=it=0;let o=Ct(r,0,i,e,!0),u=[];if(!o||o.next===o.prev)return u;let s=0,a=0,l=0;if(n&&(o=Se(r,t,o,e)),r.length>80*e){s=r[0],a=r[1];let f=s,d=a;for(let p=e;p<i;p+=e){let m=r[p],h=r[p+1];m<s&&(s=m),h<a&&(a=h),m>f&&(f=m),h>d&&(d=h)}l=Math.max(f-s,d-a),l=l!==0?32767/l:0}for(It(o,u,s,a,l);J.length;)It(J.pop(),u,s,a,l);return u}function Ct(r,t,e,n,i){let o=null,u=Ee(r,t,e,n);if(Tt+=i?Math.abs(u):-Math.abs(u),i===u>0)for(let s=t;s<e;s+=n)o=zt(s/n|0,r[s],r[s+1],o);else for(let s=e-n;s>=t;s-=n)o=zt(s/n|0,r[s],r[s+1],o);return o&&G(o,o.next)&&(V(o),o=o.next),o}function I(r,t=r){let e=t===r,n=r,i;do i=!1,n!==n.next&&(k.size===0||!k.has(n))&&(G(n,n.next)||g(n.prev,n,n.next)===0)?((e||n===t)&&(t=n.prev),O=!0,V(n),n=n.prev,i=!0):(e||n!==t)&&(n=n.next,i=!e);while(i||n!==t);return t}function It(r,t,e,n,i){i&&Pe(r,e,n,i);let o=r,u=!1,s=i?ve(r):!1,a=0;for(;r.prev!==r.next;){let l=r.prev,f=r.next,d=g(l,r,f);if(d<0&&(s||(i?ye(r,e,n,i):ge(r)))){t.push(l.i,r.i,f.i),a-=d,V(r),r=f,o=f;continue}if(s=!1,r=f,r===o){if(O=!1,r=I(r),O){o=r;continue}if(!u){r=be(r,t),o=r,u=!0;continue}we(r);break}}it+=a}function ve(r){let t=r;do{if(g(t.prev,t,t.next)>=0)return!1;t=t.next}while(t!==r);return!0}function ge(r){let t=r.prev,e=r,n=r.next,i=t.x,o=e.x,u=n.x,s=t.y,a=e.y,l=n.y,f=Math.min(i,o,u),d=Math.min(s,a,l),p=Math.max(i,o,u),m=Math.max(s,a,l),h=n.next;for(;h!==t;){if(h.x>=f&&h.x<=p&&h.y>=d&&h.y<=m&&!(i===h.x&&s===h.y)&&Y(i,s,o,a,u,l,h.x,h.y)&&g(h.prev,h,h.next)>=0)return!1;h=h.next}return!0}function ye(r,t,e,n){let i=r.prev,o=r,u=r.next,s=i.x,a=o.x,l=u.x,f=i.y,d=o.y,p=u.y,m=Math.min(s,a,l),h=Math.min(f,d,p),y=Math.max(s,a,l),w=Math.max(f,d,p),c=rt(m,h,t,e,n),B=rt(y,w,t,e,n),x=r.prevZ;for(;x&&x.z>=c;){if(x.x>=m&&x.x<=y&&x.y>=h&&x.y<=w&&x!==u&&!(s===x.x&&f===x.y)&&Y(s,f,a,d,l,p,x.x,x.y)&&g(x.prev,x,x.next)>=0)return!1;x=x.prevZ}let v=r.nextZ;for(;v&&v.z<=B;){if(v.x>=m&&v.x<=y&&v.y>=h&&v.y<=w&&v!==u&&!(s===v.x&&f===v.y)&&Y(s,f,a,d,l,p,v.x,v.y)&&g(v.prev,v,v.next)>=0)return!1;v=v.nextZ}return!0}function be(r,t){let e=r,n=!1;do{let i=e.prev,o=e.next.next;Et(i,e,e.next,o,!1)&&E(i,o)&&E(o,i)&&(t.push(i.i,e.i,o.i),it+=Math.abs(g(i,e,o)),V(e),V(e.next),e=r=o,n=!0),e=e.next}while(e!==r);return n?I(e):e}function we(r){let t=r;do{let e=t.next.next;for(;e!==t.prev;){if(t.i!==e.i&&Ce(t,e)){let n=Vt(t,e);t=I(t,t.next),n=I(n,n.next),J.push(n,t);return}e=e.next}t=t.next}while(t!==r)}var q=!1;function Se(r,t,e,n){let i=[];for(let o=0,u=t.length;o<u;o++){let s=t[o]*n,a=o<u-1?t[o+1]*n:r.length,l=Ct(r,s,a,n,!1);l===l.next&&k.add(l),i.push(Te(l))}i.sort(_e),Ae(r.length/n,t.length),Gt(e,e),q=!0;for(let o=0;o<i.length;o++)e=Be(i[o],e);return q=!1,I(e)}function _e(r,t){return r.x-t.x||r.y-t.y||(r.next.y-r.y)/(r.next.x-r.x)-(t.next.y-t.y)/(t.next.x-t.x)}function Be(r,t){let e=Ie(r,t);if(!e)return t;let n=Vt(e,r),i=n.next;Gt(e,i.next),I(n.prev,n);let o=e.prev;return g(o,e,r)===0&&(o.x-e.x)*(r.x-e.x)+(o.y-e.y)*(r.y-e.y)<0?e:I(e,e.next)}var kt=16,b=new Float64Array(0),N=0,tt=[],et=[];function Ae(r,t){let e=Math.ceil((r+2*t)/kt)+t+2;b.length<e*4&&(b=new Float64Array(e*4)),N=0}function Gt(r,t){let e=r;do{let n=N++;tt[n]=e;let i=e.x,o=e.y,u=e.x,s=e.y,a=0;do{let f=e.next;e.z=n,f.x<i&&(i=f.x),f.x>u&&(u=f.x),f.y<o&&(o=f.y),f.y>s&&(s=f.y),e=f}while(++a<kt&&e!==t);et[n]=e;let l=n*4;b[l]=i,b[l+1]=o,b[l+2]=u,b[l+3]=s}while(e!==t)}function Me(r,t){let e=r.z*4;t.x<b[e]&&(b[e]=t.x),t.y<b[e+1]&&(b[e+1]=t.y),t.x>b[e+2]&&(b[e+2]=t.x),t.y>b[e+3]&&(b[e+3]=t.y)}function Ut(r){let t=et[r];for(;t.prev.next!==t;)t=t.next;return et[r]=t,t}function Pt(r){let t=tt[r];for(;t.prev.next!==t;)t=t.next;return tt[r]=t,t}function Ie(r,t){let e=t,n=r.x,i=r.y,o=-1/0,u;if(G(r,e))return e;for(let p=0,m=0;p<N;p++,m+=4){if(i<b[m+1]||i>b[m+3]||b[m]>n||b[m+2]<=o)continue;let h=Ut(p);e=Pt(p);do{if(G(r,e.next))return e.next;if(i<=e.y&&i>=e.next.y&&e.next.y!==e.y){let y=e.x+(i-e.y)*(e.next.x-e.x)/(e.next.y-e.y);if(y<=n&&y>o&&(o=y,u=e.x<e.next.x?e:e.next,y===n))return u}e=e.next}while(e!==h)}if(!u)return null;let s=u.x,a=u.y,l=Math.min(i,a),f=Math.max(i,a),d=1/0;for(let p=0,m=0;p<N;p++,m+=4){if(b[m+2]<s||b[m]>n||b[m+3]<l||b[m+1]>f)continue;let h=Ut(p);e=Pt(p);do{if(n>=e.x&&e.x>=s&&n!==e.x&&Y(i<a?n:o,i,s,a,i<a?o:n,i,e.x,e.y)){let y=Math.abs(i-e.y)/(n-e.x);(E(e,r)||e.y===i&&e.next.y===i&&e.next.x>n)&&(y<d||y===d&&(e.x>u.x||e.x===u.x&&Ue(u,e)))&&(u=e,d=y)}e=e.next}while(e!==h)}return u}function Ue(r,t){return g(r.prev,r,t.prev)<0&&g(t.next,r,r.next)<0}var S=[],U=[],M=new Uint32Array(0),T=new Uint32Array(0),C=new Uint32Array(256);function Pe(r,t,e,n){let i=r,o=0;do i.z=rt(i.x,i.y,t,e,n),S[o++]=i,i=i.next;while(i!==r);ze(o);let u=null;for(let s=0;s<o;s++){let a=S[s];a.prevZ=u,u&&(u.nextZ=a),u=a}u.nextZ=null,S.fill(null,0,o),U.fill(null,0,o)}function ze(r){if(r<=32){for(let t=1;t<r;t++){let e=S[t],n=e.z,i=t-1;for(;i>=0&&S[i].z>n;)S[i+1]=S[i],i--;S[i+1]=e}return}M.length<r&&(M=new Uint32Array(r),T=new Uint32Array(r),U=new Array(r));for(let t=0;t<r;t++)M[t]=S[t].z;j(r,S,M,U,T,0),j(r,U,T,S,M,8),j(r,S,M,U,T,16),j(r,U,T,S,M,24)}function j(r,t,e,n,i,o){C.fill(0);for(let s=0;s<r;s++)C[e[s]>>>o&255]++;let u=0;for(let s=0;s<256;s++){let a=C[s];C[s]=u,u+=a}for(let s=0;s<r;s++){let a=e[s],l=C[a>>>o&255]++;n[l]=t[s],i[l]=a}}function rt(r,t,e,n,i){return r=(r-e)*i|0,t=(t-n)*i|0,r=(r|r<<8)&16711935,r=(r|r<<4)&252645135,r=(r|r<<2)&858993459,r=(r|r<<1)&1431655765,t=(t|t<<8)&16711935,t=(t|t<<4)&252645135,t=(t|t<<2)&858993459,t=(t|t<<1)&1431655765,r|t<<1}function Te(r){let t=r,e=r;do(t.x<e.x||t.x===e.x&&t.y<e.y)&&(e=t),t=t.next;while(t!==r);return e}function Y(r,t,e,n,i,o,u,s){return(i-u)*(t-s)>=(r-u)*(o-s)&&(r-u)*(n-s)>=(e-u)*(t-s)&&(e-u)*(o-s)>=(i-u)*(n-s)}function Ce(r,t){let e=G(r,t)&&g(r.prev,r,r.next)>0&&g(t.prev,t,t.next)>0;return r.next.i!==t.i&&(e||E(r,t)&&E(t,r)&&(g(r.prev,r,t.prev)!==0||g(r,t.prev,t)!==0))&&!ke(r,t)&&(e||Ge(r,t))}function g(r,t,e){return(t.y-r.y)*(e.x-t.x)-(t.x-r.x)*(e.y-t.y)}function G(r,t){return r.x===t.x&&r.y===t.y}function Et(r,t,e,n,i=!0){let o=g(r,t,e),u=g(r,t,n),s=g(e,n,r),a=g(e,n,t);return(o>0&&u<0||o<0&&u>0)&&(s>0&&a<0||s<0&&a>0)?!0:i?!!(o===0&&Z(r,e,t)||u===0&&Z(r,n,t)||s===0&&Z(e,r,n)||a===0&&Z(e,t,n)):!1}function Z(r,t,e){return t.x<=Math.max(r.x,e.x)&&t.x>=Math.min(r.x,e.x)&&t.y<=Math.max(r.y,e.y)&&t.y>=Math.min(r.y,e.y)}function ke(r,t){let e=Math.min(r.x,t.x),n=Math.max(r.x,t.x),i=Math.min(r.y,t.y),o=Math.max(r.y,t.y),u=r;do{let s=u.next;if(u.x>n&&s.x>n||u.x<e&&s.x<e||u.y>o&&s.y>o||u.y<i&&s.y<i){u=s;continue}if(u.i!==r.i&&s.i!==r.i&&u.i!==t.i&&s.i!==t.i&&Et(u,s,r,t))return!0;u=s}while(u!==r);return!1}function E(r,t){return g(r.prev,r,r.next)<0?g(r,t,r.next)>=0&&g(r,r.prev,t)>=0:g(r,t,r.prev)<0||g(r,r.next,t)<0}function Ge(r,t){let e=r,n=!1,i=(r.x+t.x)/2,o=(r.y+t.y)/2;do{let u=e.next;e.y>o!=u.y>o&&i<(u.x-e.x)*(o-e.y)/(u.y-e.y)+e.x&&(n=!n),e=u}while(e!==r);return n}function Vt(r,t){let e=nt(r.i,r.x,r.y),n=nt(t.i,t.x,t.y),i=r.next,o=t.prev;return r.next=t,t.prev=r,e.next=i,i.prev=e,n.next=e,e.prev=n,o.next=n,n.prev=o,n}function zt(r,t,e,n){let i=nt(r,t,e);return n?(i.next=n.next,i.prev=n,n.next.prev=i,n.next=i):(i.prev=i,i.next=i),i}function V(r){r.next.prev=r.prev,r.prev.next=r.next,r.prevZ&&(r.prevZ.nextZ=r.nextZ),r.nextZ&&(r.nextZ.prevZ=r.prevZ),q&&Me(r.prev,r.next)}function nt(r,t,e){return{i:r,x:t,y:e,prev:null,next:null,z:0,prevZ:null,nextZ:null}}function Ee(r,t,e,n){let i=r[t+1],o=0;for(let u=t,s=e-n;u<e;u+=n)o+=(r[s]-r[u])*(r[u+1]-i+(r[s+1]-i)),s=u;return o}var Oe=W.default||W;function ot(r,t,e){if(r)for(let n in r){let i=n.toLocaleLowerCase(),o=t[i];if(o){let u=r[n];n==="header"&&(u=u.replace(/@in\s+[^;]+;\s*/g,"").replace(/@out\s+[^;]+;\s*/g,"")),e&&o.push(`//----${e}----//`),o.push(u)}else yt(`${n} placement hook does not exist in shader`)}}var Ve=/\{\{(.*?)\}\}/g;function st(r){let t={};return(r.match(Ve)?.map(n=>n.replace(/[{()}]/g,""))??[]).forEach(n=>{t[n]=[]}),t}function Dt(r,t){let e,n=/@in\s+([^;]+);/g;for(;(e=n.exec(r))!==null;)t.push(e[1])}function ut(r,t,e=!1){let n=[];Dt(t,n),r.forEach(s=>{s.header&&Dt(s.header,n)});let i=n;e&&i.sort();let o=i.map((s,a)=>`       @location(${a}) ${s},`).join(`
`),u=t.replace(/@in\s+[^;]+;\s*/g,"");return u=u.replace("{{in}}",`
${o}
`),u}function Rt(r,t){let e,n=/@out\s+([^;]+);/g;for(;(e=n.exec(r))!==null;)t.push(e[1])}function De(r){let e=/\b(\w+)\s*:/g.exec(r);return e?e[1]:""}function Re(r){let t=/@.*?\s+/g;return r.replace(t,"")}function $t(r,t){let e=[];Rt(t,e),r.forEach(a=>{a.header&&Rt(a.header,e)});let n=0,i=e.sort().map(a=>a.indexOf("builtin")>-1?a:`@location(${n++}) ${a}`).join(`,
`),o=e.sort().map(a=>`       var ${Re(a)};`).join(`
`),u=`return VSOutput(
            ${e.sort().map(a=>` ${De(a)}`).join(`,
`)});`,s=t.replace(/@out\s+[^;]+;\s*/g,"");return s=s.replace("{{struct}}",`
${i}
`),s=s.replace("{{start}}",`
${o}
`),s=s.replace("{{return}}",`
${u}
`),s}function at(r,t){let e=r;for(let n in t){let i=t[n];i.join(`
`).length?e=e.replace(`{{${n}}}`,`//-----${n} START-----//
${i.join(`
`)}
//----${n} FINISH----//`):e=e.replace(`{{${n}}}`,"")}return e}var A=Object.create(null),lt=new Map,$e=0;function Ft({template:r,bits:t}){let e=jt(r,t);if(A[e])return A[e];let{vertex:n,fragment:i}=Fe(r,t);return A[e]=Zt(n,i,t),A[e]}function Ht({template:r,bits:t}){let e=jt(r,t);return A[e]||(A[e]=Zt(r.vertex,r.fragment,t)),A[e]}function Fe(r,t){let e=t.map(u=>u.vertex).filter(u=>!!u),n=t.map(u=>u.fragment).filter(u=>!!u),i=ut(e,r.vertex,!0);i=$t(e,i);let o=ut(n,r.fragment,!0);return{vertex:i,fragment:o}}function jt(r,t){return t.map(e=>(lt.has(e)||lt.set(e,$e++),lt.get(e))).sort((e,n)=>e-n).join("-")+r.vertex+r.fragment}function Zt(r,t,e){let n=st(r),i=st(t);return e.forEach(o=>{ot(o.vertex,n,o.name),ot(o.fragment,i,o.name)}),{vertex:at(r,n),fragment:at(t,i)}}var Nt=`
    @in aPosition: vec2<f32>;
    @in aUV: vec2<f32>;

    @out @builtin(position) vPosition: vec4<f32>;
    @out vUV : vec2<f32>;
    @out vColor : vec4<f32>;

    {{header}}

    struct VSOutput {
        {{struct}}
    };

    @vertex
    fn main( {{in}} ) -> VSOutput {

        var worldTransformMatrix = globalUniforms.uWorldTransformMatrix;
        var modelMatrix = mat3x3<f32>(
            1.0, 0.0, 0.0,
            0.0, 1.0, 0.0,
            0.0, 0.0, 1.0
          );
        var position = aPosition;
        var uv = aUV;

        {{start}}

        vColor = vec4<f32>(1., 1., 1., 1.);

        {{main}}

        vUV = uv;

        var modelViewProjectionMatrix = globalUniforms.uProjectionMatrix * worldTransformMatrix * modelMatrix;

        vPosition =  vec4<f32>((modelViewProjectionMatrix *  vec3<f32>(position, 1.0)).xy, 0.0, 1.0);

        vColor *= globalUniforms.uWorldColorAlpha;

        {{end}}

        {{return}}
    };
`,Yt=`
    @in vUV : vec2<f32>;
    @in vColor : vec4<f32>;

    {{header}}

    @fragment
    fn main(
        {{in}}
      ) -> @location(0) vec4<f32> {

        {{start}}

        var outColor:vec4<f32>;

        {{main}}

        var finalColor:vec4<f32> = outColor * vColor;

        {{end}}

        return finalColor;
      };
`,Wt=`
    in vec2 aPosition;
    in vec2 aUV;

    out vec4 vColor;
    out vec2 vUV;

    {{header}}

    void main(void){

        mat3 worldTransformMatrix = uWorldTransformMatrix;
        mat3 modelMatrix = mat3(
            1.0, 0.0, 0.0,
            0.0, 1.0, 0.0,
            0.0, 0.0, 1.0
          );
        vec2 position = aPosition;
        vec2 uv = aUV;

        {{start}}

        vColor = vec4(1.);

        {{main}}

        vUV = uv;

        mat3 modelViewProjectionMatrix = uProjectionMatrix * worldTransformMatrix * modelMatrix;

        gl_Position = vec4((modelViewProjectionMatrix * vec3(position, 1.0)).xy, 0.0, 1.0);

        vColor *= uWorldColorAlpha;

        {{end}}
    }
`,Xt=`

    in vec4 vColor;
    in vec2 vUV;

    out vec4 finalColor;

    {{header}}

    void main(void) {

        {{start}}

        vec4 outColor;

        {{main}}

        finalColor = outColor * vColor;

        {{end}}
    }
`;var Kt={name:"global-uniforms-bit",vertex:{header:`
        struct GlobalUniforms {
            uProjectionMatrix:mat3x3<f32>,
            uWorldTransformMatrix:mat3x3<f32>,
            uWorldColorAlpha: vec4<f32>,
            uResolution: vec2<f32>,
        }

        @group(0) @binding(0) var<uniform> globalUniforms : GlobalUniforms;
        `}},pr={name:"global-uniforms-ubo-bit",vertex:{header:`
          uniform globalUniforms {
            mat3 uProjectionMatrix;
            mat3 uWorldTransformMatrix;
            vec4 uWorldColorAlpha;
            vec2 uResolution;
          };
        `}},Qt={name:"global-uniforms-bit",vertex:{header:`
          uniform mat3 uProjectionMatrix;
          uniform mat3 uWorldTransformMatrix;
          uniform vec4 uWorldColorAlpha;
          uniform vec2 uResolution;
        `}};function Lt({bits:r,name:t}){let e=Ft({template:{fragment:Yt,vertex:Nt},bits:[Kt,...r]});return _t.from({name:t,vertex:{source:e.vertex,entryPoint:"main"},fragment:{source:e.fragment,entryPoint:"main"}})}function Jt({bits:r,name:t}){return new St({name:t,...Ht({template:{vertex:Wt,fragment:Xt},bits:[Qt,...r]})})}var Ot={name:"color-bit",vertex:{header:`
            @in aColor: vec4<f32>;
        `,main:`
            vColor *= vec4<f32>(aColor.rgb * aColor.a, aColor.a);
        `}},qt={name:"color-bit",vertex:{header:`
            in vec4 aColor;
        `,main:`
            vColor *= vec4(aColor.rgb * aColor.a, aColor.a);
        `}};var ct={};function He(r){let t=[];if(r===1)t.push("@group(1) @binding(0) var textureSource1: texture_2d<f32>;"),t.push("@group(1) @binding(1) var textureSampler1: sampler;");else{let e=0;for(let n=0;n<r;n++)t.push(`@group(1) @binding(${e++}) var textureSource${n+1}: texture_2d<f32>;`),t.push(`@group(1) @binding(${e++}) var textureSampler${n+1}: sampler;`)}return t.join(`
`)}function je(r){let t=[];if(r===1)t.push("outColor = textureSampleGrad(textureSource1, textureSampler1, vUV, uvDx, uvDy);");else{t.push("switch vTextureId {");for(let e=0;e<r;e++)e===r-1?t.push("  default:{"):t.push(`  case ${e}:{`),t.push(`      outColor = textureSampleGrad(textureSource${e+1}, textureSampler${e+1}, vUV, uvDx, uvDy);`),t.push("      break;}");t.push("}")}return t.join(`
`)}function te(r){return ct[r]||(ct[r]={name:"texture-batch-bit",vertex:{header:`
                @in aTextureIdAndRound: vec2<u32>;
                @out @interpolate(flat) vTextureId : u32;
            `,main:`
                vTextureId = aTextureIdAndRound.y;
            `,end:`
                if(aTextureIdAndRound.x == 1)
                {
                    vPosition = vec4<f32>(roundPixels(vPosition.xy, globalUniforms.uResolution), vPosition.zw);
                }
            `},fragment:{header:`
                @in @interpolate(flat) vTextureId: u32;

                ${He(r)}
            `,main:`
                var uvDx = dpdx(vUV);
                var uvDy = dpdy(vUV);

                ${je(r)}
            `}}),ct[r]}var ft={};function Ze(r){let t=[];for(let e=0;e<r;e++)e>0&&t.push("else"),e<r-1&&t.push(`if(vTextureId < ${e}.5)`),t.push("{"),t.push(`	outColor = texture(uTextures[${e}], vUV);`),t.push("}");return t.join(`
`)}function ee(r){return ft[r]||(ft[r]={name:"texture-batch-bit",vertex:{header:`
                in vec2 aTextureIdAndRound;
                out float vTextureId;

            `,main:`
                vTextureId = aTextureIdAndRound.y;
            `,end:`
                if(aTextureIdAndRound.x == 1.)
                {
                    gl_Position.xy = roundPixels(gl_Position.xy, uResolution);
                }
            `},fragment:{header:`
                in float vTextureId;

                uniform sampler2D uTextures[${r}];

            `,main:`

                ${Ze(r)}
            `}}),ft[r]}var re={name:"round-pixels-bit",vertex:{header:`
            fn roundPixels(position: vec2<f32>, targetSize: vec2<f32>) -> vec2<f32>
            {
                return (floor(((position * 0.5 + 0.5) * targetSize) + 0.5) / targetSize) * 2.0 - 1.0;
            }
        `}},ne={name:"round-pixels-bit",vertex:{header:`
            vec2 roundPixels(vec2 position, vec2 targetSize)
            {
                return (floor(((position * 0.5 + 0.5) * targetSize) + 0.5) / targetSize) * 2.0 - 1.0;
            }
        `}};var D=class{constructor(t){typeof t=="number"?this.rawBinaryData=new ArrayBuffer(t):t instanceof Uint8Array?this.rawBinaryData=t.buffer:this.rawBinaryData=t,this.uint32View=new Uint32Array(this.rawBinaryData),this.float32View=new Float32Array(this.rawBinaryData),this.size=this.rawBinaryData.byteLength}get int8View(){return this._int8View||(this._int8View=new Int8Array(this.rawBinaryData)),this._int8View}get uint8View(){return this._uint8View||(this._uint8View=new Uint8Array(this.rawBinaryData)),this._uint8View}get int16View(){return this._int16View||(this._int16View=new Int16Array(this.rawBinaryData)),this._int16View}get int32View(){return this._int32View||(this._int32View=new Int32Array(this.rawBinaryData)),this._int32View}get float64View(){return this._float64Array||(this._float64Array=new Float64Array(this.rawBinaryData)),this._float64Array}get bigUint64View(){return this._bigUint64Array||(this._bigUint64Array=new BigUint64Array(this.rawBinaryData)),this._bigUint64Array}view(t){return this[`${t}View`]}destroy(){this.rawBinaryData=null,this.uint32View=null,this.float32View=null,this.uint16View=null,this._int8View=null,this._uint8View=null,this._int16View=null,this._int32View=null,this._float64Array=null,this._bigUint64Array=null}static sizeOf(t){switch(t){case"int8":case"uint8":return 1;case"int16":case"uint16":return 2;case"int32":case"uint32":case"float32":return 4;default:throw new Error(`${t} isn't a valid view type`)}}};function ht(r,t,e,n){if(e??(e=0),n??(n=Math.min(r.byteLength-e,t.byteLength)),!(e&7)&&!(n&7)){let i=n/8;new Float64Array(t,0,i).set(new Float64Array(r,e,i))}else if(!(e&3)&&!(n&3)){let i=n/4;new Float32Array(t,0,i).set(new Float32Array(r,e,i))}else new Uint8Array(t).set(new Uint8Array(r,e,n))}var ie={normal:"normal-npm",add:"add-npm",screen:"screen-npm"},Ne=(r=>(r[r.DISABLED=0]="DISABLED",r[r.RENDERING_MASK_ADD=1]="RENDERING_MASK_ADD",r[r.MASK_ACTIVE=2]="MASK_ACTIVE",r[r.INVERSE_MASK_ACTIVE=3]="INVERSE_MASK_ACTIVE",r[r.RENDERING_MASK_REMOVE=4]="RENDERING_MASK_REMOVE",r[r.NONE=5]="NONE",r))(Ne||{});function xt(r,t){return t.alphaMode==="no-premultiply-alpha"&&ie[r]||r}var Ye=["precision mediump float;","void main(void){","float test = 0.1;","%forloop%","gl_FragColor = vec4(0.0);","}"].join(`
`);function We(r){let t="";for(let e=0;e<r;++e)e>0&&(t+=`
else `),e<r-1&&(t+=`if(test == ${e}.0){}`);return t}function oe(r,t){if(r===0)throw new Error("Invalid value of `0` passed to `checkMaxIfStatementsInShader`");let e=t.createShader(t.FRAGMENT_SHADER);try{for(;;){let n=Ye.replace(/%forloop%/gi,We(r));if(t.shaderSource(e,n),t.compileShader(e),!t.getShaderParameter(e,t.COMPILE_STATUS))r=r/2|0;else break}}finally{t.deleteShader(e)}return r}var P=null;function se(){if(P)return P;let r=wt();return P=r.getParameter(r.MAX_TEXTURE_IMAGE_UNITS),P=oe(P,r),r.getExtension("WEBGL_lose_context")?.loseContext(),P}var X=class{constructor(){this.ids=Object.create(null),this.textures=[],this.count=0}clear(){for(let t=0;t<this.count;t++){let e=this.textures[t];this.textures[t]=null,this.ids[e.uid]=null}this.count=0}};var pt=class{constructor(){this.renderPipeId="batch",this.action="startBatch",this.start=0,this.size=0,this.textures=new X,this.blendMode="normal",this.topology="triangle-strip",this.canBundle=!0}destroy(){this.textures=null,this.gpuBindGroup=null,this.bindGroup=null,this.batcher=null,this.elements=null}},$=[],K=0;bt.register({clear:()=>{if($.length>0)for(let r of $)r&&r.destroy();$.length=0,K=0}});function ue(){return K>0?$[--K]:new pt}function ae(r){r.elements=null,$[K++]=r}var R=0,le=class ce{constructor(t){this.uid=vt("batcher"),this.dirty=!0,this.batchIndex=0,this.batches=[],this._elements=[],t={...ce.defaultOptions,...t},t.maxTextures||(gt("v8.8.0","maxTextures is a required option for Batcher now, please pass it in the options"),t.maxTextures=se());let{maxTextures:e,attributesInitialSize:n,indicesInitialSize:i}=t;this.attributeBuffer=new D(n*4),this.indexBuffer=new Uint16Array(i),this.maxTextures=e}begin(){this.elementSize=0,this.elementStart=0,this.indexSize=0,this.attributeSize=0;for(let t=0;t<this.batchIndex;t++)ae(this.batches[t]);this.batchIndex=0,this._batchIndexStart=0,this._batchIndexSize=0,this.dirty=!0}add(t){this._elements[this.elementSize++]=t,t._indexStart=this.indexSize,t._attributeStart=this.attributeSize,t._batcher=this,this.indexSize+=t.indexSize,this.attributeSize+=t.attributeSize*this.vertexSize}checkAndUpdateTexture(t,e){let n=t._batch.textures.ids[e._source.uid];return!n&&n!==0?!1:(t._textureId=n,t.texture=e,!0)}updateElement(t){this.dirty=!0;let e=this.attributeBuffer;t.packAsQuad?this.packQuadAttributes(t,e.float32View,e.uint32View,t._attributeStart,t._textureId):this.packAttributes(t,e.float32View,e.uint32View,t._attributeStart,t._textureId)}break(t){let e=this._elements;if(!e[this.elementStart])return;let n=ue(),i=n.textures;i.clear();let o=e[this.elementStart],u=xt(o.blendMode,o.texture._source),s=o.topology;this.attributeSize*4>this.attributeBuffer.size&&this._resizeAttributeBuffer(this.attributeSize*4),this.indexSize>this.indexBuffer.length&&this._resizeIndexBuffer(this.indexSize);let a=this.attributeBuffer.float32View,l=this.attributeBuffer.uint32View,f=this.indexBuffer,d=this._batchIndexSize,p=this._batchIndexStart,m="startBatch",h=[],y=this.maxTextures;for(let w=this.elementStart;w<this.elementSize;++w){let c=e[w];e[w]=null;let x=c.texture._source,v=xt(c.blendMode,x),_=u!==v||s!==c.topology;if(x._batchTick===R&&!_){c._textureId=x._textureBindLocation,d+=c.indexSize,c.packAsQuad?(this.packQuadAttributes(c,a,l,c._attributeStart,c._textureId),this.packQuadIndex(f,c._indexStart,c._attributeStart/this.vertexSize)):(this.packAttributes(c,a,l,c._attributeStart,c._textureId),this.packIndex(c,f,c._indexStart,c._attributeStart/this.vertexSize)),c._batch=n,h.push(c);continue}x._batchTick=R,(i.count>=y||_)&&(this._finishBatch(n,p,d-p,i,u,s,t,m,h),m="renderBatch",p=d,u=v,s=c.topology,n=ue(),i=n.textures,i.clear(),h=[],++R),c._textureId=x._textureBindLocation=i.count,i.ids[x.uid]=i.count,i.textures[i.count++]=x,c._batch=n,h.push(c),d+=c.indexSize,c.packAsQuad?(this.packQuadAttributes(c,a,l,c._attributeStart,c._textureId),this.packQuadIndex(f,c._indexStart,c._attributeStart/this.vertexSize)):(this.packAttributes(c,a,l,c._attributeStart,c._textureId),this.packIndex(c,f,c._indexStart,c._attributeStart/this.vertexSize))}i.count>0&&(this._finishBatch(n,p,d-p,i,u,s,t,m,h),p=d,++R),this.elementStart=this.elementSize,this._batchIndexStart=p,this._batchIndexSize=d}_finishBatch(t,e,n,i,o,u,s,a,l){t.gpuBindGroup=null,t.bindGroup=null,t.action=a,t.batcher=this,t.textures=i,t.blendMode=o,t.topology=u,t.start=e,t.size=n,t.elements=l,++R,this.batches[this.batchIndex++]=t,s.add(t)}finish(t){this.break(t)}ensureAttributeBuffer(t){t*4<=this.attributeBuffer.size||this._resizeAttributeBuffer(t*4)}ensureIndexBuffer(t){t<=this.indexBuffer.length||this._resizeIndexBuffer(t)}_resizeAttributeBuffer(t){let e=Math.max(t,this.attributeBuffer.size*2),n=new D(e);ht(this.attributeBuffer.rawBinaryData,n.rawBinaryData),this.attributeBuffer=n}_resizeIndexBuffer(t){let e=this.indexBuffer,n=Math.max(t,e.length*1.5);n+=n%2;let i=n>65535?new Uint32Array(n):new Uint16Array(n);if(i.BYTES_PER_ELEMENT!==e.BYTES_PER_ELEMENT)for(let o=0;o<e.length;o++)i[o]=e[o];else ht(e.buffer,i.buffer);this.indexBuffer=i}packQuadIndex(t,e,n){t[e]=n+0,t[e+1]=n+1,t[e+2]=n+2,t[e+3]=n+0,t[e+4]=n+2,t[e+5]=n+3}packIndex(t,e,n,i){let o=t.indices,u=t.indexSize,s=t.indexOffset,a=t.attributeOffset;for(let l=0;l<u;l++)e[n++]=i+o[l+s]-a}destroy(t={}){if(this.batches!==null){for(let e=0;e<this.batchIndex;e++)ae(this.batches[e]);this.batches=null,this.geometry.destroy(!0),this.geometry=null,t.shader&&(this.shader?.destroy(),this.shader=null);for(let e=0;e<this._elements.length;e++)this._elements[e]&&(this._elements[e]._batch=null);this._elements=null,this.indexBuffer=null,this.attributeBuffer.destroy(),this.attributeBuffer=null}}};le.defaultOptions={maxTextures:null,attributesInitialSize:4,indicesInitialSize:6};var fe=le;var Xe=new Float32Array(1),Ke=new Uint32Array(1),Q=class extends Mt{constructor(){let e=new L({data:Xe,label:"attribute-batch-buffer",usage:z.VERTEX|z.COPY_DST,shrinkToFit:!1}),n=new L({data:Ke,label:"index-batch-buffer",usage:z.INDEX|z.COPY_DST,shrinkToFit:!1}),i=24;super({attributes:{aPosition:{buffer:e,format:"float32x2",stride:i,offset:0},aUV:{buffer:e,format:"float32x2",stride:i,offset:8},aColor:{buffer:e,format:"unorm8x4",stride:i,offset:16},aTextureIdAndRound:{buffer:e,format:"uint16x2",stride:i,offset:20}},indexBuffer:n})}};var he={};function xe(r){let t=he[r];if(t)return t;let e=new Int32Array(r);for(let n=0;n<r;n++)e[n]=n;return t=he[r]=new Bt({uTextures:{value:e,type:"i32",size:r}},{isStatic:!0}),t}var F=class extends At{constructor(t){let e=Jt({name:"batch",bits:[qt,ee(t),ne]}),n=Lt({name:"batch",bits:[Ot,te(t),re]});super({glProgram:e,gpuProgram:n,resources:{batchSamplers:xe(t)}}),this.maxTextures=t}};var H=null,pe=class me extends fe{constructor(t){super(t),this.geometry=new Q,this.name=me.extension.name,this.vertexSize=6,H??(H=new F(t.maxTextures)),this.shader=H}packAttributes(t,e,n,i,o){let u=o<<16|t.roundPixels&65535,s=t.transform,a=s.a,l=s.b,f=s.c,d=s.d,p=s.tx,m=s.ty,{positions:h,uvs:y}=t,w=t.color,c=t.attributeOffset,B=c+t.attributeSize;for(let x=c;x<B;x++){let v=x*2,_=h[v],mt=h[v+1];e[i++]=a*_+f*mt+p,e[i++]=d*mt+l*_+m,e[i++]=y[v],e[i++]=y[v+1],n[i++]=w,n[i++]=u}}packQuadAttributes(t,e,n,i,o){let u=t.texture,s=t.transform,a=s.a,l=s.b,f=s.c,d=s.d,p=s.tx,m=s.ty,h=t.bounds,y=h.maxX,w=h.minX,c=h.maxY,B=h.minY,x=u.uvs,v=t.color,_=o<<16|t.roundPixels&65535;e[i+0]=a*w+f*B+p,e[i+1]=d*B+l*w+m,e[i+2]=x.x0,e[i+3]=x.y0,n[i+4]=v,n[i+5]=_,e[i+6]=a*y+f*B+p,e[i+7]=d*B+l*y+m,e[i+8]=x.x1,e[i+9]=x.y1,n[i+10]=v,n[i+11]=_,e[i+12]=a*y+f*c+p,e[i+13]=d*c+l*y+m,e[i+14]=x.x2,e[i+15]=x.y2,n[i+16]=v,n[i+17]=_,e[i+18]=a*w+f*c+p,e[i+19]=d*c+l*w+m,e[i+20]=x.x3,e[i+21]=x.y3,n[i+22]=v,n[i+23]=_}_updateMaxTextures(t){this.shader.maxTextures!==t&&(H=new F(t),this.shader=H)}destroy(){this.shader=null,super.destroy()}};pe.extension={type:[dt.Batcher],name:"default"};var an=pe;var de=class{constructor(t){this.items=Object.create(null);let{renderer:e,type:n,onUnload:i,priority:o,name:u}=t;this._renderer=e,e.gc.addResourceHash(this,"items",n,o??0),this._onUnload=i,this.name=u}add(t){return this.items[t.uid]?!1:(this.items[t.uid]=t,t.once("unload",this.remove,this),t._gcLastUsed=this._renderer.gc.now,!0)}remove(t,...e){if(!this.items[t.uid])return;let n=t._gpuData[this._renderer.uid];n&&(this._onUnload?.(t,...e),t.off("unload",this.remove,this),n.destroy(),t._gpuData[this._renderer.uid]=null,this.items[t.uid]=null)}removeAll(...t){Object.values(this.items).forEach(e=>e&&this.remove(e,...t))}destroy(...t){this.removeAll(...t),this.items=Object.create(null),this._renderer=null,this._onUnload=null}};export{Oe as a,ot as b,st as c,ut as d,$t as e,at as f,Ft as g,Ht as h,Nt as i,Yt as j,Wt as k,Xt as l,Kt as m,pr as n,Qt as o,Lt as p,Jt as q,Ot as r,qt as s,te as t,ee as u,re as v,ne as w,D as x,ht as y,ie as z,Ne as A,xt as B,oe as C,se as D,X as E,pt as F,fe as G,Q as H,xe as I,F as J,an as K,de as L};
