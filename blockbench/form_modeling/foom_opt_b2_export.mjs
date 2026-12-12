import fs from 'node:fs';
import path from 'node:path';
import {spawnSync} from 'node:child_process';
// B2 is a root transform of the already validated B1 Leg export, not a rebake of the preview.
// This keeps every animated batch and motion pivot identical in local space.
const project = path.resolve(process.argv[2] || process.cwd());
const base=path.join(project,'build','foom-opt-b1-leg-resourcepack');
const dest=path.join(project,'build','foom-opt-b2-resourcepack');
const rel='assets/foom/anatomy/polygon';
const modules={head:1440,segment:180,segment_middle:180,segment_rear:180,joint:156,tail:156};
const fail=s=>{throw new Error(s)};
if(!fs.existsSync(path.join(base,rel,'foom_base_head.json'))){
 const exp=path.join(project,'blockbench','form_modeling','foom_opt_b1_leg_export.mjs');
 if(!fs.existsSync(exp))fail('B1 Leg resourcepack missing. Run the previous B1 Leg exporter first.');
 const res=spawnSync(process.execPath,[exp,project],{cwd:project,stdio:'inherit'});
 if(res.error || res.status!==0)fail('B1 Leg export failed.');
}
const count=p=>p.batches.reduce((n,b)=>n+b.indices.length/3,0)+p.children.reduce((n,c)=>n+count(c),0);
const near=(a,b)=>Array.isArray(a)&&a.length===b.length&&a.every((v,i)=>Math.abs(v-b[i])<1e-6);
const S=[.85,.9,.7], anchor=[0,9.25/16,-5.75/16];
const data=new Map();
for(const [id,n] of Object.entries(modules)){
 const key=`foom_base_${id}.json`, bytes=fs.readFileSync(path.join(base,rel,key)), m=JSON.parse(bytes);
 if(m.format!=='foom:polygon/1'||count(m.root)!==n)fail('Wrong B1 resource: '+key);
 if(id==='head'){
  const r=m.root;
  if(r.name!=='head'||!near(r.pivot,[0,9/16,0])||!near(r.rotation,[0,0,0])||!near(r.scale,[1,1,1])) fail('Unexpected head frame; refusing to guess.');
  r.pivot=r.pivot.map((v,i)=>anchor[i]+S[i]*(v-anchor[i]));
  r.scale=S;
  if(count(r)!==n)fail('Triangle count changed');
  data.set(key,Buffer.from(JSON.stringify(m)+'\n'));
 }else data.set(key,bytes);
}
// All inputs validated before writing. Never changes src, B1, or the JAR.
fs.mkdirSync(path.join(dest,rel),{recursive:true});
for(const [key,bytes] of data)fs.writeFileSync(path.join(dest,rel,key),bytes);
fs.writeFileSync(path.join(dest,'pack.mcmeta'),JSON.stringify({pack:{pack_format:34,description:'FOOM Opt B2 - head 85/90/70, B1 Leg body'}},null,2)+'\n');
console.log('B2: head X 85%, Y 90%, Z 70%; neck pivot preserved.');
console.log('Head: 1440 triangles; other five modules byte-identical to B1 Leg.');
console.log('Motion channels, local pivots, UV and texture references unchanged.');
console.log('Resource pack: '+dest);
