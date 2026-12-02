import fs from 'node:fs';
import path from 'node:path';
import {readCube, readModelTextures, visitProject} from './model-import.mjs';
import {compileAnimations} from './animations.mjs';
import {radians, subtract, zero, unit} from './model-math.mjs';

for (const [model, texture, muzzles] of [
    ['turret', 'foom_turret', ['left', 'right', 'center']],
    ['fire_turret', 'fire_turret', ['center']],
    ['water_turret', 'water_turret', ['center']]
]) {
    bake(model, texture, muzzles);
}

function bake(modelName, textureName, muzzles) {
    const source = 'blockbench/equipment/turret/' + textureName + '.bbmodel';
    const target = 'src/main/resources/assets/foom/anatomy/' + modelName + '.json';
    const textureSource = 'blockbench/equipment/turret/' + textureName + '.png';
    const textureTarget = 'src/main/resources/assets/foom/textures/equipment/' + textureName + '.png';
    const model = JSON.parse(fs.readFileSync(source, 'utf8'));
    if (model.animations?.length) compileAnimations(model,source);
    const textures = readModelTextures(model, source);
    const relativeTexture = path.resolve(path.dirname(source), textures[0].path);
    if (textures.length !== 1 || relativeTexture !== path.resolve(textureSource)
        || [textures[0].width, textures[0].height, textures[0].uvWidth, textures[0].uvHeight].some(n => n !== 128)) {
        throw new Error(source + ': expected the linked 128 x 128 turret PNG');
    }
    const requiredPaths = new Set(['turret/rotating_base/head/indicators']);
    const markerPaths = new Set(['turret/turret_anchor',
        ...muzzles.map(side => 'turret/rotating_base/head/barrel_' + side + '/muzzle_' + side)]);
    const validVector = value => Array.isArray(value) && value.length === 3 && value.every(Number.isFinite);
    const roots = Object.create(null);
    visitProject(model, source, {
        group(group, node, parent, context) {
            if (!validVector(group.origin) || !validVector(group.rotation)
                || group.mirror_uv || group.reset || (group.scale !== undefined
                    && (!validVector(group.scale) || !group.scale.every((n, i) => n === unit[i])))) {
                throw new Error(context + ': unsupported turret pivot, rotation, scale or mirror');
            }
            const binding = parent ? parent.binding + '/' + group.name : group.name;
            if (markerPaths.delete(binding) && node.children.length !== 0) {
                throw new Error(context + ': turret marker must be an empty group');
            }
            requiredPaths.delete(binding);
            const part = {
                pivot: subtract(group.origin, parent?.origin ?? zero),
                angles: radians(group.rotation),
                cubes: [],
                children: Object.create(null)
            };
            (parent?.part.children ?? roots)[group.name] = part;
            return {origin: group.origin, part, binding};
        },
        element(element, parent, context) {
            const cube = readCube(element, textures, context);
            if (!parent || !element.box_uv || cube.rotation.some(Boolean) || cube.faces.length !== 6
                || cube.faces.some(face => face.spin)) {
                throw new Error(context + ': turret bake requires a grouped, unrotated Box UV cube with six unrotated faces');
            }
            parent.part.cubes.push({
                from: subtract(cube.from, parent.origin),
                to: subtract(cube.to, parent.origin),
                faces: element.faces
            });
        }
    }, true);
    if (!roots.turret || Object.keys(roots).length !== 1) throw new Error(source + ': expected a single turret root');
    for (const binding of [...requiredPaths, ...markerPaths]) {
        throw new Error(source + ': missing turret group ' + binding);
    }

    if (model.meta?.format_version !== '5.0' || model.meta?.model_format !== 'modded_entity') {
        throw new Error('Expected FOOM turret Blockbench 5 modded_entity model');
    }
    if (!model.elements?.length) {
        throw new Error(source + ': expected at least one turret cube');
    }
    if (model.resolution?.width !== 128 || model.resolution?.height !== 128) {
        throw new Error('Turret texture must be 128 x 128');
    }

    const data = {
        generated: 'FOOM turret Blockbench import',
        texture: 'textures/equipment/' + textureName,
        root: roots.turret
    };
    const json = JSON.stringify(data, null, 2) + '\n';
    if (process.argv.includes('--check')) {
        if (JSON.stringify(JSON.parse(fs.readFileSync(target, 'utf8'))) !== JSON.stringify(data)
            || !fs.readFileSync(textureSource).equals(fs.readFileSync(textureTarget))) {
            throw new Error(target + ': run importTurretModel to update the baked resources');
        }
        console.log(modelName + ' bake verified');
    } else {
        fs.mkdirSync(path.dirname(target), {recursive: true});
        if (!fs.existsSync(target) || fs.readFileSync(target, 'utf8').replaceAll('\r\n', '\n') !== json) fs.writeFileSync(target, json);
        fs.mkdirSync(path.dirname(textureTarget), {recursive: true});
        if (!fs.existsSync(textureTarget) || !fs.readFileSync(textureSource).equals(fs.readFileSync(textureTarget))) {
            fs.copyFileSync(textureSource, textureTarget);
        }
        console.log(modelName + ' import OK');
    }
}
