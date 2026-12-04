import assert from 'node:assert/strict';
import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {atomicWrite} from './art-files.mjs';
import {image, png} from './crystal-atlas.mjs';
import {decodeMask} from './crystal-pulse.mjs';
import {readCube, readPng, transformCube} from './model-import.mjs';
import {bakeStudioPart, parseStudioProject} from './studio-component.mjs';

const root = fileURLToPath(new URL('../../', import.meta.url));
const art = path.join(root, 'blockbench/equipment/cargo');
const assets = path.join(root, 'src/main/resources/assets/foom');
const size = 128;
const checking = process.argv.includes('--check');
const zero = [0, 0, 0];

function publish(directory, name, data) {
    const file = path.join(directory, name);
    const bytes = Buffer.isBuffer(data) ? data : Buffer.from(JSON.stringify(data) + '\n');
    if (checking) assert(fs.readFileSync(file).equals(bytes), 'Stale cargo export: ' + file);
    else atomicWrite(file, bytes);
}

function loadAtlas(name) {
    const file = path.join(art, name + '.png');
    const bytes = fs.readFileSync(file);
    const {width, height} = readPng(bytes, file);
    assert(width === size && height === size, file + ': expected a 128×128 atlas');
    return {bytes, pixels: decodeMask(bytes, width, height)};
}

const dot = (a, b) => a.reduce((sum, value, i) => sum + value * b[i], 0);

// Project the actual atlas and cuboids into a clean, fixed-angle inventory sprite.
function makeIcon(quads, atlas, glow) {
    const icon = image(32, 32);
    const right = [.866, 0, .5];
    const up = [-.25, .866, .433];
    const view = [.433, .5, -.75];
    const projected = quads.map(({normal, vertices}) => ({
        normal, vertices: vertices.map(({position, uv}) => ({
            x: dot(position, right), y: -dot(position, up), z: dot(position, view), uv,
        })),
    })).filter(({normal}) => dot(normal, view) > 0.0001);
    const points = projected.flatMap(face => face.vertices);
    const xs = points.map(p => p.x), ys = points.map(p => p.y);
    const minX = Math.min(...xs), maxX = Math.max(...xs), minY = Math.min(...ys), maxY = Math.max(...ys);
    const scale = 28 / Math.max(maxX-minX, maxY-minY);
    const depth = new Float64Array(32*32).fill(-Infinity);
    for (const {normal, vertices} of projected) {
        const [a,b,,d] = vertices.map(p => ({
            ...p, x: (p.x-(minX+maxX)/2)*scale+16, y: (p.y-(minY+maxY)/2)*scale+16,
        }));
        const bx = b.x-a.x, by = b.y-a.y, dx = d.x-a.x, dy = d.y-a.y;
        const determinant = bx*dy-by*dx;
        const shade = .77 + .23 * Math.max(0, dot(normal,[.31,.89,-.32]));
        for (let y=0; y<32; y++) for (let x=0; x<32; x++) {
            const px = x+.5-a.x, py = y+.5-a.y;
            const s = (px*dy-py*dx)/determinant, t = (bx*py-by*px)/determinant;
            if (s < 0 || s >= 1 || t < 0 || t >= 1) continue;
            const z = a.z + s*(b.z-a.z) + t*(d.z-a.z);
            const pixel = y*32+x;
            if (depth[pixel] >= z) continue;
            const uv = a.uv.map((value,i) => Math.floor(size*(value + s*(b.uv[i]-value) + t*(d.uv[i]-value))));
            const source = (uv[1]*size + uv[0])*4;
            const color = glow?.[source+3] ? glow : atlas;
            const lighting = color === glow ? 1 : shade;
            depth[pixel] = z;
            icon.pixels.set([0,1,2].map(c => Math.round(color[source+c]*lighting)).concat(255),pixel*4);
        }
    }
    assert(depth.filter(value => Number.isFinite(value)).length > 160, 'Cargo icon is empty or undersized');
    return png(icon);
}

