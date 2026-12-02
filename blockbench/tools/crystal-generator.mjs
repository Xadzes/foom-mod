import fs from 'node:fs';
import path from 'node:path';
import {createHash} from 'node:crypto';
import {pathToFileURL} from 'node:url';
import {atomicWrite} from './art-files.mjs';
import {crystalPaint, packAtlas, png, rgb, rockPaint} from './crystal-atlas.mjs';
import {dot, faceNormal, preview, views} from './crystal-preview.mjs';
import {boxCorners, compose, corners, localTransform, radians, subtract, transformPoint, uvCorners, zero} from './model-math.mjs';
import {readPng, visitProject} from './model-import.mjs';

const key = /^[a-z][a-z0-9_]*$/;
const between = (value, low, high) => Number.isFinite(value) && value >= low && value <= high;
const requireThat = (condition, message) => { if (!condition) throw new Error(message); };
const vector = (value, size, low, high) =>
    Array.isArray(value) && value.length === size && value.every(n => between(n, low, high));
const rounded = value => Math.round(value * 1e6) / 1e6;
const distance = (a, b) => Math.hypot(...subtract(a,b));
const midpoint = points => points[0].map((_, axis) => points.reduce((sum, point) => sum + point[axis], 0) / points.length);
const slug = value => typeof value === 'string' && key.test(value);

