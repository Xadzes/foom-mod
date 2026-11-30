import fs from 'node:fs';
import path from 'node:path';
import {spawnSync} from 'node:child_process';
import {randomUUID} from 'node:crypto';
import {pathToFileURL} from 'node:url';
import {atomicWrite,renameWithRetry} from './art-files.mjs';
import {compileAnimations} from './animations.mjs';
import {bakeStudioComponent} from './studio-component.mjs';
import {readItem} from './items-3d.mjs';
import {loadPng} from './model-import.mjs';

const assets = 'src/main/resources/assets';
const stageName = 'build/blockbench/art-stage';
const packName = 'build/blockbench/foom-art-pack';
const resultsName = 'build/blockbench/art-results.json';

function read(file) {
    try { return JSON.parse(fs.readFileSync(file,'utf8')); }
    catch (error) { throw new Error(file+': '+error.message,{cause:error}); }
}
function json(data) { return JSON.stringify(data)+'\n'; }
function slash(file) { return file.replaceAll('\\','/'); }
function valid(condition, message) { if (!condition) throw new Error(message); }

function workPath(file) {
    valid(typeof file === 'string' && !path.isAbsolute(file) && !slash(file).split('/').some(part=>part==='..'),
        'Invalid project path: '+file);
    return file;
}

function modelSource(file) {
    valid(/^blockbench\/.+\.bbmodel$/.test(workPath(file)), 'Expected a Blockbench source path: '+file);
    return file;
}

function resource(id, prefix, suffix) {
    const match = /^([a-z0-9_-]+):([a-z0-9_/.-]+)$/.exec(id);
    valid(match && match[2].startsWith(prefix) && match[2].endsWith(suffix)
        && !match[2].split('/').some(p=>p==='.' || p==='..' || !p),
        'Invalid resource '+id+' (expected '+prefix+'…'+suffix+')');
    return assets+'/'+match[1]+'/'+match[2];
}

export function planAdditionalArt(root) {
    const manifest = read(path.join(root,'blockbench/art-catalog.json'));
    const products = new Map();
    const add = (file, data) => {
        valid(!products.has(file),'Duplicate art output '+file);
        products.set(file,json(data));
    };
    for (const entry of manifest.components) {
        const input = path.join(root,modelSource(entry.file));
        add(resource(entry.output,'anatomy/components/','.json'),bakeStudioComponent(input,path.join(root,assets)));
    }
    for (const entry of manifest.animations) {
        const input = path.join(root,modelSource(entry.file));
        const baked = compileAnimations(read(input),input,entry.prefix);
        valid(baked.clips.length,input+': project has no clips to import');
        add(resource(entry.output,'anatomy/clips/','.json'),baked);
    }
    for (const {file,id,...options} of manifest.items) {
        const input = path.join(root,modelSource(file));
        const output = resource(id.replace(':',':models/item/')+'.json','models/item/','.json');
        add(output,readItem(input,options,path.join(root,assets)));
    }
    return products;
}

function command(root, ...args) {
    const run = spawnSync(process.execPath,args,{cwd:root,stdio:'inherit'});
    if (run.error) throw run.error;
    valid(run.status===0,'Art step failed: '+args.join(' '));
}

function files(root, relative) {
    const directory = path.join(root,relative);
    if (!fs.existsSync(directory)) return [];
    return fs.readdirSync(directory,{recursive:true,withFileTypes:true})
        .filter(entry=>entry.isFile()).map(entry=>slash(path.relative(root,path.join(entry.parentPath??entry.path,entry.name)))).sort();
}

function checkAssets(root) {
    for (const file of files(root,assets)) {
        if (file.endsWith('.png')) loadPng(path.join(root,file));
        if (file.endsWith('.json')) read(path.join(root,file));
    }
}

function prepare(root) {
    const stage = path.resolve(root,stageName);
    // Only replace the fixed, disposable Gradle staging directory.
    valid(stage === path.join(root,'build','blockbench','art-stage')
        && !fs.lstatSync(stage,{throwIfNoEntry:false})?.isSymbolicLink(), 'Invalid art stage path '+stage);
    if (fs.existsSync(stage)) fs.rmSync(stage,{recursive:true});
    fs.mkdirSync(stage,{recursive:true});
    const art = path.join(root,'blockbench');
    fs.cpSync(art,path.join(stage,'blockbench'),{recursive:true,filter:file=>file!==path.join(art,'backups')});
    fs.cpSync(path.join(root,assets),path.join(stage,assets),{recursive:true});
    for (const name of ['studio-baseline.json','studio-items.json']) {
        const relative = 'build/blockbench/'+name;
        atomicWrite(path.join(stage,relative),fs.readFileSync(path.join(root,relative)));
    }
    command(stage,'blockbench/tools/models.mjs','import');
    command(stage,'blockbench/tools/studio.mjs','bake');
    command(stage,'blockbench/tools/turret.mjs');
    command(stage,'blockbench/tools/studio.mjs','items');
    const additional = planAdditionalArt(stage);
    for (const [file,data] of additional) atomicWrite(path.join(stage,file),data);
    atomicWrite(path.join(stage,'build/blockbench/additional-products.json'),json([...additional.keys()]));
    checkAssets(stage);
}

