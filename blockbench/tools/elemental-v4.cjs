const fs=require('fs'),z=require('zlib'),crypto=require('crypto')
const out='blockbench/elemental_b21_v4/'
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
const order=['fire','earth','water','ether','ice','lightning','darkness']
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
const assert=require('node:assert/strict')
const dev='build/dev-runs/elemental_v4/'
fs.mkdirSync(dev,{recursive:true})
fs.mkdirSync(out+'export/',{recursive:true})
const count=model=>model.elements.reduce((s,e)=>s+Object.keys(e.faces).length,0)
const base='blockbench/elemental_b21_v3/'
function decode(buf){
 assert.equal(buf.toString('ascii',37,41),'IDAT')
 const data=z.inflateSync(buf.subarray(41,41+buf.readUInt32BE(33)))
 assert.equal(data.length,512*1537)
 return Buffer.concat(Array.from({length:512},(_,i)=>{
 assert.equal(data[i*1537],0)
 return data.subarray(i*1537+1,(i+1)*1537)
 }))
}
function anatomy(){
 remove(/^(mill_|nose_brazier|coal_flame|fire_cheek_vent)/)
 const group=element==='earth'?'jaw':'skull'
 const organ=mesh('throat_'+element,group,[0,-3,-2])
 function lobe(s,rows,n,shift=0,style=0){
 const rings=rows.map(([x,y,z,w,h],i)=>ring([x,y,z],[w,0,0],[0,h,0],n,shift).map(([a,b,c],j)=>{
 if(element==='earth'&&style===0){
 if(j===0)b+=.19
 if(j===3&&i>=2)a-=[0,0,.39,.01,.5,.04,.32][i]
 if(j===5)b-=.14
 }
 return [a*s,b,c]
 }))
 loft(organ,rings,()=>style)
 }
 if(element==='fire'){
 lobe(1,[[0,-3.22,-6.12,2.52,.72],[0,-4.24,-4.77,4.55,1.94],
 [0,-4.72,-2.16,4.95,2.49],[0,-4.75,.15,4.51,2.24],
 [0,-4.98,1.89,3.54,1.28],[0,-4.67,3.42,2.12,.84]],10,.5)
 }
 for(const s of [-1,1]){
 if(element==='earth'){
 lobe(s,[[3.28,-3.04,-4.87,1.03,.86],[3.94,-3.87,-2.92,1.88,1.76],
 [4.28,-4.39,-.66,2.14,2.44],[4.31,-4.92,1.27,1.99,2.08],
 [3.84,-5.24,2.75,1.85,1.76],[3.01,-5.47,4.41,1.38,1.17],
 [1.52,-5.12,5.62,.76,.69]],6)
 lobe(s,[[2.91,-5.29,1.61,.52,.56],[1.97,-5.46,2.49,1.28,.73],[1.79,-5.29,3.22,.42,.49]],4,0,1)
 }
 if(element==='water'){
 for(let i=0;i<3;i++)lobe(s,[[2.41+i*.64,-3.47,1.15-i*.94,.73,.58],
 [2.67+i*.66,-4.72+i*.16,-.71-i*.92,1.08,1.69-i*.14],
 [3.04+i*.79,-5.37+i*.22,-3.33-i*.86,.89,1.26-i*.09],
 [3.42+i*.82,-5.12+i*.31,-5.37-i*.71,.23,.32]],5,.25,i)
 }
 if(element==='ice'){
 for(let i=0;i<3;i++)lobe(s,[[1.65+1.15*i,-3.36,1.2-.84*i,1.12,.67],
 [2.2+i*1.16,-4.79+i*.39,-1.23-i*.75,1.52,1.81],
 [2.5+i*1.43,-5.2+i*.41,-3.41-i*.75,1.24,1.43],
 [2.98+i*1.58,-5.93+i*.39,-5.12-.85*i,.16,.15]],4,0,i)
 }
 if(element==='lightning'){
 lobe(s,[[2.44,-3.38,1.16,.83,.62],[3.26,-4.32,-.33,1.55,1.65],
 [3.64,-4.68,-2.51,1.86,2.1],[3.42,-4.55,-4.6,1.49,1.47],
 [2.54,-3.57,-6.14,.42,.49]],7,.25)
 }
 if(element==='darkness'){
 for(let i=0;i<3;i++)lobe(s,[[1.27+i*1.32,-3.44,1-i*.61,.86,.75],
 [1.64+i*1.3,-4.83+i*.31,-1.4-i*.38,1.29,1.59],
 [2.13+i*1.32,-5.88+i*.51,-3.6-i*.52,.91,1.11],
 [2.68+i*1.53,-6.37+i*.53,-5.76-i*.57,.12,.17]],4,.38,i)
 }
 if(element==='ether'){
 lobe(s,[[2.97,-3.15,-4.72,1.07,.62],[3.06,-4.26,-3.45,1.43,1.25],
 [2.69,-5.32,-1.63,.98,1.29],[2.02,-5.95,-.14,.65,.76],
 [1.65,-6.58,1.33,.16,.28]],5)
 }
 }
 if(element==='ether'){
 loft(organ,[[-4.28,.33],[-5.89,1.92],[-7.34,.27]].map(([y,r])=>ring([0,y,.84],[r,0,0],[0,0,r],6)),()=>4)
 }
}
function paint(e,f,p){
 const [a,b,c,d,h,l,eye]=colors
 let [x,y,z]=p;x=Math.abs(x)
 const k=f.paint
 if(element==='earth'){
 if(k===1||z>4.67&&x<2.58)return mix(b,l,.51)
 if(z>1&&Math.abs(y+4.4+.46*Math.sin(x*2+z))<.14&&x>4.9)return eye
 const rock=e.name.startsWith('segment_')
 const v=y+.32*Math.abs((z+1)%3)+.21*Math.sin(x*1.51+z*.55)
 const band=Math.cos(v*(rock?1.84:2.08)+.52*x)
 const fissure=Math.abs(z+.48*x-.39*Math.abs(y+4.4)-2.15)
 if(!rock&&fissure<.088)return d
 if(!rock&&Math.sin(4*x-1.6*y)+Math.cos(3*z+2.7*y)>1.87)return l
 if(rock&&Math.abs(x-3-.52*Math.abs(y-1.42)+.22*Math.cos(z))<.12)return c
 if(rock)return band<-.91?mix(c,a,.37):band>.82?mix(a,b,.72):y>2.7?mix(a,b,.34):a
 return band<-.81?d:band>.76?mix(a,b,.49):y<-5.5?c:mix(c,a,.55)
 }
 if(element==='fire'){
 if(z>2.47){
 const slit=Math.abs(y+5.09-.24*x+.16*Math.cos(x*2.7))
 if(slit<.11&&x<1.4)return l
 if(slit<.32&&x<1.91)return eye
 if(slit<.54&&x<2.17)return h
 return d
 }
 const v=z+.44*Math.abs(y+4.6)+.45*Math.cos(1.3*x+.94*y)
 const seam=Math.abs(Math.sin((v+.41)*1.23))
 if(seam<.18)return l
 if(seam<.42)return eye
 if(seam<.61)return h
 return y<-5.6?d:mix(c,d,.39)
 }
 if(element==='water'){
 const v=y+.28*Math.sin(z*1.2)-k*.29
 return v<-6.05?l:v<-5.55?mix(h,l,.44):v<-5.12?h:mix(c,a,.37+.22*k)
 }
 if(element==='ice'){
 const v=Math.abs(z+.71*Math.abs(y+4.4)+.48*x+.97)
 return v<.095?h:y< -5.48+.38*k?mix(l,a,.28):x>4.44?mix(a,h,.28):mix(a,c,.51)
 }
 if(element==='lightning'){
 let v=Math.abs(y+4.63+.37*Math.abs(z+2.53)-.72*Math.abs(z+1.72)+.22*x)
 const node=Math.hypot((z+2.52)*.69,y+5.25)
 return node<.64?l:node<.91?eye:v<.18?l:v<.41?h:v<.65?c:y< -5?d:mix(c,a,.55)
 }
 if(element==='darkness'){
 const v=Math.abs(y+4.33-.31*z-.5*k+.14*Math.cos(x*3))
 return v<.19?mix(h,eye,.40):v<.37?h:y<-5.4+.48*k?c:d
 }
 if(k===4)return y<-6.21?h:y<-5.69?eye:l
 return y<-5.94?l:y<-5.06?h:mix(a,c,.51)
}
function texture(source,palette){
 colors=palette.split(' ').map(rgb)
 atlas=Buffer.alloc(512*512*3)
 for(let y=0;y<112;y++)source.copy(atlas,1536*y,1536*y,1536*y+336)
 const patches=[]
 for(const e of m.elements){
 if(/^(iris|pupil)_/.test(e.name))continue
 for(const f of Object.values(e.faces)){
 const ids=f.vertices.slice(),pt=k=>add(e.vertices[k],e.origin)
 const dist=(i,j)=>Math.hypot(...sub(pt(ids[i]),pt(ids[j])))
 for(let t=0;t<2&&dist(0,1)<Math.max(dist(1,2),dist(2,0));t++)ids.push(ids.shift())
 const pts=ids.map(pt),len=dist(0,1),base=unit(sub(pts[1],pts[0])),vec=sub(pts[2],pts[0]),offset=dot(base,vec),height=Math.hypot(...cross(base,vec))
 const old=ids.map(k=>f.uv[k])
 const fresh=e.name.startsWith('throat_')||element==='earth'&&/^segment_.._shell/.test(e.name)
 if(!fresh)assert(old[1][1]===old[0][1]&&old[1][0]>old[0][0])
 patches.push({e,f,ids,pts,len,offset,height,old,fresh})
 }}
 patches.sort((a,b)=>b.height-a.height)
 for(let scale=1;scale>=.68;scale-=.025){
 let x=112,y=0,row=0
 for(const p of patches){
 const w=Math.max(2,p.fresh?Math.ceil(p.len*4*scale):Math.round((p.old[1][0]-p.old[0][0])*scale))
 const h=Math.max(2,p.fresh?Math.ceil(p.height*4*scale):Math.round((p.old[2][1]-p.old[0][1])*scale))
 if(x+w+3>512){y+=row;x=y<112?112:0;row=0}
 Object.assign(p,{x,y,w,h});x+=w+3;row=Math.max(row,h+3)}
 if(y+row<=512)break
 }
 for(const {e,f,ids,pts,len,offset,height,x:u,y:v,w,h,old,fresh} of patches){
 assert(v+h+3<=512&&u+w+3<=512)
 const uv=[[1.5,1.5],[1.5+w,1.5],[1.5+w*offset/len,1.5+h]]
 ids.forEach((k,i)=>f.uv[k]=add(uv[i],[u,v]))
 const du=mul(sub(pts[1],pts[0]),1/w),dv=mul(sub(sub(pts[2],pts[0]),mul(du,w*offset/len)),1/h)
 for(let j=0;j<h+3;j++)for(let i=0;i<w+3;i++){
 const dest=((v+j)*512+u+i)*3
 if(!fresh){
 const sx=Math.floor(old[0][0]+(i-1)*(old[1][0]-old[0][0])/w)
 const sy=Math.floor(old[0][1]+(j-1)*(old[2][1]-old[0][1])/h)
 const start=(sy*512+sx)*3
 source.copy(atlas,dest,start,start+3)
 }else{
 const p=add(pts[0],add(mul(du,i-1),mul(dv,j-1)))
 const col=avg([[-.24,-.24],[.24,.24],[-.24,.24],[.24,-.24]].map(([a,b])=>paint(e,f,add(p,add(mul(du,a),mul(dv,b))))))
 atlas.set(col.map(byte),dest)
 }}
 f.texture=0;delete f.paint
 }
 const tex=png(512,512,atlas)
 m.textures[0].source='data:image/png;base64,'+tex.toString('base64')
 return tex
}
async function main(){
 const {bakePolygon}=await import('./polygon-export.mjs')
 const alt={fire:'479fcf a6dff9 53263f 271b40 0089ed 9afcff 75f5ce',water:'ef89ac ffdabf 783f62 3d1b53 e04499 ffefd8 7affde',earth:'70b794 c1e8c1 325868 243e55 65909c ffeabd ffb745'}
 for(element of order.filter(n=>process.argv.length===2||process.argv.slice(2).includes(n))){
 const name='foom_'+element
 const original=JSON.parse(fs.readFileSync(base+name+'.bbmodel'))
 const save=(tag,...args)=>fs.writeFileSync(dev+element+'_'+tag+'.png',render(...args))
 m=structuredClone(original)
 atlas=decode(fs.readFileSync(base+name+'.png'))
 const close=[780,556,.69,-.21,[0,-2.61,-1.3],18.9]
 if(['fire','earth'].includes(element))save('before',960,780,.64,.04,[0,.36,-1.1],22.7)
 anatomy()
 const tex=texture(atlas,palettes[element])
 const file=out+name+'.bbmodel'
 fs.writeFileSync(file,JSON.stringify(m))
 fs.writeFileSync(out+name+'.png',tex)
 const baked=bakePolygon(JSON.parse(fs.readFileSync(file)),file,name,{group:'root',textureNames:{0:name}}).model
 const tally=n=>n.batches.reduce((a,b)=>a+b.indices.length/3,0)+n.children.reduce((a,b)=>a+tally(b),0)
 assert.equal(tally(baked.root),count(m))
 assert.equal(baked.materials.length,1)
 fs.writeFileSync(out+'export/'+name+'.json',JSON.stringify(baked))
 console.log(element,count(original),count(m),original.elements.length,m.elements.length)
 save('close',...close)
 if(['fire','earth'].includes(element))save('after',960,780,.64,.04,[0,.36,-1.1],22.7)
 save('side',1100,562,0,.03,[0,1,-12.68],45)
 save('front',780,562,Math.PI/2,.017,[0,1,0],780*45/1100)
 save('body',1100,562,.62,.18,[0,1,-12.68],45)
 save('low',780,556,Math.PI/2,-.37,[0,-3.45,0],18.9)
 if(alt[element]){
 m=structuredClone(original);anatomy()
 fs.writeFileSync(out+name+'_alt.png',texture(decode(fs.readFileSync(base+name+'_alt.png')),alt[element]))
 save('alt',...close)
 }
 }}
main()
