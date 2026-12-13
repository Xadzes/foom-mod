import fs from 'node:fs';
import z from 'node:zlib';
import assert from 'node:assert/strict';
import {bakePolygon} from './polygon-export.mjs';

const source = 'blockbench/elemental_b21_v4/';
const assets = 'src/main/resources/assets/foom/';
const modules = JSON.parse(fs.readFileSync('blockbench/studio-catalog.json')).polygonAnatomy.modules;
const check = process.argv.includes('--check');
function output(path, bytes) {
    if (check) assert(fs.readFileSync(assets + path).equals(Buffer.from(bytes)), path);
    else fs.writeFileSync(assets + path, bytes);
}

// The V4 painter writes unfiltered 512px RGB rows in one IDAT.
function png(data, channels) {
    const number = n => { const b = Buffer.alloc(4); b.writeUInt32BE(n); return b; };
    function chunk(name, payload) {
        const body = Buffer.concat([Buffer.from(name), payload]);
        return Buffer.concat([number(payload.length), body, number(z.crc32(body))]);
    }
    const rows = Array.from({length:512}, (_, y) => Buffer.concat([Buffer.of(0),
        data.subarray(y*512*channels, (y+1)*512*channels)]));
    return Buffer.concat([Buffer.from('89504e470d0a1a0a','hex'),
        chunk('IHDR',Buffer.concat([number(512),number(512),Buffer.of(8,channels === 4 ? 6 : 2,0,0,0)])),
        chunk('IDAT',z.deflateSync(Buffer.concat(rows))),chunk('IEND',Buffer.alloc(0))]);
}

function textures(name, project, base, energy) {
    const original = fs.readFileSync(source + name + '.png');
    assert(original.equals(Buffer.from(project.textures[0].source.split(',')[1], 'base64')));
    assert.equal(original.toString('ascii',37,41),'IDAT');
    const raw = z.inflateSync(original.subarray(41,41+original.readUInt32BE(33)));
    assert.equal(raw.length,512*1537);
    const neutral = Buffer.alloc(512*512*3), mask = Buffer.alloc(512*512*4);
    for (let y=0;y<512;y++) {
        assert.equal(raw[y*1537],0);
        for (let x=0;x<512;x++) {
            const i = y*512+x, j = y*1537+1+x*3;
            const r=raw[j], g=raw[j+1], b=raw[j+2];
            const lum = .3*r+.55*g+.15*b;
            const eye = x<112 && y<112;
            // Pupil ink shares the iris projection. Keep highlights and dark silhouettes.
            const shade = eye ? (lum<55 ? lum : 116+lum*.54) : 184*Math.pow(lum/base,.77);
            neutral.fill(Math.min(255,Math.round(shade)),3*i,3*i+3);
            if (!eye && energy(r,g,b)) {
                mask.set([r,g,b,Math.round(Math.min(150,lum*.72))],4*i);
            }
        }
    }
    const path = 'textures/entity/polygon/'+name;
    output(path+'_shade.png',png(neutral,3));
    output(path+'_glow.png',png(mask,4));
}

const paints = {
    fire:[105,(r,g,b)=>r>211 && g>56 && b<g*.73],
    earth:[125,(r,g,b)=>r>201 && g>164 && b>126],
    ether:[137,(r,g,b)=>b>226 && r>159 && g>122],
    water:[112,(r,g,b)=>g>196 && b>158 && g>r*1.14],
    ice:[184,(r,g,b)=>b>239 && g>226],
    lightning:[160,(r,g,b)=>r>244 && g>180 && b<158],
    darkness:[67,(r,g,b)=>b>156 && r>102]
};
function count(node) {
    return node.batches.reduce((n,b)=>n+b.indices.length/3,0)+node.children.reduce((n,c)=>n+count(c),0);
}
let total=0;
for (const [element,paint] of Object.entries(paints)) {
    const name='foom_'+element, file=source+name+'.bbmodel';
    const project=JSON.parse(fs.readFileSync(file));
    textures(name,project,...paint);
    let triangles=0;
    for (const [key,options] of Object.entries(modules)) {
        const part=key.slice('foom_base_'.length);
        const binding=structuredClone(options);
        if (part==='tail') binding.splitElements=true;
        if (part==='head') binding.parts.jaw.splitElements=true;
        const {model}=bakePolygon(project,file,name,{...binding,textureNames:{0:name}});
        if (part!=='joint') triangles+=count(model.root);
        if (part==='head') {
            // V4 vertices already include B2 scaling. Expose that frame to saddle and organs only.
            const scale=element==='fire'?[.89,.9,.81]:[.85,.9,.7];
            const pivot=project.groups.find(g=>g.name==='eye_left').origin.map((v,i)=>
                (v-[4.6,.5,3.2][i]*scale[i]+(i===1?9:0))/16);
            const head=model.root;
            head.pivot=head.pivot.map((v,i)=>(v-pivot[i])/scale[i]);
            head.scale=scale.map(v=>1/v);
            model.root={name:'fit',pivot,scale,rotation:[0,0,0],batches:[],children:[head]};
        }
        output('anatomy/polygon/'+name+'_'+part+'.json',JSON.stringify(model));
    }
    assert.equal(triangles,count(JSON.parse(fs.readFileSync(source+'export/'+name+'.json')).root));
    console.log(element, triangles);
    total+=triangles;
}
assert.equal(total,17682);
