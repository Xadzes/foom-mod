const fs=require('node:fs'),assert=require('node:assert/strict')
const read=(v,n)=>JSON.parse(fs.readFileSync('blockbench/elemental_b21_v'+v+'/foom_'+n+'.bbmodel'))
const add=(a,b)=>a.map((v,i)=>v+b[i]),sub=(a,b)=>a.map((v,i)=>v-b[i]),dot=(a,b)=>a.reduce((s,v,i)=>s+v*b[i],0)
const cross=([a,b,c],[x,y,z])=>[b*z-c*y,c*x-a*z,a*y-b*x]
const isTail=e=>e.name.startsWith('tail_')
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
 if(isTail(e))tris.push({n:e.name,t:[a,b,c]})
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
 if(isTail(e)&&volume<0)errors.push('winding '+e.name)
 }
 for(let i=0;i<tris.length;i++){
 const {n,t}=tris[i]
 for(let j=0;j<i;j++){
 const {n:m,t:r}=tris[j]
 if(n!==m&&!(n.match(/tail_(shell|belly)/)&&m.match(/tail_(shell|belly)/)))continue
 if(hits(t,r)||hits(r,t))errors.push('intersection '+n+'/'+m)
 }}
 return [...new Set(errors)]
}
for(let n of ['fire','water','ether','ice','lightning','darkness','earth']){
 const v2=read(2,n),v3=read(3,n)
 assert.deepEqual(v3.groups,v2.groups)
 const group=v3.groups.find(g=>g.name==='tail')
 const inGroup=a=>a.flatMap(g=>g.uuid===group.uuid?[g]:g.children?inGroup(g.children):[])
 const members=inGroup(v3.outliner)[0].children
 const base=v3.elements.filter(isTail)
 for(let e of base)assert(members.includes(e.uuid))
 for(let e of v2.elements){
 const after=v3.elements.find(a=>a.uuid===e.uuid)
 assert.deepEqual(after.origin,e.origin)
 if(!isTail(e))assert.deepEqual(after.vertices,e.vertices)
 else for(let [k,p] of Object.entries(e.vertices))if(p[2]+e.origin[2]>-26)assert.deepEqual(after.vertices[k],p)
 }
 const pts=base.flatMap(e=>Object.keys(e.vertices).map(k=>xyz(e,k)))
 const sym=pts.filter(p=>p[2]<-26&&!pts.some(q=>Math.hypot(p[0]+q[0],p[1]-q[1],p[2]-q[2])<.001)).length
 let gap=Infinity
 for(let yaw of [-25,-12,0,12,25])for(let pitch of [-12,0,12]){
 let a=yaw*Math.PI/180,b=pitch*Math.PI/180
 for(let p of pts){
 let [x,y,z]=sub(p,group.origin),u=y*Math.cos(b)-z*Math.sin(b),v=y*Math.sin(b)+z*Math.cos(b)
 let q=[x*Math.cos(a)+v*Math.sin(a),u,v*Math.cos(a)-x*Math.sin(a)]
 assert(Math.abs(Math.hypot(...q)-Math.hypot(x,y,z))<1e-7)
 if(p[2]<-26)gap=Math.min(gap,-24.4-q[2]-group.origin[2])
 }}
 const errors=inspect(v3)
 assert.deepEqual(errors,[])
 assert(n==='darkness'||sym===0)
 assert(gap>0)
 for(let e of base.slice(2)){
 const contact=triangles(e).some(t=>base.slice(0,2).some(b=>triangles(b).some(r=>hits(t,r)||hits(r,t))))
 console.log(e.name,contact?'attached':'separate')
 }
 console.log(n,errors,'unpaired vertices',sym,'clearance',gap.toFixed(2))
}
