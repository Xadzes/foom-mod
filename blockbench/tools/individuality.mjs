// Run from the repository root. Coordinates in sixteenths, local +Z towards the face.
import fs from 'node:fs';
import assert from 'node:assert/strict';
import {deflateSync,crc32} from 'node:zlib';
import {bakePolygon} from './polygon-export.mjs';
import {tissue} from './tissue.mjs';

const art='blockbench/individuality/', assets='src/main/resources/assets/foom/';
const out=assets+'anatomy/polygon/individuality/';
const check=process.argv.includes('--check');
function save(path,data){
    if(check) assert(fs.readFileSync(path).equals(Buffer.from(data)),path);
    else fs.writeFileSync(path,data);
}
for(const dir of [art,out])fs.mkdirSync(dir,{recursive:true});
const hosts=['ether','fire','water','earth','ice','lightning','darkness'];
const traits=['long_antennae','side_spikes','bone_visor','fluffy_crest','crystal_horns'];
const paint=[
    ['ffffff','75569d','c79af7','94fff1'],
    ['ffffff','502c3c','bd4431','ffc74a'],
    ['ffffff','156782','52d7bd','ffe6ba'],
    ['ffffff','704439','c48e54','afe87c'],
    ['ffffff','6389b8','a3e6fb','fbffff'],
    ['ffffff','523960','f1a525','96ffff'],
    ['ffffff','392744','8161aa','f3badf']
];
// Thin growth rings, ash, nacre, inclusions, frost, filaments and velvet.
const pixels=Buffer.alloc(64*193);
for(let y=0;y<64;y++)for(let x=0;x<64;x++){
    let i=Math.floor(y/6)%7,v=y%6,u=x%16;
    const mark=[(v+u)%5==0,(u*7+v*11)%13<2,(v+Math.round(1.2*Math.sin(u*.56)))%4==0,
        (u*3+v*5)%7<2,(u+v*2)%9===0,(u-v+8)%6===1,(u>>1)%3===1][i];
    const c=Buffer.from(paint[i][x>>4],'hex');
    for(let k=0;k<3;k++)pixels[y*193+1+x*3+k]=Math.min(255,Math.round(c[k]*(.75+.043*v+(mark?.14:0))));
}
const number=n=>{let b=Buffer.alloc(4);b.writeUInt32BE(n);return b};
function chunk(tag,bytes){
    let body=Buffer.concat([Buffer.from(tag),bytes]);
    return Buffer.concat([number(bytes.length),body,number(crc32(body))]);
}
const png=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([number(64),number(64),Buffer.of(8,2,0,0,0)])),chunk('IDAT',deflateSync(pixels)),chunk('IEND',Buffer.alloc(0))]);
save(assets+'textures/entity/polygon/individuality.png',png);

function antenna({tube,bud,fan,shard},i){
    const paths=[
        [[.4,2,.1],[1.38,4,-.17],[1.06,5.32,-1]],
        [[.68,1.9,.05],[1.67,3.8,.7],[1.42,5.8,.54]],
        [[.52,2.52,1.1],[2,4.28,2.1],[3.22,4.04,2.88]],
        [[.87,1.92,-.22],[1.12,3.77,-1.23],[2.08,4.95,-1.44]],
        [[.54,2.17,.23],[1.62,4.69,.55],[2.28,5.64,1.28]],
        [[.34,2,1.3],[1.5,3.7,1.88],[1.31,5.55,2.36]],
        [[1.21,2.63,.26],[1.92,4.71,-.86],[1.15,5.9,-1.71]]
    ][i];
    const [a,b,c]=paths,[x,y,z]=c;
    tube(0,[[0,-.55,0,.68],[...a,.41],[...b,.29]],6);
    tube(1,[[...a,.37],[...b,.36],[x,y,z,.21]],i===3?4:6);
    switch(i){
    case 0: bud(3,x,y+.93,z,.62,.75); bud(2,x,y,z,.42,.29);break;
    case 1: fan(2,b,[x+.41,y+.91,z-.6],.77,.67);bud(3,x+.16,y,z+.23,.49,.79);break;
    case 2: fan(2,b,[x+.79,y-.53,z+.48],.64,.34);bud(3,x+.63,y-.45,z+.3,.36);break;
    case 3: shard(x-.49,y-.56,z,1.73,.86,.54);bud(3,x-.34,y+.09,z+.68,.22);break;
    case 4: for(let k of [-1,0,1])shard(x,y-.22,z,1.32-k*k*.43,.33,k*.73);
        bud(3,x,y,z,.41);break;
    case 5: fan(2,a,[x+1.5,y-.5,z-.41],.34,.73);bud(3,x+1.5,y-.5,z-.41,.34);bud(3,x,y,z,.49);break;
    case 6: tube(2,[[x+.6,y-.6,z+.43,.29],[x,y,z,.52],[x-.86,y+.11,z+.05,.36],[x-1.29,y-.55,z+.26,.12]]);
        bud(3,x-.93,y-.24,z+.1,.33);break;
    }
}

