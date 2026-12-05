import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {spawnSync} from 'node:child_process';
import {after, test} from 'node:test';
import {importGeometry, readPng} from './model-import.mjs';
import {compose, localTransform, radians, transformPoint} from './model-math.mjs';
import {bakeStudioComponent} from './studio-component.mjs';

const work = fs.mkdtempSync(path.join(os.tmpdir(), 'foom-import-'));
after(() => fs.rmSync(work, {recursive: true}));
const basePng = 'src/main/resources/assets/foom/textures/entity/caterpillar.png';
const turretPng = 'blockbench/equipment/turret/foom_turret.png';
fs.copyFileSync(basePng, path.join(work, 'base.png'));
fs.copyFileSync(turretPng, path.join(work, 'turret.png'));
const file = path.join(work, 'test.bbmodel');

function fixture() {
    return {
        meta: {format_version: '5.0', model_format: 'free'},
        textures: [
            {uuid: 'base', relative_path: 'base.png', uv_width: 128, uv_height: 64},
            {uuid: 'turret', relative_path: 'turret.png', uv_width: 128, uv_height: 128}
        ],
        groups: [
            {uuid: 'root', name: 'root', origin: [10,0,0], rotation: [0,0,90], scale: [-2,3,4]},
            {uuid: 'joint', name: 'joint', origin: [11,0,0], rotation: [90,0,0]},
            {uuid: 'marker', name: 'emit_left', origin: [11,1,0]}
        ],
        outliner: [{uuid: 'root', children: [{uuid: 'joint', children: ['cube', {uuid: 'marker', children: []}]}]}],
        elements: [{
            uuid: 'cube', name: 'fractional_cube', type: 'cube', origin: [11.5,0,0],
            from: [11.5,0,0], to: [12.5,1,1], rotation: [0,90,0],
            faces: {
                south: {texture: 0, uv: [16,8,32,16], rotation: 90},
                up: {texture: 1, uv: [32,64,16,32], rotation: 270},
                north: {texture: null}
            }
        }]
    };
}

function close(actual, expected) {
    assert.equal(actual.length, expected.length);
    actual.forEach((value, index) => assert.ok(Math.abs(value - expected[index]) < 1e-10, [actual, expected].join(' != ')));
}

test('nested pivots, cube rotation and reflected nonuniform scales preserve UVs and outward winding', () => {
    const result = importGeometry(fixture(), file);
    assert.equal(result.quads.length, 2);
    assert.deepEqual(result.textures.map(({width,height}) => [width,height]), [[128,64],[128,128]]);
    const [south, up] = result.quads;
    const expected = [[7,-5,4], [7,-5,0], [10,-5,0], [10,-5,4]];
    south.vertices.forEach(({position}, index) => close(position, expected[index]));
    close(south.normal, [0,-1,0]);
    assert.deepEqual(south.vertices.map(vertex => vertex.uv), [
        [0.125,0.125],[0.25,0.125],[0.25,0.25],[0.125,0.25]
    ]);
    close(up.normal, [0,0,1]);
    assert.deepEqual(up.vertices[0].uv, [0.125,0.25]);
    function winding({vertices, normal}) {
        const [a,b,c] = vertices.map(vertex => vertex.position);
        const [x,y,z] = b.map((value, index) => value - a[index]);
        const [u,v,w] = c.map((value, index) => value - a[index]);
        const cross = [y*w-z*v,z*u-x*w,x*v-y*u];
        assert.ok(cross.reduce((dot, value, index) => dot + value * normal[index], 0) > 0);
    }
    result.quads.forEach(winding);
    const [root,joint,marker] = result.groups;
    assert.equal(marker.binding, 'root/joint/emit_left');
    assert.equal(marker.marker, true);
    close(transformPoint(compose(compose(root.local, joint.local), marker.local), [0,0,0]), [10,-2,4]);
});

test('normals remain perpendicular under a shearing composition', () => {
    const model = fixture();
    model.groups[1].rotation = [30,20,50];
    model.elements[0].rotation = [10,40,20];
    for (const {vertices, normal} of importGeometry(model, file).quads) {
        close([Math.hypot(...normal)], [1]);
        for (const vertex of vertices.slice(1)) {
            const tangent = vertex.position.map((value, axis) => value - vertices[0].position[axis]);
            close([tangent.reduce((sum, value, axis) => sum + value*normal[axis], 0)], [0]);
        }
    }
});

test('axis rotations compose as translation * Z * Y * X * scale', () => {
    const matrix = localTransform([4,5,6], radians([90,90,90]), [2,3,4]);
    close(transformPoint(matrix, [1,1,1]), [8,8,4]);
});

test('invalid inputs identify the file and affected object', () => {
    const cases = [
        [p => p.groups[1].uuid = 'root', /test\.bbmodel\/joint: missing or duplicate UUID/],
        [p => p.outliner[0].children.push({uuid:'missing',children:[]}), /root: unknown or repeated reference missing/],
        [p => p.outliner[0].children.push({uuid:'root',children:[]}), /root: unknown or repeated reference root/],
        [p => p.outliner[0].children = [], /test\.bbmodel: orphaned object joint/],
        [p => p.groups[0].scale[2] = 0, /root: singular group scale/],
        [p => p.elements[0].type = 'mesh', /fractional_cube: unsupported element type/],
        [p => p.elements[0].box_uv = true, /Box UV requires all six saved faces/],
        [p => p.elements[0].faces.up.texture = 2, /fractional_cube\/up: unknown texture 2/],
        [p => p.elements[0].faces.up.rotation = 45, /fractional_cube\/up: UV rotation/],
        [p => p.elements[0].faces.up.uv[1] = 129, /fractional_cube\/up: UV outside texture/],
        [p => p.textures[1].relative_path = 'absent.png', /absent\.png: missing PNG texture/],
        [p => p.animations = [{}], /test\.bbmodel: animation data is unsupported/]
    ];
    for (const [edit, error] of cases) {
        const model = fixture();
        edit(model);
        assert.throws(() => importGeometry(model, file), error);
    }
});

