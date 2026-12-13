// Run from the repository root after export and gallery generation.
const fs=require('node:fs'), assert=require('node:assert/strict');
const path='blockbench/mutations_v5/', resources='src/main/resources/';
const read=p=>JSON.parse(fs.readFileSync(p));
const current=read(path+'catalog.json'), previous=read('blockbench/mutations/catalog.json');
const matrix=read(resources+'data/foom/anatomy/mutation_matrix.json');
const live=current.filter(m=>m.ability);
assert.equal(live.length,15);
assert.equal(new Set(current.map(m=>m.id)).size,63);
assert.equal(current.filter(m=>m.priority).length,14);
assert.equal(current.slice(0,61).reduce((n,m)=>n+Object.keys(matrix[m.id].hosts).length,0),427);
for(const [i,m] of current.entries()){
 const before=previous[i],id=m.id;
 assert.equal(id,before.id); assert.equal(m.ability,before.ability);
 const model=read(path+id+'.bbmodel');
 if(before.art===m.art)assert.deepEqual(model.elements,read('blockbench/mutations/'+id+'.bbmodel').elements,id);
 const runtime=resources+'assets/foom/anatomy/polygon/mutations/'+id.toLowerCase()+'.json';
 assert.equal(fs.existsSync(runtime),!!m.ability,id);
 if(m.ability){
   let triangles=0;
   function walk(node){
     for(const b of node.batches){
       assert(b.indices.every(k=>k>=0&&k<b.vertices.length));
       triangles+=b.indices.length/3;
     }
     node.children.forEach(walk);
   }
   walk(read(runtime).root);
   assert.equal(triangles,m.triangles,id);
 }
 if(['N01','N02','N07'].includes(id))assert.notDeepEqual(model.elements,read(path+'alt-'+id+'.bbmodel').elements);
}
for(const [id,names] of Object.entries({N01:['hind_right','hind_left','shin_hind_left','shin_hind_right'],N02:['flex_right','tip_right'],N12:['flex_right','tip_right'],ARC:['left','right']}))
 for(const name of names)assert(current.find(m=>m.id===id).hinges.some(([n])=>n===name),id+' '+name);
const html=fs.readFileSync(path+'index.html','utf8');
for(const [,link] of html.matchAll(/(?:src|href)="([^"#]+)"/g))assert(fs.statSync(path+link).size>0,link);
console.log('63 models, 427 fits, 15 runtime meshes, hinge names, gallery links OK');