function spikes({tube,bud,fan},i){
    bud(0,-.22,0,0,.92,1,1.75);
    for(let k of [-1,0,1]){
        const a=[.12,.05,k*1.03], len=[2.6,2.27,1.82,1.83,1.57,2.34,2.12][i]-.53*k*k;
        const b=[len,[1.34,.55,1.5,.9,-1.89,.94,-.77][i]-.27*k*k,k*1.83-[.87,1.9,.38,.1,.76,1.61,1.29][i]];
        if(i===2 || i===5){
            tube(i===2?2:1,[[...a,.5],[len*.76,.62,k*1.42-.56,.34],[...b,.22]],6);
            bud(3,...b,.31);
            if(i===2)fan(2,[len*.67,.51,k*1.42-.56],[len+.56,1,k*1.55-.9],.33,.82);
        }else if(i===6){
            tube(2,[[...a,.72],[1.34,.32,k*1.33-.58,.54],[...b,.29],[len-.2,-1.53,b[2]-.45,.045]],6);
        }else{
            tube(i===1?1:2,[[...a,.62],[len*.57,b[1]*.45,b[2]*.75,.69],
                [...b,i===3?.48:.045]],i===4?5:i===1?4:6,.87);
            if(i===0 || i===1)fan(3,[.21,.48,k*1.13],[len*.72,b[1]*.74+.43,b[2]*.83],.16,.85);
            if(i===3)bud(1,len*.71,.17,b[2],.54,.56);
        }
    }
}

function visor({tube,bud,fan},i){
    // Curved brow with an open eye socket and a short nasal keystone.
    const d=[.11,.22,.02,.4,.18,.09,.04][i];
    tube(i===6?2:1,[[-.08,0,0,.87],[1.91,.19,-.37,.96+d],[3.46,.34,-1.21,.71],
        [4.52,.47,-2.14,.55],[5.23,.16,-3.02,.16]],i===3?5:7,.77);
    tube(2,[[.02,.46,.24,.46],[1.86,.68,-.08,.54],[3.47,.82,-1.04,.36],[4.71,.71,-2.22,.11]],6,.8);
    if(i===0 || i===4)fan(3,[.12,.3,.62],[1.58,i===4?-1.41:-.76,.49],.4,.62);
    if(i===6)fan(1,[2,.51,.28],[2.4,-1.12,.66],.46,.58);
    if(i===5)tube(3,[[.17,-.55,.65,.17],[1.5,.34,.41,.19],[2.3,.24,.36,.15],[3.52,.49,-.53,.1]],5);
    for(let k=0;k<3;k++){
        let x=.49+k*1.07,z=.68-.125*x*x;
        if(i===2)fan(3,[x,-.27,z],[x+.42,1.22,z-.85],.28,.45);
        if(i===3)bud(2,x,0,z,.5,.75,.49);
        if(i===1)fan(3,[x,.61,z-.15],[x-.28,.12-k*.22,z+.13],.15,.82);
    }
}

function crest({tube,bud,fan},i,head){
    let h=[2.13,2.55,1.92,1.37,2.05,2.28,2.35][i];
    let span=head?.82:1.2;
    for(let k of [-1,0,1]){
        let z=k*span, height=h-.36*k*k, lean=[.29,.49,.65,.34,.66,.27,.15][i];
        let q=[.88,.59,1.63,.28,1.02,.7,1.4][i];
        tube(k===0?0:2,[[0,-.69,z,.7],[.19,.54,z-.18,.83],[lean,height*.84,z-q*.64,.48],
            [lean*1.3,height+.48,z-q,.065]],i===4?5:6,i===2?.35:.89);
        if(i===3)bud(3,lean,height,z-q,.53,.44);
        else if(i===5 || i===0) {
            fan(1,[.42,0,z],[.94,height+.65,z-q-.12],.2,.72);
            bud(3,.94,height+.64,z-q-.12,i===5?.15:.24);
        } else fan(i===1?3:1,[.59,.04,z],[1.11,height*.72,z-q-.34],.38,.67);
    }
}

