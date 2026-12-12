const fs=require('fs'),z=require('zlib'),crypto=require('crypto')
const out='blockbench/elemental_b21_v3/'
fs.mkdirSync(out,{recursive:true})
const read=f=>JSON.parse(fs.readFileSync('blockbench/'+f+'.bbmodel'))
const add=(a,b)=>a.map((v,i)=>v+b[i]),sub=(a,b)=>a.map((v,i)=>v-b[i]),mul=(a,n)=>a.map(v=>v*n),dot=(a,b)=>a.reduce((s,v,i)=>s+v*b[i],0),cross=([a,b,c],[x,y,z])=>[b*z-c*y,c*x-a*z,a*y-b*x],unit=a=>mul(a,1/Math.hypot(...a)),avg=a=>mul(a.reduce(add),1/a.length),mix=(a,b,t)=>add(mul(a,1-t),mul(b,t)),rgb=s=>s.match(/../g).map(x=>parseInt(x,16)),round=a=>a.map(x=>+x.toFixed(5)),byte=v=>Math.min(255,Math.max(0,Math.round(v)))
function png(w,h,buf){
function n(v){let b=Buffer.alloc(4);b.writeUInt32BE(v);return b}
function chunk(t,d){let b=Buffer.concat([Buffer.from(t),d]);return Buffer.concat([n(d.length),b,n(z.crc32(b))])}
return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([n(w),n(h),Buffer.from([8,2,0,0,0])])),chunk('IDAT',z.deflateSync(Buffer.concat(Array.from({length:h},(_,i)=>Buffer.concat([Buffer.from([0]),buf.subarray(i*w*3,(i+1)*w*3)]))))),chunk('IEND',Buffer.alloc(0))])}
const palettes={
fire:'bd4437 f89a5c 522333 2e1d30 f94a15 fff09c ff9a23',
water:'2589ac 9bead8 195079 0a4768 1cdac9 bffff4 ffb765',
ether:'9775cd eabbef 473574 312966 bc78ff ffe2ff 6afdf4',
ice:'8ac8e2 e5fafb 497294 3269a0 78dafa f5ffff 2287cb',
lightning:'e19934 ffe694 664057 35274a ffbd0d fffca7 50e5ff',
darkness:'453b70 9381af 2a2248 191730 8664c0 daabff 61ebc9',
earth:'a5724d eab980 60443e 403738 938178 e3c798 9ee076'}
const order=Object.keys(palettes)
let m,colors,atlas,element
function mesh(name,group,origin){
let uuid=crypto.createHash('sha256').update(element+'/'+name).digest('hex').slice(0,32).replace(/(.{8})(.{4})(.{4})(.{4})(.{12})/,'$1-$2-$3-$4-$5'),e={name,uuid,type:'mesh',origin,rotation:[0,0,0],color:0,shading:'flat',render_sides:'front',export:true,visibility:true,vertices:{},faces:{}}
let g=m.groups.find(q=>q.name===group).uuid
function attach(a){for(let i of a)if(i.uuid===g){i.children.push(uuid);return true}else if(i.children&&attach(i.children))return true}
if(!attach(m.outliner))throw Error(group)
m.elements.push(e);return e}
function remove(re){
let ids=m.elements.filter(e=>re.test(e.name)).map(e=>e.uuid)
m.elements=m.elements.filter(e=>!ids.includes(e.uuid))
function prune(a){return a.filter(x=>!ids.includes(x)).map(x=>{if(x.children)x.children=prune(x.children);return x})}
m.outliner=prune(m.outliner)}
function loft(e,rings,paint){
let ids=rings.map(r=>r.map(p=>{let k='v'+Object.keys(e.vertices).length.toString(36).padStart(6,'0');e.vertices[k]=round(sub(p,e.origin));return k}))
const reverse=dot(cross(sub(rings[0][1],rings[0][0]),sub(rings[0][2],rings[0][0])),sub(avg(rings[1]),avg(rings[0])))<0
function tri(a,b,c,center,col){
let [pa,pb,pc]=[a,b,c].map(k=>add(e.vertices[k],e.origin))
if(reverse!==([a,b,c].every(k=>ids[0].includes(k))))[b,c]=[c,b]
e.faces['f'+Object.keys(e.faces).length.toString(36).padStart(6,'0')]={vertices:[a,b,c],uv:{},paint:col}}
for(let i=1;i<ids.length;i++){
let a=ids[i-1],b=ids[i],center=avg([...rings[i-1],...rings[i]])
for(let j=0;j<a.length;j++){
let k=(j+1)%a.length,col=paint(i-1,j)
tri(a[j],a[k],b[j],center,col);tri(a[k],b[k],b[j],center,col)}
for(let r of [0,ids.length-1])if((r===0&&i===1)||(r&&i===r)){
let l=ids[r];for(let j=1;j<l.length-1;j++)tri(l[0],l[j],l[j+1],center,paint(r?i:-1,j))}}}
const ring=(o,u,v,n,shift=0)=>Array.from({length:n},(_,i)=>{let a=(i+shift)*2*Math.PI/n;return add(o,add(mul(u,Math.cos(a)),mul(v,Math.sin(a))))})
function anatomy(){
const fire=element==='fire'
m=read(fire?'foom_fire_v3_manual':'form_modeling/foom_full_v2_opt_b21_curvedlegs')
m.name=m.model_identifier='foom_'+element
if(fire){
 for(let e of m.elements)for(let p of Object.values(e.vertices)){
 if(/antenna|tip/.test(e.name)){p[1]*=.72;p[2]*=.74}
 if(/crest/.test(e.name)){p[0]*=1.38;p[1]=4+(p[1]-4)*.69;p[2]*=1.13}
 }
}
remove(/antenna|tip_/)
if(fire){
 remove(/^forehead_ridge$/)
 const shrink=([x,y,z])=>round([x*.89,y*.9,z*.81-1.23])
 for(let e of m.elements)if(!/^(segment|tail)/.test(e.name)){
 e.origin=shrink(e.origin)
 for(let p of Object.values(e.vertices)){p[0]*=.89;p[1]*=.9;p[2]*=.81}
 }
 for(let g of m.groups)if(/^(eye_|antenna_|jaw|skull)/.test(g.name))g.origin=shrink(g.origin)
 let bowl=mesh('nose_brazier','skull',[0,2.4,5.08])
 loft(bowl,[[1.88,1.35],[3.3,1.78],[3.96,2.13],[4.54,2.13],[4.54,1.61],[4.14,1.31]].map(([y,r])=>ring([0,y,5.08],[r,0,0],[0,0,-r*.83],8,.5)),(k,j)=>k===1?6:k===3?2:k===4?4:k===5?5:k===2&&j%2?7:3)
 let flame=mesh('coal_flame','skull',bowl.origin)
 loft(flame,[[4.05,1.21,5.1],[4.94,1.05,5.02],[5.65,.63,4.64],[6.62,.08,4.78]].map(([y,r,z])=>ring([0,y,z],[r,0,0],[0,0,-r*.8],5)),(k,j)=>k===0?5:k===1&&j%2?8:6)
}
const styles={
 fire:[[2.58,3.98,.31,.61],[3.21,5.5,-.4,.74],[3.98,6.58,-1.62,.56],[4.36,7.26,-3.47,.07]],
 water:[[2.46,4,-.4,.48],[3.12,6.5,.21,.33],[3.92,7.82,.8,.42],[4.7,8.35,1.35,.96],[5.42,8.54,1.83,.48],[5.86,8.49,2.1,.08]],
 ice:[[2.46,4,-.4,.74],[3.66,6.3,-1.4,1.04],[4.5,7.54,-2.14,.79],[6.45,10.36,-4.2,.06]],
 earth:[[2.46,3.95,-.4,.84],[3.31,5.65,-.84,.77],[3.47,6,-.94,1.12],[3.82,6.86,-1.16,1.05],[3.96,7.17,-1.25,.68]],
 ether:[[2.46,4,-.4,.5],[2.16,6.36,-1,.27],[1.94,7.36,-1.32,.08]],
 darkness:[[2.46,4,-.4,.77],[3.52,5.95,-1.82,.86],[4.67,6.83,-4.88,.56],[5.43,6.4,-7.95,.08]]
}
if(['ether','ice'].includes(element))remove(/_leg_/)
for(let s of [1,-1]){
 let side=s>0?'left':'right'
 if(styles[element]){
 let pts=styles[element],group='antenna_'+side
 let e=mesh(group+'_main',group,m.groups.find(g=>g.name===group).origin)
 const n={ice:4,earth:6,water:5,fire:5,darkness:5,ether:5}[element]
 loft(e,pts.map(([x,y,z,r],i)=>{let d=unit(sub(pts[Math.min(pts.length-1,i+1)].slice(0,3),pts[Math.max(0,i-1)].slice(0,3)));return ring([x*s,y,z],mul(unit(cross(d,[0,0,1])),s*r),mul(unit(cross(d,cross(d,[0,0,1]))),r),n)}),(k,j)=>({
 fire:k===0?3:k===1?4:6,water:k<2?2:k===2?4:5,earth:k===1?6:k===2?3:4,ice:k===0?2:j%2?5:8,ether:k===0?2:6,darkness:k===1&&j===1?6:3
 })[element])
 if(element==='ether'){
 let tip=mesh('tip_'+side,group,[1.94*s,9.12,-1.32])
 loft(tip,[[-1.16,.11],[0,1.19],[1.16,.11]].map(([y,r])=>ring(add(tip.origin,[0,y,0]),[r,0,0],[0,0,r],5)),(k,j)=>j%2?6:5)
 }
 }
 if(element==='water'){
 let e=mesh('branchia_'+side,'skull',[s*5.45,.1,-2.5])
 for(let i=0;i<4;i++){
 let a=1.03-i*.57,dir=[s*.38,Math.sin(a),-Math.cos(a)],w=[0,Math.cos(a),Math.sin(a)],o=[s*5.42,.25+Math.sin(a)*1.6,-2.25-Math.cos(a)*1.35]
 loft(e,[[0,.44,.47],[1.7,.39,1.14],[3.8-i*.2,.2,.65],[4.92-i*.24,.08,.105]].map(([l,d,b])=>ring(add(o,mul(dir,l)),[d,0,0],mul(w,b),4)),(k,j)=>k<0?3:k>=2?5:k===0?j%2?7:4:j%2?4:8)
 }}
 if(element==='lightning'){
 let pts=[[2.45,4,-.4],[2.96,7.5,-1.2],[4.03,9,-4.91],[4.38,7.5,-5.18],[5.13,8.16,-9.6],[5.13,5.48,-9.6],[5.13,2.25,-9.6]].map(([x,y,z])=>[x*s,y,z])
 let e=mesh('antenna_'+side+'_main','antenna_'+side,pts[0])
 loft(e,pts.map((o,i)=>{let d=unit(sub(pts[Math.min(6,i+1)],pts[Math.max(0,i-1)])),r=[.64,.52,.52,.5,.5,.45,.45][i]
 return ring(o,[s*r,0,0],mul(unit(cross([1,0,0],d)),r),6)}),(i,j)=>i===0?2:i===5?6:j%3===0?5:j%3===1?4:3)
 let socket=mesh('conductor_'+side,'segment_01',pts[6])
 loft(socket,[[1.95,1.07],[4.3,1.07],[4.68,.94]].map(([y,r])=>ring([s*5.13,y,-9.6],[r,0,0],[0,0,r],6)),i=>i===1?5:3)
 }
 if(element==='earth'){
 let e=mesh('mill_'+side,'jaw',[s*2.03,-5.68,.83])
 loft(e,[[-4.53,1.24],[-3.97,1.79],[-3.33,1.79],[-3.12,1.57],[3.12,1.57],[3.33,1.79],[3.97,1.79],[4.29,1.4],[4.29,.94],[4.12,.74],[4.34,.51]].map(([z,r])=>ring(add(e.origin,[0,0,z]),[r,0,0],[0,r,0],7,.25)),(k,j)=>k===3?j%2?4:2:k===7?5:k===8?3:k===10?6:k===5||k===1?3:k===9?2:4)
 }
 for(let i=0;i<3;i++){
 let seg='segment_0'+(i+1),name=seg+'_leg_'+side,x=[4.77,4.45,3.78][i],z=[-9.92,-16.02,-21.58][i],o=[s*x,[-2.53,-2.71,-2.82][i],z]
 if(element==='ether'){
 let e=mesh(name,name,o),c=[s*(x+1.6),-5.67,z],r=1.94-i*.12
 loft(e,[-.87,-.49,0,.49,.87].map((h,k)=>{let a=r*Math.sqrt(1-h*h);return ring(add(c,[0,h*r,0]),[a,0,0],[0,0,a],7,k%2*.5)}),(k,j)=>k===-1||k===4?5:k===0?7:k===1?4:k===2?8:j%2?5:8)
 }
 if(element==='ice'){
 let e=mesh(name,name,o)
 loft(e,[[0,0,0,.82,1],[1.65,-3.45,-.35,.8,1.27],[3.45,-4.26,-.65,.58,2.32],[6.85,-4.5,-1.62,.29,2.12],[8.25,-4.45,-2.64,.1,.79]].map(([a,b,c,h,w])=>ring(add(o,[s*a,b,c]),[0,h,0],[0,0,w],6)),(k,j)=>k>=3?5:k===0?2:j===1||j===4?5:j===0?8:4)
 }
 if(element==='darkness'){
 let e=mesh(seg+'_mantle_'+side,seg,[s*x,1,z])
 let f=[1,.94,.79][i]
 for(let j=0;j<2;j++){
 let q=[s*(j?6.62:5.06)*f,[.45,.27,-.11][i]+(j?1.38:3.72)*f,z+1.64-j*.85]
 loft(e,[[0,.72,.24],[2.05,1.45,.53],[4.7,.18,.1]].map(([l,w,h])=>ring(add(q,[s*l*.21,-l*.17,-l]),[s*h*.81,h*.59,0],[-s*w*.59,w*.81,0],4)),(k,t)=>k===1&&t===0?7:k===0?2:3)
 }}
 }
}}
const assert=require('node:assert/strict')
const sidePath='build/dev-runs/elemental_v3/'
fs.mkdirSync(sidePath,{recursive:true})
const triCount=model=>model.elements.reduce((a,e)=>a+Object.keys(e.faces).length,0)
const tail=e=>e.name.startsWith('tail_')
function sculpt(){
 const profile={
 // Half-width, vertical scale, vertical displacement, longitudinal extension per cross section.
 fire:[[3.26,1.04,.24,.28],[2.12,1.06,.74,.72],[1.06,1.12,1.45,1.24]],
 water:[[3.21,.66,.23,0],[2.03,.49,.5,0],[1,.34,.65,0]],
 ether:[[2.83,.87,.55,.16],[1.39,.66,1.07,.3],[.35,.35,1.54,.43]],
 ice:[[3.59,.88,.08,.56],[3.16,.65,.36,1.08],[2.51,.27,.87,1.75]],
 lightning:[[3.81,.85,.21,0],[2.78,.74,.51,0],[1.43,.57,.72,0]],
 darkness:[[4.13,.77,.24,.4],[3.23,.57,.58,1],[.65,.3,.85,2.4]],
 earth:[[4.92,1.18,.18,.4],[4.92,1.5,.4,.92],[3.88,1.87,.78,1.19]]
 }[element]
 for(const e of m.elements.filter(tail)){
 for(const [key,p] of Object.entries(e.vertices)){
 let [x,y,z]=add(p,e.origin),k=z<-28.6?2:z<-27.6?1:z<-26?0:-1
 if(k<0)continue
 let [width,scale,dy,extension]=profile[k]
 x*=width/[3.536,2.187,1][k]
 y=(y+1.6)*scale-1.6+dy
 z-=extension
 if(element==='ice'){z+=Math.abs(x)*.39*(k+1)/3;y+=Math.abs(x)*.13}
 if(element==='earth'&&y>-.6)y+=.58
 if(element==='darkness')x+=.43*k
 e.vertices[key]=round(sub([x,y,z],e.origin))
 }}
 // Match the three decimated pairs without changing the joint or face indices.
 if(element!=='darkness')for(let e of m.elements.filter(tail)){
 const pts=Object.values(e.vertices).filter(p=>p[2]<.42)
 const odd=pts.filter(p=>!pts.some(q=>Math.hypot(p[0]+q[0],p[1]-q[1],p[2]-q[2])<.001))
 for(let p of odd.filter(p=>p[0]>0)){
 let q=odd.find(q=>q[0]<0&&Math.abs(q[2]-p[2])<.48)
 assert(q)
 const [x,y,z]=avg([p,[-q[0],q[1],q[2]]])
 p.splice(0,3,x,y,z);q.splice(0,3,-x,y,z)
 }}
 const organ=(name)=>mesh('tail_'+name,'tail',m.groups.find(g=>g.name==='tail').origin.slice())
 function blade(e,s,rows,n,col){
 loft(e,rows.map(([x,y,z,w,h])=>ring([s*x,y,z],[w,0,0],[0,h,0],n)),col)
 }
 if(element==='ether'){
 const e=organ('focus')
 blade(e,1,[[0,-.07,-29.97,.14,.12],[0,-.07,-31.12,1.59,1.46],[0,-.07,-32.86,.11,.11]],6,(k,j)=>k===0?j%2?6:5:j%2?4:8)
 }
 for(const s of [-1,1]){
 const suffix=s===1?'left':'right'
 if(element==='water')blade(organ('fluke_'+suffix),s,[[1.27,-1.34,-27.12,1.15,.85],[2.33,-1.24,-28.95,2.14,.67],[3.91,-.9,-31.22,1.81,.46],[5.58,-.35,-32.76,.18,.13]],4,(k,j)=>k===2?5:k===1?j%2?4:8:0)
 if(element==='lightning')blade(organ('prong_'+suffix),s,[[2,-1.27,-26.91,1.22,1.27],[3.25,-.53,-29.46,1.08,1.07],[2.17,.46,-30.61,.78,.85],[2.14,.69,-32.47,.36,.48]],4,(k,j)=>k===0?2:k===1?4:k===2?6:5)
 if(element==='fire'){
 let e=organ('vent_'+suffix)
 loft(e,[[.9,.05,-26.76,1,1.56],[1.04,1.7,-27.11,.82,1.23],[1.13,2.5,-27.91,.54,.75],[1.13,2.46,-27.91,.32,.49]].map(([x,y,z,w,h])=>ring([x*s,y,z],[w,0,0],[0,0,h],4)),(k,j)=>k===3?5:k===2?6:k===1?3:2)
 }
 }
 if(element==='darkness'){
 for(let j of [-1,0,1])blade(organ('veil_'+(j+1)),1,[[j*2.15,.18,-25.72,1.69,.67],[j*2.77,.57-Math.abs(j)*.41,-28.06,1.86,.53],[j*3.94+.74,.46-Math.abs(j)*.62,-32.64+Math.abs(j)*1.61-j*.29,.12,.1]],4,(k,i)=>k===1&&i===(j<0?1:0)?4:i<2?2:3)
 }
}
function tangent(x,z){return element==='fire'?(x-5.22)*.46-(z-1.91)*.85:(x-5.06)*.48-(z-1.04)*.88}
function eyePaint(u,y){
 // Project in the local tangent plane, compensating the elongated fire head.

 const v=y-.44,X=Math.abs(u),Y=Math.abs(v),r=Math.hypot(u,v)
 const [,b,,,h,l,iris]=colors,ink=[26,17,40]
 let inside=false
 switch(element){
 case 'fire':inside=(X/.62)**1.55+(Y/1.26)**1.55<1;break
 case 'water':inside=(X/1.13)**2+(Y/.62)**2<1;break
 case 'ether':if(X+Y<.32)return [255,252,238];inside=X/.98+Y/1.22<1;break
 case 'ice':inside=Math.max(X/1.1,Y/1.21)+Math.min(X,Y)*1.63<1;break
 case 'lightning':inside=Y<.22&&X<.88||v>0&&v<1.21&&u>-.99+.72*v&&u<-.21+.62*v||v<0&&v>-1.21&&u<.99+.72*v&&u>.21+.62*v;break
 case 'darkness':inside=r<.99;if(inside&&Math.hypot(u-.35,v-.13)>.89)return [253,233,255];break
 case 'earth':inside=Y<.89&&X+.55*Y<1.04;break
 }
 if(inside)return mix(ink,[55,36,64],Math.max(0,-v*.39))
 const t=Math.max(0,Math.min(1,(v+1.43)/3.41))
 return mix(mix(iris,[255,249,208],.51),mul(iris,.68),t)
}
function tailPaint(x,y,z){
 const [a,b,c,d,h,l,eye,mid,high]=colors
 let t=-z-24,phase=Math.cos(x*1.6+t*.7)
 switch(element){
 case 'fire':{let f=Math.abs(t-2.26-.51*phase-y*.34);return f<.14?l:f<.36?eye:f<.59?h:d}
 case 'water':return Math.abs(y+1.12+.31*phase)<.25?high:y<-1.2?b:a
 case 'earth':{let v=y+.24*phase+.24*Math.cos(3*t);return v>1?b:v>.46?a:v>-.37?c:v>-.65?b:v>-2?a:v>-2.37?b:c}
 case 'ice':return Math.abs(t-3.52+.71*Math.abs(y+.56)-.45*x)<.12?h:y<-.94?mix(a,c,.48):x<1.34?l:high
 case 'ether':return Math.abs(t+.86*x-4.04)<.27?eye:y<-.67?c:a
 case 'lightning':return Math.abs(t+.86*Math.abs(y+.5)-3.4)<.37?l:t>3?d:a
 case 'darkness':return y<-.92?d:phase>.77?mid:c
 }
}

