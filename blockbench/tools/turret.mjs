import fs from 'node:fs';
import path from 'node:path';

const source = 'blockbench/equipment/turret/foom_turret.bbmodel';
const target = 'src/main/resources/assets/foom/anatomy/turret.json';
const textureSource = 'blockbench/equipment/turret/foom_turret.png';
const textureTarget = 'src/main/resources/assets/foom/textures/equipment/foom_turret.png';
const model = JSON.parse(fs.readFileSync(source, 'utf8'));

if (model.meta?.format_version !== '5.0' || model.meta?.model_format !== 'modded_entity') {
    throw new Error('Expected FOOM turret Blockbench 5 modded_entity model');
}
if (!model.elements?.length || model.elements.some(element => element.box_uv !== true)) {
    throw new Error('Every turret cube must use Box UV');
}
if (model.resolution?.width !== 128 || model.resolution?.height !== 128) {
    throw new Error('Turret texture must be 128 x 128');
}

const requiredGroups = new Set([
    'turret', 'base', 'rotating_base', 'head', 'foundation', 'armor', 'bolts',
    'housing', 'armor_head', 'barrel_left', 'barrel_right', 'barrel_center',
    'indicators', 'turret_anchor', 'muzzle_left', 'muzzle_right', 'muzzle_center'
]);
if (model.groups.length !== 17) throw new Error('Expected exactly 17 turret groups');
const groupNames = new Set(model.groups.map(group => group.name));
for (const name of requiredGroups) {
    if (!groupNames.has(name)) throw new Error('Missing turret group: ' + name);
}

const pivots = new Map(model.groups.map(group => [group.name, group.origin]));
const expectedPivots = {
    turret: [0, 0, 0],
    rotating_base: [0, 4, 0],
    head: [0, 16, 0],
    barrel_left: [-3, 17, -4],
    barrel_right: [3, 17, -4],
    barrel_center: [0, 14, -4],
    turret_anchor: [0, 0, 0],
    muzzle_left: [-3, 17, -11],
    muzzle_right: [3, 17, -11],
    muzzle_center: [0, 14, -12]
};
for (const [name, expected] of Object.entries(expectedPivots)) {
    const actual = pivots.get(name);
    if (!actual || actual.some((value, axis) => value !== expected[axis])) {
        throw new Error('Unexpected turret pivot: ' + name);
    }
}

function findOutlinerNode(uuid) {
    for (const root of model.outliner) {
        if (root.uuid === uuid) return root;
        const found = findOutlinerNodeIn(root, uuid);
        if (found) return found;
    }
    return null;
}
function findOutlinerNodeIn(node, uuid) {
    for (const child of node.children ?? []) {
        if (typeof child === 'object' && child.uuid === uuid) return child;
        if (typeof child === 'object') {
            const found = findOutlinerNodeIn(child, uuid);
            if (found) return found;
        }
    }
    return null;
}
for (const name of ['turret_anchor', 'muzzle_left', 'muzzle_right', 'muzzle_center']) {
    const uuid = model.groups.find(group => group.name === name)?.uuid;
    const node = uuid ? findOutlinerNode(uuid) : null;
    if (!node) throw new Error('Missing empty turret marker: ' + name);
    if ((node.children ?? []).length !== 0) {
        throw new Error('Turret marker must be empty: ' + name);
    }
}

const groups = new Map(model.groups.map(group => [group.uuid, group]));
const elements = new Map(model.elements.map(element => [element.uuid, element]));
const nodes = new Map();

function index(node) {
    if (node.uuid) nodes.set(node.uuid, node);
    if (!node.children) return;
    for (const child of node.children) {
        if (typeof child === 'object') index(child);
    }
}
for (const root of model.outliner) index(root);

const vector = value => [value[0], value[1], value[2]];

function build(node, parentOrigin) {
    const group = groups.get(node.uuid);
    const origin = group.origin;
    const relative = origin.map((value, axis) => value - parentOrigin[axis]);
    const cubes = [];
    const children = {};

    for (const child of node.children ?? []) {
        if (typeof child === 'string') {
            if (elements.has(child)) {
                const element = elements.get(child);
                cubes.push({
                    from: vector(element.from).map((value, axis) => value - origin[axis]),
                    to: vector(element.to).map((value, axis) => value - origin[axis]),
                    faces: element.faces
                });
            } else if (nodes.has(child)) {
                const childNode = nodes.get(child);
                const childGroup = groups.get(child);
                children[childGroup.name] = build(childNode, origin);
            }
        } else {
            const childGroup = groups.get(child.uuid);
            if (childGroup) children[childGroup.name] = build(child, origin);
        }
    }
    return {
        pivot: relative,
        angles: group.rotation.map(value => value * Math.PI / 180),
        cubes,
        children
    };
}

const root = model.outliner[0];
const data = {
    generated: 'FOOM turret Blockbench import',
    texture: 'textures/equipment/foom_turret',
    root: build(root, [0, 0, 0])
};
fs.mkdirSync(path.dirname(target), {recursive: true});
fs.writeFileSync(target, JSON.stringify(data, null, 2) + '\n');
fs.mkdirSync(path.dirname(textureTarget), {recursive: true});
fs.copyFileSync(textureSource, textureTarget);
console.log('turret import OK');
