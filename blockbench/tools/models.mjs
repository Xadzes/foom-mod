// FOOM art pipeline. All coordinates are model pixels, with +Y up and +Z towards the snout.
import fs from 'node:fs';
import {forestPreview} from './preview.mjs';
import path from 'node:path';
import {createHash, randomUUID} from 'node:crypto';
import {spawnSync} from 'node:child_process';

const manifest = JSON.parse(fs.readFileSync('blockbench/manifest.json'));
const {source, texture, derived, anchors} = manifest;
const work = 'build/blockbench';
const texPath = path.relative(path.dirname(source), texture).replaceAll('\\','/');
const zero = [0,0,0];
const gameAssets = 'src/main/resources/assets/foom/';
const previewPath = 'blockbench/previews/foom_base_forest.bbmodel';
function atlasLocation() {
    const bytes=fs.readFileSync(texture);
    if(bytes.equals(fs.readFileSync(manifest.originalAtlas))) return 'textures/entity/caterpillar.png';
    const hash=createHash('sha256').update(bytes).digest('hex');
    return 'textures/entity/land/'+hash+'.png';
}
const corners = {
    down:['001','000','100','101'], up:['010','011','111','110'],
    west:['010','000','001','011'], north:['110','100','000','010'],
    east:['111','101','100','110'], south:['011','001','101','111']
};
const hidden = new Set(['head_fur','segment_fur','lid','hood','chitin','eclipse_large','eclipse_small','rear_spots']);
const add = (a,b) => a.map((v,i)=>v+b[i]);
const sub = (a,b) => a.map((v,i)=>v-b[i]);
function check(condition, context, reason) {
    if (!condition) throw Error(context + ': ' + reason);
}
function vector(a, length, context) {
    check(Array.isArray(a) && a.length === length && a.every(n=>Number.isFinite(n) && Math.abs(n)<1e5),context,'invalid coordinates');
    return a;
}
function id(key) {
    const s = createHash('sha256').update(key).digest('hex');
    return [s.slice(0,8),s.slice(8,12),'4'+s.slice(13,16),'8'+s.slice(17,20),s.slice(20,32)].join('-');
}
function splitParts(name, bone) {
    const antenna = ['antennae','antenna_tips'].includes(name);
    if (!antenna && !name.endsWith('_feet')) return bone;
    const children = {};
    bone.cubes.forEach((cube,i)=>{
        const side = cube.from[0]<0?'left':'right';
        const key = antenna ? side : (i<2?'rear':'front');
        const pivot = antenna ? [side==='left'?-3.2:3.2, name==='antennae'?14.45:16.3,2.5]
                              : [(cube.from[0]+cube.to[0])/2,3.6,(cube.from[2]+cube.to[2])/2];
        const group = children[key] ??= {pivot, angles:zero, children:{}, cubes:[]};
        group.cubes.push({...cube,from:sub(cube.from,group.pivot),to:sub(cube.to,group.pivot)});
    });
    return {...bone,cubes:[],children};
}
function exportProject(snapshot) {
    const groups=[], elements=[];
    function group(key,name,origin,rotation,visible) {
        const uuid=id(key);
        groups.push({uuid,name,origin,rotation,visibility:visible,export:true});
        return {uuid,isOpen:false,children:[]};
    }
    function append(parent,key,name,bone,parentOrigin,scale,visible) {
        const origin=add(parentOrigin,bone.pivot.map(n=>n*scale));
        visible = visible && !hidden.has(name);
        const item=group(key,name,origin,bone.angles.map(n=>n*180/Math.PI),visible);
        parent.children.push(item);
        bone.cubes.forEach((cube,i)=>{
            const uuid=id(key+'/'+i), faces={};
            for (const [face,order] of Object.entries(corners)) {
                const [tl,bl,br,tr] = order.map(k=>cube.faces[face][k]);
                check(tl[0]===bl[0] && tl[1]===tr[1] && br[0]===tr[0] && br[1]===bl[1], key,'unexpected baked UV orientation');
                faces[face]={uv:[...tl,...br],texture:0};
            }
            const position=v=>add(origin,v.map(n=>n*scale));
            elements.push({uuid,type:'cube',name:name+'_'+(i+1),from:position(cube.from),to:position(cube.to),
                origin,box_uv:false,autouv:0,faces,visibility:visible});
            item.children.push(uuid);
        });
        for (const [child,b] of Object.entries(bone.children)) append(item,key+'/'+child,child,b,origin,scale,visible);
    }
    const root=group('root','root',zero,zero,true);
    function section(name,key,offset,scale) {
        const origin=[0,0,offset], parent=group(key,key,origin,zero,true);
        parent.isOpen=true;
        root.children.push(parent);
        for (const binding of manifest[name]) append(parent,key+'/'+binding,binding,
            splitParts(binding,snapshot.body.children[binding]),origin,scale,true);
        if (name==='head') for (const binding of manifest.face)
            append(parent,key+'/'+binding,binding,snapshot.face.children[binding],origin,scale,true);
        for (const [anchor,pos] of Object.entries(anchors[name]))
            parent.children.push(group(key+'/'+anchor,anchor,add(origin,pos.map(n=>n*scale)),zero,true));
    }
    section('head','head',0,1);
    section('segment','segment',manifest.previewSegments[0].offset,1);
    root.isOpen=true;
    return {meta:{format_version:'5.0',model_format:'free',box_uv:false},name:'foom_base',
        resolution:{width:128,height:64},groups,elements,outliner:[root],
        textures:[{uuid:id('atlas'),name:'caterpillar.png',id:'0',relative_path:texPath,mode:'link',internal:false,uv_width:128,uv_height:64}]};
}
function atlas(args, input) {
    const run=spawnSync('java',['blockbench/tools/Atlas.java',texture,...args],{input,maxBuffer:8*1024*1024});
    check(!run.error && run.status===0,texture,run.error?.message ?? run.stderr?.toString());
    return run.stdout.toString().trim();
}
function validateTexture(project, file) {
    const t=project.textures?.[0];
    check(project.textures?.length===1 && t?.name==='caterpillar.png' && t.uv_width===128 && t.uv_height===64,source,'expected one 128 x 64 caterpillar.png atlas');
    check(t.relative_path && path.resolve(path.dirname(file),t.relative_path)===path.resolve(texture),source,'relink '+texture);
    const png=fs.readFileSync(texture);
    check(png.subarray(0,8).equals(Buffer.from('89504e470d0a1a0a','hex')) && png.readUInt32BE(16)===128 && png.readUInt32BE(20)===64,texture,'invalid PNG dimensions');
    check(!t.layers_enabled,t.name,'save a flattened PNG');
    const embedded=t.source?.startsWith('data:') ? Buffer.from(t.source.split(',')[1],'base64') : undefined;
    atlas(['check'],embedded);
}
function convert(p, file=source) {
    check(/^5\./.test(p.meta?.format_version) && p.meta.model_format==='free',source,'expected Blockbench 5 Generic Model');
    check(!p.animation_controllers?.length && !p.animations?.length,source,'keyframes are unsupported');
    validateTexture(p,file);
    const objects=new Map(), visited=new Set();
    for (const obj of [...p.groups,...p.elements]) {
        check(obj.uuid && !objects.has(obj.uuid),obj.name,'missing or duplicate UUID');
        objects.set(obj.uuid,obj);
    }
    function take(uuid,where) {
        check(objects.has(uuid) && !visited.has(uuid),where,'unknown or repeated reference '+uuid);
        visited.add(uuid);
        return objects.get(uuid);
    }
    function parse(node,parent,where) {
        const g=take(node.uuid,where);
        where+='/'+g.name;
        check(!g.type || g.type==='group',where,'expected group');
        const origin=vector(g.origin,3,where), rotation=vector(g.rotation??zero,3,where);
        check(g.export!==false,where,'export disabled');
        const result={pivot:sub(origin,parent),angles:rotation.map(n=>n*Math.PI/180), children:Object.create(null),cubes:[]};
        check(!g.mirror_uv && !g.reset && (!g.scale || g.scale.every(n=>n===1)),where,'unsupported group mirror, reset or scale');
        for (const child of node.children) {
            if (typeof child!=='string') {
                const name=objects.get(child.uuid)?.name;
                check(name && !Object.hasOwn(result.children,name),where,'duplicate group '+name);
                result.children[name]=parse(child,origin,where);
                continue;
            }
            const c=take(child,where), loc=where+'/'+c.name;
            check(!c.mirror_uv && !c.mesh && (c.render_order??'default')==='default',loc,'unsupported cube mirror or render order; mirror the face UV coordinates instead');
            check(c.type==='cube' && !c.box_uv && !c.inflate && !c.rescale && c.export!==false && (c.stretch??[1,1,1]).every(n=>n===1),loc,'only ordinary per-face UV cubes supported');
            const from=sub(vector(c.from,3,loc),origin), to=sub(vector(c.to,3,loc),origin);
            check(to.every((n,i)=>n>from[i]),loc,'cube has zero or negative size');
            const faces={};
            for(const face of Object.keys(corners)) {
                const f=c.faces[face];
                check(f && f.texture===0 && !(f.rotation??0),loc+'/'+face,'expected atlas 0 and unrotated face UV');
                const uv=vector(f.uv,4,loc+'/'+face);
                check(uv.every((n,i)=>n>=0 && n<=(i%2?64:128)),loc+'/'+face,'UV outside atlas');
                faces[face]=uv;
            }
            const angles=vector(c.rotation??zero,3,loc);
            const cube={from,to,faces};
            if(angles.some(Boolean)) {
                const pivot=sub(vector(c.origin,3,loc),origin);
                const key='$cube_'+result.cubes.length+'_'+Object.keys(result.children).length;
                result.children[key]={pivot,angles:angles.map(n=>n*Math.PI/180),children:{},cubes:[{...cube,from:sub(from,pivot),to:sub(to,pivot)}]};
            } else result.cubes.push(cube);
        }
        return result;
    }
    check(p.outliner?.length===1 && objects.get(p.outliner[0].uuid)?.name==='root',source,'expected root');
    const root=parse(p.outliner[0],zero,'');
    check(visited.size===objects.size,source,'orphaned group or element');
    function structural(bone,where,pivot) {
        check(bone && !bone.cubes.length && bone.angles.every(n=>n===0) && bone.pivot.every((v,i)=>Math.abs(v-pivot[i])<0.00001),where,'fixed scene group moved or contains cubes');
    }
    structural(root,'root',zero);
    check(Object.keys(root.children).length===2,source,'expected head and segment');
    for(const section of ['head','segment']) {
        const b=root.children[section];
        structural(b,section,section==='head'?zero:[0,0,manifest.previewSegments[0].offset]);
        const required=[...manifest[section],...Object.keys(anchors[section]),...(section==='head'?manifest.face:[])];
        for (const name of required) check(b.children[name],section,'missing '+name);
        for (const name of Object.keys(b.children)) check(required.includes(name),section,'unbound group '+name);
        for (const name of Object.keys(anchors[section])) {
            const anchor=b.children[name];
            check(!anchor.cubes.length && !Object.keys(anchor.children).length && anchor.angles.every(n=>!n),section+'/'+name,'expected empty pivot');
        }
        for(const side of ['left_feet','right_feet']) {
            const feet=b.children[side], where=section+'/'+side;
            onlyBindings(feet,['front','rear'],where);
            for(const pair of ['front','rear']) {
                const leg=feet.children[pair], slot=where+'/'+pair;
                check(leg,where,'missing '+pair);
                check(Object.keys(leg.children).every(name=>name.startsWith('$cube_')),slot,'leg groups must contain cubes directly');
                if(section==='segment' || pair==='front') {
                    check(leg.cubes.length || Object.keys(leg.children).length,slot,'missing leg geometry');
                }
            }
        }
    }
    const head=root.children.head.children;
    for(const side of ['left','right']) {
        for(const name of ['antennae','antenna_tips']) check(head[name].children[side],name,'missing '+side);
        const eye=head.ROUND.children[side], socket=eye?.children.socket, lens=socket?.children.lens;
        for(const [node,names] of [[eye,['temple','socket']],[socket,['inner_wall','bevel','hood','chitin','lens']],
            [lens,['well','iris','pupil','glint','eclipse_large','eclipse_small','lid']]])
            for(const name of names) check(node?.children[name],'ROUND/'+side,'missing '+name);
    }
    function onlyBindings(group,names,where) {
        check(!group.cubes.length && Object.keys(group.children).every(name=>names.includes(name)),where,'add cubes inside a rendered material group');
    }
    onlyBindings(head.ROUND,['left','right'],'ROUND');
    for(const side of ['left','right']) {
        const eye=head.ROUND.children[side], socket=eye.children.socket;
        onlyBindings(eye,['temple','socket'],'ROUND/'+side);
        onlyBindings(socket,['inner_wall','bevel','hood','chitin','lens'],'ROUND/'+side+'/socket');
        onlyBindings(socket.children.lens,['well','iris','pupil','glint','eclipse_large','eclipse_small','lid'],'ROUND/'+side+'/lens');
    }
    check(head.ROUND.angles.every(n=>!n) && head.ROUND.pivot.every(n=>!n),'ROUND','move individual eye groups');
    return {generated:'Blockbench import, format 1',texture:atlasLocation(),head,segment:root.children.segment.children};
}
function backup(file,bytes) {
    const hash=createHash('sha256').update(bytes).digest('hex');
    const target=path.join('blockbench/backups',hash+'-'+path.basename(file));
    fs.mkdirSync(path.dirname(target),{recursive:true});
    if(!fs.existsSync(target)) fs.writeFileSync(target,bytes,{flag:'wx'});
}
function write(file,data) {
    fs.mkdirSync(path.dirname(file),{recursive:true});
    if(fs.existsSync(file) && fs.readFileSync(file).equals(Buffer.from(data))) return;
    const temp=file+'.'+randomUUID()+'.tmp';
    try {
        fs.writeFileSync(temp,data,{flag:'wx'});
        if(fs.existsSync(file) && !file.startsWith(work+'/')) backup(file,fs.readFileSync(file));
        fs.renameSync(temp,file);
    } finally {fs.rmSync(temp,{force:true});}
}
try {
    const action=process.argv[2];
    if(action==='export') {
        const p=exportProject(JSON.parse(fs.readFileSync(work+'/baked.json')));
        const reference=convert(p);
        write(work+'/reference.json',JSON.stringify(reference)+'\n');
        if(!fs.existsSync(source)) write(source,JSON.stringify(p)+'\n');
        else {
            const candidate=work+'/export/foom_base.bbmodel';
            p.textures[0].relative_path=path.relative(path.dirname(candidate),texture).replaceAll('\\','/');
            write(candidate,JSON.stringify(p)+'\n');
            console.log('Existing source protected. Comparison export: '+candidate);
        }
    } else {
        const input=action==='check-editor' ? process.argv[3] : source;
        const project=JSON.parse(fs.readFileSync(input));
        const result=convert(project,input);
        const data=JSON.stringify(result)+'\n';
        if(action==='check-editor') console.log('Editor save imported successfully');
        else if(action==='probe') {
            check(fs.readFileSync(derived,'utf8')===data,derived,'import first');
            const project=JSON.parse(fs.readFileSync(source));
            const shell=project.groups.find(g=>g.name==='head_shell');
            const node=project.outliner[0].children.find(n=>n.children.some(c=>c.uuid===shell.uuid));
            const first=node.children.find(c=>c.uuid===shell.uuid).children.find(c=>typeof c==='string');
            const cube=project.elements.find(c=>c.uuid===first);
            cube.from[0]+=0.25;
            cube.to[0]+=0.25;
            const dir=work+'/probe-client', pack=dir+'/resourcepacks/foom-probe';
            fs.mkdirSync(pack+'/assets/foom/anatomy',{recursive:true});
            fs.writeFileSync(pack+'/assets/foom/anatomy/land.json',JSON.stringify(convert(project)));
            fs.writeFileSync(pack+'/pack.mcmeta',JSON.stringify({pack:{pack_format:34,description:'FOOM isolated model probe'}}));
            fs.writeFileSync(dir+'/options.txt','version:3955\nresourcePacks:["vanilla","mod_resources","mod/foom","mod/neoforge","file/foom-probe"]\nonboardAccessibility:false\n');
            fs.rmSync(dir+'/probe-result.txt',{force:true});
        } else if(action==='import') {
            const preview=forestPreview(project,manifest,id,colors=>atlas(colors));
            backup(source,fs.readFileSync(source));
            backup(texture,fs.readFileSync(texture));
            if (result.texture.startsWith('textures/entity/land/')) write(gameAssets+result.texture,fs.readFileSync(texture));
            write(previewPath,JSON.stringify(preview)+'\n');
            write(derived,data);
        }
        else if(action==='validate') {
            check(fs.readFileSync(derived,'utf8')===data,derived,'stale; run importFoomModels');
            check(fs.readFileSync(gameAssets+result.texture).equals(fs.readFileSync(texture)),texture,'stale game atlas');
            check(fs.readFileSync(previewPath,'utf8')===JSON.stringify(forestPreview(project,manifest,id,colors=>atlas(colors)))+'\n',previewPath,'stale preview');
        }
        else throw Error('expected export, import or validate');
        console.log(action+' OK: '+source);
    }
} catch(error) {
    console.error(source+' — '+error.message);
    process.exitCode=1;
}
