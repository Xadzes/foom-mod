// Artist sources generated once from the Minecraft model builders. Edits are never reseeded.
import fs from 'node:fs';
import path from 'node:path';
import {createHash} from 'node:crypto';
import {spawnSync} from 'node:child_process';

const catalog = read('blockbench/studio-catalog.json');
const jsonPath = 'build/blockbench/studio-baseline.json';
const zero = [0, 0, 0];
const unit = [1, 1, 1];
const epsilon = 0.00002;
const corners = {
    down:['001','000','100','101'], up:['010','011','111','110'],
    west:['010','000','001','011'], north:['110','100','000','010'],
    east:['111','101','100','110'], south:['011','001','101','111']
};
const normals = {
    down: [0,-1,0], up: [0,1,0], west: [-1,0,0],
    north: [0,0,-1], east: [1,0,0], south: [0,0,1]
};
const add = (a,b) => a.map((n,i)=>n+b[i]);
const subtract = (a,b) => a.map((n,i)=>n-b[i]);
const multiply = (a,b) => a.map((n,i)=>n*b[i]);
const almost = (a,b) => a.length === b.length && a.every((n,i)=>Math.abs(n-b[i]) <= epsilon);

function read(file) { return JSON.parse(fs.readFileSync(file, 'utf8')); }
function write(file, data) {
    fs.mkdirSync(path.dirname(file), {recursive: true});
    const text = JSON.stringify(data)+'\n';
    if (!fs.existsSync(file) || fs.readFileSync(file, 'utf8') !== text) fs.writeFileSync(file, text);
}
function unchanged(file, data) {
    return fs.existsSync(file) && JSON.stringify(read(file))===JSON.stringify(data);
}
function requireThat(value, message) { if (!value) throw new Error(message); }
function uuid(key) {
    const id = createHash('sha256').update('foom/studio/'+key).digest('hex');
    return id.slice(0,8)+'-'+id.slice(8,12)+'-4'+id.slice(13,16)+'-8'+id.slice(17,20)+'-'+id.slice(20,32);
}
function modelPath(component) { return 'blockbench/'+component.file; }
function select(component, capture) {
    const tree = capture[component.tree];
    const selector = component.groups && new RegExp(component.groups);
    const children = Object.fromEntries(Object.entries(tree.children).filter(([name]) => !selector || selector.test(name)));
    requireThat(Object.keys(children).length, component.id+': no captured groups');
    return {...tree, children};
}
function atlas(component) {
    const file = catalog.textures[component.texture];
    const data = fs.readFileSync(file);
    return {file, width:data.readUInt32BE(16), height:data.readUInt32BE(20)};
}
function boxCorners(from, to, face) {
    return corners[face].map(corner => [...corner].map((bit,i) => bit==='0'?from[i]:to[i]));
}
function uvCorners([u,v,s,t], rotation=0) {
    const ordered = [[u,v],[u,t],[s,t],[s,v]];
    return ordered.map((_,i)=>ordered[(i+rotation/90)%4]);
}
function encodeUV(points, context) {
    for (const spin of [0,90,180,270]) {
        const reversed=points.map((_,i)=>points[(i+(4-spin/90))%4]);
        const uv=[...reversed[0],...reversed[2]];
        if (uvCorners(uv, spin).every((value,i)=>almost(value, points[i]))) {
            return spin ? {uv, texture:0, rotation:spin} : {uv, texture:0};
        }
    }
    throw Error(context+': UV cannot be represented by an editable cuboid');
}
function cubeData(cube, scale, tex, context) {
    const points = Object.values(cube.faces).flatMap(face => face.vertices.map(vertex => vertex.position));
    // Keep deformed bounds from the polygons, not the undeformed ModelPart.Cube metadata.
    const from = zero.map((_,i)=>Math.min(...points.map(p=>p[i])));
    const to = zero.map((_,i)=>Math.max(...points.map(p=>p[i])));
    const faces = {};
    for (const face of Object.keys(corners)) {
        const baked = cube.faces[face];
        if (!baked) continue;
        const positionUV = boxCorners(from,to,face).map(point=>{
            const matching = baked.vertices.filter(v=>almost(v.position,point));
            requireThat(matching.length===1, context+'/'+face+': vertices do not define a unique cuboid corner');
            return multiply(matching[0].uv, [tex.width,tex.height]);
        });
        faces[face] = encodeUV(positionUV, context+'/'+face);
    }
    return {from:multiply(from,scale), to:multiply(to,scale), faces};
}
function seedProject(component, tree, tex) {
    const groups=[], elements=[];
    function append(part, name, key, parentOrigin, visible, depth) {
        requireThat(almost(part.scale,unit) || !Object.keys(part.children).length,
            key+': scaled hierarchy needs explicit project representation');
        const origin=add(parentOrigin,part.pivot);
        visible = visible && (depth!==1 || !component.visible || component.visible.includes(name));
        const id=uuid(key);
        groups.push({uuid:id,name,origin,rotation:part.angles.map(n=>n*180/Math.PI),visibility:visible,export:true});
        const children=part.cubes.map((cube,index)=>{
            const info=cubeData(cube,part.scale,tex,key+'/'+(index+1));
            const id=uuid(key+'/cube/'+index);
            elements.push({uuid:id,type:'cube',name:name+'_'+(index+1),from:add(origin,info.from),
                to:add(origin,info.to),origin,box_uv:false,autouv:0,faces:info.faces,visibility:visible});
            return id;
        });
        for(const [child,snapshot] of Object.entries(part.children)) {
            children.push(append(snapshot,child,key+'/'+child,origin,visible,depth+1));
        }
        return {uuid:id,isOpen:depth<=1,children};
    }
    const outliner=[append(tree,'root',component.id,zero,true,0)];
    return {meta:{format_version:'5.0',model_format:'free',box_uv:false},name:component.id,
        resolution:{width:tex.width,height:tex.height},groups,elements,outliner,
        textures:[{uuid:uuid(component.id+'/atlas'),name:path.basename(tex.file),id:'0',
            relative_path:path.relative(path.dirname(modelPath(component)),tex.file).replaceAll('\\','/'),
            mode:'link',internal:false,uv_width:tex.width,uv_height:tex.height}]};
}
function parseProject(project, tex, context) {
    requireThat(project.meta?.model_format==='free' && project.outliner?.length===1, context+': expected a single Generic Model root');
    const entries=new Map();
    for (const object of [...project.groups,...project.elements]) {
        requireThat(!entries.has(object.uuid), context+': duplicate UUID '+object.uuid);
        entries.set(object.uuid,object);
    }
    function take(id,key) {
        const value=entries.get(id);
        requireThat(entries.delete(id), key+': unknown or repeated UUID '+id);
        return value;
    }
    function group(node, parent, prefix) {
        const item=take(node.uuid,prefix);
        const key=prefix+'/'+item.name;
        const children=Object.create(null), cubes=[];
        requireThat((!item.type || item.type==='group') && item.export!==false
            && item.origin?.length===3 && item.origin.every(Number.isFinite)
            && (item.rotation??zero).length===3 && (item.rotation??zero).every(Number.isFinite)
            && (!item.scale || almost(item.scale,unit)) && !item.mirror_uv && !item.reset,
        key+': invalid or unsupported group transform');
        for(const child of node.children) {
            if(typeof child !== 'string') {
                const name=entries.get(child.uuid)?.name;
                requireThat(name && !Object.hasOwn(children,name),key+': missing or duplicated child name');
                children[name]=group(child,item.origin,key);
                continue;
            }
            const cube=take(child,key);
            requireThat(cube.type==='cube' && !cube.box_uv && !cube.inflate && !cube.rotation?.some(Boolean)
                && cube.export!==false && !cube.mirror_uv && !cube.rescale
                && (cube.render_order??'default')==='default' && (!cube.stretch || almost(cube.stretch,unit)),
                key+'/'+cube.name+': expected an unrotated per-face cuboid');
            requireThat(cube.from?.length===3 && cube.to?.length===3
                && cube.from.every((v,i)=>Number.isFinite(v) && Number.isFinite(cube.to[i]) && v<cube.to[i]),
            key+'/'+cube.name+': invalid cuboid coordinates');
            const faces=Object.fromEntries(Object.entries(cube.faces).filter(([,face])=>face.texture!==null)
                .map(([direction,face])=>{
                    requireThat(face.texture===0 && corners[direction] && face.uv?.length===4 && face.uv.every(Number.isFinite),
                        key+': invalid face');
                    return [direction,face];
                }));
            cubes.push({from:subtract(cube.from,item.origin),to:subtract(cube.to,item.origin),faces});
        }
        return {pivot:subtract(item.origin,parent),angles:(item.rotation??zero).map(n=>n*Math.PI/180),cubes,children};
    }
    const root=group(project.outliner[0],zero,context);
    requireThat(entries.size===0,context+': orphaned objects');
    const texture=project.textures[0];
    requireThat(project.resolution.width===tex.width && project.resolution.height===tex.height
        && project.textures.length===1 && texture.uv_width===tex.width && texture.uv_height===tex.height
        && texture.relative_path && path.resolve(path.dirname(context),texture.relative_path)===path.resolve(tex.file),
    context+': changed texture binding or atlas resolution');
    return root;
}
function compare(captured, project, tex, context) {
    requireThat(almost(captured.pivot,project.pivot) && almost(captured.angles,project.angles),
        context+': pivot or local rotation differs');
    requireThat(captured.cubes.length===project.cubes.length,context+': cuboid count differs');
    requireThat(Object.keys(captured.children).sort().join()===Object.keys(project.children).sort().join(),
        context+': hierarchy differs');
    let quads=0;
    for(let index=0;index<captured.cubes.length;index++) {
        const input=captured.cubes[index], output=project.cubes[index];
        requireThat(Object.keys(input.faces).sort().join()===Object.keys(output.faces).sort().join(),
            context+': face set differs');
        for (const [direction,face] of Object.entries(output.faces)) {
            const coords=boxCorners(output.from,output.to,direction);
            const uvs=uvCorners(face.uv,face.rotation??0).map(uv=>[uv[0]/tex.width,uv[1]/tex.height]);
            const reference=input.faces[direction];
            const exact=reference.vertices.map((vertex,index)=>({
                position:multiply(vertex.position,captured.scale),uv:vertex.uv,index
            }));
            const indices=coords.map((position,index)=>exact.findIndex(v=>almost(v.position,position) && almost(v.uv,uvs[index])));
            requireThat(almost(reference.normal,normals[direction])
                && indices.every((value,index)=>value>=0 && value===(indices[0]+index)%4),
            context+'/cube '+(index+1)+'/'+direction+': position, UV, normal or winding differs');
            quads++;
        }
    }
    for(const [name,child] of Object.entries(captured.children)) quads+=compare(child,project.children[name],tex,context+'/'+name);
    return quads;
}

