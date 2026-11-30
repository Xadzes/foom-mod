import fs from 'node:fs';
import path from 'node:path';
import {inflateSync} from 'node:zlib';
import {
    boxCorners, compose, corners, faceTransform, localTransform, normals,
    radians, subtract, transformPoint, unit, uvCorners, zero
} from './model-math.mjs';

function requireThat(condition, context, reason) {
    if (!condition) throw new Error(context + ': ' + reason);
}

function vector(value, size, context) {
    requireThat(Array.isArray(value) && value.length === size && value.every(Number.isFinite),
        context, 'expected ' + size + ' finite coordinates');
    return value;
}

const pngSignature = Buffer.from('89504e470d0a1a0a', 'hex');
const pngChannels = {0: 1, 2: 3, 3: 1, 4: 2, 6: 4};
const pngDepths = {0: [1,2,4,8,16], 2: [8,16], 3: [1,2,4,8], 4: [8,16], 6: [8,16]};
const crcTable = Array.from({length: 256}, (_, value) => {
    for (let bit = 0; bit < 8; bit++) value = (value >>> 1) ^ ((value & 1) ? 0xedb88320 : 0);
    return value;
});

export function readPng(bytes, context) {
    requireThat(bytes.subarray(0, 8).equals(pngSignature), context, 'invalid PNG signature');
    let header, palette, end = false;
    const data = [];
    for (let offset = 8; offset < bytes.length;) {
        requireThat(offset + 12 <= bytes.length && !end, context, 'truncated PNG or data after IEND');
        const length = bytes.readUInt32BE(offset);
        const start = offset + 8;
        requireThat(start + length + 4 <= bytes.length, context, 'truncated PNG chunk');
        const type = bytes.toString('ascii', offset + 4, start);
        let crc = -1;
        for (const byte of bytes.subarray(offset + 4, start + length)) crc = (crc >>> 8) ^ crcTable[(crc ^ byte) & 255];
        requireThat(((crc ^ -1) >>> 0) === bytes.readUInt32BE(start + length), context, 'invalid ' + type + ' CRC');
        requireThat(header || type === 'IHDR', context, 'missing PNG header');
        const payload = bytes.subarray(start, start + length);
        if (type === 'IHDR') {
            requireThat(!header && length === 13, context, 'invalid PNG header');
            header = payload;
        } else if (type === 'IDAT') {
            data.push(payload);
        } else if (type === 'PLTE') {
            requireThat(!palette && !data.length && length > 0 && length <= 768 && length % 3 === 0, context, 'invalid PNG palette');
            palette = length / 3;
        } else if (type === 'IEND') {
            requireThat(length === 0, context, 'invalid PNG end');
            end = true;
        } else {
            requireThat((type.charCodeAt(0) & 32) !== 0, context, 'unsupported critical PNG chunk ' + type);
        }
        offset = start + length + 4;
    }
    requireThat(header && data.length && end, context, 'incomplete PNG');
    const width = header.readUInt32BE(0), height = header.readUInt32BE(4);
    const [depth, color, compression, filter, interlace] = header.subarray(8);
    requireThat(width > 0 && height > 0 && pngDepths[color]?.includes(depth)
        && compression === 0 && filter === 0 && interlace <= 1
        && (color !== 3 || palette <= 2 ** depth), context, 'invalid PNG format');
    const passes = interlace === 0 ? [[0,0,1,1]]
        : [[0,0,8,8],[4,0,8,8],[0,4,4,8],[2,0,4,4],[0,2,2,4],[1,0,2,2],[0,1,1,2]];
    const rows = passes.map(([x,y,dx,dy]) => [
        Math.ceil(Math.max(0,width-x)/dx), Math.ceil(Math.max(0,height-y)/dy)
    ]).filter(([w,h]) => w && h).map(([w,h]) => [Math.ceil(w*depth*pngChannels[color]/8)+1,h]);
    const size = rows.reduce((total, [stride, count]) => total + stride*count, 0);
    requireThat(size <= 64 * 1024 * 1024, context, 'PNG exceeds decoded size limit');
    let pixels;
    try {
        pixels = inflateSync(Buffer.concat(data), {maxOutputLength: size});
    } catch (error) {
        throw new Error(context + ': invalid PNG image data', {cause: error});
    }
    requireThat(pixels.length === size, context, 'invalid PNG image length');
    let offset = 0;
    for (const [stride, count] of rows) {
        for (let row = 0; row < count; row++, offset += stride) {
            requireThat(pixels[offset] <= 4, context, 'invalid PNG row filter');
        }
    }
    return {width, height};
}