function exportCargo(id, enchanted) {
    const file = path.join(art, id+'.bbmodel');
    const project = JSON.parse(fs.readFileSync(file, 'utf8'));
    const {bytes, pixels} = loadAtlas(id);
    const mask = enchanted ? loadAtlas(id+'_emissive') : null;
    const atlas = {file: path.join(art,id+'.png'), width:size, height:size};
    assert(project.resolution.width === size && project.resolution.height === size);
    assert(project.textures.length === 1 && project.textures[0].relative_path === id+'.png');
    assert(project.elements.length >= 20 && project.elements.length <= 40);
    const part = parseStudioProject(project, file, atlas);
    const stationary = group => group.pivot.every(value => value === 0)
        && group.angles.every(value => value === 0) && group.scale.every(value => value === 1);
    assert(stationary(part) && !part.cubes.length && Object.keys(part.children).join() === 'cargo');
    assert(stationary(part.children.cargo) && !Object.keys(part.children.cargo.children).length);
    const textures = [{uvWidth: size, uvHeight: size}];
    const covered = new Set(), glowing = new Set();
    const quads = project.elements.flatMap(element => {
        const context = id + '/' + element.name;
        const cube = readCube(element, textures, context);
        assert(cube.faces.length === 6, context + ': missing face');
        for (const {uv, direction} of cube.faces) {
            const [u0,v0,u1,v1] = uv;
            assert(u1 > u0 && v1 > v0 && uv.every(Number.isInteger), context + '/' + direction + ': invalid UV');
            for (let y=v0; y<v1; y++) for (let x=u0; x<u1; x++) {
                const i = (y*size+x)*4;
                assert(pixels[i+3] === 255, context + '/' + direction + ': unpainted texel');
                covered.add(i);
                if (mask?.pixels[i+3]) glowing.add(i);
            }
        }
        const faces = transformCube(cube, zero, null, textures, context);
        for (const {vertices} of faces) for (const {position:[x,y,z]} of vertices) {
            // Same attachment-local envelope as the original cargo, including rotated corners.
            const halfWidth = y > .45 ? 5.35 : 6.55;
            assert(Math.abs(x) <= halfWidth && y >= -1.8 && y <= 5.6 && Math.abs(z) <= 4.35,
                context + ': exceeds the original mounted envelope');
        }
        return faces;
    });
    if (mask) {
        assert(glowing.size >= 24 && glowing.size < covered.size/3, id + ': glow should cover only accents');
        for (let i=0; i<mask.pixels.length; i+=4) {
            assert(!mask.pixels[i+3] || pixels[i+3] === 255, id + ': emission outside the opaque atlas');
        }
    }
    const texture = 'foom:textures/entity/equipment/cargo/' + id;
    const material = {texture: texture+'.png', mode:'cutout', tint:'white'};
    if (mask) material.layers = [{texture: texture+'_emissive.png', emissive:true}];
    publish(assets,'anatomy/studio/'+id+'.json',{width:size,height:size,children:bakeStudioPart(part).children});
    publish(assets,'anatomy/visuals/'+id+'/default.json',{materials:{cargo:material}});
    publish(assets,'textures/entity/equipment/cargo/'+id+'.png',bytes);
    if (mask) publish(assets,'textures/entity/equipment/cargo/'+id+'_emissive.png',mask.bytes);
    const icon = makeIcon(quads,pixels,mask?.pixels);
    publish(art,id+'_icon.png',icon);
    publish(assets,'textures/item/'+id+'.png',icon);
    publish(assets,'models/item/'+id+'.json',{parent:'minecraft:item/generated',textures:{layer0:'foom:item/'+id}});
    console.log(id + ': ' + project.elements.length + ' elements, ' + quads.length + ' UV faces, '
        + glowing.size + ' emissive texels inside UVs');
}

exportCargo('cargo_module',false);
exportCargo('iron_cargo_module',false);
exportCargo('diamond_cargo_module',true);
