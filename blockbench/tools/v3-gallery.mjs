import fs from 'node:fs';
const root='blockbench/blocks/crystals/v3/';
const names={ether:'Эфир',fire:'Огонь',lightning:'Молния',water:'Вода',darkness:'Тьма',ice:'Лёд',earth:'Земля',ascended_ether:'Возвышенный Эфир'};
const elements=Object.keys(names);
const href=(src,title)=>'<a href="'+src+'">'+title+'</a>';
const pic=(src,title,style='')=>'<figure>'+href(src,'<img loading="lazy" src="'+src+'" alt="'+title+'" style="'+style+'">')+'<figcaption>'+title+'</figcaption></figure>';
const grid=(n,s)=>'<div class="grid" style="--n:'+n+'">'+s+'</div>';
const model=(e,id,label)=>pic(e+'/previews/'+id+'.png',label);
const stats=fs.readFileSync(root+'geometry.csv','utf8').trim().split('\n').slice(1).map(l=>l.split(','));
let html=`<!doctype html><html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>FOOM · CRYSTALS V3</title><style>
*{box-sizing:border-box}body{background:#100f18;color:#eeeaf9;font:16px/1.5 system-ui;margin:0 auto;padding:4vw;max-width:1530px}
header,section{padding:24px 0;border-bottom:1px solid #393448}h1{font-size:clamp(36px,6vw,82px);letter-spacing:-.05em;line-height:1;margin:18px 0}
h2{font-size:30px;margin:12px 0}a,small,summary{color:#c6a9ff}nav{display:flex;flex-wrap:wrap;gap:15px}p,figcaption{color:#c7c1d5}
.grid{display:grid;grid-template-columns:repeat(var(--n),1fr);gap:10px;margin:16px 0}figure{margin:0;min-width:0;background:#191724;border-radius:10px;overflow:hidden}
img{display:block;width:100%}figcaption{padding:8px 12px;font-size:14px}summary{cursor:pointer;padding:9px 0}.crop{aspect-ratio:1;overflow:hidden;position:relative}.crop img{position:absolute;width:200%;height:200%;object-fit:contain}
@media(max-width:720px){.grid{grid-template-columns:1fr 1fr}figcaption{font-size:12px}}
</style><header><small>FOOM　 /　 0.9.400　 /　 MINECRAFT 1.21.1</small><h1>CRYSTALS V3</h1>
<p>Семь стихий · 21 вариант · Возвышенный Эфир. Нажмите на изображение, чтобы открыть его в полном размере.</p><nav>`
    +elements.map(e=>href('#'+e,names[e])).join('')+href('geometry.csv','Геометрия CSV')+'</nav></header>';
html+='<section><h2>Клиент Minecraft</h2><p>Экран проверки NeoForge с Sable 2.0.5. Три ряда игровых моделей и предметы под ними. Порядок вариантов определяется позицией блока. Освещение интерфейса. Вход в мир заблокирован локальным соединением Netty.</p>';
for(const file of ['v3-front','v3-back','client-models'])if(fs.existsSync(root+file+'.png')&&(file!=='client-models'||!fs.existsSync(root+'v3-front.png')))html+=pic(file+'.png',file==='v3-back'?'Вид сзади':'Вид спереди');
html+='</section><section><h2>Программные рендеры</h2><p>Показаны исходные меши и текстуры. Ночной вид моделирует работу маски свечения.</p>'+pic('overview.png','Эфир, Огонь, Молния, Вода · Тьма, Лёд, Земля, Возвышенный Эфир')+'</section>';
for(const [i,e] of elements.entries()){
    const n=i===7?1:3;
    const concept='../../../..'+'/references/crystals/foom_'+(i<3?e:'water_darkness_ice_earth')+'.png';
    const reference=i<3?pic(concept,'Концепт'):i===7?model('ether','variant1','Обычный Эфир'):
        '<figure><div class="crop">'+href(concept,'<img src="'+concept+'" style="left:-'+((i-3)%2)*100+'%;top:-'+Math.floor((i-3)/2)*100+'%">')+'</div><figcaption>Концепт</figcaption></figure>';
    const counts=stats.filter(r=>r[0].startsWith(e+'_')).map(r=>r[2]+' / '+r[3]);
    html+='<section id="'+e+'"><h2>'+names[e]+'</h2><p>Треугольники по вариантам, основа / со свечением　'+counts.join('　·　')+'</p>'+
        grid(n===1?3:4,reference+(n===3?model(e,'v2','V2'):'')+model(e,'variant1','V3')+model(e,'night','V3 · свечение'));
    if(n===3)html+=grid(3,[1,2,3].map(k=>model(e,'variant'+k,'Вариант '+k)).join(''));
    for(let v=0;v<n;v++){
        const angles=['Спереди','45°','Справа','135°','Сзади','225°','Слева','315°','Сверху','Снизу'];
        const imgs=angles.map((a,j)=>j<8&&j%2&&e!=='ice'?'':model(e,v+'-'+(j===8?'top':j===9?'bottom':j),a)).join('');
        html+='<details '+(!v?'open':'')+'><summary>Ракурсы · '+(v+1)+'</summary>'+grid(e==='ice'?5:3,imgs)+'</details>';
    }
    html+=grid(6,['crystal_base','rock_base','crystal_emissive','rock_emissive',e+'_crystal',e+'_core'].map((m,k)=>pic(e+'/'+m+'.png',['Минерал','Порода','Свечение граней','Свечение породы','Кристалл','Ядро'][k],'image-rendering:pixelated')).join(''))+'</section>';
}
html+='<h2>Сравнение силуэтов</h2>'+grid(4,[['ether','darkness'],['water','ice'],['earth','lightning'],['ice','ice']].map(([a,b])=>model(a,a===b?'v2':'variant1',names[a]+(a===b?' V2':''))+model(b,'variant1',names[b]+' V3')).join(''))+'</html>';
fs.writeFileSync(root+'index.html',html);
