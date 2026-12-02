import assert from 'node:assert/strict';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import {spawnSync} from 'node:child_process';
import {test} from 'node:test';
import {inflateSync} from 'node:zlib';
import {generate} from './crystal-generator.mjs';
import {dot, faceNormal} from './crystal-preview.mjs';
import {subtract, uvCorners} from './model-math.mjs';
import {readModelTextures, readPng, visitProject} from './model-import.mjs';

const root = 'blockbench/blocks/crystals/ether';
const configFile = root+'/ether_cluster_base.json';
const config = JSON.parse(fs.readFileSync(configFile));
const projectFile = root+'/'+config.file+'.bbmodel';
const project = JSON.parse(fs.readFileSync(projectFile));

function pointMean(points) {
    return points[0].map((_,axis) => points.reduce((sum,p) => sum+p[axis],0)/points.length);
}

function overlaps(first, second) {
    // A shared border counts as separated. The bottom-cap triangles share borders.
    for (const shape of [first,second]) {
        for (let i = 0; i < shape.length; i++) {
            const edge = subtract(shape[(i+1)%shape.length],shape[i]);
            const normal = [-edge[1],edge[0]];
            const a = first.map(uv => dot(uv,normal));
            const b = second.map(uv => dot(uv,normal));
            if (Math.max(...a) <= Math.min(...b)+1e-5 || Math.max(...b) <= Math.min(...a)+1e-5) return false;
        }
    }
    return true;
}

function alphas(bytes, width) {
    const compressed = [];
    for (let i = 8; i < bytes.length;) {
        const length = bytes.readUInt32BE(i);
        if (bytes.toString('ascii',i+4,i+8) === 'IDAT') compressed.push(bytes.subarray(i+8,i+8+length));
        i += length+12;
    }
    const decoded = inflateSync(Buffer.concat(compressed));
    const stride = width*4+1;
    return [...decoded].filter((_,i) => i%stride%4 === 0 && i%stride !== 0);
}

test('saved Free Model has separate closed crystals, valid UVs and linked textures', () => {
    const names = new Map(project.groups.map(group => [group.uuid,group.name]));
    const root = project.outliner[0];
    assert.equal(names.get(root.uuid),'ether_cluster');
    assert.deepEqual(root.children.map(group => names.get(group.uuid)),['rock_base','crystals']);
    assert.deepEqual(root.children[0].children.map(group => names.get(group.uuid)),
        ['rock_core','rock_fragments','scattered_debris']);
    const textures = readModelTextures(project,projectFile);
    const islands = textures.map(() => []);
    let meshes = 0;
    let rocks = 0;
    visitProject(project,projectFile,{element(element) {
        const {faces} = element;
        if (element.type === 'mesh') {
            meshes++;
            const vertexList = Object.values(element.vertices);
            const center = pointMean(vertexList);
            const edges = new Map();
            assert.equal(vertexList.length,13);
            assert.equal(Object.values(faces).filter(face => face.vertices.length === 4).length,6);
            assert.equal(Object.values(faces).filter(face => face.vertices.length === 3).length,10);
            for (const point of vertexList) point.forEach((value,i) => {
                assert.ok(value+element.origin[i] >= -1e-6 && value+element.origin[i] <= 16+1e-6,element.name);
            });
            for (const face of Object.values(faces)) {
                const points = face.vertices.map(vertex => element.vertices[vertex]);
                const normal = faceNormal(points);
                assert.ok(dot(normal,subtract(pointMean(points),center)) > 0,element.name);
                const polygon = face.vertices.map(vertex => face.uv[vertex]);
                islands[face.texture].push(polygon);
                for (let i = 0; i < face.vertices.length; i++) {
                    const a = face.vertices[i];
                    const b = face.vertices[(i+1)%face.vertices.length];
                    const edge = [a,b].sort().join(':');
                    const uses = edges.get(edge) ?? [];
                    uses.push(a < b ? 1 : -1);
                    edges.set(edge,uses);
                }
            }
            for (const uses of edges.values()) assert.ok(uses.length === 2 && uses[0]+uses[1] === 0,element.name);
        } else {
            assert.equal(element.type,'cube');
            rocks++;
            assert.ok(element.to.every((value,i) => element.from[i] >= 0 && value > element.from[i] && value <= 16));
            for (const face of Object.values(faces)) islands[face.texture].push(uvCorners(face.uv));
        }
    }});
    assert.equal(meshes,7);
    assert.equal(rocks,23);
    for (const [index,polygons] of islands.entries()) {
        const {width,height,path:relative} = textures[index];
        assert.ok(!path.isAbsolute(relative));
        const disk = fs.readFileSync(path.join(path.dirname(projectFile),relative));
        assert.deepEqual(disk,Buffer.from(project.textures[index].source.split(',')[1],'base64'));
        for (const [i,polygon] of polygons.entries()) {
            assert.ok(polygon.every(([u,v]) => u >= 1 && u <= width-1 && v >= 1 && v <= height-1));
            for (const other of polygons.slice(0,i)) {
                assert.ok(!overlaps(polygon,other),'overlapping UV islands: '+JSON.stringify([index,polygon,other]));
            }
        }
        const alpha = alphas(disk,width);
        if (index < 2) assert.ok(alpha.every(value => value === 0 || value === 255));
        else {
            assert.ok(alpha.some(value => value > 24));
            assert.ok(alpha.filter(value => value > 0).length < alpha.length/4);
        }
    }
});

