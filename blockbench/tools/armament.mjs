// Run from project root with Node 22+. Model units are pixels, firing axis is -Z.
import fs from 'node:fs';
import {deflateSync, crc32} from 'node:zlib';
import {createHash} from 'node:crypto';
const assets='src/main/resources/assets/foom/';
const out='blockbench/armament/';
for(const dir of [out,assets+'anatomy/armament']) fs.mkdirSync(dir,{recursive:true});
const save=(path,data)=>fs.writeFileSync(path,JSON.stringify(data)+'\n');
const u32=n=>{const b=Buffer.alloc(4);b.writeUInt32BE(n);return b};
function chunk(tag,data){
  const payload=Buffer.concat([Buffer.from(tag),data]);
  return Buffer.concat([u32(data.length),payload,u32(crc32(payload))]);
}
// 8x8 weathered metal, leather, brass, mineral and luminous facets.
const palette=['363343','666275','bb773f','713e30','e2ae61','ffffff','9e55dc','fa5424','19cce8','dc8d31','addffd','ffce27','922044','28202d','99745d','ceeaff'];
const pixels=Buffer.alloc(128*385);
for(let y=0;y<8;y++)for(let x=0;x<128;x++){
  const m=x>>3,u=x%8,edge=u===0||y===0?26:u===7||y===7?-32:0;
  let v=parseInt(palette[m],16);
  let shade=edge+((x*313+y*143+x*y*71)%23)-11;
  if(m>=5&&m<=12)shade+=u+y<6?38:u>y+1?-23:0;
  if(m<5&&u===1&&(y===1||y===6))shade+=65;
  for(let i=0;i<3;i++) pixels[385*y+3*x+i+1]=Math.min(255,Math.max(0,((v>>(16-8*i))&255)+shade));
}
const png=Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',Buffer.concat([u32(128),u32(128),Buffer.from([8,2,0,0,0])])),chunk('IDAT',deflateSync(pixels)),chunk('IEND',Buffer.alloc(0))]);
fs.writeFileSync(assets+'textures/equipment/armament.png',png);
const families=[
 ['sputnik','turret','spear'],['spark','fire_turret','volcano'],['drop','water_turret','whirlpool'],
 ['hammer','earth_turret','cataclysm'],['icicle','cryostasis','absolute_zero'],
 ['discharge','cascade','thunderer'],['parasite','vampire','devourer']
];
const zero=[0,0,0],group=(pivot=zero)=>({pivot,angles:zero,cubes:[],children:{}});
const plus=(a,b)=>a.map((v,i)=>v+b[i]);
for(const [family,ids] of families.entries())for(const [size,id] of ids.entries()){
  const gem=6+family,scale=[.72,1,1.17][size];
  const root=group(),base=root.children.rotating_base=group();
  root.children.base=group();
  const head=base.children.head=group([0,8,0]);
  const glow=head.children.indicators=group();
  const barrel=head.children.barrel_center=group();
  let length=9;
  const box=(m,x,y,z,w,h,d,parent=head)=>{
    const from=[x-w/2,y-h/2,z-d/2],to=[x+w/2,y+h/2,z+d/2];
    const faces={};
    for(const f of ['north','south','west','east','up','down'])faces[f]={uv:[m*8,0,m*8+8,8]};
    parent.cubes.push({from,to,faces});
  };
  const lamp=(...args)=>box(5,...args,glow);
  const pair=fn=>{fn(-1);fn(1)};
  const ring=(r,z,m,t=2,d=2)=>pair(s=>{
    box(m,0,s*r,z,2*r+t,t,d);box(m,s*r,0,z,t,2*r-t,d)
  });
  const body=()=>{
    box(0,0,0,1,9,7,9);box(3,0,0,2,9.5,7.5,2);
    pair(s=>{box(2,s*4.65,0,-1,1,5,4);box(gem,s*5.2,0,-1,.5,2,2)});
    box(1,0,0,5,7,5,2);
  };
  const tank=()=>{box(gem,0,3,3,5,6,5);box(2,0,6,3,5.5,1,5.5);box(0,0,7,3,3,1,3)};
  box(0,0,1,0,9,2,8,base);box(2,0,2.5,0,7,1,6,base);box(1,0,4,0,5,3,5,base);
  switch(id){
    case 'turret': {
      // Preserve the animated rig and all three server muzzle transforms.
      base.pivot=[0,4,0];head.pivot=[0,12,0];root.children.turret_anchor=group();
      for(const name of ['foundation','armor','bolts'])root.children.base.children[name]=group();
      const housing=head.children.housing=group([0,-16,0]);
      const armor=head.children.armor_head=group([0,-16,0]);
      box(1,0,6,0,5,6,5,base);box(2,0,8,0,7,2,6,base);
      box(0,0,16,1,11,8,9,housing);box(6,0,16,5,7,6,4,housing);
      box(3,0,16,2,12,9,2,armor);box(6,0,21,3,4,4,4,housing);
      box(6,0,24,3,2,2,2,housing);
      pair(s=>{box(2,s*5.5,16,-1,1.5,6,4,armor);lamp(s*6.3,0,-1,.6,3,2)});
      for(const [side,x,y,depth] of [['left',-3,1,7],['right',3,1,7],['center',0,-2,8]]){
        const part=head.children['barrel_'+side]=group([x,y,-4]);
        box(1,0,0,-2,3.8,3.8,6,part);
        box(2,0,0,-4,4,4,1,part);
        box(13,0,0,1-depth,3.8,3.8,2,part);
        lamp(x,y,-4-depth,2.4,2.4,1);
        part.children['muzzle_'+side]=group([0,0,-depth]);
      }
      break;
    }
    case 'sputnik':
      body();box(6,0,5,1,3,4,3);box(6,0,7.5,1,1.5,1,1.5);
      box(1,0,0,-5,6,6,4);ring(2.5,-7,2,1.5);lamp(0,0,-8,3,3,2);break;
    case 'spear':
      body();length=18;box(6,0,4,2,4,4,5);box(6,0,6.5,2,2,2,3);
      box(13,0,0,-9,3,3,12);for(const z of [-5,-9,-13])ring(2.5,z,1,1.5,1.5);
      lamp(0,0,-15,2.5,2.5,4);box(6,0,0,-17.5,1.5,1.5,1);break;
    case 'spark':
      body();box(7,0,0,-5,5,5,4);box(2,0,0,-7,6,6,2);lamp(0,0,-8,4,4,2);
      for(const z of [0,2,4])box(1,0,4,z,6,1,1);break;
    case 'fire_turret':
      body();length=14;box(7,0,0,-6,6,5,6);box(0,0,0,-10,8,6,4);
      ring(4,-13,1);lamp(0,0,-12,6,6,1);
      pair(s=>{box(2,s*5,-2,-4,1.5,2,12);box(7,s*3,3,-4,1.5,1.5,10)});break;
    case 'volcano':
      body();length=11;box(7,0,0,-3,10,10,5);ring(5,-7,0,3,6);ring(5,-10,2,3);
      lamp(0,0,-5.7,7,7,1);pair(s=>box(7,s*4,4,2,2,5,3));break;
    case 'drop':
      body();tank();box(1,0,0,-5,4,4,4);box(2,0,0,-7,5,5,1);lamp(0,0,-8,2,2,2);break;
    case 'water_turret':
      body();tank();length=10;ring(4,-6,1,2.5,5);ring(4,-9,8,1.5,1);
      lamp(0,0,-5,4,4,2);pair(s=>box(2,s*5,0,-7,2,3,4));break;
    case 'whirlpool':
      length=3;ring(6,0,0,3,4);ring(5,-2,8,1,1);
      for(const s of [-1,1]){
        box(2,s*6,0,-2,3,3,2);box(8,s*7,-3,1,2,6,2);
        box(15,s*3,s*6,-3,4,2,1);box(15,s*6,-s*3,-3,2,4,1);
        lamp(s*6,0,-3,1.5,1.5,1);
      }break;
    case 'hammer':
      body();length=12;box(1,0,0,-6,3,3,6);box(2,0,0,-8,6,6,1);
      box(14,0,0,-10,5,5,4);pair(s=>box(0,s*3,-2,-8,1,2,9));lamp(0,4,1,3,2,3);break;
    case 'earth_turret':
      body();length=10;ring(4,-6,0,2,6);ring(4,-9,2,2);
      box(1,0,4,1,7,2,6);box(14,-1,5.5,0,4,2,3);box(14,2,6,2,3,3,3);
      for(let i=1;i<=4;i++){
        const charge=glow.children['charge_'+i]=group();
        pair(s=>box(5,s*5.5,0,2*i-5,1,3,1,charge));
      }break;
    case 'cataclysm':
      length=0;box(0,0,7,0,16,3,6);box(1,0,4,0,3,6,3);
      box(14,0,0,0,7,6,7);box(2,0,0,0,8,2,8);lamp(0,-3,0,6,1,6);
      pair(s=>{box(1,6*s,0,0,3,13,5);box(2,s*6,4,0,4,2,6);box(9,s*6,-2,-3,3,7,2);
        box(0,s*5,-6,0,6,2,7)});break;
    case 'icicle':
      body();length=12;for(const x of [-3,0,3]){
        box(1,x,0,-6,2.5,3,6);box(10,x,0,-9,2,2,4);lamp(x,0,-11,1,1,2)
      }break;
    case 'cryostasis':
      length=15;box(0,0,-1,0,6,4,16);box(3,0,0,6,7,5,3);
      pair(s=>{box(1,s*2,0,-2,1,2,16);box(0,s*6,0,-5,9,2,3);
        box(1,s*10,0,-2,2,2,6);box(2,s*10,0,1,2.5,3,2);
        for(let i=0;i<4;i++)box(3,s*(8.75-2.5*i),0,2+i,2.6,.6,1)});
      box(10,0,1,-3,2,2,18);lamp(0,1,-12,3,3,3);box(15,0,1,-14,1,1,2);break;
    case 'absolute_zero':
      length=2;box(0,0,-5,0,11,3,6);
      for(let x=-4;x<=4;x+=2)box(1,x,-5,-3,1,4,2);
      lamp(0,2,0,5,5,5);box(10,0,2,0,3,8,3);
      for(let i=0;i<6;i++){
        const a=i*Math.PI/3,arm=group([0,2,0]);arm.angles=[0,0,a];head.children['arm_'+i]=arm;
        box(1,0,6,1,2,6,2,arm);box(2,0,8,0,3,2,3,arm);box(10,0,8,-2,2.5,2.5,2,arm)
      }break;
    case 'discharge':
      body();pair(s=>{box(2,0,s*2,-6,2,1.5,7);box(4,0,s*2,-9,3,2,2)});lamp(0,0,-9,1,1,1);break;
    case 'cascade':
      box(0,0,-2,0,9,5,7);lamp(0,1,0,4,4,4);
      for(const s of [-1,0,1]){
        const arm=group([s*3,0,0]);arm.angles=[0,0,-s*.85];head.children['coil_'+(s+1)]=arm;
        box(2,0,4,0,3,7,3,arm);for(const y of [2,5,7])box(13,0,y,0,4,1,4,arm);
        box(11,0,8,0,2,2,2,arm)
      }length=2;break;
    case 'thunderer':
      length=1;box(2,0,1,0,7,13,7);
      for(const y of [-4,-1,2,5])box(13,0,y,0,8,1,8);
      pair(s=>{box(1,0,8,s*5,13,3,3);box(1,s*5,8,0,3,3,7);box(11,s*5,-3,0,2,4,3)});
      for(const x of [-5,0,5]){box(4,x,10,0,1,5,1);lamp(x,13,0,1.5,2,1.5)}break;
    case 'parasite':
      body();box(12,0,0,-5,4,4,5);lamp(0,0,-8,2,2,3);
      pair(x=>pair(y=>{box(12,x*4,y*3,-3,2,2,6);box(13,x*4,y*4,-6,2,3,2);
        box(12,x*3,y*5,-7,3,1,2)}));break;
    case 'vampire':
      length=11;body();pair(s=>{box(13,0,s*3,-6,5,2,7);box(12,0,s*2,-10,3,2,3);
        box(12,s*5,0,0,2,5,5);lamp(s*6,0,0,1,3,3);
        box(12,s*4,4,3,1.5,4,2);box(12,s*4,5,0,1.5,2,6);box(12,s*4,3,-3,1.5,4,2)});
      box(12,0,0,6,5,6,3);lamp(0,0,-4,3,3,2);break;
    case 'devourer':
      length=10;box(13,0,0,2,12,11,7);ring(4,-2,12,1,1);box(13,0,0,-2,6,6,2);
      pair(s=>{box(0,0,s*6,-3,14,3,10);box(2,0,s*6,-8,13,2,1);
        box(12,s*6,0,1,2,8,4);
        for(const x of [-5,-2,2,5]){box(12,x,s*4,-7,2,3,2);lamp(x,s*2.5,-7,1,1.5,1)}
      });break;
  }
  if(id!=='turret')barrel.children.muzzle_center=group([0,0,-length]);
  // Group only the moving pieces. Muzzle nodes stay fixed for the shared aiming rig.
  function moving(name,select,parent=head,pivot=zero){
    const part=group(pivot);
    parent.cubes=parent.cubes.filter(c=>{
      const [x,y,z]=c.from.map((v,i)=>(v+c.to[i])/2);
      if(!select(x,y,z,c.faces.up.uv[0]/8))return true;
      for(const key of ['from','to'])c[key]=c[key].map((v,i)=>v-pivot[i]);
      part.cubes.push(c);
      return false;
    });
    if(!part.cubes.length)throw Error(id+' missing '+name);
    parent.children[name]=part;
  }
  switch(id){
    case 'turret': moving('prism',(x,y)=>y>19,head.children.housing,[0,20,3]);break;
    case 'sputnik': moving('lens',(x,y,z)=>z===-7);break;
    case 'spear':
      for(let i=0;i<3;i++)moving('ring_'+i,(x,y,z)=>z===-5-4*i);
      break;
    case 'spark': moving('vents',(x,y)=>y===4);break;
    case 'fire_turret': moving('nozzle',(x,y,z)=>z===-13);break;
    case 'volcano': moving('mortar',(x,y,z)=>z<=-7);break;
    case 'hammer': moving('ram',(x,y,z)=>y===0&&z<=-6);break;
    case 'earth_turret': moving('breech',(x,y,z)=>z<=-6);moving('gravel',(x,y)=>y>5);break;
    case 'cataclysm': moving('hammer',(x,y)=>x===0&&y<7);break;
    case 'drop': moving('pump',(x,y,z)=>y===0&&z<=-5);break;
    case 'water_turret': moving('iris',(x,y,z)=>z===-9);break;
    case 'whirlpool': moving('blades',(x,y,z,m)=>m===15);break;
    case 'icicle': moving('needles',(x,y,z,m)=>m===10);break;
    case 'cryostasis':
      moving('string',(x,y,z,m)=>m===3&&z<6);
      moving('bolt',(x,y,z,m)=>m===10||m===15);break;
    case 'thunderer': moving('rods',(x,y)=>y===10);break;
    case 'discharge': case 'parasite': case 'vampire': case 'devourer':
      for(const sign of [-1,1]){
        const name=sign===1?'upper':'lower';
        moving(name,(x,y,z)=>Math.sign(y)===sign&&(
          id==='parasite'?Math.abs(y)>=3&&z<=-3:
          id==='devourer'?Math.abs(y)>=4:
          z<=-6));
        if(id==='devourer')moving('teeth_'+name,(x,y)=>Math.sign(y)===sign,glow);
      }break;
  }
  // Finishing passes use the local coordinates of the existing moving groups.
  const parts=head.children;
  const jaw=s=>s>0?parts.upper:parts.lower;
  const corners=fn=>pair(x=>pair(y=>fn(x,y)));
  switch(id){
    case 'sputnik': // lens locks and forked crystal cradle
      corners((x,y)=>box(4,x*2.35,y*2.35,-8,1.3,1.3,1,parts.lens));
      pair(s=>{box(2,s*2,4.5,1,1,3,3.5);box(4,s*2,6,1,1.4,1,2)});
      box(6,0,0,6.1,3,1.5,.6);break;
    case 'turret':
      for(const side of ['left','right','center']){
        const tube=parts['barrel_'+side];
        pair(s=>box(6,s*1.94,0,-1.7,.45,1.4,3.2,tube));
        box(4,0,1.93,-4,1.7,.6,1.4,tube);
      }
      pair(s=>{box(2,s*2.6,4,3,1.3,3,3);box(4,s*2.6,5.6,3,1.6,.8,2)});
      break;
    case 'spear':
      for(let i=0;i<3;i++)corners((x,y)=>
        box(i===1?4:6,x*2.55,y*2.55,-5-4*i,1.7,1.7,2.1,parts['ring_'+i]));
      pair(s=>box(2,s*2.4,4,2,1.1,1.7,5.2));break;
    case 'spark':
      pair(s=>{
        box(0,s*2.6,0,-5,1,4,2.4);
        box(4,s*2.7,0,-8,1.3,2,1.1);
        box(2,s*3,4,2,.8,1.5,5.4,parts.vents);
        box(7,s*3.1,4.8,2,.65,.5,2,parts.vents);
      });break;
    case 'fire_turret':
      corners((x,y)=>box(2,x*3.8,y*3.8,-13.6,2.1,2.1,1.4,parts.nozzle));
      pair(s=>{
        box(1,s*5,-2,-8,2,2.5,1.4);
        box(2,s*3,3,-6,2,2,1);
        box(7,s*4.1,0,-10,1,1.6,3);
      });break;
    case 'volcano':
      corners((x,y)=>{box(1,x*5.2,y*5.2,-6.8,3,3,4.2,parts.mortar);
        box(7,x*5.1,y*5.1,-11,1.3,1.3,.8,parts.mortar)});
      pair(s=>box(13,s*4,6.4,2,2.4,1,3.4));
      box(2,0,5,-3,3,1.4,3);break;
    case 'drop':
      pair(s=>{box(1,s*2.65,4.7,3,.8,2.2,2);box(8,s*2,0,-5,.8,1.4,2,parts.pump)});
      box(2,0,4.6,5.6,3,2,.7);box(15,0,4.6,6,1.7,1.3,.4);
      box(2,0,7.6,3,1,1,1);box(4,0,8.1,3,3,.6,.8);break;
    case 'water_turret':
      corners((x,y)=>{
        box(2,x*3.7,y*3.7,-8.6,2,2,1.5,parts.iris);
        box(15,x*3.15,y*3.15,-9.4,1.2,1.2,.7,parts.iris);
      });
      pair(s=>{box(8,s*5.1,1.5,-4,1,1.3,4);box(4,s*5.1,1.5,-5,1.6,1.7,1)});
      break;
    case 'whirlpool':
      pair(s=>{
        box(8,s*2,s*4.8,-3,2,2,1.4,parts.blades);
        box(8,s*4.8,-s*2,-3,2,2,1.4,parts.blades);
        box(1,s*7,-5,1,2.5,1.4,2.5);
      });
      corners((x,y)=>box(2,x*6,y*6,-2,2.4,2.4,1.3));break;
    case 'hammer':
      pair(s=>{
        box(2,s*3,-2,-11,1.6,2.6,1);
        box(9,s*1.9,0,-10.5,1,5.4,1.6,parts.ram);
        box(1,s*3,0,-5,1,3,3);
      });
      box(0,0,0,-12,3,3,.6,parts.ram);box(9,0,0,-12.4,2,2,.5,parts.ram);break;
    case 'earth_turret':
      corners((x,y)=>{box(1,x*4,y*4,-9,2.3,2.3,2.4,parts.breech);
        box(4,x*4,y*4,-10.3,1,1,.6,parts.breech)});
      pair(s=>{
        box(2,s*3.6,5,1,.9,2,6);
        box(9,s*2,5.8,-1.5,2,2,2,parts.gravel);
        box(14,s*3,0,-6,1,3,4,parts.breech);
      });
      box(13,0,0,-3.6,5,5,1);break;
    case 'cataclysm':
      pair(s=>{
        box(0,s*6,1,-3,3.5,1.2,2.6);
        box(4,s*6,4,-3.2,2,1.6,1);
        box(9,s*2,0,-4,1.5,4,1,parts.hammer);
        box(14,s*5,-6,-3.6,4,1.5,.8);
      });break;
    case 'icicle':
      for(const x of [-3,0,3]){
        box(2,x,0,-7,2.8,3.4,1);
        box(15,x,1,-9,1,.6,2.5,parts.needles);
        box(10,x,1.6,-5,1,.7,2.4);
      }
      box(1,0,4,2,5,1.4,2);break;
    case 'cryostasis':
      pair(s=>{
        box(2,s*5,0,-5,1.6,2.6,3.6);
        box(10,s*7,1,-5,3.5,1.1,1.6);
        box(4,s*10,1.5,1,1.5,1,1.5);
        box(15,s*1.35,1,-10,1,1,2.5,parts.bolt);
        box(10,s*1.3,2,4,1,1.3,3,parts.bolt);
        box(2,s*2.1,.9,-8,1.4,1,2);
      });break;
    case 'absolute_zero':
      for(let i=0;i<6;i++){
        const arm=parts['arm_'+i];
        box(10,0,5.5,-.2,1,3,1,arm);box(15,0,8,-3,1.3,1.3,1,arm);
      }
      pair(s=>box(2,s*5,-5,0,1.6,3.4,5));
      box(15,0,2,-2.5,2,2,1);break;
    case 'discharge':
      pair(s=>{
        box(13,0,s*2,-5,3,2.5,2,jaw(s));
        box(11,0,s*2,-6.4,2.7,2.1,.9,jaw(s));
        box(11,0,s*1.35,-9,1.4,1.6,1.4,jaw(s));
        box(2,s*2.5,3.5,1,1.4,1.3,5);
      });break;
    case 'cascade':
      for(let i=0;i<3;i++){
        const coil=parts['coil_'+i];
        box(4,0,3.5,0,3.5,.8,3.5,coil);
        box(4,0,7.6,0,3,.6,3,coil);
        box(11,0,9,0,1,1.6,1,coil);
      }
      box(2,0,-2,-3.6,5,2,1);break;
    case 'thunderer':
      for(const x of [-5,0,5]){
        box(2,x,10,0,2.4,1,2.4,parts.rods);
        box(11,x,11.5,0,1.6,.7,1.6,parts.rods);
      }
      corners((x,z)=>box(4,x*5,9.5,z*5,2,1,2));break;
    case 'parasite':
      corners((x,y)=>{
        box(2,x*4,y*3,-3,2.5,2.5,1,jaw(y));
        box(13,x*2,y*4,-7.5,1,2,1.4,jaw(y));
        box(12,x*2,y*3,-8,1.2,1.4,1.3,jaw(y));
      });break;
    case 'vampire':
      pair(s=>{
        box(2,s*4,5,1,2.1,2.5,1);
        box(2,s*4,5,-2,2.1,2.5,1);
        box(13,s*4,4,3,2,1.5,2.4);
        box(12,0,s*4,-6,2,1,5,jaw(s));
        box(2,0,s*3,-8,5.5,2.5,1,jaw(s));
        box(13,0,s*2,-11,1,1.4,2,jaw(s));
      });
      box(13,0,0,7.5,3,4,1);break;
    case 'devourer':
      corners((x,y)=>{
        box(2,x*6.8,y*5,-1,1.5,3,3,jaw(y));
        box(4,x*7.6,y*5,-1,.8,1.5,1.5,jaw(y));
        box(12,x*4,y*7.5,-4,2,1,6,jaw(y));
        box(13,x*4,y*6,-8.6,2,2.5,1,jaw(y));
      });break;
  }
  const elements=[],uuid=name=>createHash('sha1').update(id+'/'+name).digest('hex').slice(0,32).replace(/(.{8})(.{4})(.{4})(.{4})(.{12})/,'$1-$2-$3-$4-$5');
  function exportPart(name,node,parent){
    const resize=v=>v.map(n=>+(n*scale).toFixed(4));
    node.pivot=resize(node.pivot);
    const origin=plus(parent,node.pivot),children=[];
    for(const c of node.cubes){
      c.from=resize(c.from);c.to=resize(c.to);
      const key='part_'+elements.length;
      const faces=Object.fromEntries(Object.entries(c.faces).map(([k,v])=>[k,{...v,texture:0}]));
      elements.push({type:'cube',name:key,uuid:uuid(key),origin,from:plus(origin,c.from),to:plus(origin,c.to),faces,box_uv:false});
      children.push(uuid(key));
    }
    for(const [k,v] of Object.entries(node.children))children.push(exportPart(k,v,origin));
    return {name,origin,uuid:uuid(name),rotation:node.angles.map(a=>a*180/Math.PI),children};
  }
  const outliner=[exportPart('root',root,zero)];
  save(out+id+'.bbmodel',{meta:{format_version:'4.10',model_format:'free',box_uv:false},name:id,resolution:{width:128,height:128},elements,outliner,
    textures:[{uuid:uuid('atlas'),id:'0',name:'armament.png',source:'data:image/png;base64,'+png.toString('base64')}]});
  save(assets+'anatomy/armament/'+id+'.json',{root,texture:'textures/equipment/armament'});
  const item=id==='turret'?'crystal_turret':id==='earth_turret'?'earth_cannon':id;
  save(assets+'models/item/'+item+'.json',{parent:'builtin/entity'});
  console.log(id,elements.length);
}
