import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath, pathToFileURL} from 'node:url';
import {atomicWrite} from './art-files.mjs';

const output = fileURLToPath(new URL('../../src/main/resources/assets/foom/models/block/', import.meta.url));
const axes = {down: [1, -1], up: [1, 1], north: [2, -1], south: [2, 1], west: [0, -1], east: [0, 1]};

export function writeCrystalBuildingModels(templateDirectory) {
    const template = name => JSON.parse(fs.readFileSync(path.join(templateDirectory, name + '.json'), 'utf8'));
    const cube = template('cube');
    let updated = 0;

    function writeModel(name, vanilla, textureSlots) {
        const specification = template(vanilla);
        const geometry = specification.elements ?? cube.elements;
        const textures = {...specification.textures, ...textureSlots};
        const glow = geometry.flatMap(element => Object.entries(element.faces).map(([direction, face]) => {
            const [axis, sign] = axes[direction];
            const from = [...element.from], to = [...element.to];
            // Offset only in the face normal to preserve the vanilla texture mapping.
            from[axis] = to[axis] = (sign < 0 ? from[axis] : to[axis]) + sign / 256;

            let texture = face.texture;
            const visited = new Set();
            while (texture.startsWith('#')) {
                if (visited.has(texture) || !textures[texture.slice(1)]) {
                    throw new Error('Unresolved texture ' + texture + ' in ' + name);
                }
                visited.add(texture);
                texture = textures[texture.slice(1)];
            }
            const key = 'glow_' + path.posix.basename(texture);
            textures[key] = texture + '_emissive';
            return {from, to, shade: false,
                neoforge_data: {block_light: 15, sky_light: 15, ambient_occlusion: false},
                faces: {[direction]: {...face, texture: '#' + key}}};
        }));
        const model = {
            parent: 'minecraft:block/block',
            render_type: 'minecraft:cutout',
            ...(specification.display && {display: specification.display}),
            textures,
            elements: [...geometry, ...glow]
        };
        updated += Number(atomicWrite(path.join(output, name + '.json'), JSON.stringify(model, null, 2) + '\n'));
    }

    for (const element of ['ether', 'fire', 'water', 'earth', 'ice', 'lightning', 'darkness']) {
        const prefix = element + '_crystal';
        const texture = name => 'foom:block/crystal_building/' + element + '/' + name;
        const bricks = {side: texture('bricks'), end: texture('bricks_top')};
        const partial = {side: bricks.side, top: bricks.end, bottom: bricks.end};
        const pillar = {side: texture('pillar_side'), end: texture('pillar_top')};
        writeModel(prefix + '_block', 'cube_all', {all: texture('raw')});
        writeModel('cut_' + prefix, 'cube_all', {all: texture('cut')});
        writeModel(prefix + '_bricks', 'cube_column', bricks);
        writeModel(prefix + '_slab', 'slab', partial);
        writeModel(prefix + '_slab_top', 'slab_top', partial);
        writeModel(prefix + '_stairs', 'stairs', partial);
        writeModel(prefix + '_stairs_inner', 'inner_stairs', partial);
        writeModel(prefix + '_stairs_outer', 'outer_stairs', partial);
        writeModel(prefix + '_pillar', 'cube_column', pillar);
        writeModel(prefix + '_pillar_horizontal', 'cube_column_horizontal', pillar);
    }
    return updated;
}

if (process.argv[1] && pathToFileURL(process.argv[1]).href === import.meta.url) {
    if (process.argv.length !== 3) {
        throw new Error('Usage: node blockbench/tools/crystal-building-models.mjs <extracted vanilla assets/minecraft/models/block directory>');
    }
    console.log('Updated crystal building models: ' + writeCrystalBuildingModels(process.argv[2]));
}