test('generation reproduces the model, textures and views byte for byte', () => {
    const first = generate(config).products;
    const second = generate(config).products;
    assert.deepEqual(first,second);
    assert.equal(first.size,11);
    for (const [file,bytes] of first) assert.deepEqual(bytes,fs.readFileSync(path.join(root,file)),file);
    for (const view of ['reference_angle','isometric','front','side','top','emissive']) {
        assert.deepEqual(readPng(first.get('previews/'+view+'.png'),view),{width:640,height:640});
    }
    const edited = structuredClone(config);
    edited.seed++;
    edited.crystals[0].sides = 4;
    edited.crystals[1].sides = 8;
    edited.crystals[1].scale = [0.9,1,0.95];
    const different = generate(edited).products;
    const meshes = JSON.parse(different.get(config.file+'.bbmodel')).elements.filter(element => element.type === 'mesh');
    assert.equal(Object.keys(meshes[0].vertices).length,9);
    assert.equal(Object.keys(meshes[1].vertices).length,17);
    assert.notDeepEqual(different.get('textures/ether_rock.png'),first.get('textures/ether_rock.png'));
    edited.crystals[0].growth[0] = 15;
    assert.throws(() => generate(edited),/outside \[0,16\]/);
});

test('default CLI preserves every existing artistic output', t => {
    const output = fs.mkdtempSync(path.join(os.tmpdir(),'foom-crystal-'));
    t.after(() => fs.rmSync(output,{recursive:true}));
    const model = path.join(output,config.file+'.bbmodel');
    fs.writeFileSync(model,'artist edit');
    const result = spawnSync(process.execPath,['blockbench/tools/crystal-generator.mjs',configFile,output],{encoding:'utf8'});
    assert.notEqual(result.status,0);
    assert.match(result.stderr,/Output exists/);
    assert.equal(fs.readFileSync(model,'utf8'),'artist edit');
    assert.deepEqual(fs.readdirSync(output),[config.file+'.bbmodel']);
});

test('water crown is a closed oval resting on three inward-leaning supports', () => {
    const root = 'blockbench/blocks/crystals/water';
    const config = JSON.parse(fs.readFileSync(root+'/water_cluster.json'));
    const {products,bounds} = generate(config,{includePreviews:false});
    assert.equal(products.size,5);
    for (const [file,bytes] of products) assert.deepEqual(bytes,fs.readFileSync(path.join(root,file)),file);
    assert.ok(bounds.every(([low,high]) => low >= 0 && high < 16));

    const {elements} = JSON.parse(products.get('water_cluster.bbmodel'));
    const crown = elements.find(element => element.name === 'oval_crown');
    const edges = new Map();
    const planes = [];
    for (const face of Object.values(crown.faces)) {
        const points = face.vertices.map(vertex => crown.vertices[vertex]);
        const normal = faceNormal(points);
        assert.ok(dot(normal,pointMean(points)) > 0);
        planes.push([normal,points[0]]);
        for (let i=0; i<face.vertices.length; i++) {
            const from = face.vertices[i];
            const to = face.vertices[(i+1)%face.vertices.length];
            const edge = [from,to].sort().join(':');
            const uses = edges.get(edge) ?? [];
            uses.push(from < to ? 1 : -1);
            edges.set(edge,uses);
        }
    }
    assert.ok([...edges.values()].every(uses => uses.length === 2 && uses[0]+uses[1] === 0));
    const spans = [0,1,2].map(axis => {
        const coordinates = Object.values(crown.vertices).map(point => point[axis]);
        return Math.max(...coordinates)-Math.min(...coordinates);
    });
    assert.ok(spans[0] > spans[2] && spans[2] > spans[1]);
    const supports = elements.filter(element => element.name.endsWith('_support'));
    assert.equal(supports.length,3);
    for (const support of supports) {
        const tip = Object.values(support.vertices).reduce((a,b) => a[1] > b[1] ? a : b);
        const origin = subtract(support.origin,crown.origin);
        const relativeTip = origin.map((value,axis) => value+tip[axis]);
        assert.ok(Math.hypot(relativeTip[0],relativeTip[2]) < Math.hypot(origin[0],origin[2]),support.name);
        assert.ok(planes.every(([normal,point]) => dot(normal,subtract(relativeTip,point)) <= 1e-5),support.name);
    }
});
