import fs from 'node:fs';
import path from 'node:path';
import {fileURLToPath, pathToFileURL} from 'node:url';
import {readCube, readPng, transformCube, visitProject} from './model-import.mjs';
import {faceTransform, localTransform, radians, subtract, transformPoint, unit, zero} from './model-math.mjs';
import {cross, triangulate} from './polygon-geometry.mjs';

const assets = fileURLToPath(new URL('../../src/main/resources/assets/foom/', import.meta.url));
const pngPrefix = 'data:image/png;base64,';
const blocks = point => point.map(value => value / 16);

function check(condition, context, reason) {
    if (!condition) throw new Error(context + ': ' + reason);
}

function vector(value, n, context) {
    check(Array.isArray(value) && value.length === n && value.every(Number.isFinite), context, 'invalid coordinates');
    return value;
}

function uvData(source, project, file) {
    return (source ?? []).map((texture, i) => {
        const context = file + '/texture ' + (texture.name ?? i);
        const uvWidth = texture.uv_width ?? project.resolution?.width;
        const uvHeight = texture.uv_height ?? project.resolution?.height;
        check([uvWidth, uvHeight].every(value => Number.isInteger(value) && value > 0),
            context, 'invalid logical UV resolution');
        return {texture, uvWidth, uvHeight, context};
    });
}

function imageData({texture, context}, file) {
    check(!texture.layers_enabled, context, 'save a flattened PNG');
    if (texture.internal !== false && texture.source?.startsWith(pngPrefix)) {
        return Buffer.from(texture.source.slice(pngPrefix.length), 'base64');
    }
    if (texture.relative_path) return fs.readFileSync(path.resolve(path.dirname(file), texture.relative_path));
    if (texture.source?.startsWith(pngPrefix)) return Buffer.from(texture.source.slice(pngPrefix.length), 'base64');
    throw new Error(context + ': missing embedded or linked PNG');
}

function normalizedUv(value, texture, context) {
    const [u, v] = vector(value, 2, context);
    check(u >= 0 && u <= texture.uvWidth && v >= 0 && v <= texture.uvHeight, context, 'UV outside logical texture');
    return [u / texture.uvWidth, v / texture.uvHeight];
}

function fitMesh(element, fit, context) {
    check(element.type === 'mesh', context, 'mesh fit requires a mesh element');
    const scale = vector(fit.scale, 3, context + '/fit scale');
    const offset = vector(fit.offset, 3, context + '/fit offset');
    check(scale.every(value => value > 0) && Number.isFinite(fit.extendZ) && fit.extendZ >= 0,
        context, 'invalid mesh fit');
    const origin = vector(element.origin, 3, context).map((value, i) => value + offset[i]);
    // Lengthen the middle without lengthening the chamfers on the two ends.
    const vertices = Object.fromEntries(Object.entries(element.vertices).map(([id, point]) => {
        const [x, y, z] = vector(point, 3, context + '/' + id);
        return [id, [x * scale[0], y * scale[1], z * scale[2] + Math.sign(z) * fit.extendZ / 2]];
    }));
    return {...element, origin, vertices};
}

function elementData(element, origin, textures, context) {
    if (element.type === 'cube') {
        const faces = transformCube(readCube(element, textures, context), origin, null, textures, context);
        return faces.flatMap(({texture, normal, vertices}) => [[0, 1, 2], [0, 2, 3]].map(triangle => ({
            texture, vertices: triangle.map(i => [...blocks(vertices[i].position), ...vertices[i].uv, ...normal])
        })));
    }
    check(element.type === 'mesh', context, 'expected a cube or mesh');
    const pivot = vector(element.origin ?? zero, 3, context);
    const rotation = radians(vector(element.rotation ?? zero, 3, context));
    const scale = vector(element.scale ?? unit, 3, context);
    const matrix = localTransform(subtract(pivot, origin), rotation, scale);
    const reflected = faceTransform(matrix, [0, 1, 0]).reflected;
    const positions = new Map(Object.entries(element.vertices ?? {}).map(([id, point]) =>
        [id, vector(point, 3, context + '/' + id)]));
    const pending = [], smooth = new Map();
    check(element.shading === undefined || ['flat', 'smooth'].includes(element.shading), context, 'invalid mesh shading');
    for (const [faceId, face] of Object.entries(element.faces ?? {})) {
        const location = context + '/' + faceId;
        const ids = face.vertices;
        check(Array.isArray(ids) && new Set(ids).size === ids.length && ids.every(id => positions.has(id)),
            location, 'invalid vertex reference');
        if (ids.length === 2) continue; // Blockbench edges are editing guides.
        check(ids.length >= 3, location, 'expected a polygon');
        const points = ids.map(id => positions.get(id));
        const triangles = triangulate(points, location);
        if (face.texture === null) continue;
        const texture = Number.isInteger(face.texture) && textures[face.texture];
        check(texture, location, 'unknown texture ' + face.texture);
        const uv = ids.map(id => normalizedUv(face.uv?.[id], texture, location + '/' + id));
        for (const triangle of triangles) {
            const [a, b, c] = triangle.map(i => points[i]);
            const normal = cross(subtract(b, a), subtract(c, a));
            const order = reflected ? [triangle[0], triangle[2], triangle[1]] : triangle;
            pending.push({texture: face.texture, normal, order, points, uv, ids});
            if (element.shading === 'smooth') {
                for (const i of triangle) {
                    const sum = smooth.get(ids[i]) ?? zero;
                    smooth.set(ids[i], sum.map((value, axis) => value + normal[axis]));
                }
            }
        }
    }
    check(pending.length, context, 'mesh has no textured polygons');
    return pending.map(({texture, normal, order, points, uv, ids}) => ({
        texture, vertices: order.map(i => {
            const average = smooth.get(ids[i]);
            const direction = average && Math.hypot(...average) > 0 ? average : normal;
            return [...blocks(transformPoint(matrix, points[i])), ...uv[i], ...faceTransform(matrix, direction).normal];
        })
    }));
}

