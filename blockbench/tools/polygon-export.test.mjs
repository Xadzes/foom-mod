import assert from 'node:assert/strict';
import fs from 'node:fs';
import test from 'node:test';
import {bakePolygon, polygonResources} from './polygon-export.mjs';
import {cross, dot, triangulate} from './polygon-geometry.mjs';
import {subtract} from './model-math.mjs';

const source = 'blockbench/foom_base_redesign.bbmodel';
const project = JSON.parse(fs.readFileSync(source, 'utf8'));
const head = JSON.parse(fs.readFileSync('blockbench/tools/polygon-foom-head.json', 'utf8'));
const bake = (input = project, bindings = head) => bakePolygon(input, source, 'foom_head', bindings);
const near = (a, b) => a.every((value, i) => Math.abs(value - b[i]) < 1e-10);

test('real mixed head preserves source PNG, fractional positions, winding and per-corner UV', () => {
    const {model, pngs} = bake();
    assert.deepEqual(model.materials[0].size, [128, 128]);
    assert.deepEqual(model.materials[0].uvSize, [64, 64]);
    assert.deepEqual([...pngs.values()][0], fs.readFileSync('blockbench/foom_base_head_step2_backup.png'));
    const root = model.root.children[0];
    assert.deepEqual(root.pivot, [0, 7 / 16, 8 / 16]);
    assert.deepEqual(root.children.map(group => group.batches[0].indices.length / 3), [108, 44, 44, 56, 56]);
    assert.equal(root.children.reduce((sum, group) => sum + group.batches[0].vertices.length, 0), 666);
    const skull = root.children.find(group => group.name === 'skull');
    const mesh = project.elements.find(element => element.name === 'skull_main');
    for (const face of Object.values(mesh.faces)) {
        for (const id of face.vertices) {
            const point = mesh.vertices[id].map((value, i) => (value + mesh.origin[i]) / 16);
            assert.ok(skull.batches[0].vertices.some(v => near(point, v) && near(face.uv[id].map(u => u / 64), v.slice(3))));
        }
    }
    for (const group of root.children) {
        const {vertices, indices} = group.batches[0];
        for (let i = 0; i < indices.length; i += 3) {
            const [a, b, c] = indices.slice(i, i + 3).map(index => vertices[index]);
            const area = cross(subtract(b.slice(0, 3), a), subtract(c.slice(0, 3), a));
            assert.ok(dot(area, a.slice(5)) > 0);
            assert.ok(Math.abs(Math.hypot(...a.slice(5)) - 1) < 1e-10);
        }
    }
    assert.deepEqual(root.children[3].motionPivot, [-1.5 / 16, 14.25 / 16, 2.5 / 16]);
});

test('V2 bake preserves full authored geometry, UVs and both 256px atlases', () => {
    const catalog = JSON.parse(fs.readFileSync('blockbench/studio-catalog.json', 'utf8')).polygonAnatomy;
    const file = 'blockbench/' + catalog.file;
    const project = JSON.parse(fs.readFileSync(file, 'utf8'));
    const triangles = part => part.batches.reduce((sum, batch) => sum + batch.indices.length / 3, 0)
        + part.children.reduce((sum, child) => sum + triangles(child), 0);
    const matches = (part, name) => part.name === name ? part : part.children.map(child => matches(child, name)).find(Boolean);
    let rendered = 0;
    for (const [name, options] of Object.entries(catalog.modules)) {
        const {model, pngs} = bakePolygon(project, file, name, {...options, textureNames: catalog.textureNames,
            textureOverrides: catalog.textureOverrides});
        for (const [relative, bytes] of polygonResources(project, file, name,
                {...options, textureNames: catalog.textureNames, textureOverrides: catalog.textureOverrides})) {
            assert.deepEqual(bytes, fs.readFileSync('src/main/resources/assets/foom/' + relative));
        }
        for (const material of model.materials) {
            assert.deepEqual(material.size, [256, 256]);
            assert.deepEqual(material.uvSize, [256, 256]);
            const atlas = material.texture.endsWith('/foom_base_head.png') ? 0 : 1;
            const authored = Buffer.from(project.textures[atlas].source.split(',')[1], 'base64');
            assert.deepEqual(pngs.get(material.texture.slice(5)), authored);
        }
        if (name.endsWith('_joint')) continue;
        rendered += triangles(model.root);
        if (name.includes('segment')) {
            assert.equal(triangles(model.root), 376);
            assert.deepEqual(model.root.children.map(part => part.motion).filter(Boolean), ['leg_left', 'leg_right']);
            const shell = model.root.children.find(part => part.name.endsWith('_shell'));
            const extent = shell.batches[0].vertices.map(vertex =>
                (model.root.pivot[2] + model.root.scale[2] * (shell.pivot[2] + vertex[2])) * 16);
            assert.ok(near([Math.min(...extent), Math.max(...extent)], [-6.4, 6.4]));
        }
        if (name.endsWith('_head')) {
            assert.equal(triangles(model.root), 3746);
            const jaw = matches(model.root, 'jaw');
            assert.equal(jaw.motion, 'jaw');
            assert.ok(near(jaw.pivot, [0, -2.8 / 16, -1 / 16]));
            for (const side of ['left', 'right']) {
                const antenna = matches(model.root, 'antenna_' + side);
                assert.equal(antenna.motion, antenna.name);
                assert.ok(near(antenna.pivot, [(side === 'left' ? 2.9 : -2.9) / 16, 4.7 / 16, 1.9 / 16]));
                const iris = matches(model.root, 'iris_' + side);
                const source = project.elements.find(element => element.name === iris.name);
                for (const face of Object.values(source.faces)) for (const id of face.vertices) {
                    assert.ok(iris.batches[0].vertices.some(v => near(v.slice(0, 3), source.vertices[id].map(axis => axis / 16))
                        && near(v.slice(3, 5), face.uv[id].map(uv => uv / 256))), iris.name + '/' + id);
                }
            }
        }
    }
    const {model: full} = bakePolygon(project, file, 'verification', {group: 'root'});
    assert.equal(rendered, triangles(full.root));
});