function bake(checkOnly=false) {
    const capture=read(jsonPath);
    const trees=new Map();
    for(const component of catalog.components) {
        const file=modelPath(component), tex=atlas(component);
        const source=parseProject(read(file),tex,file);
        requireBindings(select(component,capture),source,file);
        requireThat(!source.cubes.length && almost(source.pivot,zero) && almost(source.angles,zero),
            file+': the component root must remain at rest and contain only groups');
        const existing=trees.get(component.tree)??{width:tex.width,height:tex.height,children:Object.create(null)};
        for(const [name,group] of Object.entries(source.children)) {
            requireThat(!Object.hasOwn(existing.children,name), file+': duplicate part '+name);
            requireThat(!component.groups || new RegExp(component.groups).test(name), file+': unbound part '+name);
            existing.children[name]=bakePart(group,tex,file+'/'+name);
        }
        trees.set(component.tree,existing);
    }
    for (const [tree,model] of trees) {
        const file='src/main/resources/assets/foom/anatomy/studio/'+tree+'.json';
        if (checkOnly) requireThat(unchanged(file,model),file+': run bakeFoomStudio first');
        else write(file,model);
    }
    console.log((checkOnly ? 'Verified ' : 'Baked ')+trees.size+' existing cuboid bindings');
}

function requireBindings(reference, edited, key) {
    for(const [name,group] of Object.entries(reference.children)) {
        requireThat(Object.hasOwn(edited.children,name),key+': missing existing animation or material group '+name);
        requireBindings(group,edited.children[name],key+'/'+name);
    }
}

