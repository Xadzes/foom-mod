import fs from 'node:fs';
import path from 'node:path';
import {pathToFileURL,fileURLToPath} from 'node:url';
// Only the three segment modules are rebuilt. Head, joint and tail are copied verbatim from tested B2.
const project=path.resolve(process.argv[2]||process.cwd());
const here=path.dirname(fileURLToPath(import.meta.url));
const bb=path.join(project,'blockbench');
const catalog=JSON.parse(fs.readFileSync(path.join(bb,'studio-catalog.json'),'utf8')).polygonAnatomy;
const base=path.join(project,'build','foom-opt-b2-resourcepack');
const dest=path.join(project,'build','foom-opt-b21-curvedlegs-resourcepack');
const rel='assets/foom/anatomy/polygon';
const candidateFile=path.join(here,'foom_b21_body_bake.bbmodel');
const candidate=JSON.parse(fs.readFileSync(candidateFile,'utf8'));
const original=JSON.parse(fs.readFileSync(path.join(bb,catalog.file),'utf8'));
const same=(a,b)=>JSON.stringify(a)===JSON.stringify(b);
const strip=({vertices,faces,...rest})=>rest;
if(!same(candidate.groups,original.groups)||!same(candidate.outliner,original.outliner)||!same(candidate.textures,original.textures)||!same(candidate.elements.map(strip),original.elements.map(strip)))throw Error('Local V2 source differs from the expected catalog. No changes written.');
const {polygonResources}=await import(pathToFileURL(path.join(bb,'tools','polygon-export.mjs')).href);
const count=p=>p.batches.reduce((n,b)=>n+b.indices.length/3,0)+p.children.reduce((n,c)=>n+count(c),0);
const meta=p=>({...p,batches:p.batches.map(b=>({texture:b.texture})),children:p.children.map(meta)});
const expected={head:1440,segment:180,segment_middle:180,segment_rear:180,joint:156,tail:156};
const replace=new Set(['segment','segment_middle','segment_rear']);
const outputs=new Map();
const near=(a,b)=>Array.isArray(a)&&a.length===b.length&&a.every((v,i)=>Math.abs(v-b[i])<1e-6);
for(const [part,n] of Object.entries(expected)){
 const id='foom_base_'+part, filename=id+'.json';
 const bytes=fs.readFileSync(path.join(base,rel,filename));
 const old=JSON.parse(bytes);
 if(old.format!=='foom:polygon/1'||count(old.root)!==n)throw Error('Unexpected B2 baseline: '+id);
 if(part==='head'&&!near(old.root.scale,[.85,.9,.7]))throw Error('B2 head scale missing.');
 if(!replace.has(part)){outputs.set(filename,bytes);continue;}
 const options={...catalog.modules[id],textureNames:catalog.textureNames,textureOverrides:catalog.textureOverrides};
 const resources=polygonResources(candidate,candidateFile,id,options);
 const data=resources.get('anatomy/polygon/'+filename), model=JSON.parse(data);
 if(!same(old.materials,model.materials)||!same(meta(old.root),meta(model.root))||count(model.root)!==228)throw Error('Unexpected body export: '+id);
 // Check that the exporter uses the original atlases present in the mod.
 for(const [k,v] of resources)if(k!=='anatomy/polygon/'+filename){
  const originalTexture=path.join(project,'src','main','resources','assets','foom',k);
  if(!fs.existsSync(originalTexture)||!fs.readFileSync(originalTexture).equals(v))throw Error('Texture mismatch: '+k);
 }
 outputs.set(filename,data);console.log(id+': 180 -> 228 triangles');
}
fs.mkdirSync(path.join(dest,rel),{recursive:true});
for(const [k,v] of outputs)fs.writeFileSync(path.join(dest,rel,k),v);
fs.writeFileSync(path.join(dest,'pack.mcmeta'),JSON.stringify({pack:{pack_format:34,description:'FOOM Opt B2.1 Curved Legs'}},null,2)+'\n');
console.log('B2 head, joint and tail copied unchanged. Full authored model: 2280 triangles.');
console.log('Resource pack: '+dest);
