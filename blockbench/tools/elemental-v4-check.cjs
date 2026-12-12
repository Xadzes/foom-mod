const fs=require('node:fs'),assert=require('node:assert/strict')
const read=(v,n)=>JSON.parse(fs.readFileSync('blockbench/elemental_b21_v'+v+'/foom_'+n+'.bbmodel'))
const add=(a,b)=>a.map((v,i)=>v+b[i]),sub=(a,b)=>a.map((v,i)=>v-b[i]),dot=(a,b)=>a.reduce((s,v,i)=>s+v*b[i],0)
const cross=([a,b,c],[x,y,z])=>[b*z-c*y,c*x-a*z,a*y-b*x]
const isOrgan=e=>e.name.startsWith('throat_')
const xyz=(e,k)=>add(e.vertices[k],e.origin)
const triangles=e=>Object.values(e.faces).map(f=>f.vertices.map(k=>xyz(e,k)))
function pierces(a,b,[o,c,d]){
 const v=sub(b,a),u=sub(c,o),w=sub(d,o),p=cross(v,w),det=dot(u,p)
 if(Math.abs(det)<1e-8)return false
 const t=sub(a,o),q=cross(t,u),i=dot(t,p)/det,j=dot(v,q)/det,k=dot(w,q)/det
 return i>1e-7&&j>1e-7&&i+j<.9999999&&k>1e-7&&k<.9999999
}
function hits(t,r){return t.some((p,i)=>pierces(p,t[(i+1)%3],r))}
function inspect(model){
 let tris=[],occupied=new Uint8Array(512*512),errors=[]
 for(let e of model.elements){
 const edges=new Map()
 let volume=0
 for(let f of Object.values(e.faces)){
 let [a,b,c]=f.vertices.map(k=>xyz(e,k))
 assert(Math.hypot(...cross(sub(b,a),sub(c,a)))>1e-8,e.name)
 volume+=dot(a,cross(b,c))/6
 if(isOrgan(e))tris.push({n:e.name,t:[a,b,c]})
 for(let i=0;i<3;i++){
 const j=f.vertices[i],k=f.vertices[(i+1)%3],key=[j,k].sort().join(',')
 const prev=edges.get(key)||0
 assert(!prev||prev!==(j<k?1:-1),e.name)
 edges.set(key,prev+(j<k?1:-1))
 assert(f.uv[j].every(v=>Number.isFinite(v)&&v>=0&&v<=512))
 }
 if(!/^(iris|pupil)_/.test(e.name)){
 const uv=Object.values(f.uv),xs=uv.map(t=>t[0]),ys=uv.map(t=>t[1])
 for(let x=Math.floor(Math.min(...xs));x<=Math.floor(Math.max(...xs));x++)
 for(let y=Math.floor(Math.min(...ys));y<=Math.floor(Math.max(...ys));y++){
 assert(x>=112||y>=112)
 assert(!occupied[512*y+x]++,e.name)
 }
 }
 }
 if(isOrgan(e)){
 assert(volume>0)
 assert([...edges.values()].every(v=>v===0))
 }
 }
}
function rotate(t,[a,b,c],angle){
 const co=Math.cos(angle),si=Math.sin(angle)
 return t.map(([x,y,z])=>[x,b+(y-b)*co-(z-c)*si,c+(y-b)*si+(z-c)*co])
}
function contact(A,B){
 for(let i=0;i<3;i++){
 const a=A.flatMap(t=>t.map(p=>p[i])),b=B.flatMap(t=>t.map(p=>p[i]))
 if(Math.min(...a)>Math.max(...b)||Math.min(...b)>Math.max(...a))return false
 }
 return A.some(t=>B.some(r=>hits(t,r)||hits(r,t)))
}
const names=['fire','earth','water','ether','ice','lightning','darkness']
let fail=false
for(const n of names){
 const old=read(3,n),m=read(4,n)
 assert.deepEqual(old.groups,m.groups)
 assert(!m.elements.some(e=>/^(mill_|nose_brazier|coal_flame|fire_cheek_vent)/.test(e.name)))
 assert.equal(m.textures.length,1)
 assert(fs.readFileSync('blockbench/elemental_b21_v4/foom_'+n+'.png').equals(Buffer.from(m.textures[0].source.split(',')[1],'base64')))
 inspect(m)
 const organ=m.elements.find(isOrgan),faces=triangles(organ)
 const jaw=m.groups.find(g=>g.name==='jaw')
 const g=m.groups.find(g=>g.name===(n==='earth'?'jaw':'skull'))
 const nested=a=>a.some(e=>e.uuid===g.uuid&&e.children.includes(organ.uuid)||e.children&&nested(e.children))
 assert(nested(m.outliner))
 for(let e of m.elements.filter(e=>!isOrgan(e))){
 let orig=old.elements.find(o=>e.uuid===o.uuid)
 assert.deepEqual(e.vertices,orig.vertices)
 assert.deepEqual(e.origin,orig.origin)
 }
 const blocks=new Set()
 const throat=m.elements.filter(e=>/^(jaw|chin|skull_main)$/.test(e.name)).flatMap(triangles)
 assert(contact(faces,throat))
 for(const a of [-.18,-.09,0,.09,.18]){
 const pose=n==='earth'?faces.map(t=>rotate(t,jaw.origin,a)):faces
 for(const e of m.elements.filter(e=>/^(eye_|pupil_|iris_|mouth_inner|segment_01_|branchia_)/.test(e.name))){
 const tris=triangles(e)
 const angles=e.name.includes('_leg_')?[-.55,0,.55]:[0]
 for(const b of angles){
 if(contact(pose,b?tris.map(t=>rotate(t,e.origin,b)):tris))blocks.add(e.name)
 }}
 }
 console.log(n,faces.length,'triangles, collisions:',[...blocks])
 if(blocks.size)fail=true
}
if(fail)process.exitCode=1
