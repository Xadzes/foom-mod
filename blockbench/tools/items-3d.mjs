import fs from 'node:fs';
import path from 'node:path';
import {pathToFileURL} from 'node:url';
import {importGeometry} from './model-import.mjs';
import {atomicWrite} from './art-files.mjs';

const contexts = new Set(['gui','firstperson_righthand','firstperson_lefthand',
    'thirdperson_righthand','thirdperson_lefthand','ground','fixed','head']);
const fields = new Set(['rotation','translation','scale','rotation_pivot','scale_pivot','mirror']);

function check(condition, context, message) {
    if (!condition) throw new Error(context+': '+message);
}

function xyz(value, context, min, max) {
    check(Array.isArray(value) && value.length === 3 && value.every(n=>Number.isFinite(n) && n>=min && n<=max),
        context,'expected three finite values between '+min+' and '+max);
    return value;
}

function displaySlots(display, file) {
    return Object.fromEntries(Object.entries(display ?? {}).map(([slot, value])=>{
        const context = file+'/display/'+slot;
        check(contexts.has(slot) && value && typeof value === 'object' && !Array.isArray(value),context,'unknown or invalid display context');
        const out = {};
        for (const [key, entries] of Object.entries(value)) {
            check(fields.has(key),context,'unsupported display field '+key);
            if (key.endsWith('_pivot')) {
                xyz(entries,context+'/'+key,0,0);
            } else if (key !== 'mirror') {
                const limit = {rotation:360,translation:80,scale:4}[key];
                out[key] = xyz(entries,context+'/'+key,-limit,limit);
            }
        }
        if (value.mirror !== undefined) {
            check(Array.isArray(value.mirror) && value.mirror.length === 3 && value.mirror.every(n=>typeof n==='boolean'),
                context,'expected three display mirror flags');
            out.scale=(out.scale??[1,1,1]).map((number, axis)=>value.mirror[axis] ? -Math.abs(number) : number);
        }
        check(!out.scale || out.scale.every(n=>Math.abs(n)>=1e-6), context,'display scale must not be zero');
        return [slot,out];
    }));
}

export function bakeItem(project, file, options = {}, assets = 'src/main/resources/assets') {
    const format = project.meta?.model_format;
    check(['free','java_block','modded_entity'].includes(format),file,'expected Generic Model, Java Block/Item or Modded Entity');
    const geometry = importGeometry({...project, groups:project.groups??[], meta:{...project.meta,model_format:'free'}},file);
    check(geometry.quads.length, file,'item is missing textured faces');
    const pivot = xyz(options.origin ?? (format==='java_block' ? [8,8,8] : [0,0,0]),file+'/origin',-1e6,1e6);
    const textureIds = geometry.textures.map(texture=>{
        const png = path.resolve(path.dirname(file),texture.path);
        const relative = path.relative(path.resolve(assets),png).replaceAll('\\','/');
        const match = /^([a-z0-9_.-]+)\/textures\/((?:item|block)\/[a-z0-9_./-]+)\.png$/.exec(relative);
        check(match && !['.','..'].includes(match[1]),png,'3D items must link to an atlas PNG in <assets>/<namespace>/textures/item or textures/block');
        return match[1]+':'+match[2];
    });
    const layer = options.layer ?? 'cutout';
    check(['solid','cutout','translucent'].includes(layer),file,'unsupported item render layer '+layer);
    const lighting = options.lighting ?? project.gui_light ?? 'side';
    check(['front','side'].includes(lighting),file,'invalid item GUI lighting');
    const quads = geometry.quads.map(quad=>({
        texture:quad.texture, normal:quad.normal,
        vertices:quad.vertices.map(vertex=>({position:vertex.position.map((n,i)=>(n-pivot[i])/16+0.5),uv:vertex.uv}))
    }));
    return {loader:'foom:studio_item',gui_light:lighting,render_type:'minecraft:'+layer,
        display:displaySlots(options.display ?? project.display,file), sprites:textureIds, quads};
}

export function readItem(file, options, assets) {
    let project;
    try { project=JSON.parse(fs.readFileSync(file,'utf8')); }
    catch(error) { throw new Error(file+': '+error.message,{cause:error}); }
    return bakeItem(project,file,options,assets);
}

if (process.argv[1] && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href) {
    const [, , input, output, assets] = process.argv;
    if (!input || !output?.endsWith('.json')) {
        throw new Error('Usage: node blockbench/tools/items-3d.mjs input.bbmodel output.json [assets-directory]');
    }
    atomicWrite(output, JSON.stringify(readItem(input,{},assets))+'\n');
}
