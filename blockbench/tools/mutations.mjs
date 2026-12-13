// Symmetric organ library. Units are 1/16 block, +Z faces the nose.
import fs from 'node:fs';
import {createHash} from 'node:crypto';
import {deflateSync,crc32} from 'node:zlib';
import assert from 'node:assert/strict';
import {bakePolygon} from './polygon-export.mjs';

import {sculpt, notes} from './mutation-v5.mjs';
// The unqualified export must never put V4 meshes back into an active V5 client.
const v5=!process.argv.includes('--v4'), alt=process.argv.includes('--alternate');
assert(v5 || !alt, 'Alternates are V5 only');
const dir=v5?'blockbench/mutations_v5/':'blockbench/mutations/', assets=v5?'src/main/resources/assets/foom/':'build/dev-runs/mutation-v4-export/';
const check=process.argv.includes('--check');
function save(path,data){
    if(path.endsWith('mutation_matrix.json'))assert.deepEqual(JSON.parse(fs.readFileSync(path)),JSON.parse(data));
    else if(check) assert(fs.readFileSync(path).equals(Buffer.from(data)),path);
    else fs.writeFileSync(path,data);
}
fs.mkdirSync(dir,{recursive:true});
fs.mkdirSync(assets+'anatomy/polygon/mutations',{recursive:true});
const ids={W01:'GILLS',W02:'FINS',G01:'ARMOR',G02:'DIGGING_JAWS',L01:'ELECTRIC_SPINES',
    D01:'CAMOUFLAGE',N01:'RUNNER_LEGS',N02:'SPRING_LEGS',N03:'FRONT_CLAWS',N04:'SCANNER',
    N05:'GLOW_TIPS',N06:'SYMBIONT',N07:'FUR_BED',B00:'BOMBARDIER',ARC:'LIGHTNING'};
const priority='E02 E03 F01 F03 W02 W04 G02 G03 I02 I03 L01 L03 D03 D06'.split(' ');
const hosts={E:'ether',F:'fire',W:'water',G:'earth',I:'ice',L:'lightning',D:'darkness'};
const colors={E:'644496 c591ff afffff',F:'793448 fc682c ffe680',W:'22658b 3ecec4 c9fff6',
    G:'68454a c78a61 f9dd91',I:'426999 91ddff f2ffff',L:'533868 f5ab30 93ffff',
    D:'332146 9960bd e5aeff',N:'70455b e29779 ffe7af',B:'571f3c bb445f ff9347',A:'553550 f7af32 99ffff'};
const design=fs.readFileSync('blockbench/tools/mutation-design.txt','utf8').trim().split(/\r?\n/).map(x=>x.split('|'));
design.push(['B00','Бомбардир','Существующие снаряды','Мускульное жерло с розеткой'],
    ['ARC','Контур Молнии','Врождённые дуги','Два корня и светлая жила']);
const add=(a,b)=>a.map((v,i)=>v+b[i]), sub=(a,b)=>a.map((v,i)=>v-b[i]), mul=(a,n)=>a.map(x=>x*n);
const cross=([a,b,c],[d,e,f])=>[b*f-c*e,c*d-a*f,a*e-b*d], unit=a=>mul(a,1/Math.hypot(...a));
const uuid=s=>createHash('sha256').update(s).digest('hex').slice(0,32).replace(/(.{8})(.{4})(.{4})(.{4})(.{12})/,'$1-$2-$3-$4-$5');
const number=n=>{let b=Buffer.alloc(4);b.writeUInt32BE(n);return b};
function chunk(tag,bytes){
    let body=Buffer.concat([Buffer.from(tag),bytes]);
    return Buffer.concat([number(bytes.length),body,number(crc32(body))]);
}
const rows=Object.values(colors).map(s=>['ffffff',...s.split(' ')]);
rows[7]=['ffffff','5e4763','72cbb4','f9e4ba'];
const pixels=Buffer.alloc(64*193);
for(let y=0;y<64;y++)for(let x=0;x<64;x++){
    let rgb=Buffer.from(rows[Math.floor(y/6)%rows.length][x>>4],'hex');
    for(let k=0;k<3;k++)pixels[y*193+1+x*3+k]=Math.round(rgb[k]*(.8+.035*(y%6)+.02*((x>>1)%2)));
}
// The last four rows are outside the ten original material bands.
if(v5)for(let y=60;y<64;y++)for(let x=0;x<16;x++){
    const nap=194+(y-60)*12+((x*13+(y>>1))%5)*6;
    pixels.fill(nap,y*193+1+x*3,y*193+4+x*3);
}
const png=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([number(64),number(64),Buffer.of(8,2,0,0,0)])),chunk('IDAT',deflateSync(pixels)),chunk('IEND',Buffer.alloc(0))]);
fs.mkdirSync(assets+'textures/entity/polygon/',{recursive:true});
if(!alt)save(assets+'textures/entity/polygon/organ_tissue.png',png);
const sockets={
    antenna:[3.8,12.6,.2], cheek:[5,9,-2], jaw:[4,6.6,3.6], throat:[3.9,6.2,.3],
    nozzle:[0,6.2,5.75], side:[5.65,9.7,0], flank:[5,6.5,0], foot:[4.7,4.7,0],
    front:[5.6,9,2], claw:[5.2,4.6,3.8], back:[3.7,12.8,0], deck:[0,13.55,0],
    tail:[2.8,6,-5], spring:[0,4.65,-5.7], arc:[0,0,0], eye:[5.1,10.5,2.1]};