function batch(triangles) {
    const batches = new Map();
    for (const {texture, vertices} of triangles) {
        if (!batches.has(texture)) batches.set(texture, {texture, vertices: [], indices: [], lookup: new Map()});
        const target = batches.get(texture);
        for (const vertex of vertices) {
            const key = JSON.stringify(vertex);
            if (!target.lookup.has(key)) {
                target.lookup.set(key, target.vertices.length);
                target.vertices.push(vertex);
            }
            target.indices.push(target.lookup.get(key));
        }
    }
    return [...batches.values()].map(({lookup, ...geometry}) => geometry);
}

export function bakePolygon(project, file, name, options) {
    check(project.meta?.model_format === 'free', file, 'expected Blockbench Generic Model');
    const textures = uvData(project.textures, project, file);
    const groups = new Map();
    const used = new Set(), usedBindings = new Set();
    const fits = new Map(Object.entries(options.meshFits ?? {}));
    const prefix = options.group + '/';
    const relative = key => key.slice(prefix.length);
    const bindings = options.parts ?? {};
    const only = options.elements ?? (options.element ? [options.element] : null);
    visitProject(project, file, {
        group(group, node, parent, context) {
            const key = parent ? parent.key + '/' + group.name : group.name;
            const selected = key === options.group || !only && key.startsWith(prefix);
            const needed = selected || prefix.startsWith(key + '/');
            const origin = vector(group.origin ?? zero, 3, context);
            const result = {key, origin, parent, children: [], triangles: [], selected, elements: new Map()};
            if (needed) {
                check(!group.reset && !group.mirror_uv, context, 'group reset and inherited Box UV mirroring are unsupported');
                const scale = vector(group.scale ?? unit, 3, context);
                check(scale.every(value => value !== 0), context, 'singular group scale');
                result.frame = {
                    pivot: blocks(subtract(origin, parent?.origin ?? zero)),
                    rotation: radians(vector(group.rotation ?? zero, 3, context)),
                    scale
                };
            }
            if (selected) {
                const partKey = key === options.group ? '' : relative(key);
                result.binding = Object.hasOwn(bindings, partKey) ? bindings[partKey] : {};
                if (Object.hasOwn(bindings, partKey)) usedBindings.add(partKey);
                if (parent?.selected) parent.children.push(result);
            }
            groups.set(key, result);
            return result;
        },
        element(element, parent, context) {
            if (!parent?.selected) return;
            if (parent.key === options.group && (options.omitElements?.includes(element.name)
                    || only && !only.includes(element.name))) return;
            if (fits.has(element.name)) {
                element = fitMesh(element, fits.get(element.name), context);
                fits.delete(element.name);
            }
            parent.elements.set(element.name, element);
            let target = parent;
            if (options.splitElements && parent.key === options.group || parent.binding.splitElements) {
                const origin = vector(element.origin ?? zero, 3, context);
                const key = parent.key + '/' + element.name;
                check(!parent.children.some(child => child.key === key), context, 'duplicate part name');
                const partKey = relative(key);
                const binding = Object.hasOwn(bindings, partKey) ? bindings[partKey] : {};
                if (Object.hasOwn(bindings, partKey)) usedBindings.add(partKey);
                target = {key, origin, children: [], triangles: [], elements: new Map(), binding,
                    frame: {pivot: blocks(subtract(origin, parent.origin)), rotation: zero, scale: unit}};
                parent.children.push(target);
            }
            const triangles = elementData(element, target.origin, textures, context);
            for (const triangle of triangles) {
                target.triangles.push(triangle);
                used.add(triangle.texture);
            }
        }
    });
    const group = groups.get(options.group);
    check(group?.selected && used.size, file, 'missing or empty selected group ' + options.group);
    check(!fits.size, file, 'missing fitted mesh ' + [...fits.keys()].join(', '));
    for (const key of Object.keys(bindings)) check(usedBindings.has(key), file, 'unknown part binding ' + key);
    const pngs = new Map();
    const materialIds = new Map();
    const materials = [...used].sort((a, b) => a - b).map((index, i) => {
        materialIds.set(index, i);
        const source = textures[index];
        const original = imageData(source, file);
        const {width, height} = readPng(original, source.context);
        const override = options.textureOverrides?.[index];
        const bytes = override ? fs.readFileSync(path.resolve(path.dirname(file), override)) : original;
        if (override) {
            const dimensions = readPng(bytes, override);
            check(dimensions.width === width && dimensions.height === height, override, 'override PNG must match source atlas dimensions');
        }
        const textureName = options.textureNames?.[index] ?? name + '_' + index;
        check(/^[a-z0-9_]+$/.test(textureName), source.context, 'invalid output texture name');
        const relativePath = 'textures/entity/polygon/' + textureName + '.png';
        check(!pngs.has(relativePath), source.context, 'duplicate output texture name');
        pngs.set(relativePath, bytes);
        const material = {texture: 'foom:' + relativePath, size: [width, height],
            uvSize: [source.uvWidth, source.uvHeight], translucent: !!source.texture.force_translucent};
        const mask = options.emissive?.[index];
        if (mask) {
            const image = fs.readFileSync(path.resolve(path.dirname(file), mask));
            const dimensions = readPng(image, mask);
            check(dimensions.width === width && dimensions.height === height, mask, 'emissive PNG must match atlas dimensions');
            const maskPath = relativePath.replace(/\.png$/, '_emissive.png');
            pngs.set(maskPath, image);
            material.emissive = 'foom:' + maskPath;
        }
        return material;
    });
    const attachments = new Set();
    function pack(node) {
        const {tint, motion, pivotElement, pivot, attachment} = node.binding;
        const context = file + '/' + node.key;
        check(tint === undefined || ['skin', 'white'].includes(tint), context, 'invalid tint channel');
        check(motion === undefined || typeof motion === 'string' && motion, context, 'invalid motion binding');
        check(!attachment || typeof attachment === 'string' && !attachments.has(attachment), context, 'duplicate or invalid attachment');
        if (attachment) attachments.add(attachment);
        let motionPivot;
        if (pivot !== undefined) {
            check(motion && pivotElement === undefined, context, 'explicit pivot requires a motion and no pivotElement');
            motionPivot = blocks(subtract(vector(pivot, 3, context), node.origin));
        }
        if (pivotElement !== undefined) {
            const element = node.elements.get(pivotElement);
            check(motion && element, context, 'motion pivot requires a named element in the same group');
            motionPivot = blocks(subtract(vector(element.origin ?? zero, 3, context), node.origin));
        }
        return {name: node.key.split('/').at(-1), ...node.frame, tint, motion, motionPivot, attachment,
            batches: batch(node.triangles.map(triangle => ({...triangle, texture: materialIds.get(triangle.texture)}))),
            children: node.children.map(pack)};
    }
    let root = pack(group);
    check(options.space === undefined || ['local', 'project'].includes(options.space), file, 'invalid module space');
    if (options.space === 'project') {
        check(options.origin === undefined, file, 'custom origin requires local space');
        for (let parent = group.parent; parent; parent = parent.parent) {
            root = {name: parent.key.split('/').at(-1), ...parent.frame, batches: [], children: [root]};
        }
    } else {
        root.pivot = options.origin === undefined ? zero
            : blocks(subtract(group.origin, vector(options.origin, 3, file + '/module origin')));
    }
    if (options.moduleScale) {
        const scale = vector(options.moduleScale, 3, file + '/module scale');
        check(options.space !== 'project' && scale.every(value => value > 0), file, 'invalid local module scale');
        root.pivot = root.pivot.map((value, axis) => value * scale[axis]);
        root.scale = root.scale.map((value, axis) => value * scale[axis]);
    }
    return {model: {format: 'foom:polygon/1', materials, root}, pngs};
}

