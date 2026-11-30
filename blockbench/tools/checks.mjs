// Run all commands against a private project copy. A failing test never edits the artist source.
import fs from 'node:fs';
import path from 'node:path';
import {spawnSync} from 'node:child_process';
import assert from 'node:assert/strict';

const manifest=JSON.parse(fs.readFileSync('blockbench/manifest.json'));
const dir=fs.mkdtempSync(path.resolve('build/blockbench/test-'));
const at=file=>path.join(dir,file);
function copy(file) {
    fs.mkdirSync(path.dirname(at(file)),{recursive:true});
    fs.copyFileSync(file,at(file));
}
function run(action,...args) {
    const result=spawnSync(process.execPath,['blockbench/tools/models.mjs',action,...args],{cwd:dir,encoding:'utf8'});
    if(result.error) throw result.error;
    return result;
}
function ok(action,...args) {
    const result=run(action,...args);
    assert.equal(result.status,0,result.stderr);
}
function firstShellCube(project,segment) {
    const shell=segment.children.find(node=>project.groups.some(group=>group.uuid===node.uuid && group.name==='segment_shell'));
    const cubeId=shell.children.find(child=>typeof child==='string');
    return project.elements.find(cube=>cube.uuid===cubeId);
}
function nestExtraLeg(project) {
    const segment=project.outliner[0].children.find(node=>project.groups.some(group=>group.uuid===node.uuid && group.name==='segment'));
    const right=segment.children.find(node=>project.groups.some(group=>group.uuid===node.uuid && group.name==='right_feet'));
    const front=right.children.find(node=>project.groups.some(group=>group.uuid===node.uuid && group.name==='front'));
    const duplicate={...project.groups.find(group=>group.uuid===front.uuid),name:'front_extra',uuid:'00000000-0000-0000-0000-000000000001'};
    project.groups.push(duplicate);
    front.children.push({uuid:duplicate.uuid,children:[]});
}
try {
    for(const file of ['blockbench/manifest.json','blockbench/tools/models.mjs','blockbench/tools/preview.mjs',
        'blockbench/tools/model-import.mjs','blockbench/tools/model-math.mjs','blockbench/tools/animations.mjs',
        'blockbench/tools/Atlas.java',manifest.texture,manifest.originalAtlas,manifest.source,manifest.derived,
        'build/blockbench/baked.json']) copy(file);
    const original=fs.readFileSync(at(manifest.source),'utf8');
    ok('import');
    const game=fs.readFileSync(at(manifest.derived),'utf8');
    ok('import');
    assert.equal(fs.readFileSync(at(manifest.derived),'utf8'),game);
    const mutate=edit=>{
        const project=JSON.parse(original);
        edit(project);
        fs.writeFileSync(at(manifest.source),JSON.stringify(project));
    };
    for(const [problem,edit] of [
        ['missing head_shell',p=>p.groups.find(g=>g.name==='head_shell').name='wrong'],
        ['missing cargo_anchor',p=>p.groups.find(g=>g.name==='cargo_anchor').name='wrong'],
        ['leg groups must contain cubes directly',nestExtraLeg],
        ['duplicate UUID',p=>p.elements[1].uuid=p.elements[0].uuid],
        ['outside atlas',p=>p.elements[0].faces.south.uv[0]=200],
        ['ordinary per-face',p=>p.elements[0].type='mesh'],
        ['expected one',p=>p.textures=[]]
    ]) {
        mutate(edit);
        const bad=run('import');
        assert.notEqual(bad.status,0);
        assert.ok(bad.stderr.includes(problem),bad.stderr);
        assert.equal(fs.readFileSync(at(manifest.derived),'utf8'),game);
    }
    mutate(p=>{
        const segment=p.outliner[0].children.find(node=>p.groups.some(group=>group.uuid===node.uuid && group.name==='segment'));
        const cube=firstShellCube(p,segment);
        cube.to[0]+=0.5;
    });
    const edited=fs.readFileSync(at(manifest.source),'utf8');
    ok('export');
    assert.equal(fs.readFileSync(at(manifest.source),'utf8'),edited);
    assert.notEqual(run('validate').status,0);
    ok('import');
    const imported=JSON.parse(fs.readFileSync(at(manifest.derived)));
    assert.equal(imported.segment.segment_shell.cubes[0].to[0],JSON.parse(game).segment.segment_shell.cubes[0].to[0]+0.5);
    const view=JSON.parse(fs.readFileSync(at('blockbench/previews/foom_base_forest.bbmodel')));
    const segments=view.outliner[0].children.filter(node=>view.groups.some(group=>group.uuid===node.uuid && /^segment_\d+$/.test(group.name)));
    const shells=segments.map(segment=>firstShellCube(view,segment));
    assert.equal(shells.length,3);
    shells.forEach((cube,i)=>assert.ok(Math.abs(cube.to[0]-imported.segment.segment_shell.cubes[0].to[0]*manifest.previewSegments[i].scale)<1e-6));
    const texturedProject=JSON.parse(edited);
    texturedProject.textures[0].source='data:image/png;base64,'+fs.readFileSync(at(manifest.texture)).toString('base64');
    fs.writeFileSync(at(manifest.source),JSON.stringify(texturedProject));
    const paintedAtlas=view.textures[0].source;
    fs.writeFileSync(at(manifest.texture),Buffer.from(paintedAtlas.split(',')[1],'base64'));
    const mismatch=run('import');
    assert.notEqual(mismatch.status,0);
    assert.match(mismatch.stderr,/Embedded and external PNG differ/);
    texturedProject.textures[0].source=paintedAtlas;
    fs.writeFileSync(at(manifest.source),JSON.stringify(texturedProject));
    ok('import');
    const resource=JSON.parse(fs.readFileSync(at(manifest.derived))).texture;
    assert.match(resource,/^textures\/entity\/land\/[a-f0-9]{64}\.png$/);
    assert.deepEqual(fs.readFileSync(at('src/main/resources/assets/foom/'+resource)),fs.readFileSync(at(manifest.texture)));
    ok('validate');
    console.log('Converter regression checks passed (geometry, instances, texture, protection and failure recovery)');
} finally {
    // Only this freshly created private test directory is owned by the test.
    fs.rmSync(dir,{recursive:true,force:true});
}