test('concave n-gon preserves area and winding; malformed polygons are rejected', () => {
    const concave = [[0, 0, 0], [3, 0, 0], [3, 3, 0], [1.5, 1, 0], [0, 3, 0]];
    for (const [points, sign] of [[concave, 1], [[...concave].reverse(), -1]]) {
        const areas = triangulate(points, 'concave').map(([a, b, c]) =>
            cross(subtract(points[b], points[a]), subtract(points[c], points[a]))[2]);
        assert.equal(areas.length, 3);
        assert.ok(areas.every(area => sign * area > 0));
        assert.equal(areas.reduce((sum, area) => sum + area, 0), 12 * sign);
    }
    assert.throws(() => triangulate([[0, 0, 0], [2, 2, 0], [0, 2, 0], [1, 0, 0]], 'crossed'), /self-intersecting/);
    assert.throws(() => triangulate([[0, 0, 0], [1, 1, 1], [2, 2, 2]], 'line'), /degenerate/);
});

test('independent module, reflected mesh transform and two atlases', () => {
    const input = structuredClone(project);
    const skull = input.elements.find(element => element.name === 'skull_main');
    skull.scale = [-1, 2, 1];
    input.textures.push({...input.textures[0], force_translucent: true});
    for (const face of Object.values(skull.faces)) face.texture = 1;
    const {model} = bake(input, {group: 'root/head', parts: head.parts});
    assert.deepEqual(model.root.pivot, [0, 0, 0]);
    assert.equal(model.materials.length, 2);
    assert.equal(model.materials[1].translucent, true);
    const {texture, vertices, indices} = model.root.children[0].batches[0];
    assert.equal(texture, 1);
    const [a, b, c] = indices.slice(0, 3).map(index => vertices[index]);
    assert.ok(dot(cross(subtract(b.slice(0, 3), a), subtract(c.slice(0, 3), a)), a.slice(5)) > 0);
    for (const [x, y, z] of Object.values(skull.vertices)) {
        assert.ok(vertices.some(v => near(v.slice(0, 3), [-x / 16, (y * 2 + 3.5) / 16, z / 16])));
    }
});

test('export diagnoses invalid vertex, texture and UV in selected geometry', () => {
    for (const [change, error] of [
        [face => face.vertices[0] = 'missing', /invalid vertex reference/],
        [face => face.texture = 12, /unknown texture/],
        [face => face.uv[face.vertices[0]] = [65, 0], /UV outside/]
    ]) {
        const input = structuredClone(project);
        change(Object.values(input.elements[0].faces)[0]);
        assert.throws(() => bake(input), error);
    }
    const input = structuredClone(project);
    input.textures[0].source = undefined;
    input.textures[0].relative_path = undefined;
    assert.throws(() => bake(input), /missing embedded or linked PNG/);
});