export function loadPng(file) {
    requireThat(fs.existsSync(file), file, 'missing PNG texture');
    return readPng(fs.readFileSync(file), file);
}

export function readModelTextures(project, file) {
    requireThat(Array.isArray(project.textures) && project.textures.length > 0, file, 'missing textures');
    const uuids = new Set();
    return project.textures.map((texture, index) => {
        const context = file + '/texture ' + (texture.name ?? index);
        requireThat(!texture.uuid || !uuids.has(texture.uuid), context, 'duplicate texture UUID');
        if (texture.uuid) uuids.add(texture.uuid);
        requireThat(!texture.layers_enabled, context, 'export a flattened PNG');
        if (texture.source?.startsWith('data:')) {
            requireThat(texture.source.startsWith('data:image/png;base64,'), context, 'expected embedded PNG');
            readPng(Buffer.from(texture.source.slice('data:image/png;base64,'.length), 'base64'), context);
        }
        requireThat(typeof texture.relative_path === 'string' && texture.relative_path.length > 0,
            context, 'link the texture to a project PNG file');
        const png = loadPng(path.resolve(path.dirname(file), texture.relative_path));
        const uvWidth = texture.uv_width ?? project.resolution?.width;
        const uvHeight = texture.uv_height ?? project.resolution?.height;
        requireThat([uvWidth, uvHeight].every(value => Number.isInteger(value) && value > 0),
            context, 'invalid texture UV resolution');
        return {name: texture.name, path: texture.relative_path, ...png, uvWidth, uvHeight};
    });
}

export function visitProject(project, file, handlers = {}, allowClips = false) {
    requireThat(/^5\./.test(project.meta?.format_version) && ['free', 'modded_entity'].includes(project.meta?.model_format),
        file, 'expected a Blockbench 5 Generic Model or Modded Entity');
    requireThat(!project.animation_controllers?.length && (allowClips || !project.animations?.length),
        file, 'animation data is unsupported by this importer');
    requireThat(Array.isArray(project.groups) && Array.isArray(project.elements)
        && Array.isArray(project.outliner) && project.outliner.length, file, 'missing groups, elements or outliner');
    const objects = new Map();
    const visited = new Set();
    for (const [kind, entries] of [['group', project.groups], ['element', project.elements]]) {
        for (const object of entries) {
            requireThat(object && typeof object.uuid === 'string' && object.uuid && !objects.has(object.uuid),
                file + '/' + object?.name, 'missing or duplicate UUID');
            objects.set(object.uuid, {kind, object});
        }
    }
    function visit(nodes, parent, prefix) {
        requireThat(Array.isArray(nodes), prefix, 'invalid children');
        const names = new Set();
        for (const node of nodes) {
            const id = typeof node === 'string' ? node : node?.uuid;
            const entry = objects.get(id);
            requireThat(entry && !visited.has(id), prefix, 'unknown or repeated reference ' + id);
            visited.add(id);
            const {object, kind} = entry;
            const context = prefix + '/' + object.name;
            requireThat(typeof object.name === 'string' && object.name && !object.name.includes('/'),
                context, 'invalid object name');
            requireThat(object.export !== false, context, 'export disabled');
            if (kind === 'group') {
                requireThat(!names.has(object.name), context, 'duplicate sibling group name');
                names.add(object.name);
                requireThat(!object.type || object.type === 'group', context, 'unsupported group type');
                const data = handlers.group?.(object, node, parent, context);
                visit(node?.children, data, context);
            } else {
                requireThat(typeof node === 'string', context, 'invalid element reference');
                handlers.element?.(object, parent, context);
            }
        }
    }
    visit(project.outliner, undefined, file);
    const orphan = [...objects].find(([id]) => !visited.has(id));
    requireThat(!orphan, file, 'orphaned object ' + orphan?.[1].object.name);
}

