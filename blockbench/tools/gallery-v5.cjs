const fs=require('node:fs'), assert=require('node:assert/strict');
const {scene}=require('./mutation-gallery.cjs');
const dir='blockbench/mutations_v5/', files=dir+'gallery/';
fs.mkdirSync(files,{recursive:true});
const all=require('../mutations_v5/catalog.json'), old=require('../mutations/catalog.json');
const by=id=>all.find(m=>m.id===id);
const groups=['F03 W05 N08','L05 F06 N16','N02 N12','G02 G05 N18','N01 D03','E04 L04 N04 N05 N09 N15 N20'];
const mixes=['fire L01','earth N06','water D06','darkness E02','lightning N04','ice N07',
 'earth W02','water L01 N07','fire L01 N04','ice G02 N07','darkness W01 N06','ether L01 N05','water N01','lightning N02'];
const hosts={fire:'Огонь',earth:'Земля',ice:'Лёд',ether:'Эфир',lightning:'Молния',darkness:'Тьма',water:'Вода'};
if(!process.argv.includes('--html')){
 for(const m of all){
    const host=m.id==='D01'?'water':m.id==='W01'?'fire':m.host;
    scene(host,m,m.id,{v5:true});
    if(groups.flatMap(g=>g.split(' ')).includes(m.id))scene(host,m,m.id+'-mono',{v5:true,mono:true});
    if(['N01','N02','N07'].includes(m.id))scene(host,m,'alt-'+m.id,{v5:true,alt:true});
 }
 for(const combo of mixes){
    const [host,id,second]=combo.split(' ');
    scene(host,by(id),'mix-'+combo.replaceAll(' ','-'),{v5:true,extra:by(second)});
 }
}

const diagnosis={
 E01:'Штатные сферы уже несут силуэт. Оставить свободное пространство под ними.',
 E02:'Фасеточный резонатор компактен. На родной светлой коже теряется грань.',
 E03:'Кристаллы над чашей читаются как рабочая зона. Проверить зазор груза перед активацией.',
 E04:'Ромбы висели над головой без общего стебля.', E05:'Низкие пластины продолжают бок. На светлом Эфире контраст слабый.',
 F01:'Два коротких канала у нижней челюсти сохраняют линию глаза и зоб.',
 F02:'Три выступа повторяли броню Земли.', F03:'Рёбра вокруг цветного диска напоминали решётку.',
 F04:'Светящиеся бусины дробили брюшную линию.', F05:'Короткая булава повторяла теневую оконечность.',
 F06:'Точечные огоньки слишком малы для обогрева тела.',
 W01:'Складки на чужой щеке сохраняют глаза. У Воды уже есть врождённые жабры.',
 W02:'Боковой веер вытянут по течению и отчётливо отделён от опор.',
 W03:'Округлая щёчная камера не заслоняет глаз. Нужна проверка на воде при движении.',
 W04:'Сифоны вынесены на плечи и читаются по направлению выброса.',
 W05:'Жёсткая обойма противоречила растяжению ткани.',W06:'Выводные поры выглядели подвешенными каплями.',
 G01:'Угловатые пластины продолжают ритм панциря. На Земле невысокий контраст.',
 G02:'Зубцы ковша выступают вперёд и сохраняют линию рта.',
 G03:'Низкие кристаллы сидят в породе, читаются сильнее в профиль.',
 G04:'Растущий вверх венчик отличается от кристаллов развилками.',
 G05:'Узкий захват повторял клешни N03.',G06:'Пластины под лапами казались отдельными платформами.',
 I01:'Штатные плоские ласты занимают зону опоры целиком.',
 I02:'Чешуя на челюсти подчёркивает выдох, не закрывает зрачки.',
 I03:'Пластины капсулы продолжают ледяной гребень. Сложенные позы требуют проверки.',
 I04:'Снова клетка с сердечником под кристаллами.',I05:'Плоская лыжа дублировала ласту.',
 I06:'Острый терминальный кристалл отличим сбоку, близок по тону к хвосту.',
 L01:'Три раздельные точки роста выглядели наклеенными.',L02:'Рисунок повторял шипы без явного разветвления.',
 L03:'Вертикальные капсулы повторяли жёсткий резервуар.',L04:'Вилка с шарами терялась на фоне дуг.',
 L05:'Три индикатора не показывали направления импульса.',
 D01:'Низкая тёмная чешуя на чужом боку совместима с переходом в маскировку.',
 D02:'Цилиндр под горлом повторял огненное жерло.', D03:'Высокий вынос колена и тонкий конец дают паучью постановку.',
 D04:'Шар нависал над радужкой.', D05:'Светлая булава повторяла огненный хвост.',
 D06:'Клыки обрамляют нижнюю челюсть, кончики не закрывают глаза.',
 D07:'Узел горла походил на щёчную камеру.',
 N01:'Второй комплект тонких лап пересекался с родными опорами.',
 N02:'Короткая цепочка под тяжёлым хвостом заканчивалась лопаткой.',
 N03:'Разведённые пальцы оставляют видимый просвет для захвата.',
 N04:'Вилка повторяла L04 и добавляла вторую пару усов.',
 N05:'Шар на палочке дублировал сканер.',N06:'Симметричная тройка повторяла минеральный нарост.',
 N07:'Зубчатый край и открытый гребень мешали воспринимать спину как ложе.',
 N08:'Жёсткие прутья не позволяли увидеть мягкую складку.',
 N09:'Наклонный кристаллический веер отличается от волосков навигации.',
 N10:'Отдельные висячие капли повторяли орошение.',N11:'Шейные шарики не показывали направления выделения.',
 N12:'Та же цепь, что у прыжка, с заменой наконечника.',
 N13:'Локальный шарик не передавал объём брюшка.',N14:'Боковые лезвия походили на броню.',
 N15:'Обращённый назад гребень не перекрывает взгляд.',
 N16:'Мелкие маркеры не давали объёма ткани.',N17:'Повтор меховой подушки с жёсткой окантовкой.',
 N18:'Слишком похожи на уменьшенные боевые клешни.',N19:'Разная кривизна пальцев читается снизу. Проверить землю на склоне.',
 N20:'Парные расходящиеся ветви различимы в профиль. Проверить с боковым грузом.',
 ARC:'Равномерная толщина делала перемычки похожими на кабели.',B00:'Круглый выступ доминировал над ртом.'
};
const category=m=>m.art===old.find(x=>x.id===m.id).art?'A':
 'ARC L01 N05 B00 D04 N06'.split(' ').includes(m.id)?'B':
 'N01 N02 N04 N07 N08 N12 N13 N14 N17 F02 F03 F04 F06 W05 G06 E04'.split(' ').includes(m.id)?'D':'C';