function bakePart(part,tex,key) {
    const cubes=part.cubes.map(cube=>{
        const faces={};
        for(const direction of Object.keys(corners)) {
            const face=cube.faces[direction];
            requireThat(face && !face.rotation
                && face.uv.every((value,i)=>value>=0 && value<=(i%2 ? tex.height : tex.width)),
            key+'/'+direction+': current game bake requires complete unrotated UVs within the atlas');
            faces[direction]=face.uv;
        }
        return {from:cube.from,to:cube.to,faces};
    });
    const children=Object.fromEntries(Object.entries(part.children)
        .map(([name,child])=>[name,bakePart(child,tex,key+'/'+name)]));
    return {pivot:part.pivot,angles:part.angles,cubes,children};
}

function previewTextures(scenes) {
    const images=new Map();
    for(const sections of Object.values(scenes)) for(const section of sections) for(const vertex of section.vertices) {
        if(!images.has(vertex.atlas)) images.set(vertex.atlas,new Set());
        images.get(vertex.atlas).add(vertex.tint);
    }
    const result=new Map();
    for(const [atlas,values] of images) {
        const [namespace,location]=atlas.split(':');
        const source='src/main/resources/assets/'+namespace+'/'+location;
        const bytes=fs.readFileSync(source);
        const width=bytes.readUInt32BE(16), height=bytes.readUInt32BE(20);
        const colors=[...values].sort((a,b)=>a-b).map(color=>color.toString(16).padStart(6,'0'));
        const run=spawnSync('java',['blockbench/tools/Atlas.java',source,'studio',...colors],{maxBuffer:16*1024*1024});
        requireThat(!run.error && run.status===0, 'Cannot tint '+source+': '+(run.error??run.stderr));
        const encoded=run.stdout.toString().trim().split(/\r?\n/);
        colors.forEach((color,i)=>result.set(atlas+'/'+parseInt(color,16),{
            width,height,name:path.basename(location,'.png')+'_'+color+'.png',source:'data:image/png;base64,'+encoded[i]
        }));
    }
    return result;
}