export function publishFiles(root, tasks, writer = atomicWrite) {
    const altered = [];
    try {
        for (const {file,data,old} of tasks) {
            if (old && data.equals(old)) continue;
            writer(path.join(root,file),data);
            altered.push({file,old});
        }
    } catch (error) {
        for (const {file,old} of altered.reverse()) {
            const target = path.join(root,file);
            if (old) atomicWrite(target,old);
            else fs.unlinkSync(target);
        }
        throw error;
    }
    return altered.length;
}

function snapshot(root, stage) {
    const catalog = read(path.join(stage,'blockbench/studio-catalog.json'));
    const land = read(path.join(stage,'blockbench/manifest.json'));
    const scenes = read(path.join(stage,'build/blockbench/studio-previews.json'));
    const output = new Set([
        land.derived, 'blockbench/previews/foom_base_forest.bbmodel',
        assets+'/foom/anatomy/turret.json', assets+'/foom/textures/equipment/foom_turret.png',
        ...catalog.components.map(component=>assets+'/foom/anatomy/studio/'+component.tree+'.json'),
        ...Object.values(catalog.itemProjects).map(file=>'blockbench/'+file),
        ...Object.keys(scenes).map(scene=>'blockbench/previews/'+scene+'.bbmodel'),
        ...read(path.join(stage,'build/blockbench/additional-products.json'))
    ]);
    if (fs.existsSync(path.join(stage,assets+'/foom/textures/entity/land'))) {
        for (const file of files(stage,assets+'/foom/textures/entity/land')) output.add(file);
    }
    return [...output].sort().map(file=>({
        file:workPath(file), data:fs.readFileSync(path.join(stage,file)),
        old:fs.existsSync(path.join(root,file)) ? fs.readFileSync(path.join(root,file)) : null
    }));
}

function publish(root) {
    const stage = path.resolve(root,stageName);
    command(stage,'blockbench/tools/studio.mjs','preview');
    command(stage,'blockbench/tools/models.mjs','validate');
    command(stage,'blockbench/tools/studio.mjs','check-bake');
    command(stage,'blockbench/tools/turret.mjs','--check');
    checkAssets(stage);
    const tasks = snapshot(root,stage);
    const pack = path.join(root,packName);
    const metadata = json({pack:{pack_format:34,description:'FOOM visual resources'}});
    const stagedPackFiles = files(path.join(stage,'src/main/resources'),'assets');
    const livePackFiles = files(pack,'assets');
    const samePack = fs.existsSync(path.join(pack,'pack.mcmeta'))
        && fs.readFileSync(path.join(pack,'pack.mcmeta'),'utf8') === metadata
        && stagedPackFiles.length === livePackFiles.length
        && stagedPackFiles.every((file,i)=>file===livePackFiles[i]
            && fs.readFileSync(path.join(pack,file)).equals(fs.readFileSync(path.join(stage,'src/main/resources',file))));
    const changed = tasks.filter(({data,old})=>!old || !data.equals(old)).length;
    const stats = path.join(root,resultsName);
    const result = {file:resultsName, data:Buffer.from(json({products:tasks.length,changed,pack:packName})),
        old:fs.existsSync(stats)?fs.readFileSync(stats):null};
    if (samePack) {
        publishFiles(root,[...tasks,result]);
        console.log('FOOM art verified. Published '+changed+' changed files; resource pack unchanged');
        return;
    }
    const pending = pack+'.'+randomUUID(), previous = pending+'.previous';
    let savedPrevious = false;
    let installed = false;
    let committed = false;
    try {
        fs.cpSync(path.join(stage,assets),path.join(pending,'assets'),{recursive:true});
        atomicWrite(path.join(pending,'pack.mcmeta'),metadata);
        if (fs.existsSync(pack)) {
            renameWithRetry(pack,previous);
            savedPrevious = true;
        }
        renameWithRetry(pending,pack);
        installed = true;
        publishFiles(root,[...tasks,result]);
        committed = true;
        console.log('FOOM art verified. Published '+changed+' changed files; resource pack: '+packName);
    } catch (error) {
        try {
            if (installed) renameWithRetry(pack,pending);
            if (savedPrevious) renameWithRetry(previous,pack);
        } catch (restoreError) {
            const backup = savedPrevious ? '; previous pack is at '+previous : '';
            throw new AggregateError([error,restoreError],'Art publication failed and pack rollback could not finish'+backup);
        }
        throw error;
    } finally {
        for (const temporary of committed ? [pending,previous] : [pending]) {
            try {
                fs.rmSync(temporary,{recursive:true,force:true,maxRetries:3});
            } catch (error) {
                console.warn('Could not remove temporary art pack '+temporary+': '+error.message);
            }
        }
    }
}

if (process.argv[1] && import.meta.url===pathToFileURL(path.resolve(process.argv[1])).href) {
    const root = process.cwd();
    switch (process.argv[2]) {
        case 'prepare': prepare(root); break;
        case 'publish': publish(root); break;
        case 'additional': {
            const files = [...planAdditionalArt(root)].map(([file,data])=>({
                file,data:Buffer.from(data),old:fs.existsSync(file)?fs.readFileSync(file):null
            }));
            console.log('Updated '+publishFiles(root,files)+' item/component/animation resources');
            break;
        }
        default: throw new Error('Expected prepare, publish or additional');
    }
}