test('PNG texture checks detect bad content and truncation beyond the header', () => {
    const png = fs.readFileSync(turretPng);
    assert.deepEqual(readPng(png, turretPng), {width:128,height:128});
    assert.throws(() => readPng(png.subarray(0, 32), 'sample.png'), /sample\.png: truncated/);
    const altered = Buffer.from(png);
    altered[altered.indexOf('IDAT') + 4] ^= 1;
    assert.throws(() => readPng(altered, 'sample.png'), /sample\.png: invalid IDAT CRC/);
});

test('canonical turret Box UV project retains all faces, named groups and three muzzle markers', () => {
    const file = 'blockbench/equipment/turret/foom_turret.bbmodel';
    const source = JSON.parse(fs.readFileSync(file, 'utf8'));
    const result = importGeometry(source, file);
    assert.equal(result.quads.length, 216);
    assert.equal(result.groups.length, 17);
    assert.deepEqual(result.groups.filter(group => group.marker && /\/muzzle_/.test(group.binding))
        .map(group => group.binding.split('/').at(-1)).sort(), ['muzzle_center','muzzle_left','muzzle_right']);
});

test('turret bake accepts an edited pivot and protects the last valid result if a binding is moved', () => {
    const dir = path.join(work, 'turret-bake');
    const source = 'blockbench/equipment/turret/foom_turret.bbmodel';
    for (const file of [source, turretPng, 'blockbench/tools/turret.mjs', 'blockbench/tools/model-import.mjs', 'blockbench/tools/animations.mjs',
        'blockbench/tools/model-math.mjs']) {
        const copy = path.join(dir, file);
        fs.mkdirSync(path.dirname(copy), {recursive: true});
        fs.copyFileSync(file, copy);
    }
    const local = path.join(dir, source);
    const project = JSON.parse(fs.readFileSync(local, 'utf8'));
    const marker = project.groups.find(group => group.name === 'muzzle_left');
    marker.origin[2] -= 0.25;
    fs.writeFileSync(local, JSON.stringify(project));
    const run = () => spawnSync(process.execPath, ['blockbench/tools/turret.mjs', '--model=turret'], {cwd: dir, encoding: 'utf8'});
    const imported = run();
    assert.equal(imported.status, 0, imported.stderr);
    const baked = path.join(dir, 'src/main/resources/assets/foom/anatomy/turret.json');
    const lastGood = fs.readFileSync(baked, 'utf8');
    const head = JSON.parse(lastGood).root.children.rotating_base.children.head;
    assert.equal(head.children.barrel_left.children.muzzle_left.pivot[2], -7.25);
    const barrel = project.groups.find(group => group.name === 'barrel_left');
    function relocate(node) {
        if (node.uuid === barrel.uuid) {
            const index = node.children.findIndex(child => child.uuid === marker.uuid);
            project.outliner[0].children.push(...node.children.splice(index, 1));
            return;
        }
        for (const child of node.children) if (typeof child === 'object') relocate(child);
    }
    relocate(project.outliner[0]);
    fs.writeFileSync(local, JSON.stringify(project));
    const invalid = run();
    assert.notEqual(invalid.status, 0);
    assert.match(invalid.stderr, /missing turret group turret\/rotating_base\/head\/barrel_left\/muzzle_left/);
    assert.equal(fs.readFileSync(baked, 'utf8'), lastGood);
});

test('Studio component stores individual texture IDs and normalized UVs and preserves authored scale', () => {
    const assets = path.join(work, 'studio-assets');
    const textures = path.join(assets,'foom','textures');
    fs.mkdirSync(textures, {recursive:true});
    fs.copyFileSync(basePng,path.join(textures,'first.png'));
    fs.copyFileSync(turretPng,path.join(textures,'second.png'));
    const input = path.join(work,'studio.bbmodel');
    const project = fixture();
    project.textures[0].relative_path = 'studio-assets/foom/textures/first.png';
    project.textures[1].relative_path = 'studio-assets/foom/textures/second.png';
    Object.assign(project.groups[0],{origin:[0,0,0],rotation:[0,0,0],scale:[1,1,1]});
    project.groups[1].scale = [2,0.75,-1];
    fs.writeFileSync(input,JSON.stringify(project));
    const baked = bakeStudioComponent(input,assets);
    const cube = baked.children.joint.cubes[0];
    assert.deepEqual(baked.children.joint.scale,[2,0.75,-1]);
    assert.deepEqual(cube.quads.map(quad=>quad.texture),['foom:textures/second.png','foom:textures/first.png']);
    assert.deepEqual(cube.quads[0].vertices[0].uv,[0.125,0.5]);
    assert.deepEqual(cube.quads[1].vertices[0].uv,[0.125,0.25]);
    project.groups[1].scale[0] = 0;
    fs.writeFileSync(input,JSON.stringify(project));
    assert.throws(()=>bakeStudioComponent(input,assets),/joint: invalid or unsupported group transform/);
    project.groups[1].scale[0] = 1;
    fs.mkdirSync(path.join(work,'textures'), {recursive:true});
    fs.copyFileSync(turretPng,path.join(work,'textures','outside.png'));
    project.textures[1].relative_path = 'textures/outside.png';
    fs.writeFileSync(input,JSON.stringify(project));
    assert.throws(()=>bakeStudioComponent(input,assets),/link a PNG under/);
});
