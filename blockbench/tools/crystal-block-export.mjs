import fs from 'node:fs';
import path from 'node:path';
import {atomicWrite} from './art-files.mjs';
import {faceNormal} from './crystal-preview.mjs';
import {decodeMask, pulseTexture} from './crystal-pulse.mjs';
import {readCube, readModelTextures, transformCube, visitProject} from './model-import.mjs';
import {compose, localTransform, radians, subtract, transformPoint, zero} from './model-math.mjs';

const [,,source, id, destination, ...flags] = process.argv;
if (!source || !/^[a-z][a-z0-9_]*$/.test(id ?? '') || !destination
    || !flags.every(flag => ['--check','--facing','--variant'].includes(flag))) {
    throw new Error('Usage: node blockbench/tools/crystal-block-export.mjs input.bbmodel block_id assets/foom [--check] [--facing]');
}

const project = JSON.parse(fs.readFileSync(source,'utf8'));
const textures = readModelTextures(project,source);
if (textures.length !== 4) throw new Error('Expected crystal, rock and their two matching emissive textures in order');
for (let i = 0; i < 2; i++) {
    if (textures[i].width !== textures[i+2].width || textures[i].height !== textures[i+2].height) {
        throw new Error('Emissive PNG size must match its base layer');
    }
}
const materials = ['crystal_base','rock_base','crystal_emissive','rock_emissive'];
const faces = [[],[]];
const crownFaces = [[],[]];
let exportingCrown = false;
function add(texture, points, uv, context) {
    if (!faces[texture] || ![3,4].includes(points.length) || points.some(point =>
        point.some(value => !Number.isFinite(value) || value < -1e-6 || value > 16+1e-6))
        || uv.some(point => point.some(value => !Number.isFinite(value) || value < 0 || value > 1))) {
        throw new Error(context+': expected a triangle or quad within the block and its base atlas');
    }
    (exportingCrown ? crownFaces : faces)[texture].push({points,uv,normal:faceNormal(points)});
}

visitProject(project,source,{
    group(group,node,parent) {
        const origin = group.origin;
        const local = localTransform(subtract(origin,parent?.origin ?? zero),radians(group.rotation ?? zero));
        return {origin,matrix:parent ? compose(parent.matrix,local) : local};
    },
    element(element,parent,context) {
        exportingCrown = id === 'water_cluster' && element.name === 'oval_crown';
        if (element.type === 'mesh') {
            const local = localTransform(subtract(element.origin,parent?.origin ?? zero),radians(element.rotation ?? zero));
            const matrix = parent ? compose(parent.matrix,local) : local;
            for (const face of Object.values(element.faces)) {
                const texture = textures[face.texture];
                if (!texture) throw new Error(context+': missing mesh texture');
                add(face.texture,face.vertices.map(key => transformPoint(matrix,element.vertices[key])),
                    face.vertices.map(key => [face.uv[key][0]/texture.uvWidth,face.uv[key][1]/texture.uvHeight]),context);
            }
        } else {
            const cube = readCube(element,textures,context);
            for (const face of transformCube(cube,parent?.origin ?? zero,parent?.matrix,textures,context)) {
                add(face.texture,face.vertices.map(vertex => vertex.position),face.vertices.map(vertex => vertex.uv),context);
            }
        }
    }
});
if (faces.some(list => !list.length)) throw new Error('Missing crystal or rock geometry');

const rounded = value => Math.round(value*1e7)/1e7;
// V3 uses padded UV islands. Do not double the mesh for entirely unlit islands.
const masks = project.foom_v3 && textures.slice(2).map(t => decodeMask(
    fs.readFileSync(path.resolve(path.dirname(source),t.path)),t.width,t.height));
