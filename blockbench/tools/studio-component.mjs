import fs from 'node:fs';
import {randomUUID} from 'node:crypto';
import path from 'node:path';
import {pathToFileURL} from 'node:url';
import {readCube, readModelTextures, transformCube, visitProject} from './model-import.mjs';
import {compileAnimations} from './animations.mjs';
import {corners, radians, subtract, unit, zero} from './model-math.mjs';

function requireThat(condition, context, message) {
    if (!condition) throw new Error(context + ': ' + message);
}

function gameTexture(file, assets) {
    const relative = path.relative(path.resolve(assets), file).replaceAll('\\','/');
    const match = /^([a-z0-9_.-]+)\/(textures\/[a-z0-9_./-]+\.png)$/.exec(relative);
    requireThat(match && match[1] !== '..' && match[1] !== '.', file,
        'link a PNG under <assets>/<namespace>/textures/');
    return match[1] + ':' + match[2];
}

export function parseStudioProject(project, file, atlas, assets = 'src/main/resources/assets') {
    requireThat(project.meta?.model_format === 'free' && project.outliner?.length === 1 && project.outliner[0]?.uuid,
        file, 'expected a single Generic Model root');
    if (project.animations?.length) compileAnimations(project,file);
    const textures = readModelTextures(project, file).map(texture => {
        const source = path.resolve(path.dirname(file), texture.path);
        const legacy = atlas && source === path.resolve(atlas.file)
            && texture.uvWidth === atlas.width && texture.uvHeight === atlas.height;
        return {...texture, game: legacy ? undefined : gameTexture(source, assets)};
    });
    let root;
    visitProject(project, file, {
        group(item, node, parent, context) {
            const angles = item.rotation ?? zero;
            const scale = item.scale ?? unit;
            requireThat(Array.isArray(item.origin) && item.origin.length === 3 && item.origin.every(Number.isFinite)
                && Array.isArray(angles) && angles.length === 3 && angles.every(Number.isFinite)
                && Array.isArray(scale) && scale.length === 3 && scale.every(value => {
                    const narrowed = Math.fround(value);
                    return Number.isFinite(narrowed) && Math.abs(narrowed) >= 1e-6 && Math.abs(narrowed) <= 1e6;
                }) && !item.mirror_uv && !item.reset, context, 'invalid or unsupported group transform');
            const part = {pivot:subtract(item.origin,parent?.origin ?? zero), angles:radians(angles),
                scale, cubes:[], children:Object.create(null)};
            if (parent) parent.part.children[item.name] = part;
            else root = part;
            return {origin:item.origin, part};
        },
        element(element, parent, context) {
            requireThat(parent && !element.box_uv, context, 'expected a grouped per-face cuboid');
            const cube = readCube(element,textures,context);
            const enhanced = cube.rotation.some(Boolean) || cube.faces.length !== 6
                || cube.faces.some(face => face.spin || textures[face.texture].game);
            const faces = Object.fromEntries(cube.faces.map(face => [face.direction,{uv:face.uv,rotation:face.spin}]));
            const quads = enhanced && Object.fromEntries(transformCube(cube,parent.origin,null,textures,context)
                .map(({direction,normal,vertices,texture})=>[direction,{normal,vertices,texture:textures[texture].game}]));
            parent.part.cubes.push({from:subtract(cube.from,parent.origin),to:subtract(cube.to,parent.origin),faces,quads});
        }
    }, true);
    return root;
}

export function bakeStudioPart(part) {
    const cubes = part.cubes.map(cube => cube.quads ? {
        from:cube.from, to:cube.to,
        quads:Object.keys(corners).flatMap(direction => cube.quads[direction] ? [cube.quads[direction]] : [])
    } : {
        from:cube.from, to:cube.to,
        faces:Object.fromEntries(Object.keys(corners).map(direction => [direction,cube.faces[direction].uv]))
    });
    const children = Object.fromEntries(Object.entries(part.children).map(([name,child]) => [name,bakeStudioPart(child)]));
    const scale = part.scale.some(value => value !== 1) ? {scale:part.scale} : {};
    return {pivot:part.pivot, angles:part.angles, ...scale, cubes, children};
}

export function bakeStudioComponent(input, assets) {
    const root = parseStudioProject(JSON.parse(fs.readFileSync(input,'utf8')),input,undefined,assets);
    requireThat(!root.cubes.length && root.pivot.every(value => value === 0)
        && root.angles.every(value => value === 0) && root.scale.every(value => value === 1),
        input, 'use an identity root containing component groups');
    return {format:'foom:studio_component/1',children:bakeStudioPart(root).children};
}

if (process.argv[1] && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href) {
    const [, , input, output, assets] = process.argv;
    if (!input || !output?.endsWith('.json')) {
        throw new Error('Usage: node blockbench/tools/studio-component.mjs input.bbmodel output.json [assets-directory]');
    }
    const model = bakeStudioComponent(input,assets);
    fs.mkdirSync(path.dirname(output),{recursive:true});
    const temporary = output + '.' + randomUUID() + '.tmp';
    try {
        fs.writeFileSync(temporary,JSON.stringify(model)+'\n',{flag:'wx'});
        fs.renameSync(temporary,output);
    } finally {
        fs.rmSync(temporary,{force:true});
    }
}
