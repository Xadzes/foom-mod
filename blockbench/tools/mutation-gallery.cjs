const fs=require('fs'),z=require('zlib'),crypto=require('crypto')
const add=(a,b)=>a.map((v,i)=>v+b[i]),sub=(a,b)=>a.map((v,i)=>v-b[i]),mul=(a,n)=>a.map(v=>v*n),dot=(a,b)=>a.reduce((s,v,i)=>s+v*b[i],0),cross=([a,b,c],[x,y,z])=>[b*z-c*y,c*x-a*z,a*y-b*x],unit=a=>mul(a,1/Math.hypot(...a)),avg=a=>mul(a.reduce(add),1/a.length),mix=(a,b,t)=>add(mul(a,1-t),mul(b,t)),rgb=s=>s.match(/../g).map(x=>parseInt(x,16)),round=a=>a.map(x=>+x.toFixed(5)),byte=v=>Math.min(255,Math.max(0,Math.round(v)))
function png(w,h,buf){
function n(v){let b=Buffer.alloc(4);b.writeUInt32BE(v);return b}
function chunk(t,d){let b=Buffer.concat([Buffer.from(t),d]);return Buffer.concat([n(d.length),b,n(z.crc32(b))])}
return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([n(w),n(h),Buffer.from([8,2,0,0,0])])),chunk('IDAT',z.deflateSync(Buffer.concat(Array.from({length:h},(_,i)=>Buffer.concat([Buffer.from([0]),buf.subarray(i*w*3,(i+1)*w*3)]))))),chunk('IEND',Buffer.alloc(0))])}
const assert=require('node:assert/strict')
let m,atlas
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
 for(let k=0;k<3;k++)buf[3*i+k]=byte((e.tint?e.tint[k]:atlas[j+k])*light)
 }}
 return png(w,h,buf)
}
function decode(buf){
 assert.equal(buf.toString('ascii',37,41),'IDAT')
 const data=z.inflateSync(buf.subarray(41,41+buf.readUInt32BE(33)))
 assert.equal(data.length,512*1537)
 return Buffer.concat(Array.from({length:512},(_,i)=>{
 assert.equal(data[i*1537],0)
 return data.subarray(i*1537+1,(i+1)*1537)
 }))
}
const dir='blockbench/mutations/', out=dir+'gallery/', v4='blockbench/elemental_b21_v4/';
fs.mkdirSync(out,{recursive:true});
const read=f=>JSON.parse(fs.readFileSync(f));
const catalog=read(dir+'catalog.json');

