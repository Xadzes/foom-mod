import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {loadPng, readCube, transformCube, visitProject} from './model-import.mjs';
import {compose, localTransform, radians, subtract, zero} from './model-math.mjs';

const source = fileURLToPath(new URL('../entities/foom_master/', import.meta.url));
const assets = fileURLToPath(new URL('../../src/main/resources/assets/foom/', import.meta.url));
const modelFile = path.join(source, 'foom_master_pokras.bbmodel');
const project = JSON.parse(fs.readFileSync(modelFile, 'utf8'));
const atlasName = 'foom_master_accessories';
const atlasFile = path.join(source, atlasName + '.png');
const clothingFile = path.join(source, 'foom_master.png');
const atlas = loadPng(atlasFile);
const clothing = loadPng(clothingFile);
const atlasIndex = project.textures.findIndex(texture => texture.name === atlasName);
const texture = project.textures[atlasIndex];
if (project.meta.model_format !== 'modded_entity' || !project.modded_entity_flip_y
        || atlas.width !== 128 || atlas.height !== 128 || texture?.uv_width !== 128 || texture.uv_height !== 128
        || clothing.width !== 64 || clothing.height !== 64) {
    throw new Error('Expected the Modded Entity project, 128×128 accessory atlas and 64×64 profession texture');
}
const textures = [];
textures[atlasIndex] = {uvWidth: atlas.width, uvHeight: atlas.height};
const parts = {head: [], body: []};
const attachments = new Map([['head_accessories', 'head'], ['body_accessories', 'body']]);

visitProject(project, modelFile, {
    group(group, node, parent, context) {
        const unsupported = group.reset || group.mirror_uv ? context : parent?.unsupported;
        const origin = group.origin;
        const local = localTransform(subtract(origin, parent?.origin ?? zero), radians(group.rotation ?? zero),
            group.scale);
        const transform = parent ? compose(parent.transform, local) : local;
        return {origin, transform, unsupported, part: parent?.part ?? attachments.get(group.name)};
    },
    element(cube, parent, context) {
        if (!parent?.part) return;
        if (parent.unsupported) throw new Error(parent.unsupported + ': unsupported group reset or mirror');
        const details = readCube(cube, textures, context);
        for (const {normal, vertices} of transformCube(details, parent.origin, parent.transform, textures, context)) {
            // Blockbench's right leg is at +X and its head pivot at Y=24.
            // Both vanilla attachment pivots are at (0, 0, 0) in the Java model.
            parts[parent.part].push({
                normal: [-normal[0], -normal[1], normal[2]],
                vertices: vertices.map(({position: [x, y, z], uv}) => [-x / 16, (24 - y) / 16, z / 16, ...uv])
            });
        }
    }
});

for (const [part, quads] of Object.entries(parts)) {
    if (!quads.length) throw new Error('Missing accessory geometry for ' + part);
}
const model = Object.entries(parts).map(([part, quads]) =>
    `  "${part}": [\n    ${quads.map(quad => JSON.stringify(quad)).join(',\n    ')}\n  ]`).join(',\n');
const villagerTextures = path.join(assets, 'textures/entity/villager');
fs.writeFileSync(path.join(assets, 'anatomy', atlasName + '.json'), '{\n' + model + '\n}\n');
fs.copyFileSync(atlasFile, path.join(villagerTextures, atlasName + '.png'));
fs.copyFileSync(clothingFile, path.join(villagerTextures, 'profession/foom_master.png'));
console.log(`Exported ${parts.head.length} head quads and ${parts.body.length} body quads`);
