import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {atomicWrite} from './art-files.mjs';
import {image, png} from './crystal-atlas.mjs';
import {decodeMask} from './crystal-pulse.mjs';
import {readPng} from './model-import.mjs';

const id = 'crystal_trade_terminal';
const source = fileURLToPath(new URL('../blocks/' + id + '/' + id, import.meta.url));
const assets = fileURLToPath(new URL('../../src/main/resources/assets/foom/', import.meta.url));
const project = JSON.parse(fs.readFileSync(source + '.bbmodel', 'utf8'));
const exported = JSON.parse(fs.readFileSync(source + '.json', 'utf8'));
const atlas = fs.readFileSync(source + '.png');
const {width, height} = readPng(atlas, source + '.png');
if (width !== 128 || height !== 128 || project.resolution.width !== width || project.resolution.height !== height
        || project.meta.model_format !== 'java_block' || project.groups.some(group => group.rotation?.some(Boolean))
        || project.elements.length !== exported.elements.length) {
    throw new Error('Expected the terminal Java Block project and its matching 128×128 export');
}

const sourceElements = new Map(project.elements.map(element => [element.name, element]));
const same = (left, right) => left?.length === right?.length && left.every((value, i) => value === right[i]);
const axes = ['x', 'y', 'z'];
for (const element of exported.elements) {
    const sourceCube = sourceElements.get(element.name);
    const rotation = element.rotation?.angle ? element.rotation : null;
    const angles = axes.map(axis => axis === rotation?.axis ? rotation.angle : 0);
    if (!sourceCube || sourceCube.type !== 'cube' || sourceCube.box_uv || sourceCube.inflate
            || !same(element.from, sourceCube.from) || !same(element.to, sourceCube.to)
            || !same(angles, sourceCube.rotation ?? [0, 0, 0])
            || (rotation && (!same(rotation.origin, sourceCube.origin) || !!rotation.rescale !== !!sourceCube.rescale))
            || Object.keys(element.faces).length !== Object.keys(sourceCube.faces).length
            || Object.entries(element.faces).some(([direction, face]) => face.texture !== '#0'
                || !same(face.uv.map(value => value * 8), sourceCube.faces[direction]?.uv)
                || (face.rotation ?? 0) !== (sourceCube.faces[direction]?.rotation ?? 0))) {
        throw new Error('Re-export the changed Blockbench element: ' + element.name);
    }
}

const pixels = decodeMask(atlas, width, height);
const mask = image(width, height);
const crystals = new Set(['crystal_main', 'crystal_tip', 'side_crystal_left', 'side_crystal_right',
    'lantern_left_core', 'lantern_right_core']);
const symbols = new Map([
    ['console_panel', ['up']], ['crystal_backplate', ['north', 'south']], ['roof_main', ['down']],
    ['roof_banner', ['north']], ['lantern_left_bottom', ['down']], ['lantern_right_bottom', ['down']]
]);
const turquoise = new Set([0x184d53, 0x237d83, 0x3bb9b8, 0x57d6ce, 0x8be8de, 0xcffff8]);
const directions = {west: [0,-1], east: [0,1], down: [1,-1], up: [1,1], north: [2,-1], south: [2,1]};

function glow(element) {
    const overlays = [];
    for (const [direction, face] of Object.entries(element.faces)) {
        if (!crystals.has(element.name) && !symbols.get(element.name)?.includes(direction)) continue;
        const [u0, v0, u1, v1] = face.uv.map(value => value * 8);
        let lit = 0;
        for (let y = Math.min(v0, v1); y < Math.max(v0, v1); y++) {
            for (let x = Math.min(u0, u1); x < Math.max(u0, u1); x++) {
                const offset = (y * width + x) * 4;
                if (pixels[offset + 3] && turquoise.has(pixels.readUIntBE(offset, 3))) {
                    pixels.copy(mask.pixels, offset, offset, offset + 4);
                    lit++;
                }
            }
        }
        if (!lit) throw new Error('No turquoise pixels on ' + element.name + '/' + direction);
        const [axis, sign] = directions[direction];
        const from = [...element.from], to = [...element.to];
        // Offset only in the face normal, so the overlay samples the same texels as the base.
        from[axis] = to[axis] = (sign < 0 ? element.from[axis] : element.to[axis]) + sign / 256;
        overlays.push({...element, name: element.name + '_glow_' + direction, from, to, shade: false,
            neoforge_data: {block_light: 15, sky_light: 15, ambient_occlusion: false},
            faces: {[direction]: {...face, texture: '#glow'}}});
    }
    return overlays;
}