function horn({tube,fan,bud,shard},i){
    bud(0,0,-.27,0,1.03,.86,1.2);
    const h=[3.09,2.86,2.58,2.42,3.65,2.73,2.93][i];
    if(i===2 || i===5) {
        tube(i===5?1:2,[[0,0,0,.71],[.56,1,-.38,.54],[1.47,1.52,-.61,.39],[1.83,h,-1.04,.16]],6);
        for(let k of [-1,1]){
            tube(2,[[.56,1,-.38,.35],[.75,1.52,k*.75,.32],[.65,h-.21,k*.91,.15]],5);
            bud(3,.65,h-.21,k*.91,i===2?.36:.21);
        }
    } else {
        const s=[.94,1.4,0,.71,.67,0,1.73][i];
        tube(i===1?1:2,[[0,-.4,0,.74],[.36,.74,-.45,1],[s,h*.74,-1.15,.64],
            [i===6?.75:s+.24,h,i===6?-1.88:-1.46,i===3?.41:.055]],i===1?4:i===4?5:7);
        if(i===3 || i===4)shard(.72,0,.16,h*.64,.49,.91);
        if(i===0 || i===1)fan(3,[.28,.2,.39],[s+.61,h*.8,-.81],.27,.68);
        if(i===6)fan(1,[.45,.42,.22],[1.86,1.93,-.37],.48,.61);
    }
}

function wing({tube,fan,bud}){
    bud(0,0,0,0,1.09,.77,1.46);
    tube(1,[[0,0,1,.62],[2,.75,1.54,.48],[4.75,1.6,.68,.37],[7.35,1.91,-1.27,.16]],7);
    for(let k=0;k<5;k++){
        const end=[7.55-k*.85,1.91-.17*k,-1.26-k*1.34];
        fan(k%2===0?2:1,[.22,.12,.91-.51*k],end,.39,4.05);
        fan(3,[.8,.38,1.06-.51*k],[end[0],end[1]+.06,end[2]],.115,1.32);
    }
}

let total=0;
for(const [i,host] of hosts.entries())for(const trait of i===0?[...traits,'wings']:traits){
    const id=host+'_'+trait;
    const {project,parts,limb}=tissue(id,png,i,{texture:'individuality'});
    for(const side of [-1,1]){
        switch(trait){
        case 'long_antennae': antenna(limb([2.35,13.07,.3],side),i);break;
        case 'side_spikes': spikes(limb([5.67,9.12,-.87],side),i);break;
        case 'bone_visor': visor(limb([0,11.76,3.94],side),i);break;
        case 'fluffy_crest':
            crest(limb([.77,13.68,.74],side,'head_'+(side>0?'right':'left')),i,true);
            crest(limb([.92,13.35,0],side,'deck_'+(side>0?'right':'left')),i,false);
            break;
        case 'crystal_horns': horn(limb([3.93,13.04,-1.14],side),i);break;
        case 'wings': wing(limb([4.3,11.96,0],side));break;
        }
    }
    const file=art+id+'.bbmodel';
    save(file,JSON.stringify(project));
    const {model}=bakePolygon(project,file,id,{group:'root',parts,textureNames:{0:'individuality'}});
    function validate(node){
        for(const batch of node.batches)for(const v of batch.vertices){
            assert(v.every(Number.isFinite)&&v.slice(3,5).every(n=>n>=0&&n<=1),id+' UV');
            assert(Math.abs(Math.hypot(...v.slice(5))-1)<.001,id+' normal');
        }
        node.children.forEach(validate);
    }
    validate(model.root);
    save(out+id+'.json',JSON.stringify(model));
    total+=project.elements.reduce((n,e)=>n+Object.keys(e.faces).length,0);
}
console.log('35 elemental traits + wings:',total,'triangles');