function hasGlow(channel, uv) {
    const {width,height} = textures[channel];
    const xs=uv.map(p=>p[0]*width), ys=uv.map(p=>p[1]*height);
    const right=Math.ceil(Math.max(...xs)), bottom=Math.ceil(Math.max(...ys));
    for(let y=Math.floor(Math.min(...ys)); y<bottom; y++)
        for(let x=Math.floor(Math.min(...xs)); x<right; x++)
            if(masks[channel][4*(y*width+x)+3]) return true;
    return false;
}
const mtl = [];
for (const [i,material] of materials.entries()) {
    mtl.push('newmtl '+material,'Ka '+(i >= 2 ? '1 1 1' : '0 0 0'),'Kd 1 1 1','map_Kd #'+material,'');
}
function objFor(geometry) {
    const obj = ['mtllib '+id+'.mtl'];
    let index = 1;
    for (const [i,material] of materials.entries()) {
        const overlay = i >= 2;
        if (!geometry[i%2].length) continue;
        obj.push('o '+material,'usemtl '+material);
        for (const {points,uv,normal} of geometry[i%2]) {
            if (overlay && masks && !hasGlow(i%2,uv)) continue;
            for (let vertex = 0; vertex < points.length; vertex++) {
                const point = points[vertex].map((value,axis) => rounded(value/16+(overlay ? normal[axis]/4096 : 0)));
                obj.push('v '+point.join(' '),'vt '+rounded(uv[vertex][0])+' '+rounded(1-uv[vertex][1]),
                    'vn '+normal.map(rounded).join(' '));
            }
            obj.push('f '+points.map((_,i) => [index+i,index+i,index+i].join('/')).join(' '));
            index += points.length;
        }
    }
    return obj.join('\n')+'\n';
}

const json = value => JSON.stringify(value,null,2)+'\n';
const model = 'foom:block/'+id;
const variants = flags.includes('--facing') ? {
    'facing=up': {model},
    'facing=down': {model,x:180},
    'facing=north': {model,x:90},
    'facing=east': {model,x:90,y:90},
    'facing=south': {model,x:90,y:180},
    'facing=west': {model,x:90,y:270}
} : {'':{model}};
const family = flags.includes('--variant') ? id.replace(/_[23]$/, '') : id;
const texturesByMaterial = {particle:'foom:block/'+family+'/rock_base',
    ...Object.fromEntries(materials.map(material => [material,'foom:block/'+family+'/'+material]))};
const objModel = (file, renderType) => ({
    loader:'neoforge:obj', model:'foom:models/block/'+file+'.obj', automatic_culling:false, flip_v:true,
    emissive_ambient:true, render_type:'minecraft:'+renderType, ambientocclusion:false, textures:texturesByMaterial
});
const baseModel = objModel(id,'cutout');
const modelJson = crownFaces[0].length ? {
    loader:'neoforge:composite', ambientocclusion:false, textures:{particle:texturesByMaterial.particle},
    children:{base:baseModel, crown:objModel(id+'_crown','translucent')}
} : baseModel;
const resources = new Map([
    ['blockstates/'+id+'.json',json({variants})],
    ['models/block/'+id+'.json',json(modelJson)],
    ['models/block/'+id+'.obj',objFor(faces)],
    ['models/block/'+id+'.mtl',mtl.join('\n')]
]);
if (flags.includes('--variant')) resources.delete('blockstates/'+id+'.json');
if (crownFaces[0].length) resources.set('models/block/'+id+'_crown.obj',objFor(crownFaces));
for (let i = 0; i < materials.length && family === id; i++) {
    const {path: texturePath, width, height} = textures[i];
    const target = 'textures/block/'+id+'/'+materials[i]+'.png';
    const bytes = fs.readFileSync(path.resolve(path.dirname(source),texturePath));
    const pulse = i >= 2 ? pulseTexture(id,bytes,width,height) : null;
    resources.set(target,pulse?.png ?? bytes);
    if (pulse) resources.set(target+'.mcmeta',json(pulse.metadata));
}
for (const [file,data] of resources) {
    const target = path.join(destination,file);
    if (flags.includes('--check')) {
        if (!fs.readFileSync(target).equals(Buffer.from(data))) throw new Error(file+': generated block resource is stale');
    } else {
        atomicWrite(target,data);
    }
}
console.log(id+': '+(faces.flat().length+crownFaces[0].length)+' base faces plus emissive overlays');
