/* Local Bedrock geometry renderer for the design review; the game is not involved. */
(() => {
'use strict';
const assets=window.CINEMATIC_MODELS;
const W=1200,H=675,D=Math.PI/180,Z=[0,0,0],ONE=[1,1,1];
const canvas=document.createElement('canvas');canvas.width=W;canvas.height=H;
const gl=canvas.getContext('webgl',{alpha:true,antialias:true,preserveDrawingBuffer:true});
if(!gl){window.CinematicModels={available:false};return;}
function shader(type,source){const s=gl.createShader(type);gl.shaderSource(s,source);gl.compileShader(s);if(!gl.getShaderParameter(s,gl.COMPILE_STATUS))throw Error(gl.getShaderInfoLog(s));return s;}
const program=gl.createProgram();
gl.attachShader(program,shader(gl.VERTEX_SHADER,`attribute vec3 p;attribute vec2 uv;attribute float shade;varying vec2 v;varying float l;void main(){gl_Position=vec4(p,1.);v=uv;l=shade;}`));
gl.attachShader(program,shader(gl.FRAGMENT_SHADER,`precision mediump float;uniform sampler2D tex;uniform sampler2D emission;uniform float lightmap;uniform vec3 tint;varying vec2 v;varying float l;void main(){vec4 c=texture2D(tex,v);if(c.a<.35)discard;vec4 e=texture2D(emission,v);vec3 color=mix(c.rgb*l*tint,e.rgb,lightmap*e.a*.75);gl_FragColor=vec4(color,1.);}`));
gl.linkProgram(program);if(!gl.getProgramParameter(program,gl.LINK_STATUS))throw Error(gl.getProgramInfoLog(program));
gl.useProgram(program);gl.enable(gl.DEPTH_TEST);gl.depthFunc(gl.LEQUAL);gl.clearColor(0,0,0,0);
const buffer=gl.createBuffer();gl.bindBuffer(gl.ARRAY_BUFFER,buffer);
for(const [n,len,offset] of [['p',3,0],['uv',2,12],['shade',1,20]]){const loc=gl.getAttribLocation(program,n);gl.enableVertexAttribArray(loc);gl.vertexAttribPointer(loc,len,gl.FLOAT,false,24,offset);}
const u=n=>gl.getUniformLocation(program,n);gl.uniform1i(u('tex'),0);gl.uniform1i(u('emission'),1);
const texTint=u('tint'),lightmap=u('lightmap');
function texture(image){const tex=gl.createTexture();gl.bindTexture(gl.TEXTURE_2D,tex);gl.texImage2D(gl.TEXTURE_2D,0,gl.RGBA,gl.RGBA,gl.UNSIGNED_BYTE,image);for(const p of [gl.TEXTURE_MIN_FILTER,gl.TEXTURE_MAG_FILTER])gl.texParameteri(gl.TEXTURE_2D,p,gl.NEAREST);for(const p of [gl.TEXTURE_WRAP_S,gl.TEXTURE_WRAP_T])gl.texParameteri(gl.TEXTURE_2D,p,gl.CLAMP_TO_EDGE);return tex;}
const add=(a,b)=>a.map((v,i)=>v+b[i]),sub=(a,b)=>a.map((v,i)=>v-b[i]);
const lerp=(a,b,t)=>a+(b-a)*t;
function euler([x,y,z]){const a=Math.cos(x*D),b=Math.sin(x*D),c=Math.cos(y*D),d=Math.sin(y*D),e=Math.cos(z*D),f=Math.sin(z*D);return [c*e,b*d*e-a*f,a*d*e+b*f,c*f,b*d*f+a*e,a*d*f-b*e,-d,b*c,a*c];}
// Cobblemon negates X and Z when baking Bedrock geometry into Minecraft parts.
const fromPart=([x,y,z])=>[-x,y,-z];
const mv=(m,v)=>[m[0]*v[0]+m[1]*v[1]+m[2]*v[2],m[3]*v[0]+m[4]*v[1]+m[5]*v[2],m[6]*v[0]+m[7]*v[1]+m[8]*v[2]];
const mm=(a,b)=>a.map((_,i)=>{const r=i-i%3,c=i%3;return a[r]*b[c]+a[r+1]*b[c+3]+a[r+2]*b[c+6];});
const pivotRotation=(r,s=ONE)=>euler(r).map((x,i)=>x*s[i%3]);
function cubeFaces(c,b,tw,th){
 const [ox,oy,oz]=c.origin,[dx,dy,dz]=c.size,n=c.inflate||0;
 const x=Math.min(ox,ox+dx)-n,X=Math.max(ox,ox+dx)+n,y=Math.min(oy,oy+dy)-n,Y=Math.max(oy,oy+dy)+n,z=Math.min(oz,oz+dz)-n,T=Math.max(oz,oz+dz)+n;
 if(X<x||Y<y||T<z)return [];
 const corners=[[x,y,z],[X,y,z],[X,Y,z],[x,Y,z],[x,y,T],[X,y,T],[X,Y,T],[x,Y,T]];
 const rotationMatrix=c.rotation&&euler(fromPart(c.rotation));
 if(rotationMatrix){const p=c.pivot||[(x+X)/2,(y+Y)/2,(z+T)/2];for(let i=0;i<8;i++)corners[i]=add(p,mv(rotationMatrix,sub(corners[i],p)));}
 const [a,h,d]=[dx,dy,dz].map(v=>Math.floor(Math.abs(v)+.000001));const uv=c.uv||[0,0];const [u,v]=Array.isArray(uv)?uv:[0,0];
 const faces=[['north',[0,1,2,3],[u+d,v+d,a,h],0],['south',[5,4,7,6],[u+d+a+d,v+d,a,h],0],['west',[4,0,3,7],[u,v+d,d,h],1],['east',[1,5,6,2],[u+d+a,v+d,d,h],1],['up',[3,2,6,7],[u+d,v,a,d],2],['down',[4,5,1,0],[u+d+a,v,a,d],2]];
 return faces.flatMap(([name,bits,rect,axis])=>{
  if(Array.isArray(uv)&&(axis===0?(!a||!h):axis===1?(!d||!h):(!a||!d)))return [];
  let rotation=0,mirror=c.mirror??b.mirror;
  if(!Array.isArray(uv)){const f=uv[name];if(!f)return [];rect=[...f.uv,...(f.uv_size||rect.slice(2))];rotation=Math.round((f.uv_rotation||0)/90);}
  else if(mirror&&(name==='east'||name==='west'))rect=faces.find(f=>f[0]===(name==='east'?'west':'east'))[2];
  let [ux,uy,uw,uh]=rect;const inset=(v,n)=>v+Math.sign(n)*.014;const U=ux+uw,V=uy+uh;ux=inset(ux,uw);uy=inset(uy,uh);
  let coord=[[ux,V],[U,V],[U,uy],[ux,uy]];if(mirror)coord=[coord[1],coord[0],coord[3],coord[2]];
  if(name==='up')coord=[coord[3],coord[2],coord[1],coord[0]];
  if(name==='down')coord=[coord[3],coord[2],coord[1],coord[0]];
  const points=bits.map(i=>corners[i]);let norm=axis===0?[0,0,name==='north'?-1:1]:axis===1?[name==='west'?-1:1,0,0]:[0,name==='up'?1:-1,0];
  if(rotationMatrix)norm=mv(rotationMatrix,norm);
  return [{points,uv:coord.map((_,i)=>{const [x,y]=coord[(i+rotation)%4];return [x/tw,y/th];}),norm}];
 });
}
// MoLang arithmetic subset used by these specific asset clips. No dynamic JS evaluation.
const compiled=new Map();const math={sin:x=>Math.sin(x*D),cos:x=>Math.cos(x*D),abs:Math.abs,sqrt:Math.sqrt,pow:Math.pow,clamp:(x,a,b)=>Math.min(b,Math.max(a,x)),min:Math.min,max:Math.max,mod:(x,y)=>x%y,lerp,floor:Math.floor,ceil:Math.ceil,pi:()=>Math.PI};
function compile(source){
 if(compiled.has(source))return compiled.get(source);
 const tokens=source.toLowerCase().match(/(?:\d*\.\d+|\d+\.?\d*)(?:e[+-]?\d+)?|[a-z_][a-z_.0-9]*|[+\-*/%(),]/g)||[];let i=0;
 function primary(){const v=tokens[i++];if(v==='-'||v==='+'){const f=primary();return t=>v==='-'?-f(t):f(t);}if(v==='('){const f=expr();if(tokens[i++]!==')')throw Error(source);return f;}if(v&&/^\d|^\./.test(v))return ()=>Number(v);if(/^(q|query)\.(anim_time|life_time)$/.test(v))return t=>t;const f=math[v?.replace(/^math\./,'')];if(f){if(tokens[i]!=='(')return ()=>f();i++;const terms=[];if(tokens[i]!==')'){terms.push(expr());while(tokens[i]===','){i++;terms.push(expr());}}if(tokens[i++]!==')')throw Error(source);return t=>f(...terms.map(a=>a(t)));}throw Error(source);}
 function term(){let a=primary();while(['*','/','%'].includes(tokens[i])){const op=tokens[i++],l=a,r=primary();a=t=>op==='*'?l(t)*r(t):op==='/'?l(t)/r(t):l(t)%r(t);}return a;}
 function expr(){let a=term();while(['+','-'].includes(tokens[i])){const op=tokens[i++],l=a,r=term();a=t=>op==='+'?l(t)+r(t):l(t)-r(t);}return a;}
 let fn;try{fn=expr();if(i!==tokens.length)throw Error(source);}catch{fn=()=>NaN;}
 compiled.set(source,fn);return fn;
}
function vec(v,t,f){if(v===undefined)return [f,f,f];const arr=Array.isArray(v)?v:[v,v,v];return arr.map(a=>{const n=typeof a==='number'?a:typeof a==='string'?compile(a)(t):NaN;return Number.isFinite(n)?n:f;});}
const cat=(a,b,c,d,t)=>.5*((2*b)+(-a+c)*t+(2*a-5*b+4*c-d)*t*t+(-a+3*b-3*c+d)*t*t*t);
function channel(data,t,f){
 const k=data?.keyframes;
 if(!k)return vec(data,t,f);
 if(!k.length)return [f,f,f];const val=(entry,pre)=>vec(entry[1]?.[pre?'pre':'post']??entry[1]?.[pre?'post':'pre']??entry[1],t,f);
 if(t<k[0][0])return val(k[0],true);if(t>=k.at(-1)[0])return val(k.at(-1),false);let i=0;while(t>=k[i+1][0])i++;const q=(t-k[i][0])/(k[i+1][0]-k[i][0]),v=val(k[i],false),w=val(k[i+1],true);
 if(k[i+1][1]?.lerp_mode==='catmullrom'){const a=val(k[Math.max(0,i-1)],false),d=val(k[Math.min(k.length-1,i+2)],true);return v.map((x,j)=>cat(a[j],x,w[j],d[j],q));}
 return v.map((x,j)=>lerp(x,w[j],q));
}
function track(animation){if(!animation)return null;return {...animation,bones:Object.fromEntries(Object.entries(animation.bones||{}).map(([name,channels])=>[name,Object.fromEntries(Object.entries(channels).map(([k,v])=>[k,v&&typeof v==='object'&&!Array.isArray(v)?{keyframes:Object.entries(v).map(([t,a])=>[Number(t),a]).sort((a,b)=>a[0]-b[0])}:v]))]))};}
function player(){
 const b=(name,pivot,origin,size,uv,shell)=>({name,pivot,cubes:[{origin,size,uv},{origin,size,uv:shell,inflate:name==='head'?.5:.25}]});
 return {description:{texture_width:64,texture_height:64},bones:[
 b('head',[0,24,0],[-4,24,-4],[8,8,8],[0,0],[32,0]),b('body',[0,24,0],[-4,12,-2],[8,12,4],[16,16],[16,32]),
 b('right_arm',[-5,22,0],[-8,12,-2],[4,12,4],[40,16],[40,32]),b('left_arm',[5,22,0],[4,12,-2],[4,12,4],[32,48],[48,48]),
 b('right_leg',[-2,12,0],[-4,0,-2],[4,12,4],[0,16],[0,32]),b('left_leg',[2,12,0],[0,0,-2],[4,12,4],[16,48],[0,48])]};
}
assets.skin.geo=player();
const ready=Promise.all(Object.entries(assets).map(async ([key,a])=>{
 const load=src=>new Promise((resolve,reject)=>{const img=new Image();img.onload=()=>resolve(img);img.onerror=reject;img.src=src;});
 a.image=await load(a.texture);if(!a.geo)return;
 a.gl=texture(a.image);if(a.emissive)a.glow=texture(await load(a.emissive));
 a.anim=Object.fromEntries(Object.entries(a.animations||{}).map(([k,v])=>[k,track(v)]));
 const {texture_width:w,texture_height:h}=a.geo.description;
 a.bones=a.geo.bones.map(b=>({...b,faces:(b.cubes||[]).flatMap(c=>cubeFaces(c,b,w,h))}));a.count=a.bones.reduce((n,b)=>n+b.faces.length,0);
}));
function construct(a,time,opt){
 const local=new Map(),camera=euler([opt.pitch??8,opt.yaw??-18,0]);
 const idle=Object.values(a.anim||{}).find((_,i)=>Object.keys(a.anim)[i].includes('idle'));
 const clip=Object.entries(a.anim||{}).find(([key])=>key.includes('cry'))?.[1];const cry=opt.cry;
 const drawCry=clip&&cry>=0&&cry<=(clip.animation_length||1.5);
 const idleAt=idle?.animation_length&&idle.loop?time%idle.animation_length:time;
 for(const b of a.bones){
  const p=b.pivot||Z;let rot=[...(b.rotation||Z)],pos=[0,0,0],size=[1,1,1];
  for(const [anim,u,weight] of [[idle,idleAt,1],[drawCry?clip:null,cry,1]]){
   const ch=anim?.bones[b.name];if(!ch)continue;
   rot=add(rot,channel(ch.rotation,u,0).map(v=>v*weight));pos=add(pos,channel(ch.position,u,0).map(v=>v*weight));size=size.map((v,i)=>v*channel(ch.scale,u,1)[i]);
  }
  rot=add(fromPart(rot),opt.pose?.[b.name]||Z);const m=pivotRotation(rot,size),shift=sub(add(p,fromPart(pos)),mv(m,p));
  const parent=local.get(b.parent);local.set(b.name,parent?{m:mm(parent.m,m),v:add(parent.v,mv(parent.m,shift))}:{m,v:shift});
 }
 return {local,camera};
}
function submit(a,rig,opt){
 const x=opt.x??600,y=opt.y??482,k=opt.size??8,offset=opt.offset||Z;const out=new Float32Array(a.count*36);let i=0;
 for(const b of a.bones){const {m,v}=rig.local.get(b.name);const matrix=mm(rig.camera,m),p=mv(rig.camera,add(v,offset));
  for(const f of b.faces){const n=mv(matrix,f.norm);const length=Math.hypot(...n)||1;const light=Math.min(1.17,.80+(.15*n[1]-.11*n[2]-.08*n[0])/length);for(const j of [0,1,2,0,2,3]){const [a,b,c]=add(p,mv(matrix,f.points[j]));out[i++]=2*(x+a*k)/W-1;out[i++]=1-2*(y-b*k)/H;out[i++]=Math.max(-.98,Math.min(.98,c/800+(opt.depth||0)));out[i++]=f.uv[j][0];out[i++]=f.uv[j][1];out[i++]=light;}}
 }
 gl.activeTexture(gl.TEXTURE0);gl.bindTexture(gl.TEXTURE_2D,a.gl);gl.activeTexture(gl.TEXTURE1);gl.bindTexture(gl.TEXTURE_2D,a.glow||a.gl);gl.uniform1f(lightmap,a.glow?1:0);gl.uniform3fv(texTint,opt.tint||ONE);gl.bufferData(gl.ARRAY_BUFFER,out,gl.STREAM_DRAW);gl.drawArrays(gl.TRIANGLES,0,i/6);
}
function figure(c,key,t,opt={}){
 const model=assets[key];if(!model?.bones)return;gl.clear(gl.COLOR_BUFFER_BIT|gl.DEPTH_BUFFER_BIT);
 const rig=construct(model,Math.max(0,t),opt);submit(model,rig,opt);
 if(opt.ball&&assets.ball.bones){const hand=rig.local.get('right_arm'),p=add(hand.v,mv(hand.m,[-6,11,-2]));const ball=assets.ball,mat=construct(ball,t,opt);const attached={camera:rig.camera,local:new Map()};for(const [name,r] of mat.local)attached.local.set(name,{m:mm(hand.m,r.m.map(x=>x*.47)),v:add(p,mv(hand.m,add(r.v.map(x=>x*.47),[0,-1.8,-1.6])))});submit(ball,attached,opt);}
 if(opt.crown&&assets.crown.bones){
  const head=model.bones.find(b=>b.name==='locator_item_hat')||model.bones.find(b=>b.name==='locator_head');
  if(head){const hat=assets.crown,mat=construct(hat,t,opt),loc=rig.local.get(head.name),k=.48;
   const anchor=add(head.pivot,[0,1,6]);
   for(const r of mat.local.values()){r.m=mm(loc.m,r.m.map(x=>x*k));r.v=add(loc.v,mv(loc.m,add(anchor,r.v.map(x=>x*k))));}
   submit(hat,mat,{...opt,tint:[1.08,1.1,1.18]});
  }
 }
 c.drawImage(canvas,0,0,W,H);
}
window.CinematicModels={available:true,ready,figure,assets};
})();