function buildPreview(name,sections,images) {
    const groups=[], elements=[], outliner=[], textures=[], indices=new Map();
    for(const section of sections) {
        const key='preview/'+name+'/'+section.name;
        const id=uuid(key);
        groups.push({uuid:id,name:section.name,origin:zero,rotation:zero,visibility:true,export:false});
        const children=[];
        const mesh={uuid:uuid(key+'/mesh'),type:'mesh',name:'generated_geometry',origin:zero,
            rotation:zero,vertices:{},faces:{},visibility:true,export:false};
        elements.push(mesh);
        children.push(mesh.uuid);
        requireThat(section.vertices.length && section.vertices.length%4===0,key+': expected rendered quads');
        const positions=new Map();
        for(let i=0;i<section.vertices.length;i+=4) {
            const quad=section.vertices.slice(i,i+4), first=quad[0], material=first.atlas+'/'+first.tint;
            requireThat(quad.every(v=>v.tint===first.tint && v.atlas===first.atlas),key+': inconsistent face material');
            const image=images.get(material);
            if(!indices.has(material)) {
                const index=textures.length;
                indices.set(material,index);
                textures.push({uuid:uuid('preview/'+name+'/'+material),name:image.name,id:String(index),
                    uv_width:image.width,uv_height:image.height,width:image.width,height:image.height,
                    internal:true,source:image.source});
            }
            const vertices=[], uv={};
            for(const v of quad) {
                const point=[v.x,v.y,v.z], pointKey=point.join(',');
                if(!positions.has(pointKey)) {
                    const vert='v'+positions.size.toString(36);
                    positions.set(pointKey,vert);
                    mesh.vertices[vert]=point;
                }
                const vert=positions.get(pointKey);
                requireThat(!Object.hasOwn(uv,vert),key+': repeated vertex in rendered face');
                vertices.push(vert);
                uv[vert]=[v.u*image.width,v.v*image.height];
            }
            mesh.faces['f'+(i/4).toString(36)]={vertices,uv,texture:indices.get(material)};
        }
        for(const [anchor,point] of Object.entries(section.anchors)) {
            const marker=uuid(key+'/'+anchor);
            groups.push({uuid:marker,name:anchor,origin:[point.x,point.y,point.z],
                rotation:zero,visibility:true,export:false});
            children.push({uuid:marker,isOpen:false,children:[]});
        }
        outliner.push({uuid:id,isOpen:true,children});
    }
    return {meta:{format_version:'5.0',model_format:'free',box_uv:false},
        name:name.replaceAll('/','_')+'_view',resolution:{width:128,height:128},groups,elements,outliner,textures};
}

