import fs from 'node:fs';
import path from 'node:path';
import {atomicWrite} from './art-files.mjs';
import {readItem} from './items-3d.mjs';

const game = 'build/blockbench/probe-client';
const assets = game+'/resourcepacks/foom-probe/assets';
const source = 'build/blockbench/e5-items/feather_glider.bbmodel';
const output = assets+'/foom/models/item/feather_glider.json';
fs.rmSync(assets+'/foom/anatomy/turret.json',{force:true});
const faces = ['north','south','east','west','up','down'];
const textures = ['foom_crystal','feather_glider'].map(name=>({
    name:name+'.png', uuid:'e5000000-0000-4000-a000-00000000000'+(name==='foom_crystal'?'1':'2'),
    relative_path:path.relative(path.dirname(source),assets+'/foom/textures/item/'+name+'.png').replaceAll('\\','/'),
    uv_width:16,uv_height:16
}));
for (const {name} of textures) {
    atomicWrite(assets+'/foom/textures/item/'+name,
        fs.readFileSync('src/main/resources/assets/foom/textures/item/'+name));
}
const root='e5000000-0000-4000-a000-000000000003', joint='e5000000-0000-4000-a000-000000000004';
const cube='e5000000-0000-4000-a000-000000000005', wing='e5000000-0000-4000-a000-000000000006';
const box = (uuid,name,from,to,origin,rotation,texture) => ({
    uuid,type:'cube',name,from,to,origin,rotation,
    faces:Object.fromEntries(faces.map(face=>[face,{texture,uv:[0,0,16,16]}]))
});
const slots = ['gui','firstperson_righthand','firstperson_lefthand','thirdperson_righthand',
    'thirdperson_lefthand','ground','fixed','head'];
const project = {
    meta:{format_version:'5.0',model_format:'free',box_uv:false},name:'E5 equipped model probe',
    resolution:{width:16,height:16},textures,
    groups:[{uuid:root,name:'root',origin:[0,0,0],rotation:[0,27,0]},
        {uuid:joint,name:'hinge',origin:[1.25,1,0],rotation:[22,-18,11],scale:[1,1.15,0.8]}],
    elements:[box(cube,'core',[-3,-2,-2],[4,2,2],[0,0,0],[0,0,12],0),
        box(wing,'wing',[-4,0,-1],[6,1.5,0],[1.25,1,0],[15,12,0],1)],
    outliner:[{uuid:root,children:[cube,{uuid:joint,children:[wing]}]}],
    display:Object.fromEntries(slots.map((slot,i)=>[slot,{
        rotation:[17+i*2,31+i*9,-11],translation:[i+1,2-i,0],scale:[0.65+i*0.05,0.8,0.75]
    }]))
};
atomicWrite(source,JSON.stringify(project)+'\n');
atomicWrite(output,JSON.stringify(readItem(source,{},assets))+'\n');
project.elements[0].to[0]+=2.25;
const changed = path.dirname(source)+'/feather_glider_reimport.bbmodel';
atomicWrite(changed,JSON.stringify(project)+'\n');
atomicWrite(game+'/item-reimport.json',JSON.stringify(readItem(changed,{},assets))+'\n');
console.log('Prepared two successive 3D item bakes for the existing feather_glider');