const state=m=>({E01:'Врождённая опора · парение ожидает решения',I01:'Врождённая ласта · заморозка в проекте',
 W01:'Жабры Воды · в игре у других стихий',D01:'Маскировка Тьмы · в игре у других стихий',ARC:'Врождённые дуги',
 N01:'В игре · фенотип бегуна',N05:'В игре · свечение кончиков',G02:'В игре · мягкие блоки'})[m.id]??(m.ability?'В игре':'Проект');
const summary=m=>({A:'Сохранить',B:'Полировка',C:'Новая форма',D:'Новая интеграция'})[category(m)];
const tri=(list)=>list.reduce((s,m)=>s+m.triangles,0);
const rows=all.map((m,i)=>{
 assert(m.id===old[i].id&&diagnosis[m.id]);
 return [m.id,m.title,category(m),state(m),diagnosis[m.id],m.art,old[i].triangles+' → '+m.triangles].join(' | ');
});
fs.writeFileSync('docs/MUTATIONS_V5_CATALOG_RU.md','# Каталог V5 · аудит V4\n\nA — сохранить, B — полировка, C — новая форма, D — смена интеграции. Первые 61 позиции входят в матрицу. B00 и ARC учитываются отдельно.\n\nID | Название | Группа | Статус | Наблюдение V4 | Решение V5 | △ V4 → V5\n---|---|---|---|---|---|---\n'+rows.join('\n')+'\n');
console.log(tri(old),tri(all),tri(old.filter(m=>m.ability)),tri(all.filter(m=>m.ability)));
for(const group of 'ABCD')console.log(group,all.filter(m=>category(m)===group).map(m=>m.id).join(' '));

const photo=(key,label,base='gallery/')=>{
 const path=base+key+'.png';
 assert(fs.existsSync(dir+path),path);
 return '<figure><a href="'+path+'"><img loading="lazy" src="'+path+'" alt="'+label+'"></a><figcaption>'+label+'</figcaption></figure>';
};
const card=(title,body,note='')=>'<article><h3>'+title+'</h3><div>'+body+'</div><p>'+note+'</p></article>';
const section=(id,title,body)=>'<h2 id="'+id+'">'+title+'</h2><section>'+body.join('')+'</section>';
let html=`<!doctype html><html lang="ru"><meta charset="utf-8"><meta name="viewport" content="width=device-width, initial-scale=1">
<title>FOOM · Мутации V5</title><style>
*{box-sizing:border-box}body{background:#12151e;color:#edf0fa;font:16px/1.5 system-ui;margin:auto;max-width:1480px;padding:2vw}h1{font-size:clamp(34px,6vw,72px);line-height:1.04;margin:.4em 0}h2{scroll-margin-top:94px;margin-top:55px}nav{background:#12151ef5;position:sticky;top:0;padding:14px 0;display:flex;gap:14px;flex-wrap:wrap;border-bottom:1px solid #444d68}a,b{color:#8fe5cb}a{text-decoration:none}a:hover{text-decoration:underline}section{display:grid;grid-template-columns:repeat(auto-fit,minmax(min(520px,100%),1fr));gap:16px}article{background:#212635;border-radius:15px;padding:16px;min-width:0}article div{display:flex;gap:6px;align-items:center}figure{margin:0;flex:1;min-width:0}img{display:block;width:100%;border-radius:8px}p,figcaption{color:#b7c2d8;font-size:14px;margin:9px 0 0}h3{margin:0 0 12px;font-size:17px}small{color:#ffc579}summary{cursor:pointer}details{margin-top:12px}#game+section article div{align-items:flex-start} @media(max-width:640px){nav{font-size:12px;gap:8px}article{padding:10px}}
</style><body><small>FOOM　 /　 0.9.301　 /　 ХУДОЖЕСТВЕННАЯ ПРОВЕРКА</small><h1>Мутации V5</h1>
<p>61 позиция и два дополнительных модуля. Нажмите на изображение для полного размера. Цвета модельных примерок условны, в игре окраску определяет геном.</p>
<nav><a href="#diff">V4 → V5</a><a href="#alt">Варианты</a><a href="#groups">Форма</a><a href="#mix">Гибриды</a><a href="#game">Minecraft</a><a href="#review">Оценка</a><a href="#all">Каталог</a></nav>`;
const focus='N01 N07 N02 ARC L01 F03 W05 N08 L05 F06 N16 N13 N14 I04 L03 W03 W06 N10 N11 D07'.split(' ');
html+=section('diff','01　Сравнение моделей',focus.map(id=>card(id+' · '+by(id).title,
 photo(id+'-detail','V4','../mutations/gallery/')+photo(id+'-detail','V5'),diagnosis[id]+' '+by(id).art)));
