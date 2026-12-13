// Pixel paths on a 16x16 design grid. Each hexadecimal pair is a point.
import { deflateSync, crc32 } from 'node:zlib';
import fs from 'node:fs';
const dir='src/main/resources/assets/foom/textures/gui/genetics/';
fs.mkdirSync(dir,{recursive:true});
const gems=['77e4d7','ff8050','4aabf4','d8a566','a5eaff','ffda55','bb8bef','c1cbd2','fff1a7'];
const files={};
function ink(id,path,color=0){files[id]=[path,gems[color]]}
const elements=['ether','fire','water','earth','ice','lightning','darkness','neutral','light'];
const symbols=['8275a88967 2582d58d25','817634386ccaebc698976a685481','82394bbcdbd982 59aabb','2392d67923 267b7d 79d6','818e 26d9 29d6 53678aab','937775c58c888d4a397093','a255287cdac9ab7573a2','2872d88d28','838c 38c8 5582b58b55'];
const powers=['38258aabc6e4 476b8d 177982','247382c4b9886a3524 886757997a','556783a5 38679baa 2c5b9cdb','36a9 985ca5a998 699ccd','1b48698bcaeb 838a 5689b6','23769565 488cc8 539983a7','2874b5e87928 398dd5','3582c58b35','2882d88c28'];
elements.forEach((s,i)=>{ink('element_'+s,symbols[i],i);ink('power_'+s,powers[i],i)});
ink('tab0','2382d396c97d4723 5476b4 768c',3);
ink('tab1','3366a9bc 4396b82c 4594 5697 5aa9 4b8c');
ink('tab2','2845a4d87c28 6585a7896775',6);
ink('tab3','18485a758c96a8e8 3292 4ccb',1);
ink('form','34a3d68b462634 5475a5 5667 9a9c',3);
ink('empty','3262 92c2c5 c9cc9c 6c3c39 3532',7);
ink('armor','2382d3bb8d4523 347789c3 778c',3);
ink('gills','b2452b b5564b b8697d',2);
ink('fins','2c3685d3895b2c 2ca6 2c65',2);
ink('front_claws','36a264485a4c24 8b93d4b68b',3);
ink('scanner','838c 65754336 9585c3c6 32728ddc 28d8',0);
ink('glow_tips','4c6654 757395 9c96b4 34445234 b2d4b6a4b2',5);
ink('bombardier','2876a7cbbd6d28 625482a57562',1);
ink('runner_legs','32a3856a99cb 4555 2878 4b7b');
ink('electric_spines','2d33a69cb2d9 376babc9',5);
ink('digging_jaws','258362485c9b 95c3d6c98a 5b7d9b',3);
ink('camouflage','182584b5e89b6c28 5583b58855 3cc2',6);
ink('spring_legs','4c9a4a9866966292 3dcc');
ink('symbiont','8d8826465688 87a4d3c788 5574 7486',0);
ink('fur_bed','2985a8d5cc5d29 48855885 6a9b',3);
ink('wings','8d7423a8 7c36 8dc3d677 9ab7',6);
ink('long_antennae','6d682544 9d98c4e3 23353223 b2d3c5b2',0);
ink('side_spikes','2b3379659774c3db2b',3);
ink('bone_visor','236593c4db98794823 568998b6',8);
ink('fluffy_crest','3c2576839874b7d5bb3c',0);
ink('crystal_horns','6d3523666d 9dc5d3999d',6);
ink('small','4674a87746 397db9',7);
ink('medium','2873c87828 4686a87746 3cbb',3);
ink('large','2372c3d97d3923 4785a88747 8b85',1);
ink('shield','2473c4b87d4824 557594998a55',2);
ink('health','2843567485a3d5d87d28 56788897',1);
ink('stamina','83582888cc57 8558 7aab',5);
ink('land','436363486aae3e43 4867 2bbb',3);
ink('swim','264686a4c6 2856a9d8 2c5babdb',2);
ink('damage','3c936add 4ab2d3c68a 389d 5c39',1);
ink('flight','2b55c297b6698c2b 6895',0);
function u32(n){const b=Buffer.alloc(4);b.writeUInt32BE(n);return b}
function chunk(type,data){const b=Buffer.concat([Buffer.from(type),data]);return Buffer.concat([u32(data.length),b,u32(crc32(b))])}
for(const [id,[paths,color]] of Object.entries(files)){
    const mask=new Set();
    for(const path of paths.split(' ')){
        const points=path.match(/../g).map(p=>[parseInt(p[0],16),parseInt(p[1],16)]);
        for(let i=1;i<points.length;i++){
            const [x,y]=points[i-1],[u,v]=points[i],n=Math.max(1,Math.abs(u-x),Math.abs(v-y));
            for(let k=0;k<=n;k++)mask.add(Math.round(x+(u-x)*k/n)+16*Math.round(y+(v-y)*k/n));
        }
    }
    const pixels=Buffer.alloc(32*129);
    for(let i=0;i<256;i++){
        const rgb=mask.has(i)?(!mask.has(i-16)&&i<104?'fff8dc':color):mask.has(i-16)?'345365':null;
        if(!rgb)continue;
        for(let x=0;x<2;x++)for(let y=0;y<2;y++)
            pixels.writeUInt32BE(parseInt(rgb+'ff',16),(2*(i>>4)+y)*129+1+(2*(i%16)+x)*4);
    }
    fs.writeFileSync(dir+id+'.png',Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),
        chunk('IHDR',Buffer.concat([u32(32),u32(32),Buffer.from([8,6,0,0,0])])),
        chunk('IDAT',deflateSync(pixels)),chunk('IEND',Buffer.alloc(0))]));
}
console.log(Object.keys(files).length,'icons');
