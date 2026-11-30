import fs from 'node:fs';
import path from 'node:path';
import {createHash} from 'node:crypto';
import {compileAnimations} from './animations.mjs';

const output = 'build/blockbench/probe-client/resourcepacks/foom-probe/assets/foom/anatomy';
const examples = 'build/blockbench/e4-animations';
const uid = key => {
    const hex = createHash('sha256').update(key).digest('hex');
    return hex.replace(/^(........)(....)(....)(....)(............).*$/,'$1-$2-$3-$4-$5');
};
const key = (channel,time,xyz,interpolation='linear') => ({
    channel,time,interpolation,data_points:[Object.fromEntries(['x','y','z'].map((axis,i)=>[axis,String(xyz[i])]))]
});

function fixture(tree, source, prefix, make, states) {
    const project = JSON.parse(fs.readFileSync(source,'utf8'));
    const sourceCopy = examples+'/'+tree+'.bbmodel';
    const groups = new Map(project.groups.map(group=>[group.uuid,group.name]));
    const ids = new Map();
    function visit(node, parent) {
        const name = groups.get(node.uuid);
        const binding = parent ? parent+'/'+name : name;
        ids.set(binding,node.uuid);
        for (const child of node.children) if (typeof child !== 'string') visit(child,binding);
    }
    visit(project.outliner[0],'');
    const root = groups.get(project.outliner[0].uuid);
    const clip = (name,loop,length,bindings) => {
        const animators = Object.fromEntries(Object.entries(bindings).map(([binding,keys]) => {
            const uuid = ids.get(root+'/'+binding);
            if (!uuid) throw new Error(tree+': missing group '+binding);
            return [uuid,{type:'bone',name:binding.split('/').at(-1),
                keyframes:keys.map((frame,i)=>({...frame,uuid:uid(name+'/'+binding+'/'+i)}))}];
        }));
        return {uuid:uid(tree+'/'+name),name,loop,length,snapping:20,animators};
    };
    project.animations = make(clip);
    for (const texture of project.textures) {
        texture.relative_path = path.relative(path.dirname(sourceCopy),path.resolve(path.dirname(source),texture.relative_path)).replaceAll('\\','/');
    }
    write(sourceCopy,project);
    write(output+'/clips/e4_probe_'+tree+'.json',compileAnimations(project,sourceCopy,prefix));
    write(output+'/animation_states/'+tree+'.json',{clips:'foom:anatomy/clips/e4_probe_'+tree+'.json',states});
}

function write(file, data) {
    fs.mkdirSync(path.dirname(file),{recursive:true});
    fs.writeFileSync(file,JSON.stringify(data)+'\n');
}

fixture('land_head','blockbench/assemblies/foom_base.bbmodel','head',clip=>[
    clip('jaw_loop','loop',2, {
        'head/left_jaw':[key('rotation',0,[0,0,0]),key('rotation',0.5,[30,0,0]),
            key('rotation',1,[0,0,0]),key('rotation',2,[0,0,0])],
        'head/ROUND/left/socket':[key('scale',0,[1,1,1]),key('scale',0.5,[1.4,0.6,1.2]),key('scale',2,[1,1,1])]
    }),
    clip('jaw_walking','hold',1,{'head/left_jaw':[key('rotation',0,[-30,0,0])]})
],{idle:{clip:'jaw_loop',speed:1},moving:{clip:'jaw_walking',blend:0.4}});

fixture('guardian','blockbench/creatures/bone_guardian.bbmodel','',clip=>[
    clip('tail_wave','loop',2,{
        tail_0:[key('rotation',0,[0,0,0],'catmullrom'),key('rotation',0.5,[0,22,0],'catmullrom'),key('rotation',2,[0,0,0],'catmullrom')],
        tail_2:[key('rotation',0,[0,0,0],'catmullrom'),key('rotation',0.7,[0,0,18],'catmullrom'),key('rotation',2,[0,0,0],'catmullrom')],
        tail_4:[key('rotation',0,[0,0,0],'catmullrom'),key('rotation',1,[15,0,0],'catmullrom'),key('rotation',2,[0,0,0],'catmullrom')]
    })
],{idle:{clip:'tail_wave'}});

fixture('turret','blockbench/equipment/turret/foom_turret.bbmodel','',clip=>[
    clip('mechanism_once','once',0.5,{
        'rotating_base/head/indicators':[key('position',0,[0,0,0],'step'),key('position',0.1,[2,0,0],'step'),
            key('position',0.4,[0,0,0])]
    })
],{firing:{clip:'mechanism_once',speed:2,blend:0}});
console.log('Prepared four isolated Blockbench clips for jaw, joints, turret and state transition');