const zones={
    antenna:'E04 L04 N04 N05 N09 N15 N20', cheek:'W01 W03 N11',jaw:'F01 G02 G05 I02 D06 N18',
    throat:'D02 D07',nozzle:'B00',side:'E05 F02 F03 W05 G01 I03 I04 L01 L03 D01 N08 N14',
    flank:'F04 F06 W02 W06 L05 N13 N16 N19',foot:'G06 I01 I05 D03 N01',front:'E02 W04 L02',
    claw:'N03',back:'G03 G04 E01',deck:'E03 N06 N07 N17',tail:'F05 I06 D05 N10 N12',
    spring:'N02',arc:'ARC',eye:'D04'};
const manifest=[];
for(const [id,title,action,art] of design){
    if(alt && !['N01','N02','N07'].includes(id))continue;
    const zone=Object.keys(zones).find(z=>zones[z].split(' ').includes(id)), origin=sockets[zone];
    assert(origin,id);
    const project={meta:{format_version:'5.0',model_format:'free',box_uv:false},name:id,
        resolution:{width:64,height:64},textures:[{name:'organ_tissue.png',id:'0',uuid:uuid('tissue'),width:64,height:64,uv_width:64,uv_height:64,mode:'bitmap',visible:true,source:'data:image/png;base64,'+png.toString('base64')}],
        groups:[],outliner:[],elements:[]};
    function group(name,p,parent){
        const g={name,origin:p,rotation:[0,0,0],uuid:uuid(id+name),export:true,visibility:true};
        project.groups.push(g);
        const node={uuid:g.uuid,children:[],isOpen:true};
        (parent?.children??project.outliner).push(node);
        return node;
    }
    const root=group('root',[0,0,0]),parts={};
    for(const side of (origin[0]||id==='ARC'?[1,-1]:[1])){
        const mirror=([x,y,z])=>[side*x,y,z], pivot=mirror(origin);
        const name=side<0?'left':'right';
        let parent=group(name,pivot,root);
        parts[name]={motion:name,splitElements:true};
        let meshes={}, hinge=pivot, branch=name;
        function joint(label,point,nested=false){
            hinge=add(pivot,mirror(point));
            const suffix=label+'_'+name;
            const prev=nested?parent:root.children.find(c=>c.uuid===uuid(id+name));
            parent=group(suffix,hinge,prev);
            branch=(nested?branch:name)+'/'+suffix;
            parts[branch]={motion:suffix,splitElements:true};
            meshes={};
        }
        function tube(mat,path,n=6,flat=1){
            const key=['root_skin','cortex','tissue','vein'][mat]+'_'+branch.split('/').at(-1);
            if(!meshes[key]){
                const mesh={name:key,uuid:uuid(id+key),origin:hinge,type:'mesh',rotation:[0,0,0],
                    shading:'flat',render_sides:'front',export:true,visibility:true,vertices:{},faces:{}};
                meshes[key]=mesh;project.elements.push(mesh);parent.children.push(mesh.uuid);
            }
            const e=meshes[key], points=path.map(p=>p.slice(0,3));
            let u;
            const rings=points.map((p,i)=>{
                const t=unit(sub(points[Math.min(i+1,path.length-1)],points[Math.max(0,i-1)]));
                if(!u)u=Math.abs(t[1])>.9?[1,0,0]:[0,1,0];
                const v=unit(cross(t,u));u=cross(v,t);
                const r=path[i][3];
                return Array.from({length:n},(_,j)=>{
                    const a=2*Math.PI*j/n, k='v'+Object.keys(e.vertices).length.toString(36).padStart(6,'0');
                    e.vertices[k]=add(sub(pivot,hinge),mirror(add(p,add(mul(u,r*Math.cos(a)),mul(v,r*flat*Math.sin(a)))))).map(x=>+x.toFixed(5));
                    return k;
                });
            });
            function tri(a,b,c){
                if(side<0)[b,c]=[c,b];
                const x=mat*16+1,y=Object.keys(colors).indexOf(id[0])*6+.5;
                const fur=v5 && id==='N07' && mat===0;
                e.faces['f'+Object.keys(e.faces).length.toString(36).padStart(6,'0')]={vertices:[a,b,c],uv:fur?{[a]:[1,60.2],[b]:[14,60.9],[c]:[8,63.8]}:{[a]:[x,y],[b]:[x+14,y+2],[c]:[x+5,y+5]},texture:0};
            }
            for(let i=1;i<rings.length;i++)for(let j=0;j<n;j++){
                const k=(j+1)%n,a=rings[i-1],b=rings[i];
                tri(a[j],a[k],b[j]);tri(a[k],b[k],b[j]);
            }
            for(let j=1;j<n-1;j++){
                const a=rings[0],b=rings.at(-1);
                tri(a[0],a[j+1],a[j]);tri(b[0],b[j],b[j+1]);
            }
        }
        const bud=(m,x,y,z,r,h=r,w=1)=>tube(m,[[x,y-h,z,r*.32],[x,y-h*.32,z,r*.94],[x,y+h*.32,z,r],[x,y+h,z,r*.32]],6,w);
        const shard=(x,y,z,h,r,lean=.4)=>tube(2,[[x,y,z,r*.6],[x+lean*.35,y+h*.35,z,r],[x+lean,y+h*.83,z,r*.56],[x+lean*1.1,y+h,z,.055]],5);
        const fan=(m,a,b,r,w)=>tube(m,[[...a,r*.43],[...add(mul(a,.55),mul(b,.45)),r],[...b,.085]],6,w);
        const offsets=[-1,0,1];
        if(v5 && sculpt({id,alt,tube,bud,fan,shard,joint,side}))continue;
        if(id!=='ARC')bud(0,0,0,0,zone==='deck'?2:1,zone==='deck'?.8:.88,zone==='deck'?1.5:1.13);
        switch(id){
        case 'ARC': {
            const arch=[[4,12,.1,.84],[4.6,14,-.6,.68],[5.3,15.6,-2,.54],[5.8,16.3,-4,.42],
                [6,16.2,-6.5,.4],[5.9,15.5,-8.6,.47],[5.5,14,-10,.65],[4.7,12.4,-11,1],[4.2,11.4,-11.5,.8]];
            tube(1,arch,8);
            tube(3,arch.map(([x,y,z,r])=>[x+r*.89,y,z,r*.26]),5);
            bud(0,4.23,12.6,.1,1.14);bud(2,4.52,12.29,-11.5,1.14,1.03);
            break;
        }
        case 'E01':bud(2,1,-1,0,1.45);break;
        case 'E02':
            for(const s of [-1,1])fan(1,[0,0,s*.5],[2,2,s*1.5],.72,.6);
            shard(1,0,0,3.8,1.18,1.2);bud(3,2.4,1.9,.45,.4);break;
        case 'E03':
            bud(1,0,.4,0,3,.77,1.12);
            for(const s of [-1,1]){
                fan(2,[s,0,0],[3*s,2,0],1.45,.56);
                joint(s<0?'guide_a':'guide_b',[1.9*s,2.65,.4]);bud(3,1.9*s,2.65,.4,.45);shard(s,2.2,-.6,1,.32,-s*.4);
            }break;
        case 'E05':case 'F02':case 'G01':case 'I03':case 'D01':case 'N14':
            for(const j of offsets){
                const z=j*2;
                if(id==='I03'){joint('plate'+(j+1),[0,-2,z]);fan(j?2:3,[0,-2,z],[1.35,5-j*j,z-1],1.62,.62);}
                else if(id==='G01'||id==='F02')tube(j===0?2:1,[[0,-2,z,.6],[1,-.2,z,1.62],[.5,2,z+.5,1.36],[0,3,z,.45]],id==='G01'?5:7,1.25);
                else fan(id==='D01'?1:2,[0,-1,z],[id==='E05'?2.4:1.1,id==='N14'?1:2,z-2],1.1,.37);
            }break;
        case 'F01':case 'W04':case 'D02':case 'B00':{
            const r=id==='B00'?1.42:.88,x=id==='W04'?3.1:id==='B00'?0:.88;
            tube(2,[[0,0,-1,r],[x*.7,.1,.6,r*1.26],[x,.6,2,r*.76],[x,.7,2.5,r]],8);
            tube(1,[[x,.7,2.44,r*.76],[x,.7,2.62,r*.71]],8);
            bud(3,x,.7,2.65,r*.38,r*.36,.3);
            if(id==='F01')fan(3,[0,-.3,1],[.3,-1,-3],.3,.55);
            break;
        }
        case 'F03':case 'W05':case 'I04':case 'L03':case 'N08':
            bud(1,.4,0,0,2.3,2.24,1.38);
            if(id==='L03')for(const j of offsets)bud(3,2.25,0,j*1.55,.76,1.62);
            else if(id==='I04')for(const j of offsets)shard(1.7,-1,j,3,.69);
            else bud(id==='F03'?3:2,1.9,0,0,1.3,1.64,1.61);
            for(const j of offsets)tube(id==='N08'?0:2,[[1,-1.7,j*1.6,.34],[3.1,-.2,j*1.42,.28],[2.5,1.3,j*1.6,.3],[.6,2,j*1.8,.4]],5);
            break;
        case 'F04':case 'F06':case 'W06':case 'L05':case 'N16':case 'N10':
            for(const j of offsets){
                const z=j*1.57,down=['W06','N10'].includes(id);
                bud(0,.35,0,z,.84);bud(3,1,-.43,z,.58,down?1.13:.64);
                if(down)bud(1,1,-1.44,z,.32,.18);
                if(id==='F04')fan(3,[.9,0,z],[1.35,3,z+1],.29,.8);
            }break;
        case 'F05':case 'I06':case 'D05':
            fan(1,[0,0,0],[1,1,-4],1.1,.73);
            if(id==='I06')shard(1,0,-3,2,.8);
            else bud(3,1,1,-3.6,.72,id==='D05'?1.25:.72);break;
        case 'W01':case 'I02':
            for(const j of offsets){
                fan(j===0?3:2,[0,-.5,j],[1.75,id==='W01'?2+j:-1,j*1.3-1.6],.94,.39);
                if(id==='I02')fan(3,[.7,0,j],[1,.25,2.3],.23,.7);
            }break;
        case 'W02':
            for(const j of offsets){
                fan(2,[0,0,j],[4.4-j*j,-1,j*2.35-2.7],1.48,.29);
                fan(3,[.2,.3,j],[4-j*j,-.5,j*2.35-2.55],.17,.8);
            }break;
        case 'W03':case 'N11':case 'N13':case 'D07':
            bud(2,.6,-.6,0,1.36,id==='N13'?2:1.46,1.35);
            for(const j of [-1,1])bud(3,1.45,0,j*.9,.4);break;
        case 'G02':case 'G05':case 'N18':case 'N03':{
            const r=id==='N18'?.49:id==='G05'?.72:1.08;
            tube(1,[[0,0,0,r],[1,-.4,1.55,r*1.27],[1.2,-.65,3,r],[.3,-.4,4.3,r*.61],[-.65,.2,4.6,.12]],6);
            if(id==='G02')for(const j of offsets){
                fan(2,[.84,-.35,2.8+j],[-.84,1.28,3+j],.64,.85);
                bud(2,1.75-j*j*.34,-.42,2.65+j,.42,.71);
            }
            else {joint('pincer',[.6,0,1]);fan(2,[.6,0,1],[0,1.65,4],r*.72,.68);}
            break;
        }
        case 'G03':case 'N06':
            bud(1,0,.56,0,1.69,.75);
            for(const j of offsets)shard(j*.85,.45,j*.7,(id==='N06'?4:3.5)-j*j*1.55,j?.72:1.04,j*.69);
            bud(3,.3,1.65,.86,.46);break;
        case 'G04':
            bud(1,0,0,0,1.9,.85);
            for(const j of offsets){fan(2,[0,.2,j],[j*1.9,3.3,j],.84,.32);bud(3,j,2.35,j,.62)}break;
        case 'G06':case 'I01':case 'I05':
            tube(2,[[1,-3,-4,.4],[1,-4.1,0,1.25],[1,-4,3,.9],[1,-3,5,.26]],6,id==='I05'?.5:1.45);
            fan(1,[0,0,0],[1,-3,0],.85,.75);break;
        case 'L01':case 'L02':
            for(const j of offsets){
                let a=[0,0,j*1.5],b=[2.6-j*j*.72,2.55-j*j,j*2-1];
                bud(0,.36,0,j*1.5,.84);
                fan(1,a,b,.75,.86);
                tube(3,[[.75,.12,j*1.5+.49,.18],[b[0]*.62,b[1]*.45,(a[2]+b[2])/2+.64,.2],[...b,.1]],5);
                if(id==='L02')fan(2,[1,1,j*1.5],[3.6,1,j*2+.6],.45,.9);
            }break;
        case 'D03':case 'N01':
            for(const j of [-1,1]){
                const x=id==='D03'?5:3;
                joint(j<0?'hind':'fore',[0,0,j]);
                tube(1,[[0,0,j,.8],[x*.55,1,j*2,.89],[x,.65,j*2.6,.78]],6);
                fan(0,[.4,.4,j],[x,1.23,j*2.6],.34,.6);
                joint(j<0?'shin_hind':'shin_fore',[x,.65,j*2.6],true);
                tube(1,[[x,.65,j*2.6,.78],[x+.42,-2,j*2,.55],[x,-4.2,j*2,.56]],6);
                fan(2,[x,-4,j*2],[x-.4,-4.4,j*2+1.6],.61,.7);
            }break;
        case 'D04':bud(1,.5,.5,0,.79);bud(3,.93,.6,.36,.48);break;
        case 'D06':
            tube(2,[[0,0,0,.82],[.64,-.7,.86,.81],[.71,-1.75,1.58,.53],[.37,-2.47,2,.28],[-.27,-2.86,2.26,.056]]);
            bud(3,.98,-.6,1,.29);break;
        case 'N02':case 'N12':
            for(let j=0;j<4;j++){
                if(j===1)joint('flex',[0,-.35,-1]);
                if(j===3)joint('tip',[0,-1.5,-4],true);
                bud(j%2,0,-j*.43,-j*1.72,1.84-j*.22,1.36-j*.1);
            }
            for(const s of [-1,1]){
                if(id==='N12')tube(2,[[0,-1.5,-4.5,.76],[s*1.6,-1.5,-6,.62],[s*1.65,-1.1,-7.8,.51],[s*.52,-.65,-8.6,.17]]);
                else fan(2,[0,-1.8,-4.5],[s*2.15,-2,-8.8],1,.65);
            }break;
        case 'N07':case 'N17':
            bud(0,0,0,0,4.35,1.02,1.11);
            bud(3,0,1.07,0,3.6,.74,1.23);
            for(const s of [-1,1])for(let j=-2;j<=2;j++){
                bud(3,3.35*s,1.48,j*1.65,1.12,1.32);
                if(id==='N07')fan(3,[3*s,1,j*1.65],[3.78*s,3.03,j*1.65-.8],.68,.74);
            }break;
        case 'N19':
            for(const j of offsets)tube(2,[[0,0,j,.49],[1,-1,j,.46],[1.5,-3,j*1.4,.27],[.7,-4,j*1.4,.13]]);break;
        case 'N09':
            for(const j of offsets)shard(.25,.15,j*.48,2.4-j*j,.53,1.35-j*j*.62);
            bud(3,1.4,2.8,0,.4);break;
        case 'N15':
            tube(0,[[0,0,0,.49],[.68,1.84,.22,.38],[.5,3.8,-1.2,.27],[.12,4.6,-2.5,.19]]);
            for(const j of offsets)fan(2,[.58,2.45+j*.72,-.55-j*.5],[1.7-j*.33,3+j*.62,-2.5-j*.42],.42,.45);
            bud(3,.12,4.6,-2.5,.48);break;
        case 'N20':
            for(const j of [-1,1]){
                joint(j<0?'inner':'outer',[0,0,j*.36]);
                tube(0,[[0,0,j*.36,.43],[1.45,1.53,j*.85,.35],[2.7,1.75,-1+j*.82,.29],[3.1,1,-2+j*.64,.21]]);
                fan(2,[3.1,1,-2+j*.64],[2.6,.41,-2.53+j*.4],.45,.65);
                bud(3,2.65,.42,-2.54+j*.4,.26);
            }break;
        case 'E04':
            for(const j of offsets)shard(1.05+j*.68,1+j*j*.77,j*1.41,1.34,.46,j*.34);
            bud(3,.5,.75,0,.53);break;
        case 'N04':case 'N05':case 'L04':{
            const h=id==='N05'?2:3;
            tube(0,[[0,0,0,.51],[.9,h*.5,.8,.36],[1.32,h,1.4,.26]],5);
            bud(3,1.32,h,1.4,id==='N05'?.81:.55);
            if(id==='N04')bud(2,1.2,2,1.24,.57,.45);
            if(id!=='N05')for(const j of [-1,1]){
                fan(2,[1,h*.64,1],[2.25,h+.3,1+j],.31,.76);
                bud(3,2.25,h+.3,1+j,id==='L04'?.54:.27);
            }break;
        }
        default:throw Error(id);
        }
    }
    const file=dir+(alt?'alt-':'')+id+'.bbmodel';
    save(file,JSON.stringify(project));
    const {model}=bakePolygon(project,file,'organ_'+id.toLowerCase(),{group:'root',parts,textureNames:{0:'organ_tissue'}});
    function validate(node){
        for(const batch of node.batches)for(const v of batch.vertices){
            assert(v.every(Number.isFinite)&&v.slice(3,5).every(n=>n>=0&&n<=1),id+' UV');
            assert(Math.abs(Math.hypot(...v.slice(5))-1)<.001,id+' normal');
        }
        node.children.forEach(validate);
    }
    validate(model.root);
    if(ids[id]&&!alt)save(assets+'anatomy/polygon/mutations/'+id.toLowerCase()+'.json',JSON.stringify(model));
    const triangles=project.elements.reduce((n,e)=>n+Object.keys(e.faces).length,0);
    manifest.push({id,title,action,art:v5?notes[id]??art:art,zone,origin,triangles,ability:ids[id],priority:priority.includes(id),hinges:project.groups.slice(1).map(g=>[g.name,g.origin]),host:hosts[id[0]]??(id==='ARC'?'lightning':'fire')});
}
if(alt)process.exit(0);
save(dir+'catalog.json',JSON.stringify(manifest,null,2)+'\n');
console.log(manifest.length,'modules',manifest.reduce((n,m)=>n+m.triangles,0),'triangles');

// Columns follow ordinary elements by name, never enum ordinal.
const matrix={};
for(const m of manifest){
    if(m.id==='ARC')continue;
    const row={};
    for(const host of Object.values(hosts)){
        let fit='fit';
        if((m.zone==='antenna' && host==='lightning') || (m.zone==='foot' && ['ice','ether'].includes(host))
            || (m.zone==='jaw' && host==='earth') || (m.zone==='cheek' && host==='water'))fit='adapt';
        if(m.id==='G02'&&host==='earth')fit='enhance';
        if(['E01','I01'].includes(m.id))fit=m.host===host?'innate':'review';
        if(['W01','D01'].includes(m.id)&&m.host===host)fit='innate';
        row[host.toUpperCase()]=fit;
    }
    matrix[m.id]={ability:m.ability,hosts:row};
}
save('src/main/resources/data/foom/anatomy/mutation_matrix.json',JSON.stringify(matrix,null,2)+'\n');