function paint(e,f,p){
 let [x,y,z]=p;x=Math.abs(x)
 let [a,b,c,d,h,l,eye,mid,high]=colors,n=e.name,body=false
 if(f.paint!=null)return colors[f.paint]
 if(n.startsWith('glint'))return [255,255,247]
 if(/^(iris|pupil)_/.test(n))return eyePaint(tangent(x,z),y)
 if(tail(e))return tailPaint(x,y,z)
 if(/pupil|mouth_inner/.test(n))return [26,16,34]
 if(n.startsWith('eye'))return [44,28,47]
 if(n.startsWith('tip'))return element==='fire'?y>7.85?l:eye:l
 if(n.startsWith('antenna'))return y>6.85?mid:c
 if(n.includes('vent')){x/=.89;y/=.9;let t=Math.abs((z+1.23)/.81-3.15);return x>5.7&&y>-3.18&&y<-2.25&&t<1.12&&Math.cos(t*8.6)>-.22?eye:d}
 if(n.includes('crest')){let v=y-e.origin[1];return v>(n.includes('03')?4.65:n.includes('02')?5.3:5.7)&&x<1.2?eye:v<4.96&&element==='fire'&&n.includes('01')?h:d}
 let shell=n.includes('shell'),leg=n.includes('leg'),head=/skull|ridge/.test(n)
 if(n==='chin'||n==='jaw'||n.includes('belly'))return mix(b,c,.17)
 if(leg)return mix(c,d,Math.min(1,Math.max(0,(-y-3)/5)))
 let dz=z-e.origin[2],v=y-e.origin[1]
 let col=mix(a,b,Math.min(.33,Math.max(0,(v+1)*.048)))
 let phase=Math.sin(x*1.35+z*.8)+Math.sin(z*1.6-y*.8)+Math.cos(y*2.15+x*.52)
 let flank=shell||head&&z<-.5
 if(shell&&Math.abs(dz)>2.47)col=mix(col,c,.37)
 if(element==='fire'&&flank){
 let k=Math.abs(Math.abs(dz)-2.15+.28*Math.sin(y*1.4+x)+.15*Math.sin(x*2.5-y))
 if(head)k=Math.abs(z+3.7+.42*Math.cos(x*1.8-y))
 if(k<.3||Math.abs(phase)<.16&&k<1.26)return k<.105?l:eye
 if(k<.58)return h
 col=mix(col,d,head?.43:.7)
 }else if(element==='darkness'&&(flank||head)){
 col=phase<-.95?d:phase<.22?c:phase>1.92?mid:a
 if(phase>2.42)return high
 }else if(element==='water'&&flank){
 let t=v-.58*Math.cos(dz*1.22)
 if(t<-.54)col=mix(a,b,.7)
 if(Math.abs(t)<.21||phase>2.08) return high
 }else if(element==='ice'&&flank){
 if(v>3.9+phase*.42||phase>2.1)return high
 if(v<0)col=mix(a,c,.4)
 }else if(element==='ether'&&flank){
 if(Math.abs(Math.abs(dz)+Math.abs(v-1.6)*.83-1.54)<.21&&shell)return high
 if(phase>2.23)return l
 }else if(element==='lightning'&&flank){
 let t=Math.abs(dz+.6*Math.abs(v-1.65)-.8)
 if(t<.86)col=t<.31?l:d
 }else if(element==='earth'&&flank){
 if(Math.abs(v-1.7+.64*Math.cos(z*.75+x))<.32)col=b
 if(phase>1.32)col=mix(c,a,.52)
 }
 return col
}
function texture(){
 atlas=Buffer.alloc(512*512*3)
 colors=palettes[element].split(' ').map(rgb)
 colors.push(mix(colors[3],colors[4],.55),mix(colors[4],colors[5],.53))
 // Same mapped point on either eye samples the same texel, including both depth layers.
 for(let y=0;y<112;y++)for(let x=0;x<112;x++){
 const c=avg([[-.25,-.25],[.25,-.25],[-.25,.25],[.25,.25]].map(([i,j])=>eyePaint((x+i-55.5)/22,.4-(y+j-55.5)/22)))
 atlas.set(c.map(byte),3*(512*y+x))
 }
 let patches=[],eyes=0
 for(let e of m.elements)for(let f of Object.values(e.faces)){
 let ids=f.vertices.slice(),pt=k=>add(e.vertices[k],e.origin)
 if(/^(iris|pupil)_/.test(e.name)){
 for(let k of ids){
 const [x,y,z]=pt(k)
 f.uv[k]=[56+22*tangent(Math.abs(x),z),56-22*(y-.4)]
 assert(f.uv[k].every(t=>t>=2&&t<=110))
 }
 f.texture=0;eyes++;continue
 }
 const dist=(i,j)=>Math.hypot(...sub(pt(ids[i]),pt(ids[j])))
 for(let t=0;t<2&&dist(0,1)<Math.max(dist(1,2),dist(2,0));t++)ids.push(ids.shift())
 let pts=ids.map(pt),len=dist(0,1),base=unit(sub(pts[1],pts[0])),vec=sub(pts[2],pts[0]),offset=dot(base,vec),height=Math.hypot(...cross(base,vec))
 patches.push({e,f,ids,pts,len,offset,height})
 }
 let count=patches.length+eyes
 for(let scale=6;scale>=2;scale-=.25){
 let x=112,y=0,row=0
 patches.sort((a,b)=>b.height-a.height)
 for(let p of patches){
 let density=scale;let w=Math.max(2,Math.ceil(p.len*density)),h=Math.max(2,Math.ceil(p.height*density))
 if(x+w+3>512){y+=row;x=y<112?112:0;row=0}
 Object.assign(p,{x,y,w,h});x+=w+3;row=Math.max(row,h+3)}
 if(y+row<=512){console.log('px/unit',scale);break}
 if(scale===2)throw Error('atlas')
 }
 for(let {e,f,ids,pts,len,offset,height,x:u,y:v,w,h} of patches){
 let uv=[[1.5,1.5],[1.5+w,1.5],[1.5+w*offset/len,1.5+h]]
 ids.forEach((k,i)=>f.uv[k]=add(uv[i],[u,v]))
 let du=mul(sub(pts[1],pts[0]),1/w),dv=mul(sub(sub(pts[2],pts[0]),mul(du,w*offset/len)),1/h)
 for(let j=0;j<h+3;j++)for(let i=0;i<w+3;i++){
 let p=add(pts[0],add(mul(du,i-1),mul(dv,j-1)))
 let color=avg([[-.24,-.24],[.24,.24],[-.24,.24],[.24,-.24]].map(([a,b])=>paint(e,f,add(p,add(mul(du,a),mul(dv,b))))))
 let noise=Math.sin(Math.floor(p[0]*2)*13+Math.floor(p[1]*2)*17+Math.floor(p[2]*2)*7)*.021
 atlas.set(color.map(x=>byte(x*(1+noise))),((v+j)*512+u+i)*3)
 }
 f.texture=0;delete f.paint
 }
 assert(patches.every(p=>p.x+p.w+3<=512&&p.y+p.h+3<=512));if(count>triCount(read("elemental_b21_v2/"+m.name))+60)throw Error('overflow')
 let tex=png(512,512,atlas)
 m.resolution={width:512,height:512}
 m.textures=[{...read('form_modeling/foom_full_v2_opt_b21_curvedlegs').textures[0],name:m.name+'.png',relative_path:'',width:512,height:512,uv_width:512,uv_height:512,source:'data:image/png;base64,'+tex.toString('base64')}]
 return count
}
function render(w,h,angle,tilt,center,span,filter=()=>true,pose=p=>p){
 let buf=Buffer.alloc(w*h*3),depth=new Float32Array(w*h).fill(-1000)
 let view=[Math.cos(angle)*Math.cos(tilt),Math.sin(tilt),Math.sin(angle)*Math.cos(tilt)],right=unit(cross([0,1,0],view)),up=cross(view,right)
 let project=p=>{let q=sub(p,center);return [w*.5+dot(q,right)*w/span,h*.5-dot(q,up)*w/span,dot(q,view)]}
 for(let i=0;i<w*h;i++){
 let x=i%w/w-.5,y=Math.floor(i/w)/h-.5
 let a=.83*Math.exp(-16*x*x-130*(y-.31)**2)
 buf.set(mul([30,34,47],(1-a)*(1.14-y*.35)).map(byte),i*3)
 }
 for(let e of m.elements.filter(filter))for(let f of Object.values(e.faces)){
 let pts=f.vertices.map(k=>pose(add(e.vertices[k],e.origin),e)),[a,b,c]=pts.map(project),ab=sub(b,a),ac=sub(c,a)
 let norm=unit(cross(sub(pts[1],pts[0]),sub(pts[2],pts[0])))
 let d=ab[0]*ac[1]-ab[1]*ac[0]
 if(d>=-1e-8)continue
 let light=.66+.49*Math.max(0,dot(norm,[.44,.78,.44]))+.19*Math.max(0,dot(norm,[.2,.62,-.75]))
 if(/glint|iris|pupil|tip/.test(e.name))light=1
 let [u,v,t]=f.vertices.map(k=>f.uv[k])
 for(let y=Math.max(0,Math.floor(Math.min(a[1],b[1],c[1])));y<=Math.min(h-1,Math.ceil(Math.max(a[1],b[1],c[1])));y++)
 for(let x=Math.max(0,Math.floor(Math.min(a[0],b[0],c[0])));x<=Math.min(w-1,Math.ceil(Math.max(a[0],b[0],c[0])));x++){
 let s=((x-a[0])*ac[1]-(y-a[1])*ac[0])/d,r=((y-a[1])*ab[0]-(x-a[0])*ab[1])/d
 if(s<0||r<0||s+r>1)continue
 let i=y*w+x,z=a[2]+s*ab[2]+r*ac[2]
 if(z<depth[i])continue
 depth[i]=z
 let at=k=>Math.floor(u[k]*(1-s-r)+v[k]*s+t[k]*r),j=(at(1)*512+at(0))*3
 for(let k=0;k<3;k++)buf[3*i+k]=byte(atlas[j+k]*light)
 }}
 return png(w,h,buf)
}
async function main(){
 const {bakePolygon}=await import('./polygon-export.mjs')
 const alt={fire:'479fcf a6dff9 53263f 271b40 0089ed 9afcff 75f5ce',water:'ef89ac ffdabf 783f62 3d1b53 e04499 ffefd8 7affde',earth:'70b794 c1e8c1 325868 243e55 65909c ffeabd ffb745'}
 for(element of order){
 anatomy()
 let v2=read('elemental_b21_v2/'+m.name)
 assert.deepEqual(m.groups,v2.groups)
 for(let e of m.elements){
 let old=v2.elements.find(v=>v.name===e.name)
 assert.deepEqual(JSON.parse(JSON.stringify(e.vertices)),old.vertices)
 for(let [key,f] of Object.entries(e.faces)){
 let prior=old.faces[key]
 assert.deepEqual(f.vertices,prior.vertices)
 if(f.paint!=null)prior.paint=f.paint
 }}
 m=v2
 const before=triCount(m)
 sculpt()
 let count=texture(),file=out+m.name+'.bbmodel'
 fs.writeFileSync(file,JSON.stringify(m))
 let model=JSON.parse(fs.readFileSync(file))
 const baked=bakePolygon(model,file,m.name,{group:'root',textureNames:{0:m.name}})
 const root=baked.model.root
 const tally=n=>n.batches.reduce((a,b)=>a+b.indices.length/3,0)+n.children.reduce((a,b)=>a+tally(b),0)
 assert.equal(tally(root),count)
 console.log(element,before,count)
 fs.writeFileSync(out+m.name+'.png',Buffer.from(m.textures[0].source.split(',')[1],'base64'))
 fs.mkdirSync(out+'export/',{recursive:true});fs.writeFileSync(out+'export/'+m.name+'.json',JSON.stringify(baked.model))
 const save=(tag,...args)=>fs.writeFileSync(sidePath+element+'_'+tag+'.png',render(...args))
 save('body',1050,572,.45,.32,[0,.77,element==='fire'?-11.6:-13.4],47)
 save('eye',480,404,.49,.04,element==='fire'?[5.22,.39,1.91]:[5.06,.39,1.04],6.1,e=>!/antenna|tip_|mill/.test(e.name))
 save('side',560,340,0,.03,[0,-.82,-28.16],14.8,e=>tail(e)||e.name.startsWith('segment_03'))
 save('top',560,340,-Math.PI/2,1.569,[0,-.82,-28.18],16.2,tail)
 save('rear',560,340,-Math.PI/2,.12,[0,-.82,-28.18],14.8,tail)
 save('angle',560,340,-.73,.46,[0,-.82,-27.38],17.4,tail)
 for(let deg of [-25,0,25]){
 const pivot=m.groups.find(g=>g.name==='tail').origin
 const a=deg*Math.PI/180
 save('pose'+deg,460,348,-Math.PI/2,1.569,[0,-1,-25.5],21,e=>tail(e)||e.name.startsWith('segment_03'),(p,e)=>{
 if(!tail(e))return p
 let [x,y,z]=sub(p,pivot)
 return add(pivot,[x*Math.cos(a)+z*Math.sin(a),y,z*Math.cos(a)-x*Math.sin(a)])
 })
 }
 if(alt[element]){
 palettes[element]=alt[element]
 anatomy()
 sculpt()
 texture()
 save('alt',1050,572,.45,.32,[0,.77,element==='fire'?-11.6:-13.4],47)
 fs.writeFileSync(out+m.name+'_alt.png',Buffer.from(m.textures[0].source.split(',')[1],'base64'))
 }
 }}
main()