export function polygonResources(project, file, name, options) {
    check(/^[a-z0-9_]+$/.test(name ?? ''), file, 'invalid polygon module id');
    const {model, pngs} = bakePolygon(project, file, name, options);
    pngs.set('anatomy/polygon/' + name + '.json', Buffer.from(JSON.stringify(model) + '\n'));
    return pngs;
}

export function writePolygonResources(outputs, checkOnly) {
    for (const [resource, bytes] of outputs) {
        const output = path.join(assets, resource);
        if (checkOnly) {
            check(fs.existsSync(output) && fs.readFileSync(output).equals(bytes), output, 'export is out of date');
        } else if (!fs.existsSync(output) || !fs.readFileSync(output).equals(bytes)) {
            fs.mkdirSync(path.dirname(output), {recursive: true});
            fs.writeFileSync(output, bytes);
        }
    }
}

function main([file, name, bindings, checkOnly]) {
    check(file && name && bindings && (checkOnly === undefined || checkOnly === '--check'), 'Usage',
        'node blockbench/tools/polygon-export.mjs <source.bbmodel> <output_id> <bindings.json> [--check]');
    const project = JSON.parse(fs.readFileSync(file, 'utf8'));
    const options = JSON.parse(fs.readFileSync(bindings, 'utf8'));
    const outputs = polygonResources(project, file, name, options);
    writePolygonResources(outputs, checkOnly);
    console.log(`${name}: ${outputs.size} resources ${checkOnly ? 'verified' : 'exported'}`);
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) main(process.argv.slice(2));
