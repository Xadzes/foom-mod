import fs from 'node:fs';
import path from 'node:path';
import {pathToFileURL} from 'node:url';

// Run from the FOOM 0.9.0.1 repository root. Read-only with respect to tracked files.
const root = path.resolve(process.argv[2] || process.cwd());
const bb = path.join(root, 'blockbench');
const catalog = JSON.parse(fs.readFileSync(path.join(bb, 'studio-catalog.json'), 'utf8')).polygonAnatomy;
if (!catalog || !catalog.modules?.foom_base_head) throw new Error('V2 polygonAnatomy catalog not found. Use FOOM 0.9.0.1.');
const originalFile = path.join(bb, catalog.file);
const candidateFile = path.join(path.dirname(originalFile), 'foom_full_v2_opt_b1_leg.bbmodel');
const original = JSON.parse(fs.readFileSync(originalFile, 'utf8'));
const candidate = JSON.parse(fs.readFileSync(candidateFile, 'utf8'));
const same = (a,b) => JSON.stringify(a) === JSON.stringify(b);
const stripGeometry = ({vertices,faces,...rest}) => rest;
if (!same(original.groups,candidate.groups) || !same(original.outliner,candidate.outliner) || !same(original.textures,candidate.textures) || !same(original.elements.map(stripGeometry),candidate.elements.map(stripGeometry)))
  throw new Error('Candidate does not match local V2 groups, hierarchy, element metadata or textures. No files written.');
const {polygonResources} = await import(pathToFileURL(path.join(bb,'tools','polygon-export.mjs')).href);
const assets = path.join(root,'src','main','resources','assets','foom');
const count = p => p.batches.reduce((n,x)=>n+x.indices.length/3,0)+p.children.reduce((n,x)=>n+count(x),0);
const metadata = p => ({...p,batches:p.batches.map(x=>({texture:x.texture})),children:p.children.map(metadata)});
const expected = {
  foom_base_head:[3746,1440],
  foom_base_segment:[376,180],
  foom_base_segment_middle:[376,180],
  foom_base_segment_rear:[376,180],
  foom_base_joint:[216,156],
  foom_base_tail:[216,156],
};
if (!same(Object.keys(catalog.modules).sort(),Object.keys(expected).sort())) throw new Error('Unexpected V2 module set.');
const outputs = new Map();
const report = [];
for (const [id,settings] of Object.entries(catalog.modules)) {
  const options = {...settings,textureNames:catalog.textureNames,textureOverrides:catalog.textureOverrides};
  const a=polygonResources(original,originalFile,id,options);
  const b=polygonResources(candidate,candidateFile,id,options);
  const key=`anatomy/polygon/${id}.json`;
  if (!fs.readFileSync(path.join(assets,key)).equals(a.get(key))) throw new Error('Local baseline differs from original source bake: '+id);
  for(const [k,v] of a) if(k!==key && !v.equals(b.get(k))) throw new Error('Unexpected texture change: '+k);
  const A=JSON.parse(a.get(key)), B=JSON.parse(b.get(key));
  if(!same(A.materials,B.materials)||!same(metadata(A.root),metadata(B.root))) throw new Error('Runtime material/part metadata changed: '+id);
  const actual=[count(A.root),count(B.root)];
  if(!same(actual,expected[id])) throw new Error('Unexpected triangle totals: '+id+' '+actual.join(' -> '));
  outputs.set(key,b.get(key));
  report.push(`${id}: ${actual.join(' -> ')} triangles`);
}
// Do not write anything before all six bakes pass validation.
const pack=path.join(root,'build','foom-opt-b1-leg-resourcepack');
for(const [key,bytes] of outputs){
  const dest=path.join(pack,'assets','foom',key);
  fs.mkdirSync(path.dirname(dest),{recursive:true});fs.writeFileSync(dest,bytes);
}
fs.writeFileSync(path.join(pack,'pack.mcmeta'),JSON.stringify({pack:{pack_format:34,description:'FOOM 0.9.0.1 - Opt B1 leg benchmark'}},null,2)+'\n');
console.log(report.join('\n'));
console.log('Full authored model: 5090 -> 2136 triangles.');
console.log('Original resources unchanged.');
console.log('Resource pack folder: '+pack);