const shades=z.inflateSync(fs.readFileSync('src/main/resources/assets/foom/textures/entity/polygon/organ_tissue.png').subarray(41,-12));
const hosts=['ether','fire','water','earth','ice','lightning','darkness'];
const bases={};
function base(host){
    if(bases[host])return bases[host];
    const file=v4+'foom_'+host;
    const elements=[];
    for(const [index,suffix] of ['head','segment','segment_middle','segment_rear','tail'].entries()){

        const src=read('src/main/resources/assets/foom/anatomy/polygon/foom_'+host+'_'+suffix+'.json');
        function visit(node,prev){
            if(host==='lightning'&&node.name.startsWith('antenna_'))return;
            const transform=p=>prev(node.pivot.map((x,i)=>x+p[i]*node.scale[i]));
            assert(node.rotation.every(x=>x===0));
            for(const batch of node.batches){
                const vertices=batch.vertices.map(v=>mul(transform(v),16)),faces=[];
                for(let i=0;i<batch.indices.length;i+=3){
                    const keys=batch.indices.slice(i,i+3);
                    faces.push({vertices:keys,uv:Object.fromEntries(keys.map(k=>[k,mul(batch.vertices[k].slice(3,5),512)]))});
                }
                elements.push({vertices,faces,name:node.name,origin:[[0,0,0],[0,0,-14.5],[0,0,-27],[0,0,-39.5],[0,7.7,-44.9]][index]});
            }
            node.children.forEach(c=>visit(c,transform));
        }
        visit(src.root,p=>p);
    }
    return bases[host]={elements,atlas:decode(fs.readFileSync(file+'.png'))};
}
function scene(host,item,key,options={}){
    const {v5=false,alt=false,mono=false,extra=null}=options;
    const source=v5?'blockbench/mutations_v5/':dir;
    const b=base(host);atlas=b.atlas;m={elements:b.elements.slice()};
    if(v5){
        const ids=[item?.id,extra?.id];
        if(ids.includes('N01')&&!['ice','ether'].includes(host))m.elements=m.elements.filter(e=>!e.name.includes('_leg_'));
        if(ids.includes('N02')||ids.includes('N12'))m.elements=m.elements.map(e=>e.name.startsWith('tail_')?
            {...e,vertices:e.vertices.map(([x,y,z])=>[x*.79,y*.76,z*.78])}:e);
        if(item?.zone==='antenna'||extra?.zone==='antenna')m.elements=m.elements.filter(e=>!e.name.startsWith('antenna_'));
    }
    function attach(id,z){
        for(const e of read(source+(alt&&id===item.id?'alt-':'')+id+'.bbmodel').elements){
            const [u,v]=Object.values(Object.values(e.faces)[0].uv)[0];
            const at=(Math.floor(v)+4)*193+1+Math.floor(u)*3;
            e.tint=e.name.startsWith('root_skin')?({water:[45,145,176],fire:[193,81,51],lightning:[228,154,49],earth:[137,97,77],ether:[157,121,203],ice:[149,202,234],darkness:[84,70,114]})[host]:shades.subarray(at,at+3);
            if(v5&&id==='N07'&&e.name.startsWith('root_skin'))e.tint=[234,204,165];
            e.origin[2]+=z;m.elements.push(e);
        }
    }
    if(host==='lightning')attach('ARC',0);
    const head=['jaw','antenna','cheek','eye','nozzle','throat','arc'].includes(item?.zone);
    const rear=['tail','spring'].includes(item?.zone)||['N06','N07','N17'].includes(item?.id);
    const z=head?0:rear?-39.5:['front','claw'].includes(item?.zone)?-14.5:-27;
    if(item&&!['ARC','I01','E01'].includes(item.id)){
        const zs=['W02','G01','N01','D03','I03','D01','I05'].includes(item.id)?[-14.5,-27,-39.5]:item.id==='L01'?[-14.5,-39.5]:[z];
        for(const offset of zs)attach(item.id,offset);
    }
    if(extra)attach(extra.id,['jaw','antenna','cheek'].includes(extra.zone)?0:-39.5);
    if(mono)m.elements=m.elements.map(e=>({...e,tint:[182,182,182]}));
    const save=(tag,...args)=>fs.writeFileSync(source+'gallery/'+key+tag+'.png',render(...args));
    if(!mono)save('',640,344,.52,.24,[0,8,-20],62);
    if(item){
        let center=add(item.origin,[0,0,z]);
        if(item.id==='ARC')center=[3,14,-5];
        if(item.id==='E01')center=[4,4,-14.5];
        if(item.zone==='spring'||item.zone==='tail')center[2]-=3;
        if(item.zone==='foot')center[1]-=1.5;
        if(item.id==='L01')center[2]=-14.5;
        save('-detail',420,344,head?1.01:rear?-.52:.5,item.zone==='deck'?.66:item.zone==='foot'?-.24:.18,center,19);
    }
}
if(require.main!==module)module.exports={scene};
else {
hosts.forEach(host=>scene(host,null,host));
for(const item of catalog)scene(item.id==='D01'?'water':item.id==='W01'?'fire':item.host,item,item.id);
const hybrids={L01:'fire',D06:'water',N06:'earth',F03:'darkness',W02:'fire',N04:'lightning',G02:'ice',E02:'earth'};
for(const [id,host] of Object.entries(hybrids))scene(host,catalog.find(x=>x.id===id),'mix-'+id);

const shots='build/dev-runs/mutation-gallery-v4/screenshots/';
const ru={ether:'Эфир',fire:'Огонь',water:'Вода',earth:'Земля',ice:'Лёд',lightning:'Молния',darkness:'Тьма'};
const image=(f,label)=>'<a href="gallery/'+f+'.png"><img loading="lazy" src="gallery/'+f+'.png" alt="'+label+'"></a>';
const panel=(title,body)=>'<article><h3>'+title+'</h3>'+body+'</article>';
let html=`<!doctype html><html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>FOOM · Атлас мутаций</title>
<style>
*{box-sizing:border-box}body{margin:auto;max-width:1450px;background:#131722;color:#edf2f9;font:16px/1.5 system-ui;padding:3vw}
h1{font-size:clamp(34px,5vw,70px);letter-spacing:-.05em;line-height:1;margin:18px 0}
h2{font-size:29px;margin:58px 0 16px;scroll-margin-top:100px}h3{font-size:18px;margin:4px 0 10px}
nav{display:flex;flex-wrap:wrap;gap:14px;position:sticky;top:0;padding:14px 0;background:#131722ed;z-index:3}
a,b{color:#86e2cf;text-decoration:none}a:hover{text-decoration:underline}
section{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(520px,100%),1fr));gap:18px}
article{background:#202635;border:1px solid #333e51;border-radius:14px;padding:15px;overflow:hidden}
img{display:block;width:100%;border-radius:8px}article>div{display:grid;grid-template-columns:1.55fr 1fr;gap:6px;align-items:center}
p,small{color:#bdcada}small{display:block;margin:10px 0 0}.pairs>article>div{grid-template-columns:1fr 1fr}
details{margin-top:10px}summary{cursor:pointer;color:#86e2cf}code{color:#ffdc91}
</style><header><b>FOOM　 /　 B2.1 V4　 /　 MUTATIONS</b><h1>Атлас мутаций</h1>
<p>Семь стихий · 41 стихийная и 20 функциональных мутаций. Нажми на изображение, чтобы открыть его в полном размере.</p></header>
<nav><a href="#base">Стихии</a><a href="#game">До и после</a><a href="#priority">14 приоритетных</a><a href="#future">Остальные стихии</a><a href="#neutral">Функциональные</a><a href="#mix">Гибриды</a><a href="#gear">Экипировка</a></nav>`;
function section(id,title,info,body,cls=''){
    html+='<h2 id="'+id+'">'+title+'</h2><p>'+info+'</p><section class="'+cls+'">'+body.join('')+'</section>';
}
section('base','Врождённая анатомия','Модели V4 в нейтральной позе. Превью рассчитаны по экспортированной геометрии.',hosts.map(h=>panel(ru[h],image(h,ru[h]))));
function shot(f){
    assert(fs.existsSync(shots+f+'.png'),f);
    fs.copyFileSync(shots+f+'.png',out+f+'.png');
    return image(f,f);
}
section('game','Игровой клиент · до и после','Слева прежние органы, справа новая геометрия. Оба кадра сняты в одном мире. Моргание и положение головы могут отличаться.',
    catalog.filter(m=>m.ability).map(m=>panel(m.id+' · '+m.title,'<div>'+shot(m.id+'-old')+shot(m.id+'-new')+'</div><small>'+m.ability+'</small>')),'pairs');
function card(m){
    let label=m.ability?'Игровой орган · '+m.ability:['E01','I01'].includes(m.id)?'Врождённая форма V4':'Проектная модель';
    if(m.id==='D01')label='В игре базовая маскировка · усиление в проекте';
    if(m.id==='W01')label='В игре жабры · на Огне показан чужой орган';
    const pivot=m.id==='E01'||m.id==='I01'?'Отдельная версия вне пула':m.hinges.map(([k,v])=>'<code>'+k+'</code>　'+v.map(x=>+x.toFixed(2)).join(' / ')).join('<br>');
    const x=m.id==='ARC'?3:m.origin[0], y=m.id==='ARC'?14:m.origin[1], z=m.id==='ARC'?-5:0;
    const theta=['jaw','antenna','cheek','eye','nozzle','throat','arc'].includes(m.zone)?1.01:
        (['tail','spring'].includes(m.zone)||['N06','N07','N17'].includes(m.id))?-.52:.5;
    const tilt=m.zone==='deck'?.66:m.zone==='foot'?-.24:.18;
    const view=[Math.cos(theta)*Math.cos(tilt),Math.sin(tilt),Math.sin(theta)*Math.cos(tilt)];
    const right=unit(cross([0,1,0],view)), up=cross(view,right);
    const center=[x,y-(m.zone==='foot'?1.5:0),z+(m.zone==='spring'||m.zone==='tail'?-3:0)];
    const dots=(m.id==='ARC'?[[4,12,.1],[4.2,11.4,-11.5]]:m.hinges.map(h=>h[1])).map(p=>{
        let d=sub(p,center);
        return '<circle cx="'+(210+dot(d,right)*420/19).toFixed(2)+'" cy="'+(172-dot(d,up)*420/19).toFixed(2)+'" r="5" stroke="#131722" stroke-width="2" fill="#ffdc68"/>';
    }).join('');
    const diagram=['E01','I01'].includes(m.id)?'':'<svg viewBox="0 0 420 344"><image width="420" height="344" href="gallery/'+m.id+'-detail.png"/>'+dots+'</svg>';
    return panel('<b>'+m.id+'</b>　'+m.title,'<div>'+image(m.id,m.title)+image(m.id+'-detail','Деталь')+'</div><small>'+label+' · '+m.triangles+' △</small><p>'+m.action+'</p><details><summary>Крепления и исходник</summary>'+diagram+pivot+'<br><a href="'+m.id+'.bbmodel">Blockbench</a></details>');
}
section('priority','14 приоритетных органов','Общий вид и крупный план. Для проектных моделей приведено назначение будущей способности.',catalog.filter(m=>m.priority).map(card));
section('future','Остальные стихийные мутации','Для E01 и I01 показана базовая анатомия. Отдельные эскизы сохранены в исходниках.',catalog.slice(0,41).filter(m=>!m.priority).map(card));
section('neutral','Функциональные мутации','Модели на огненном фууме. Группы и координаты приведены в локальных единицах Blockbench.',catalog.slice(41,61).map(card));
section('mix','Межстихийные сочетания','Модельные примерки. В происхождении органа можно убедиться по цвету тканей и каналов.',Object.entries(hybrids).map(([id,h])=>panel(ru[h]+' · '+id+'　'+catalog.find(m=>m.id===id).title,'<div>'+image('mix-'+id,id)+image('mix-'+id+'-detail',id)+'</div>')));
html+='<h2>Отдельные модули</h2><section>'+card(catalog.at(-2))+card(catalog.at(-1))+'</section>';
section('gear','Экипировка и окрасы','Игровые кадры с седлом, грузом и турелями. На Тьме может сработать врождённая маскировка.',[...hosts.map(h=>panel(ru[h],shot('cargo-'+h.toUpperCase()))),panel('Молния · всадник',shot('rider'))]);
fs.writeFileSync(dir+'index.html',html+'</html>\n');
}