html+=section('alt','02　Два варианта',focus.slice(0,3).map((id,i)=>card(by(id).title,
 photo('alt-'+id+'-detail','Вариант A')+photo(id+'-detail','Выбран B'),
 ['Двойная опора дробит силуэт. Одна широкая ступня лучше передаёт массу.','Поперечные валики получились слишком правильными. Выбраны продольные пучки.','Раздвоенная пятка скрывает изгиб. Цельная дуга яснее показывает направление толчка.'][i]+' <a href="alt-'+id+'.bbmodel">Исходник A</a>')));
html+='<h2 id="groups">03　Форма без цвета</h2>';
for(const row of groups)html+='<h3>'+row.replaceAll(' ','　/　')+'</h3><section>'+row.split(' ').map(id=>card(by(id).title,photo(id,'Силуэт')+photo(id+'-detail','Корень')+photo(id+'-mono-detail','Рельеф'),state(by(id)))).join('')+'</section>';
html+=section('mix','04　Межстихийные примерки',mixes.map(combo=>{
 const [host,...ids]=combo.split(' '),key='mix-'+combo.replaceAll(' ','-');
 return card(hosts[host]+' · '+ids.join(' + '),photo(key,'Общий вид')+photo(key+'-detail','Первый орган'),(ids.every(id=>by(id).ability)?'Игровые органы, модельная примерка':'Проектная комбинация')+' · '+ids.map(id=>by(id).title).join(' + '));
}));
const game=all.filter(m=>m.ability).map(m=>card(m.id+' · '+m.title,
 photo(m.id+'-new','Minecraft V4','../mutations/gallery/')+photo('game-'+m.id+'-new','Minecraft V5'),state(m)));
const shots={run:'Бегун с шипами · движение по ступени',ether:'Эфир · сферические опоры',ice:'Лёд · ласты',compress:'Хвост · подготовка',release:'Хвост · импульс',turn:'Молния · поворот',far:'Дальний план',cave:'Под каменным сводом',night:'Ночное освещение',sleep:'Ложе с игроком',rider:'Молния · всадник'};
for(const host of Object.keys(hosts))shots['cargo-'+host.toUpperCase()]=hosts[host]+' · экипировка';
for(const [key,title] of Object.entries(shots))if(fs.existsSync(files+'game-'+key+'.png'))game.push(card(title,photo('game-'+key,'Minecraft · диагностическая сцена')));
html+=section('game','05　Игровой клиент',game);
html+=section('review','06　Что проверить перед анимациями',[
 card('Пять наиболее удачных','','D06 · клыки оставляют глаза открытыми.<br>W02 · веер задаёт направление плавания.<br>N02 · теперь видна опорная пятка.<br>L01 · основание сливается с боком.<br>ARC · расширенные корни сохраняют просвет над шеей.'),
 card('Пять спорных','','N07 · край ещё угловат, смягчить короткими прядями.<br>F04 · каналы теряются, подогнать к контуру кожи.<br>G06 · уточнить постановку на склоне.<br>L02 · увеличить вынос развилки от плеча.<br>N10 · проверить читаемость фильер под хвостом.')
]);
html+=section('all','07　Каталог и исходники',all.map((m,i)=>card(m.id+' · '+m.title+'　<small>'+state(m)+'</small>',photo(m.id,'Модель')+photo(m.id+'-detail','Посадка'),
 summary(m)+' · '+old[i].triangles+' → '+m.triangles+' △ · <a href="'+m.id+'.bbmodel">Blockbench</a><br>'+diagnosis[m.id]+' '+m.art+'<details><summary>Шарниры</summary>'+m.hinges.map(([n,v])=>n+'　'+v.join(', ')).join('<br>')+'</details>')));
fs.writeFileSync(dir+'index.html',html+'</body></html>\n');