function previews(checkOnly) {
    const scenes=read('build/blockbench/studio-previews.json');
    const images=previewTextures(scenes);
    for(const [name,sections] of Object.entries(scenes)) {
        const file='blockbench/previews/'+name+'.bbmodel';
        const scene=buildPreview(name,sections,images);
        if(checkOnly) requireThat(unchanged(file,scene),file+': stale preview');
        else write(file,scene);
        const faces=scene.elements.reduce((count,mesh)=>count+Object.keys(mesh.faces).length,0);
        console.log(name+': '+sections.length+' sections, '+faces+' posed quads');
    }
}

function items(checkOnly) {
    const capture=read('build/blockbench/studio-items.json');
    for(const [name,relative] of Object.entries(catalog.itemProjects)) {
        const source=capture[name], file='blockbench/'+relative;
        const vertices=source.quads.flatMap(quad=>quad.map(v=>({
            ...v,u:v.u/source.width,v:v.v/source.height,tint:0xFFFFFF,atlas:source.texture
        })));
        const images=new Map([[source.texture+'/16777215',{width:source.width,height:source.height,
            name:path.basename(source.texture)}]]);
        const project=buildPreview(name,[{name:'minecraft_item_generated',anchors:{},vertices}],images);
        project.name=name;
        project.resolution={width:source.width,height:source.height};
        const texture=project.textures[0];
        texture.internal=false;
        texture.mode='link';
        texture.relative_path=path.relative(path.dirname(file),source.texture).replaceAll('\\','/');
        if(checkOnly) requireThat(unchanged(file,project),file+': stale item geometry');
        else write(file,project);
        console.log(name+': '+source.quads.length+' generated item quads');
    }
}

function prepareProbe() {
    const component=catalog.components.find(entry=>entry.id==='saddle');
    const file=modelPath(component), tex=atlas(component);
    const project=read(file);
    const cube=project.elements.find(entry=>entry.name==='saddle_seat_1');
    requireThat(cube,'Missing saddle probe cube');
    const model=read('src/main/resources/assets/foom/anatomy/studio/foom.json');
    const original=parseProject(project,tex,file).children.saddle_seat;
    requireThat(JSON.stringify(model.children.saddle_seat)===JSON.stringify(bakePart(original,tex,file)),
        file+': run bakeFoomStudio first');
    cube.from[0]+=0.25;
    cube.to[0]+=0.25;
    const edited=parseProject(project,tex,file).children.saddle_seat;
    model.children.saddle_seat=bakePart(edited,tex,file);
    write('build/blockbench/probe-client/resourcepacks/foom-probe/assets/foom/anatomy/studio/foom.json',model);
}

const action=process.argv[2];
if (action === 'seed' || action === 'check') {
    const capture=read(jsonPath);
    const coverage=new Set();
    let total=0;
    for(const component of catalog.components) {
        const file=modelPath(component), tex=atlas(component), tree=select(component,capture);
        for (const name of Object.keys(tree.children)) {
            const key=component.tree+'/'+name;
            requireThat(!coverage.has(key),'Multiple independent sources for '+key);
            coverage.add(key);
        }
        if(action==='seed' && !fs.existsSync(file)) write(file,seedProject(component,tree,tex));
        const quads=compare(tree,parseProject(read(file),tex,file),tex,component.id);
        total+=quads;
        console.log(component.id+': '+quads+' oriented quads');
    }
    const base=read('blockbench/manifest.json');
    for (const [name,tree] of Object.entries(capture)) {
        for (const group of Object.keys(tree.children)) {
            const inBase=name==='foom' && [...base.head,...base.segment].includes(group)
                || name==='face' && (base.face.includes(group) || group==='mouth_anchor');
            requireThat(inBase || coverage.has(name+'/'+group),'Unassigned captured group '+name+'/'+group);
        }
    }
    console.log(total+' quads, '+total*4+' vertices match; '+coverage.size+' root component groups');
} else if (action==='bake') {
    bake();
} else if (action==='check-bake') {
    bake(true);
} else if (action==='preview' || action==='check-previews') {
    previews(action==='check-previews');
} else if (action==='items' || action==='check-items') {
    items(action==='check-items');
} else if (action==='probe') {
    prepareProbe();
} else {
    throw Error('Expected studio seed, check, bake, check-bake, preview, check-previews, items, check-items or probe');
}
