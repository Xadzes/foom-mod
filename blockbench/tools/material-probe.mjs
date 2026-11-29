// Test assets stay under build and are mounted only by runModelProbe.
import fs from 'node:fs';
import path from 'node:path';
import {deflateSync} from 'node:zlib';
import {bakeStudioComponent} from './studio-component.mjs';

const pack = 'build/blockbench/probe-client/resourcepacks/foom-probe';
const assets = pack + '/assets';
const output = assets + '/foom';
const directory = output + '/textures/e3_probe';
fs.mkdirSync(directory,{recursive:true});

function chunk(name, data) {
    const payload = Buffer.concat([Buffer.from(name),data]);
    let crc = -1;
    for (const byte of payload) {
        crc ^= byte;
        for (let bit=0;bit<8;bit++) crc = (crc >>> 1) ^ ((crc & 1) ? 0xedb88320 : 0);
    }
    const length = Buffer.alloc(4), checksum = Buffer.alloc(4);
    length.writeUInt32BE(data.length);
    checksum.writeUInt32BE((crc ^ -1) >>> 0);
    return Buffer.concat([length,payload,checksum]);
}

function texture(name, width, height, color, masked = false) {
    const stride = width*4+1;
    const pixels = Buffer.alloc(stride*height);
    for (let y=0;y<height;y++) {
        for (let x=0;x<width;x++) {
            const stripe = ((x>>2)+(y>>2))%2;
            const pixel = y*stride+x*4+1;
            pixels.set([...color.map(channel=>Math.max(0, channel-stripe*24)),
                masked && stripe ? masked === 'blend' ? 96 : 0 : 255],pixel);
        }
    }
    const header = Buffer.alloc(13);
    header.writeUInt32BE(width,0);
    header.writeUInt32BE(height,4);
    header.set([8,6],8);
    const snapshot = Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),chunk('IHDR',header),
        chunk('IDAT',deflateSync(pixels)),chunk('IEND',Buffer.alloc(0))]);
    fs.writeFileSync(directory+'/'+name+'.png',snapshot);
    return {uuid:'e3-probe-'+name,name:name+'.png',relative_path:'../'+path.relative(pack,directory).replaceAll('\\','/')+'/'+name+'.png',
        uv_width:width,uv_height:height, resource:'foom:textures/e3_probe/'+name+'.png'};
}

const bone = texture('bone',64,128,[174,152,124]);
const shell = texture('shell',128,64,[61,97,112]);
const trim = texture('trim',32,64,[162,217,208],'blend');
const mask = texture('glow',32,32,[239,252,252],true);

const guardian = JSON.parse(fs.readFileSync('blockbench/creatures/bone_guardian.bbmodel','utf8'));
const [root] = guardian.outliner;
const plate = guardian.groups.find(group => group.name === 'shell_0');
const old = root.children.find(node => node.uuid === plate.uuid);
const source = 'build/blockbench/e3-materials/plate.bbmodel';
const originalOrigin = [...plate.origin];
const rootGroup = guardian.groups.find(group=>group.uuid===root.uuid);
const plateCubes = guardian.elements.filter(element=>old.children.includes(element.uuid));
plateCubes[0].to[0] += 1.75;
plateCubes[0].rotation = [27,19,-14];
plateCubes[0].origin = originalOrigin;
plate.scale = [1.45,0.62,-1.7];
for (const cube of plateCubes) {
    for (const [face,data] of Object.entries(cube.faces)) {
        const useTrim = face === 'south' || face === 'up';
        const atlas = useTrim ? trim : shell;
        data.texture = useTrim ? 1 : 0;
        data.uv = data.uv.map((value,axis)=>value*(axis%2 ? atlas.uv_height : atlas.uv_width)/128);
    }
}
const linked = [shell,trim].map(({resource,...entry})=>({...entry,
    relative_path:path.relative(path.dirname(source),directory+'/'+entry.name).replaceAll('\\','/')}));
fs.mkdirSync(path.dirname(source),{recursive:true});
fs.writeFileSync(source, JSON.stringify({
    meta:guardian.meta, resolution:{width:128,height:128},
    groups:[rootGroup,plate], elements:plateCubes, outliner:[{...root,children:[old]}], textures:linked
})+'\n');
const component = bakeStudioComponent(source,assets);
const componentPath = 'anatomy/components/e3_probe_plate.json';
fs.mkdirSync(path.dirname(output+'/'+componentPath),{recursive:true});
fs.writeFileSync(output+'/'+componentPath,JSON.stringify(component)+'\n');

const boneGroups = ['neck','skull','mandible','torso','crown','fore_left','fore_right','hind_left','hind_right'];
const materials = Object.fromEntries(boneGroups.map(group=>[group,{texture:bone.resource,mode:'solid',tint:'white'}]));
materials.shell_0 = {mode:'cutout',tint:'white'};
materials.shell_1 = {texture:shell.resource,mode:'solid',tint:'white'};
materials.shell_2 = {texture:trim.resource,mode:'translucent',tint:'white'};
for (const side of ['left','right']) {
    materials['eye_'+side] = {layers:[{texture:mask.resource,emissive:true,tint:'genetic.eyes'}]};
}
materials['tail_6/crystal'] = {layers:[{texture:mask.resource,emissive:true,tint:'elemental'},
    {texture:mask.resource,tint:'#7DF2D2'}]};
const variant = output+'/anatomy/visuals/guardian/slate.json';
fs.mkdirSync(path.dirname(variant),{recursive:true});
fs.writeFileSync(variant,JSON.stringify({parts:{shell_0:{model:'foom:'+componentPath,part:'shell_0'}},materials},null,2)+'\n');
console.log('Prepared isolated Slate visual, independent 64×128, 128×64, 32×64 and 32×32 PNGs');
