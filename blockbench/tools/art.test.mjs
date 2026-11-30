import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {test} from 'node:test';
import {atomicWrite} from './art-files.mjs';
import {planAdditionalArt,publishFiles} from './art.mjs';
import {readItem} from './items-3d.mjs';

function fixture(t) {
    const root = fs.mkdtempSync(path.join(os.tmpdir(),'foom-art-'));
    t.after(()=>fs.rmSync(root,{recursive:true}));
    const assets = path.join(root,'src/main/resources/assets');
    const item = 'blockbench/test.bbmodel';
    const file = path.join(root,item);
    const texture = assets+'/foom/textures/item/texture.png';
    atomicWrite(texture,fs.readFileSync('src/main/resources/assets/foom/textures/item/feather_glider.png'));
    const project = {
        meta:{format_version:'5.0',model_format:'java_block'},
        resolution:{width:16,height:16},groups:[],
        textures:[{name:'texture.png',relative_path:path.relative(path.dirname(file),texture)}],
        elements:[{name:'blade',uuid:'blade',type:'cube',from:[4,4,4],to:[12,6,8],origin:[8,8,8],
            rotation:[0,0,90],faces:{south:{texture:0,uv:[0,0,8,16]}}}],
        outliner:['blade'],display:{gui:{rotation:[10,30,0]},fixed:{translation:[1,0,0],mirror:[true,false,false]}}
    };
    atomicWrite(file,JSON.stringify(project));
    const catalog = {items:[{id:'foom:existing_item',file:item}],components:[],animations:[]};
    atomicWrite(path.join(root,'blockbench/art-catalog.json'),JSON.stringify(catalog));
    return {root,assets,file,project,texture};
}

test('item import preserves pivot, UV and vanilla display transforms', t=>{
    const {assets,file,project}=fixture(t);
    const result=readItem(file,{},assets);
    assert.equal(result.loader,'foom:studio_item');
    assert.deepEqual(result.sprites,['foom:item/texture']);
    assert.deepEqual(result.display.fixed,{translation:[1,0,0],scale:[-1,1,1]});
    assert.deepEqual(result.quads[0].normal,[0,0,1]);
    assert.deepEqual(result.quads[0].vertices.map(v=>v.uv),[[0,0],[0,1],[0.5,1],[0.5,0]]);
    assert.ok(result.quads[0].vertices[0].position.every((v,i)=>Math.abs(v-[0.625,0.25,0.5][i])<1e-9));
    project.display.gui.rotation_pivot=[2,0,0];
    atomicWrite(file,JSON.stringify(project));
    assert.throws(()=>readItem(file,{},assets),/test\.bbmodel\/display\/gui\/rotation_pivot/);
});

test('bad sources abort planning before publication; identical outputs are incremental', t=>{
    const {root,file,project,texture}=fixture(t);
    const plan=planAdditionalArt(root);
    const [name,data]=[...plan][0];
    assert.equal(publishFiles(root,[{file:name,data:Buffer.from(data),old:null}]),1);
    const target=path.join(root,name);
    const original=fs.readFileSync(target);
    const before=fs.statSync(target).mtimeMs;
    assert.equal(publishFiles(root,[{file:name,data:Buffer.from(data),old:original}]),0);
    assert.equal(fs.statSync(target).mtimeMs,before);
    project.elements[0].to[0]+=1;
    atomicWrite(file,JSON.stringify(project));
    assert.notEqual(planAdditionalArt(root).get(name),data);
    atomicWrite(texture,Buffer.from('not a PNG'));
    assert.throws(()=>planAdditionalArt(root),/texture\.png: invalid PNG/);
    assert.deepEqual(fs.readFileSync(target),original);
    atomicWrite(file,'{');
    assert.throws(()=>planAdditionalArt(root),/test\.bbmodel:/);
    assert.deepEqual(fs.readFileSync(target),original);
});

test('publication restores already-written files if a later write fails', t=>{
    const {root}=fixture(t);
    const first=path.join(root,'first.json');
    atomicWrite(first,'old');
    const tasks=[{file:'first.json',data:Buffer.from('new'),old:Buffer.from('old')},
        {file:'second.json',data:Buffer.from('new'),old:null}];
    const write=(file,data)=>{
        if (file.endsWith('second.json')) throw new Error('simulated failed write');
        atomicWrite(file,data);
    };
    assert.throws(()=>publishFiles(root,tasks,write),/simulated/);
    assert.equal(fs.readFileSync(first,'utf8'),'old');
    assert.equal(fs.existsSync(path.join(root,'second.json')),false);
});