function shiftToUpper(element) {
    const shift = ([x, y, z]) => [x, y - 16, z];
    const rotation = element.rotation && {...element.rotation, origin: shift(element.rotation.origin)};
    return {...element, from: shift(element.from), to: shift(element.to), rotation};
}

function splitPillar(element, upper) {
    const part = structuredClone(element);
    const fraction = (element.to[1] - 16) / (element.to[1] - element.from[1]);
    delete part.faces[upper ? 'down' : 'up'];
    for (const [direction, face] of Object.entries(part.faces)) {
        if (directions[direction][0] === 1) continue;
        const split = face.uv[1] + fraction * (face.uv[3] - face.uv[1]);
        face.uv[upper ? 3 : 1] = split;
    }
    if (upper) part.from[1] = 16;
    else part.to[1] = 16;
    return part;
}

const lower = [], upper = [], item = [];
for (const element of exported.elements) {
    const geometry = [element, ...glow(element)];
    item.push(...geometry);
    if (element.name.startsWith('pillar_')) {
        lower.push(splitPillar(element, false));
        upper.push(shiftToUpper(splitPillar(element, true)));
    } else if (element.from[1] >= 16) {
        upper.push(...geometry.map(shiftToUpper));
    } else {
        // The angled console stays intact across the boundary to preserve its rotation and UV.
        lower.push(...geometry);
    }
}

const location = 'foom:block/' + id;
const model = elements => ({
    parent: 'minecraft:block/block',
    render_type: 'minecraft:cutout',
    textures: {'0': location, particle: location, glow: location + '_emissive'},
    elements
});
const display = {
    gui: {rotation: [30, 225, 0], translation: [0, -3, 0], scale: [0.42, 0.42, 0.42]},
    ground: {translation: [0, 2, 0], scale: [0.22, 0.22, 0.22]},
    fixed: {rotation: [0, 180, 0], translation: [0, -3.2, 0], scale: [0.4, 0.4, 0.4]},
    thirdperson_righthand: {rotation: [65, 225, 0], translation: [0, 1, 0], scale: [0.28, 0.28, 0.28]},
    firstperson_righthand: {rotation: [0, 225, 0], translation: [0, -2, 0], scale: [0.32, 0.32, 0.32]},
    firstperson_lefthand: {rotation: [0, 45, 0], translation: [0, -2, 0], scale: [0.32, 0.32, 0.32]}
};
const variants = {};
for (const [index, facing] of ['north', 'east', 'south', 'west'].entries()) {
    for (const half of ['lower', 'upper']) {
        variants['facing=' + facing + ',half=' + half] = {
            model: location + (half === 'upper' ? '_upper' : ''), ...(index && {y: index * 90})
        };
    }
}
const json = value => JSON.stringify(value, null, 2) + '\n';
const modelJson = ({elements, ...properties}) => json({
    ...properties, elements: '__elements__'
}).replace('"__elements__"', '[\n    ' + elements.map(element => JSON.stringify(element)).join(',\n    ') + '\n  ]');
const output = new Map([
    ['blockstates/' + id + '.json', json({variants})],
    ['models/block/' + id + '.json', modelJson(model(lower))],
    ['models/block/' + id + '_upper.json', modelJson(model(upper))],
    ['models/item/' + id + '.json', modelJson({...model(item), display})],
    ['textures/block/' + id + '.png', atlas],
    ['textures/block/' + id + '_emissive.png', png(mask)]
]);
for (const [file, contents] of output) {
    const target = path.join(assets, file);
    if (process.argv.includes('--check')) {
        if (!fs.readFileSync(target).equals(Buffer.from(contents))) throw new Error('Stale terminal resource: ' + file);
    } else {
        atomicWrite(target, contents);
    }
}
console.log(`Terminal: ${exported.elements.length} authored elements, ${item.length - exported.elements.length} emissive faces`);