export function readCube(cube, textures, context) {
    requireThat(cube.type === 'cube' && !cube.inflate && !cube.rescale && !cube.mesh && !cube.mirror_uv
        && (cube.render_order ?? 'default') === 'default' && (cube.stretch === undefined
            || vector(cube.stretch, 3, context + '/stretch').every(value => value === 1)),
        context, 'unsupported element type, inflation, rescale, Box UV mirror, stretch or render order');
    const from = vector(cube.from, 3, context + '/from'), to = vector(cube.to, 3, context + '/to');
    requireThat(to.every((value, axis) => value > from[axis]), context, 'cube has zero or negative size');
    const rotation = radians(vector(cube.rotation ?? zero, 3, context + '/rotation'));
    const origin = vector(cube.origin ?? zero, 3, context + '/origin');
    requireThat(cube.faces && typeof cube.faces === 'object', context, 'missing saved face UV data');
    if (cube.box_uv) {
        requireThat(Object.keys(corners).every(face => cube.faces[face]), context, 'Box UV requires all six saved faces');
    }
    const faces = Object.entries(cube.faces).flatMap(([direction, face]) => {
        const location = context + '/' + direction;
        requireThat(Object.hasOwn(corners, direction) && face && typeof face === 'object', location, 'invalid face');
        if (face.texture === null) return [];
        const texture = Number.isInteger(face.texture) && textures[face.texture];
        requireThat(texture, location, 'unknown texture ' + face.texture);
        const uv = vector(face.uv, 4, location);
        const spin = face.rotation ?? 0;
        requireThat([0,90,180,270].includes(spin), location, 'UV rotation must be 0, 90, 180 or 270');
        requireThat(uv.every((value, axis) => value >= 0 && value <= (axis % 2 ? texture.uvHeight : texture.uvWidth)),
            location, 'UV outside texture resolution');
        return [{direction, texture: face.texture, uv, spin}];
    });
    requireThat(faces.length > 0, context, 'cuboid has no textured faces');
    return {from, to, rotation, origin, faces};
}

export function transformCube(cube, parentOrigin, parentTransform, textures, context) {
    const {from, to, rotation, origin, faces} = cube;
    const local = localTransform(subtract(origin, parentOrigin), rotation);
    const matrix = parentTransform ? compose(parentTransform, local) : local;
    return faces.map(({direction, texture, uv, spin}) => {
        let orientation;
        try {
            orientation = faceTransform(matrix, normals[direction]);
        } catch (error) {
            throw new Error(context + '/' + direction + ': ' + error.message, {cause: error});
        }
        const coordinates = uvCorners(uv, spin);
        const {uvWidth, uvHeight} = textures[texture];
        const vertices = boxCorners(from, to, direction).map((point, index) => ({
            position: transformPoint(matrix, subtract(point, origin)),
            uv: [coordinates[index][0] / uvWidth, coordinates[index][1] / uvHeight]
        }));
        if (orientation.reflected) vertices.reverse();
        requireThat(vertices.every(vertex => vertex.position.every(Number.isFinite)), context, 'invalid transformed vertex');
        return {direction, texture, normal: orientation.normal, vertices};
    });
}

export function importGeometry(project, file) {
    const textures = readModelTextures(project, file);
    const groups = [], quads = [];
    visitProject(project, file, {
        group(group, node, parent, context) {
            requireThat(!group.mirror_uv && !group.reset, context, 'unsupported group UV mirror or reset');
            const origin = vector(group.origin, 3, context + '/pivot');
            const rotation = radians(vector(group.rotation ?? zero, 3, context + '/rotation'));
            const scale = vector(group.scale ?? unit, 3, context + '/scale');
            requireThat(scale.every(value => value !== 0), context, 'singular group scale');
            const local = localTransform(subtract(origin, parent?.origin ?? zero), rotation, scale);
            const transform = parent ? compose(parent.transform, local) : local;
            const binding = parent ? parent.binding + '/' + group.name : group.name;
            groups.push({binding, local, marker: node.children?.length === 0});
            return {origin, transform, binding};
        },
        element(cube, parent, context) {
            const details = readCube(cube, textures, context);
            for (const quad of transformCube(details, parent?.origin ?? zero, parent?.transform, textures, context)) {
                quads.push({binding: parent?.binding ?? '', element: cube.name, ...quad});
            }
        }
    });
    return {textures, groups, quads};
}