function validateConfig(config) {
    requireThat(slug(config.id) && slug(config.file) && typeof config.name === 'string' && config.name
        && Number.isInteger(config.seed) && between(config.seed, -2147483648, 2147483647), 'Invalid model identity or seed');
    const groups = [config.crystals, config.rock?.core, config.rock?.fragments, config.rock?.debris];
    const names = new Set();
    for (const entries of groups) {
        requireThat(Array.isArray(entries) && entries.length > 0, 'All geometry groups must contain elements');
        for (const {id} of entries) {
            requireThat(slug(id) && !names.has(id), 'Invalid or duplicate element id: '+id);
            names.add(id);
        }
    }
    for (const material of ['crystal','rock']) {
        const palette = config.palette?.[material];
        requireThat(palette?.length === 7 && palette.every(color => /^#[a-f0-9]{6}$/i.test(color)),
            'Expected seven RGB colors for '+material);
        const settings = config.textures?.[material];
        requireThat([32,64,128,256].includes(settings?.size) && between(settings.pixelsPerUnit,0.5,8)
            && slug(settings.base) && slug(settings.emissive), 'Invalid atlas settings for '+material);
    }
    const files = Object.values(config.textures).flatMap(({base,emissive}) => [base,emissive]);
    requireThat(new Set(files).size === 4, 'Expected four distinct texture names');
    for (const name of ['crystalCore','crystalEdges','rockCracks']) {
        requireThat(between(config.emissive?.[name],0,1), 'Invalid emissive strength '+name);
    }
    requireThat(between(config.emissive.crackWidth,0.01,1), 'Invalid crack width');
    requireThat(Array.isArray(config.rock.cracks) && config.rock.cracks.every(line => Array.isArray(line)
        && line.length > 1 && line.every((point,i) => vector(point,2,0,16) && (!i || distance(point,line[i-1]) > 0))),
    'Invalid rock crack polyline');
}

function verifyFace(face, inside, context) {
    const normal = faceNormal(face.points);
    const start = face.points[0];
    for (let i = 1; i < face.points.length - 1; i++) {
        const tri = [start, face.points[i], face.points[i+1]];
        requireThat(dot(faceNormal(tri),normal) > 0.99999, context+': non-planar or reversed polygon');
    }
    requireThat(dot(normal,subtract(midpoint(face.points),inside)) > 1e-6, context+': inward winding');
}

function crystal(params, density, index) {
    const {id, growth, radii, height, tipFraction, upperScale, apexOffset, phase = 0, twist = 0,
        tilt = [0,0], scale = [1,1,1], sides = 6} = params;
    requireThat(Number.isInteger(sides) && between(sides,4,8) && vector(growth,3,0,16)
        && vector(radii,2,0.1,8) && vector(apexOffset,2,-8,8) && vector(tilt,2,-75,75)
        && vector(scale,3,0.1,4) && between(height,0.4,16) && between(upperScale,0.5,1.5)
        && between(tipFraction,0.1,0.6) && Number.isFinite(phase) && Number.isFinite(twist)
        && Math.hypot(...apexOffset.map((value,i) => value/radii[i])) <= 0.25,
    id+': invalid crystal parameters');
    const start = radians([phase])[0];
    const ring = Array.from({length:sides}, (_,i) => {
        const angle = (2*Math.PI*i)/sides + start;
        return [radii[0]*Math.cos(angle),0,radii[1]*Math.sin(angle)];
    });
    const shoulder = height*(1-tipFraction);
    const local = [...ring, ...ring.map(([x,,z]) => [x*upperScale,shoulder,z*upperScale]),
        [apexOffset[0],height,apexOffset[1]]];
    const matrix = compose(localTransform(growth,radians([tilt[0],0,tilt[1]])),
        localTransform(zero,radians([0,twist,0]),scale));
    const points = local.map(vertex => transformPoint(matrix,vertex).map(rounded));
    const inside = transformPoint(matrix,[0,shoulder/2,0]);
    const edgeUse = new Map();
    const faces = [];
    const pixels = (length, min) => Math.max(min,Math.round(length*density));
    const add = (style, indices, uv, width, height, shade) => {
        const face = {style, indices, points:indices.map(i => points[i]), uv, width, height, shade,
            material:'crystal', grain:index*137+faces.length*31};
        verifyFace(face,inside,id+'/'+style);
        faces.push(face);
        for (let i = 0; i < indices.length; i++) {
            const a = indices[i];
            const b = indices[(i+1)%indices.length];
            const edge = Math.min(a,b)+':'+Math.max(a,b);
            const uses = edgeUse.get(edge) ?? [];
            uses.push(Math.sign(b-a));
            edgeUse.set(edge,uses);
        }
    };
    // Paint distinct faces even when their dihedral angles are similar.
    for (let i = 0; i < sides; i++) {
        const j = (i+1)%sides;
        const a = i+sides;
        const b = j+sides;
        const width = Math.max(distance(points[i],points[j]),distance(points[a],points[b]));
        const taper = upperScale <= 1 ? upperScale : 1/upperScale;
        const narrow = (1-taper)/2;
        const bottom = upperScale > 1 ? narrow : 0;
        const top = upperScale < 1 ? narrow : 0;
        const normal = faceNormal([points[i],points[a],points[b]]);
        const shade = 0.48 + dot(normal,[-0.38,0.06,0.61])*1.2 + 0.18*Math.sin(i*2.4+index);
        add('side',[i,a,b,j],[[bottom,1],[top,0],[1-top,0],[1-bottom,1]],pixels(width,3),
            pixels((distance(points[i],points[a])+distance(points[j],points[b]))/2,3),shade);
        const edge = subtract(points[b],points[a]);
        const tip = subtract(points[sides*2],points[a]);
        const along = dot(edge,tip)/dot(edge,edge);
        const min = Math.min(0,along);
        const span = Math.max(1,along)-min;
        const tipHeight = Math.hypot(...tip.map((value,axis) => value-edge[axis]*along));
        add('tip',[a,sides*2,b],[[-min/span,1],[(along-min)/span,0],[(1-min)/span,1]],
            pixels(Math.hypot(...edge)*span,3),pixels(tipHeight,2),shade);
    }
    const cap = ring.map(([x,,z]) => [(x/radii[0]+1)/2,(z/radii[1]+1)/2]);
    add('cap',ring.map((_,i) => i),cap,pixels(2*radii[0]*scale[0],2),pixels(2*radii[1]*scale[2],2),0);
    requireThat([...edgeUse.values()].every(uses => uses.length === 2 && uses[0]+uses[1] === 0),
        id+': non-manifold or open geometry');
    return {type:'mesh', id, origin:growth, points, faces};
}

function rock({id,from,to}, density) {
    requireThat(vector(from,3,0,16) && vector(to,3,0,16) && to.every((n,i) => n > from[i]),
        id+': invalid stone cuboid');
    const inside = midpoint([from,to]);
    const faces = Object.keys(corners).map(style => {
        const points = boxCorners(from,to,style);
        const face = {style, points, uv:uvCorners([0,0,1,1]), material:'rock',
            width:Math.max(1,Math.round(distance(points[0],points[3])*density)),
            height:Math.max(1,Math.round(distance(points[0],points[1])*density)),
            shade:{up:2.64,down:0.3,north:1.85,south:1.79,west:1.6,east:1.28}[style]};
        verifyFace(face,inside,id+'/'+style);
        return face;
    });
    return {type:'cube', id, from, to, origin:inside, faces};
}

function ovalCrystal({id, center, radii, sides}, density) {
    requireThat(vector(center,3,0,16) && vector(radii,3,0.1,8)
        && Number.isInteger(sides) && between(sides,8,16), id+': invalid oval dimensions');
    const latitudes = [-55,-23,23,55].map(angle => angle*Math.PI/180);
    const points = latitudes.flatMap(latitude => Array.from({length:sides}, (_,i) => {
        const longitude = (i+0.5)*2*Math.PI/sides;
        return [
            center[0] + radii[0]*Math.cos(latitude)*Math.cos(longitude),
            center[1] + radii[1]*Math.sin(latitude),
            center[2] + radii[2]*Math.cos(latitude)*Math.sin(longitude)
        ].map(rounded);
    }));
    points.push([center[0],center[1]-radii[1],center[2]], [center[0],center[1]+radii[1],center[2]]);
    const faces = [];
    const add = (style, indices, uv, width, height, shade) => {
        const face = {style, indices, points:indices.map(i => points[i]), uv, shade, material:'crystal',
            width:Math.max(4,Math.round(width*density)), height:Math.max(4,Math.round(height*density)),
            grain:2701+faces.length*83};
        verifyFace(face,center,id+'/'+style);
        faces.push(face);
    };
    for (let i=0; i<sides; i++) {
        const j = (i+1)%sides;
        const shade = Math.cos((i+0.5)*2*Math.PI/sides-0.8);
        for (let ring=0; ring<latitudes.length-1; ring++) {
            const a = ring*sides+i, b = ring*sides+j, c = b+sides, d = a+sides;
            add(ring === 1 ? 'oval_belly' : 'oval_bevel',[a,d,c,b],[[0,1],[0,0],[1,0],[1,1]],
                Math.max(distance(points[a],points[b]),distance(points[c],points[d])),
                distance(points[a],points[d]),shade+(ring-1)*0.45);
        }
        const last = (latitudes.length-1)*sides;
        const low = points.length-2, high = points.length-1;
        add('oval_bevel',[i,j,low],[[0,0],[1,0],[0.5,1]],distance(points[i],points[j]),
            distance(points[i],points[low]),shade-0.5);
        add('oval_bevel',[last+i,high,last+j],[[0,1],[0.5,0],[1,1]],distance(points[last+i],points[last+j]),
            distance(points[last+i],points[high]),shade+0.5);
    }
    return {type:'mesh',id,origin:center,points,faces};
}

function bbmodel(config, collection, textureFiles) {
    const id = name => {
        const hex = createHash('sha256').update(config.id + '/' + name).digest('hex');
        return hex.replace(/^(........)(....)(....)(....)(............).*$/,'$1-$2-$3-$4-$5');
    };
    const groups = [];
    const group = (name, children) => {
        const uuid = id('group/'+name);
        groups.push({name, uuid, origin:[0,0,0], rotation:[0,0,0], visibility:true, export:true});
        return {uuid, children, isOpen:name === config.id || name === 'crystals'};
    };
    const serialized = new Map();
    const elements = Object.values(collection).flat().map(object => {
        const {id:name, origin, faces, type} = object;
        const uuid = id('element/'+name);
        serialized.set(name,uuid);
        const entry = {type,name,uuid,origin,rotation:[0,0,0],visibility:true,export:true,scope:0};
        if (type === 'cube') return {...entry,from:object.from,to:object.to,box_uv:false,autouv:0,
            faces:Object.fromEntries(faces.map(face => [face.style,{texture:1,uv:face.rect}]))};
        const keys = object.points.map((_,i) => 'v'+String(i).padStart(3,'0'));
        const polygons = faces.flatMap(face => face.indices.length <= 4 ? [{face, offset:face.indices.map((_,i)=>i)}]
            : face.indices.slice(1,-1).map((_,i) => ({face,offset:[0,i+1,i+2]})));
        return {...entry, color:0,
            vertices:Object.fromEntries(keys.map((vertex,i) => [vertex,subtract(object.points[i],origin).map(rounded)])),
            faces:Object.fromEntries(polygons.map(({face,offset},i) => {
                const vertices = offset.map(j => keys[face.indices[j]]);
                return ['f'+String(i).padStart(6,'0'),
                    {texture:0, vertices, uv:Object.fromEntries(vertices.map((vertex,j) => [vertex,face.uv[offset[j]]]))}];
            }))};
    });
    const children = name => collection[name].map(({id:name}) => serialized.get(name));
    const outliner = [group(config.id, [
        group('rock_base',['rock_core','rock_fragments','scattered_debris'].map(name => group(name,children(name)))),
        group('crystals',children('crystals'))
    ])];
    const textures = textureFiles.map(({channel, file, size, bytes},i) => ({
        id:String(i), uuid:id('texture/'+channel), name:path.posix.basename(file), relative_path:file,
        source:'data:image/png;base64,'+bytes.toString('base64'), internal:false, mode:'link', saved:true,
        width:size, height:size, uv_width:size, uv_height:size, visible:i < 2
    }));
    return {meta:{format_version:'5.0',model_format:'free',box_uv:false},name:config.name,
        resolution:{width:textures[0].width,height:textures[0].height},
        elements,groups,outliner,textures};
}

export function generate(config, {includePreviews = true} = {}) {
    validateConfig(config);
    const collection = {
        rock_core:config.rock.core.map(entry => rock(entry,config.textures.rock.pixelsPerUnit)),
        rock_fragments:config.rock.fragments.map(entry => rock(entry,config.textures.rock.pixelsPerUnit)),
        scattered_debris:config.rock.debris.map(entry => rock(entry,config.textures.rock.pixelsPerUnit)),
        crystals:config.crystals.map((entry,index) => entry.shape === 'oval'
            ? ovalCrystal(entry,config.textures.crystal.pixelsPerUnit)
            : crystal(entry,config.textures.crystal.pixelsPerUnit,index))
    };
    const objects = Object.values(collection).flat();
    const faces = objects.flatMap(object => object.faces);
    for (const object of objects) for (const face of object.faces) {
        requireThat(face.points.every(point => vector(point,3,0,16)), object.id+': vertex outside [0,16]');
    }
    const bounds = [0,1,2].map(axis => {
        const values = faces.flatMap(face => face.points.map(point => point[axis]));
        return [Math.min(...values),Math.max(...values)];
    });
    const palettes = Object.fromEntries(Object.entries(config.palette).map(([name,value]) => [name,value.map(rgb)]));
    const atlases = {
        crystal:packAtlas(faces.filter(face => face.material === 'crystal'),config.textures.crystal.size,
            (face,x,y) => crystalPaint(face,x,y,config.seed,palettes.crystal,config.emissive),'crystal'),
        rock:packAtlas(faces.filter(face => face.material === 'rock'),config.textures.rock.size,
            (face,x,y) => rockPaint(face,x,y,config.seed,palettes.rock,config.emissive,config.rock.cracks),'rock')
    };
    for (const face of faces) {
        const [u,v] = face.rect;
        face.uv = face.uv.map(([x,y]) => [rounded(u+x*face.width),rounded(v+y*face.height)]);
    }
    const textureFiles = [['crystal','base'],['rock','base'],['crystal','emissive'],['rock','emissive']]
        .map(([material,pass]) => ({
            channel:material+'_'+pass, file:'textures/'+config.textures[material][pass]+'.png',
            size:config.textures[material].size, bytes:png(atlases[material][pass === 'base' ? 'base' : 'mask'])
        }));
    const project = bbmodel(config,collection,textureFiles);
    visitProject(project,config.file);
    const products = new Map(textureFiles.map(({file,size,bytes}) => {
        const {width,height} = readPng(bytes,file);
        requireThat(width === size && height === size, file+': incorrect PNG dimensions');
        return [file,bytes];
    }));
    products.set(config.file+'.bbmodel',Buffer.from(JSON.stringify(project,null,2)+'\n'));
    if (includePreviews) {
        for (const [name,view] of Object.entries(views)) {
            products.set('previews/'+name+'.png',png(preview(faces,atlases,view)));
        }
        products.set('previews/emissive.png',png(preview(faces,atlases,views.reference_angle,true)));
    }
    return {products, bounds, crystalCount:collection.crystals.length, rockCount:objects.length-collection.crystals.length};
}

if (process.argv[1] && import.meta.url === pathToFileURL(path.resolve(process.argv[1])).href) {
    const [, , source, destination, ...flags] = process.argv;
    requireThat(source && destination && flags.every(flag => ['--force','--no-previews'].includes(flag)),
        'Usage: node blockbench/tools/crystal-generator.mjs config.json output-directory [--force] [--no-previews]');
    const config = JSON.parse(fs.readFileSync(source,'utf8'));
    const {products,bounds,crystalCount,rockCount} = generate(config, {includePreviews:!flags.includes('--no-previews')});
    const existing = [...products.keys()].filter(file => fs.existsSync(path.join(destination,file)));
    requireThat(flags.includes('--force') || !existing.length,
        'Output exists: '+existing.join(', ')+'. Use a new directory or explicitly pass --force.');
    for (const [file,bytes] of products) atomicWrite(path.join(destination,file),bytes);
    console.log(crystalCount+' crystal meshes, '+rockCount+' stone cubes. XYZ bounds '+JSON.stringify(bounds));
}
